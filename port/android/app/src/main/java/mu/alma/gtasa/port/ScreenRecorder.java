package mu.alma.gtasa.port;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaScannerConnection;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.Range;
import android.view.Surface;

import java.io.File;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Records the game's frames and sound to MP4 with the Android hardware
 * encoders.
 *
 * The native side copies the game's back buffer into one of three shared
 * textures and draws it into the encoder's input surface on its own thread.
 * For sound, OpenAL's final mixed output is copied into a small lock-free
 * buffer, and an AAC encoder converts it on the muxer's worker thread. This
 * class configures the codecs and muxer and drains their output on its own
 * worker thread, so the game's GL and audio threads never wait for a codec.
 * F9 toggles recording from the native key handler.
 */
public final class ScreenRecorder {

    public interface Listener {
        void onRecorderActiveChanged(boolean active);

        void onRecorderPermissionRequired();
    }

    private static final long MIN_FREE_BYTES = 200L * 1024L * 1024L;
    private static final long STOP_TIMEOUT_MS = 2000L;
    private static final long FINALIZE_TIMEOUT_MS = 1500L;
    private static final long PAUSE_JOIN_TIMEOUT_MS = 4000L;
    private static final long DEQUEUE_TIMEOUT_US = 10000L;
    private static final long STORAGE_CHECK_MS = 1000L;
    private static final int AUDIO_PCM_BYTES = 8192;
    private static final String RECORDINGS_DIR = "GTA-SA/Recordings";

    private static final List<Object> LEAKED_ON_TIMEOUT = new ArrayList<>();

    private final Context context;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();

    private Thread worker;
    private boolean stopRequested;

    public ScreenRecorder(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    /** F9: start a recording, or stop the current one. */
    public void toggle() {
        synchronized (lock) {
            if (worker == null) {
                stopRequested = false;
                worker = new Thread(this::run, "ScreenRecorder");
                worker.start();
            } else {
                stopRequested = true;
                lock.notifyAll();
            }
        }
    }

    /** Stops recording on pause. Waits a bounded time and never hangs the UI. */
    public void stopForPause() {
        Thread thread;
        synchronized (lock) {
            if (worker == null)
                return;
            stopRequested = true;
            lock.notifyAll();
            thread = worker;
        }
        try {
            thread.join(PAUSE_JOIN_TIMEOUT_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private boolean isStopRequested() {
        synchronized (lock) {
            return stopRequested;
        }
    }

    private boolean hasStoragePermission() {
        if (Build.VERSION.SDK_INT >= 30)
            return Environment.isExternalStorageManager();
        return context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void run() {
        Session session = null;
        boolean timedOut = false;
        String stopMessage = null;
        String savedNote = null;
        boolean sessionActive = false;
        try {
            if (!hasStoragePermission()) {
                if (Build.VERSION.SDK_INT <= 29)
                    mainHandler.post(() -> listener.onRecorderPermissionRequired());
                else
                    postMessage("Screen recording needs storage access. Allow it in the launcher.");
                return;
            }
            if (!prepareDirectory())
                return;

            session = startSession();
            if (session == null)
                return;

            sessionActive = true;
            setActive(true);
            StopResult result = recordLoop(session);
            stopMessage = result.message;
            savedNote = result.note;
            timedOut = result.timedOut;
        } catch (Exception e) {
            stopMessage = "Recording stopped: " + e.getMessage();
        } finally {
            if (session != null) {
                if (!timedOut) {
                    finishCodec(session);
                } else {
                    closeMuxer(session, true);
                    if (session.audioCodec != null)
                        releaseCodec(session.audioCodec, true);
                    // Keep the codec and surface alive for the abandoned encoder thread.
                    synchronized (LEAKED_ON_TIMEOUT) {
                        LEAKED_ON_TIMEOUT.add(session.codec);
                        LEAKED_ON_TIMEOUT.add(session.surface);
                    }
                }
                if (stopMessage != null)
                    postMessage(stopMessage);
                else
                    postSavedMessage(session.lastSavedName, savedNote);
            }
            synchronized (lock) {
                worker = null;
                stopRequested = false;
            }
            if (sessionActive)
                setActive(false);
        }
    }

    private boolean prepareDirectory() {
        File dir = recordingsDir();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            postMessage("Screen recording failed: cannot create " + dir.getAbsolutePath());
            return false;
        }
        if (!dir.canWrite()) {
            postMessage("Screen recording is off: no write access to " + dir.getAbsolutePath());
            return false;
        }
        if (availableBytes(dir) < MIN_FREE_BYTES) {
            postMessage("Screen recording is off: not enough free storage.");
            return false;
        }
        return true;
    }

    private File recordingsDir() {
        return new File(Environment.getExternalStorageDirectory(), RECORDINGS_DIR);
    }

    private static long availableBytes(File dir) {
        try {
            return new StatFs(dir.getAbsolutePath()).getAvailableBytes();
        } catch (Exception e) {
            return Long.MAX_VALUE;
        }
    }

    private Session startSession() {
        long size = nativeSourceSize();
        int sourceWidth = (int) (size >>> 32);
        int sourceHeight = (int) size;
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            postMessage("Screen recording is not ready yet. Press F9 again.");
            return null;
        }

        RecorderSettings settings = RecorderSettings.load(
                context.getSharedPreferences(LauncherSettings.PREFS, Context.MODE_PRIVATE));
        List<Attempt> attempts = buildAttempts(sourceWidth, sourceHeight, settings);
        if (attempts.isEmpty()) {
            postMessage("Screen recording is not supported by this device's video encoder.");
            return null;
        }

        String lastError = null;
        for (Attempt attempt : attempts) {
            MediaCodec codec = null;
            Surface surface = null;
            boolean started = false;
            boolean keep = false;
            try {
                codec = MediaCodec.createByCodecName(attempt.codecName);
                MediaFormat format = MediaFormat.createVideoFormat(attempt.mime, attempt.width, attempt.height);
                format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
                format.setInteger(MediaFormat.KEY_BIT_RATE, attempt.bitrate);
                format.setInteger(MediaFormat.KEY_FRAME_RATE, attempt.fps);
                format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                surface = codec.createInputSurface();
                codec.start();
                started = true;
                String error = nativeStart(surface, attempt.width, attempt.height, attempt.fps);
                if (error == null) {
                    Session session = new Session();
                    session.codec = codec;
                    session.surface = surface;
                    session.width = attempt.width;
                    session.height = attempt.height;
                    session.settings = settings;
                    session.startMs = SystemClock.elapsedRealtime();
                    session.dir = recordingsDir();
                    session.baseName = "rec_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                            .format(new Date());
                    if (attempt.scalePercent != settings.scalePercent || attempt.fps != settings.fps) {
                        postMessage("Recording at " + attempt.scalePercent + "% and " + attempt.fps
                                + " fps: the video encoder cannot use the chosen size and rate.");
                    }
                    String audioError = startAudio(session);
                    if (audioError != null)
                        postMessage(audioError);
                    keep = true;
                    return session;
                }
                lastError = error;
            } catch (Exception e) {
                lastError = "Recording failed: " + e.getMessage();
            } finally {
                if (!keep) {
                    if (surface != null)
                        surface.release();
                    if (codec != null)
                        releaseCodec(codec, started);
                }
            }
        }
        postMessage(lastError != null ? lastError
                : "Screen recording is not supported by this device's video encoder.");
        return null;
    }

    /**
     * Starts the AAC encoder for the game audio when the game has audio output.
     * Returns an error message if the encoder cannot start, or null when audio
     * is ready or the game is silent (the recording then has no audio track).
     */
    private String startAudio(Session session) {
        if (!session.settings.audio)
            return null;
        long format = nativeAudioFormat();
        int rate = (int) (format >>> 32);
        int channels = (int) (format & 0xffffL);
        if (rate <= 0 || (channels != 1 && channels != 2))
            return null;
        MediaCodec codec = null;
        boolean started = false;
        try {
            codec = MediaCodec.createEncoderByType("audio/mp4a-latm");
            MediaFormat fmt = MediaFormat.createAudioFormat("audio/mp4a-latm", rate, channels);
            fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            int bitrate = session.settings.audioBitrateFor(channels);
            try {
                MediaCodecInfo.CodecCapabilities caps = codec.getCodecInfo()
                        .getCapabilitiesForType("audio/mp4a-latm");
                if (caps != null && caps.getAudioCapabilities() != null) {
                    MediaCodecInfo.AudioCapabilities audioCaps = caps.getAudioCapabilities();
                    if (!audioCaps.isSampleRateSupported(rate))
                        throw new IllegalStateException("sample rate is not supported");
                    bitrate = clampBitrate(bitrate, audioCaps.getBitrateRange());
                }
            } catch (IllegalStateException e) {
                throw e;
            } catch (Exception ignored) {
                // Capabilities are optional; use the standard bitrate.
            }
            fmt.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
            fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, AUDIO_PCM_BYTES);
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            started = true;
            session.audioCodec = codec;
            session.audioSampleRate = rate;
            session.audioChannels = channels;
            session.audioFrameBytes = channels * 2;
            session.audioDeadlineMs = SystemClock.elapsedRealtime() + 2000L;
            session.audioPcm = new byte[AUDIO_PCM_BYTES];
            return null;
        } catch (Exception e) {
            if (codec != null)
                releaseCodec(codec, started);
            return "Recording without sound: the audio encoder could not start.";
        }
    }

    private static void releaseCodec(MediaCodec codec, boolean started) {
        try {
            if (started)
                codec.stop();
        } catch (Exception ignored) {
        }
        try {
            codec.release();
        } catch (Exception ignored) {
        }
    }

    private static final class Attempt {
        final String codecName;
        final String mime;
        final int width;
        final int height;
        final int bitrate;
        final int scalePercent;
        final int fps;

        Attempt(String codecName, String mime, int width, int height, int bitrate,
                int scalePercent, int fps) {
            this.codecName = codecName;
            this.mime = mime;
            this.width = width;
            this.height = height;
            this.bitrate = bitrate;
            this.scalePercent = scalePercent;
            this.fps = fps;
        }
    }

    /**
     * Encoder candidates, best first: the chosen codec, size and frame rate
     * first, then H.264, smaller sizes and lower rates when the encoder cannot
     * use the choice. Only sizes and rates the codec reports as supported are
     * tried; nothing goes above the chosen size or rate.
     */
    private static List<Attempt> buildAttempts(int sourceWidth, int sourceHeight,
                                               RecorderSettings settings) {
        List<Attempt> attempts = new ArrayList<>();
        String[] mimes = RecorderSettings.CODEC_H264.equals(settings.codec)
                ? new String[]{"video/avc"} : new String[]{"video/hevc", "video/avc"};
        MediaCodecInfo[] infos = new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
        double quality = settings.qualityMultiplier();

        for (int scalePercent : RecorderSettings.SCALE_PERCENTS) {
            if (scalePercent > settings.scalePercent)
                continue;
            double scale = scalePercent / 100.0;
            for (int fps : RecorderSettings.FPS_VALUES) {
                if (fps > settings.fps)
                    continue;
                for (String mime : mimes) {
                    for (MediaCodecInfo info : infos) {
                        if (!info.isEncoder() || !supportsType(info, mime))
                            continue;
                        MediaCodecInfo.VideoCapabilities caps;
                        try {
                            MediaCodecInfo.CodecCapabilities codecCaps =
                                    info.getCapabilitiesForType(mime);
                            caps = codecCaps.getVideoCapabilities();
                        } catch (Exception e) {
                            continue;
                        }
                        if (caps == null)
                            continue;
                        int alignW = Math.max(1, caps.getWidthAlignment());
                        int alignH = Math.max(1, caps.getHeightAlignment());
                        int width = ((int) Math.floor(sourceWidth * scale) / alignW) * alignW;
                        int height = ((int) Math.floor(sourceHeight * scale) / alignH) * alignH;
                        if (width <= 0 || height <= 0)
                            continue;
                        try {
                            if (!caps.isSizeSupported(width, height)
                                    || !caps.areSizeAndRateSupported(width, height, fps))
                                continue;
                            Range<Integer> bitrateRange = caps.getBitrateRange();
                            long pixels = (long) width * height;
                            long perPixel = "video/hevc".equals(mime) ? 6L : 8L;
                            long wanted = Math.round(pixels * perPixel * quality);
                            int high = clampBitrate(wanted, bitrateRange);
                            attempts.add(new Attempt(info.getName(), mime, width, height, high,
                                    scalePercent, fps));
                            int low = clampBitrate(wanted * 2L / 3L, bitrateRange);
                            if (low != high)
                                attempts.add(new Attempt(info.getName(), mime, width, height, low,
                                        scalePercent, fps));
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        }
        return attempts;
    }

    private static boolean supportsType(MediaCodecInfo info, String mime) {
        for (String type : info.getSupportedTypes()) {
            if (mime.equals(type))
                return true;
        }
        return false;
    }

    private static int clampBitrate(long value, Range<Integer> range) {
        long lower = range.getLower();
        long upper = range.getUpper();
        long clamped = Math.max(lower, Math.min(upper, value));
        return (int) clamped;
    }

    private static final class Session {
        MediaCodec codec;
        Surface surface;
        int width;
        int height;
        RecorderSettings settings;
        long startMs;
        File dir;
        String baseName;
        MediaMuxer muxer;
        File currentFile;
        MediaFormat outputFormat;
        int trackIndex;
        long segmentBaseUs = -1L;
        int segmentIndex;
        String lastSavedName;
        boolean muxerFailed;
        final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

        MediaCodec audioCodec;
        int audioSampleRate;
        int audioChannels;
        int audioFrameBytes;
        MediaFormat audioFormat;
        int audioTrackIndex = -1;
        long audioFramesFed;
        long audioBaseUs;
        boolean audioBaseSet;
        boolean audioFailed;
        long audioDeadlineMs;
        byte[] audioPcm;
        int audioPcmPos;
        int audioPcmLen;
        final MediaCodec.BufferInfo audioInfo = new MediaCodec.BufferInfo();
        final ArrayList<PendingSample> pending = new ArrayList<>();
    }

    /** A codec output sample held until the muxer knows both track formats. */
    private static final class PendingSample {
        final byte[] data;
        final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        final boolean audio;

        PendingSample(byte[] data, MediaCodec.BufferInfo src, boolean audio) {
            this.data = data;
            this.info.set(0, src.size, src.presentationTimeUs, src.flags);
            this.audio = audio;
        }
    }

    private static final class StopResult {
        final String message;
        final boolean timedOut;
        final String note;

        StopResult(String message, boolean timedOut, String note) {
            this.message = message;
            this.timedOut = timedOut;
            this.note = note;
        }
    }

    private StopResult recordLoop(Session session) {
        boolean stopping = false;
        long stopDeadline = 0L;
        long nextStorageCheck = SystemClock.elapsedRealtime() + STORAGE_CHECK_MS;
        long timeLimitMs = session.settings.timeLimitMs();
        String stopMessage = null;
        String stopNote = null;

        while (true) {
            long now = SystemClock.elapsedRealtime();
            if (!stopping && isStopRequested()) {
                nativeRequestStop();
                stopping = true;
                stopDeadline = now + STOP_TIMEOUT_MS;
            }
            if (!stopping && timeLimitMs > 0L && now - session.startMs >= timeLimitMs) {
                stopNote = "time limit reached";
                nativeRequestStop();
                stopping = true;
                stopDeadline = now + STOP_TIMEOUT_MS;
            }

            int index;
            try {
                index = session.codec.dequeueOutputBuffer(session.info, DEQUEUE_TIMEOUT_US);
            } catch (Exception e) {
                stopMessage = "Recording stopped: the video encoder failed.";
                nativeRequestStop();
                stopping = true;
                stopDeadline = now + STOP_TIMEOUT_MS;
                index = MediaCodec.INFO_TRY_AGAIN_LATER;
            }

            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                session.outputFormat = session.codec.getOutputFormat();
                maybeOpenMuxer(session);
            } else if (index >= 0) {
                boolean end = (session.info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                if (!end)
                    writeSample(session, index, false);
                session.codec.releaseOutputBuffer(index, false);
                if (end)
                    break;
            }

            if (!stopping && session.audioCodec != null && session.audioFormat == null
                    && SystemClock.elapsedRealtime() >= session.audioDeadlineMs) {
                abortAudio(session);
            }
            serviceAudio(session);

            if (!stopping && session.muxerFailed) {
                stopMessage = "Recording stopped: cannot write to storage.";
                nativeRequestStop();
                stopping = true;
                stopDeadline = SystemClock.elapsedRealtime() + STOP_TIMEOUT_MS;
            }

            if (!stopping && session.audioFailed) {
                stopMessage = "Recording stopped: the audio encoder failed.";
                nativeRequestStop();
                stopping = true;
                stopDeadline = SystemClock.elapsedRealtime() + STOP_TIMEOUT_MS;
            }

            if (!nativeIsActive()) {
                String error = nativeTakeError();
                if (error != null && !error.isEmpty() && stopMessage == null)
                    stopMessage = error;
                break;
            }

            now = SystemClock.elapsedRealtime();
            if (stopping && now >= stopDeadline) {
                nativeAbandon();
                return new StopResult(
                        stopMessage != null ? stopMessage : "Recording stopped after a timeout.", true,
                        null);
            }

            if (!stopping && now >= nextStorageCheck) {
                nextStorageCheck = now + STORAGE_CHECK_MS;
                if (availableBytes(session.dir) < MIN_FREE_BYTES) {
                    stopMessage = "Recording stopped: storage is full.";
                    nativeRequestStop();
                    stopping = true;
                    stopDeadline = now + STOP_TIMEOUT_MS;
                }
            }
        }

        if (!stopping) {
            nativeRequestStop();
        }
        return new StopResult(stopMessage, false, stopNote);
    }

    private void serviceAudio(Session session) {
        if (session.audioCodec == null || session.audioFailed)
            return;
        feedAudio(session);
        if (session.audioFailed)
            return;
        while (true) {
            int index;
            try {
                index = session.audioCodec.dequeueOutputBuffer(session.audioInfo, 0L);
            } catch (Exception e) {
                session.audioFailed = true;
                return;
            }
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                session.audioFormat = session.audioCodec.getOutputFormat();
                maybeOpenMuxer(session);
            } else if (index >= 0) {
                boolean end = (session.audioInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                if (!end)
                    writeSample(session, index, true);
                try {
                    session.audioCodec.releaseOutputBuffer(index, false);
                } catch (Exception ignored) {
                }
                if (end)
                    return;
            } else {
                return;
            }
        }
    }

    /** Drops audio when the AAC encoder does not come up and keeps video running. */
    private void abortAudio(Session session) {
        if (session.audioCodec != null)
            releaseCodec(session.audioCodec, true);
        session.audioCodec = null;
        session.audioTrackIndex = -1;
        session.audioFailed = false;
        maybeOpenMuxer(session);
    }

    /**
     * Moves captured PCM from the native ring into the AAC encoder.
     * Returns true when the ring and the Java buffer hold no more data.
     */
    private boolean feedAudio(Session session) {
        if (session.audioCodec == null || session.audioFailed)
            return true;
        while (true) {
            if (session.audioPcmPos >= session.audioPcmLen) {
                int count = nativeAudioRead(session.audioPcm, session.audioPcm.length);
                if (count <= 0) {
                    session.audioPcmPos = 0;
                    session.audioPcmLen = 0;
                    return true;
                }
                if (!session.audioBaseSet) {
                    session.audioBaseUs = nativeAudioStartOffsetUs();
                    session.audioBaseSet = true;
                }
                session.audioPcmPos = 0;
                session.audioPcmLen = count;
            }
            int index;
            try {
                index = session.audioCodec.dequeueInputBuffer(0L);
            } catch (Exception e) {
                session.audioFailed = true;
                return true;
            }
            if (index < 0)
                return false;
            ByteBuffer input;
            try {
                input = session.audioCodec.getInputBuffer(index);
            } catch (Exception e) {
                session.audioFailed = true;
                return true;
            }
            if (input == null) {
                session.audioFailed = true;
                return true;
            }
            input.clear();
            int frameBytes = session.audioFrameBytes;
            int capacity = input.capacity() / frameBytes * frameBytes;
            int remaining = session.audioPcmLen - session.audioPcmPos;
            if (capacity <= 0) {
                session.audioFailed = true;
                return true;
            }
            int take = Math.min(remaining, capacity);
            input.put(session.audioPcm, session.audioPcmPos, take);
            long ptsUs = audioPtsUs(session);
            session.audioFramesFed += take / frameBytes;
            session.audioPcmPos += take;
            session.audioCodec.queueInputBuffer(index, 0, take, ptsUs, 0);
        }
    }

    private long audioPtsUs(Session session) {
        return session.audioBaseUs + session.audioFramesFed * 1000000L / session.audioSampleRate;
    }

    private void writeSample(Session session, int index, boolean audio) {
        MediaCodec source = audio ? session.audioCodec : session.codec;
        MediaCodec.BufferInfo info = audio ? session.audioInfo : session.info;
        if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0)
            return;
        int size = info.size;
        if (size <= 0)
            return;
        ByteBuffer buffer;
        try {
            buffer = source.getOutputBuffer(index);
        } catch (Exception e) {
            return;
        }
        if (buffer == null)
            return;
        if (session.muxer == null) {
            if (session.pending.size() >= 30)
                session.pending.remove(0);
            byte[] copy = new byte[size];
            buffer.position(info.offset);
            buffer.get(copy, 0, size);
            session.pending.add(new PendingSample(copy, info, audio));
            return;
        }
        writeToMuxer(session, buffer, info, audio, true);
    }

    private void writeToMuxer(Session session, ByteBuffer buffer, MediaCodec.BufferInfo info,
            boolean audio, boolean allowRotate) {
        int track = audio ? session.audioTrackIndex : session.trackIndex;
        if (track < 0)
            return;
        if (session.segmentBaseUs < 0L)
            session.segmentBaseUs = info.presentationTimeUs;
        info.presentationTimeUs = Math.max(0L, info.presentationTimeUs - session.segmentBaseUs);
        try {
            session.muxer.writeSampleData(track, buffer, info);
        } catch (Exception e) {
            if (audio)
                session.audioFailed = true;
            else
                session.muxerFailed = true;
            return;
        }
        if (allowRotate) {
            File file = session.currentFile;
            if (file != null && file.length() >= session.settings.splitBytes())
                rotateMuxer(session);
        }
    }

    private void maybeOpenMuxer(Session session) {
        if (session.muxer != null)
            return;
        if (session.outputFormat == null)
            return;
        if (session.audioCodec != null && session.audioFormat == null)
            return;
        if (!openMuxer(session))
            session.muxerFailed = true;
    }

    private boolean openMuxer(Session session) {
        if (session.outputFormat == null)
            return false;
        String suffix = session.segmentIndex == 0 ? "" : "_" + (session.segmentIndex + 1);
        File file = new File(session.dir, session.baseName + suffix + ".mp4");
        MediaMuxer muxer = null;
        try {
            muxer = new MediaMuxer(file.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int videoTrack = muxer.addTrack(session.outputFormat);
            int audioTrack = -1;
            if (session.audioCodec != null && session.audioFormat != null)
                audioTrack = muxer.addTrack(session.audioFormat);
            muxer.start();
            session.muxer = muxer;
            session.trackIndex = videoTrack;
            session.audioTrackIndex = audioTrack;
            session.currentFile = file;
            session.segmentBaseUs = -1L;
            session.segmentIndex++;
            flushPending(session);
            return true;
        } catch (Exception e) {
            if (muxer != null) {
                try {
                    muxer.release();
                } catch (Exception ignored) {
                }
            }
            return false;
        }
    }

    /** Writes samples that arrived while the muxer waited for both formats. */
    private void flushPending(Session session) {
        if (session.pending.isEmpty())
            return;
        ArrayList<PendingSample> list = new ArrayList<>(session.pending);
        session.pending.clear();
        for (PendingSample sample : list) {
            if (session.muxer == null)
                break;
            writeToMuxer(session, ByteBuffer.wrap(sample.data), sample.info, sample.audio, false);
        }
    }

    private void rotateMuxer(Session session) {
        closeMuxer(session, true);
        if (!openMuxer(session))
            session.muxerFailed = true;
    }

    private void closeMuxer(Session session, boolean scan) {
        if (session.muxer == null)
            return;
        MediaMuxer muxer = session.muxer;
        File file = session.currentFile;
        session.muxer = null;
        session.currentFile = null;
        session.audioTrackIndex = -1;
        try {
            muxer.stop();
        } catch (Exception ignored) {
        }
        try {
            muxer.release();
        } catch (Exception ignored) {
        }
        if (file != null && file.length() > 0) {
            session.lastSavedName = file.getName();
            if (scan)
                scanFile(file);
        }
    }

    private void finishCodec(Session session) {
        try {
            session.codec.signalEndOfInputStream();
        } catch (Exception ignored) {
        }
        long deadline = SystemClock.elapsedRealtime() + FINALIZE_TIMEOUT_MS;
        boolean videoEnd = false;
        boolean audioEnd = session.audioCodec == null || session.audioFailed;
        boolean audioEosQueued = audioEnd;
        while ((!videoEnd || !audioEnd) && SystemClock.elapsedRealtime() < deadline) {
            if (!videoEnd) {
                int index;
                try {
                    index = session.codec.dequeueOutputBuffer(session.info, 0L);
                } catch (Exception e) {
                    videoEnd = true;
                    index = MediaCodec.INFO_TRY_AGAIN_LATER;
                }
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    session.outputFormat = session.codec.getOutputFormat();
                    maybeOpenMuxer(session);
                } else if (index >= 0) {
                    videoEnd = (session.info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    if (!videoEnd)
                        writeSample(session, index, false);
                    try {
                        session.codec.releaseOutputBuffer(index, false);
                    } catch (Exception ignored) {
                    }
                }
            }
            if (!audioEnd) {
                boolean drained = feedAudio(session);
                if (!audioEosQueued && drained && !session.audioFailed) {
                    try {
                        int index = session.audioCodec.dequeueInputBuffer(0L);
                        if (index >= 0) {
                            session.audioCodec.queueInputBuffer(index, 0, 0, audioPtsUs(session),
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            audioEosQueued = true;
                        }
                    } catch (Exception e) {
                        session.audioFailed = true;
                    }
                }
                while (!session.audioFailed) {
                    int index;
                    try {
                        index = session.audioCodec.dequeueOutputBuffer(session.audioInfo, 0L);
                    } catch (Exception e) {
                        session.audioFailed = true;
                        break;
                    }
                    if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        session.audioFormat = session.audioCodec.getOutputFormat();
                        maybeOpenMuxer(session);
                    } else if (index >= 0) {
                        boolean end = (session.audioInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                        if (!end)
                            writeSample(session, index, true);
                        try {
                            session.audioCodec.releaseOutputBuffer(index, false);
                        } catch (Exception ignored) {
                        }
                        if (end) {
                            audioEnd = true;
                            break;
                        }
                    } else {
                        break;
                    }
                }
                if (session.audioFailed)
                    audioEnd = true;
            }
            if (!videoEnd || !audioEnd)
                SystemClock.sleep(1L);
        }
        closeMuxer(session, true);
        if (session.surface != null)
            session.surface.release();
        releaseCodec(session.codec, true);
        if (session.audioCodec != null)
            releaseCodec(session.audioCodec, true);
    }

    private void scanFile(File file) {
        String path = file.getAbsolutePath();
        mainHandler.post(() -> MediaScannerConnection.scanFile(
                context, new String[]{path}, new String[]{"video/mp4"}, null));
    }

    private void setActive(boolean value) {
        mainHandler.post(() -> listener.onRecorderActiveChanged(value));
    }

    private void postMessage(String message) {
        mainHandler.post(() -> android.widget.Toast.makeText(context, message,
                android.widget.Toast.LENGTH_LONG).show());
    }

    private void postSavedMessage(String name, String note) {
        if (name == null)
            return;
        postMessage("Recording saved: " + name + (note == null ? "" : " (" + note + ")"));
    }

    private static native long nativeSourceSize();

    private static native long nativeAudioFormat();

    private static native long nativeAudioStartOffsetUs();

    private static native int nativeAudioRead(byte[] buffer, int size);

    private static native String nativeStart(Surface surface, int width, int height, int fps);

    private static native void nativeRequestStop();

    private static native boolean nativeIsActive();

    private static native String nativeTakeError();

    private static native void nativeAbandon();
}
