package mu.alma.gtasa.port;

import android.content.SharedPreferences;

/** Screen recorder settings shared by the launcher and the game. */
final class RecorderSettings {
    static final String KEY_CODEC = "rec_video_codec";
    static final String KEY_SCALE = "rec_scale_percent";
    static final String KEY_FPS = "rec_fps";
    static final String KEY_QUALITY = "rec_quality";
    static final String KEY_AUDIO = "rec_audio";
    static final String KEY_AUDIO_BITRATE = "rec_audio_bitrate";
    static final String KEY_SPLIT = "rec_split_gb";
    static final String KEY_TIME_LIMIT = "rec_time_limit_min";

    static final String CODEC_AUTO = "auto";
    static final String CODEC_H264 = "h264";

    static final String QUALITY_SAVER = "saver";
    static final String QUALITY_BALANCED = "balanced";
    static final String QUALITY_HIGH = "high";
    static final String QUALITY_MAXIMUM = "maximum";

    static final int[] SCALE_PERCENTS = {100, 75, 50, 25};
    static final int[] FPS_VALUES = {60, 30, 24};
    static final int[] AUDIO_BITRATES = {0, 64000, 96000, 128000, 192000};
    static final int[] SPLIT_GIGABYTES = {4, 2};
    static final int[] TIME_LIMIT_MINUTES = {0, 1, 5, 10, 30, 60};

    static final int DEFAULT_SCALE = 100;
    static final int DEFAULT_FPS = 60;
    static final int DEFAULT_AUDIO_BITRATE = 0;
    static final int DEFAULT_SPLIT_GB = 4;
    static final int DEFAULT_TIME_LIMIT = 0;

    String codec = CODEC_AUTO;
    int scalePercent = DEFAULT_SCALE;
    int fps = DEFAULT_FPS;
    String quality = QUALITY_BALANCED;
    boolean audio = true;
    int audioBitrate = DEFAULT_AUDIO_BITRATE;
    int splitGb = DEFAULT_SPLIT_GB;
    int timeLimitMin = DEFAULT_TIME_LIMIT;

    static RecorderSettings defaults() {
        return new RecorderSettings();
    }

    static RecorderSettings load(SharedPreferences prefs) {
        RecorderSettings settings = new RecorderSettings();
        if (prefs == null)
            return settings;
        settings.codec = validCodec(prefs.getString(KEY_CODEC, settings.codec));
        settings.scalePercent = validInt(prefs.getInt(KEY_SCALE, settings.scalePercent),
                SCALE_PERCENTS, DEFAULT_SCALE);
        settings.fps = validInt(prefs.getInt(KEY_FPS, settings.fps), FPS_VALUES, DEFAULT_FPS);
        settings.quality = validQuality(prefs.getString(KEY_QUALITY, settings.quality));
        settings.audio = prefs.getBoolean(KEY_AUDIO, settings.audio);
        settings.audioBitrate = validInt(prefs.getInt(KEY_AUDIO_BITRATE, settings.audioBitrate),
                AUDIO_BITRATES, DEFAULT_AUDIO_BITRATE);
        settings.splitGb = validInt(prefs.getInt(KEY_SPLIT, settings.splitGb),
                SPLIT_GIGABYTES, DEFAULT_SPLIT_GB);
        settings.timeLimitMin = validInt(prefs.getInt(KEY_TIME_LIMIT, settings.timeLimitMin),
                TIME_LIMIT_MINUTES, DEFAULT_TIME_LIMIT);
        return settings;
    }

    void save(SharedPreferences prefs) {
        if (prefs == null)
            return;
        prefs.edit()
                .putString(KEY_CODEC, codec)
                .putInt(KEY_SCALE, scalePercent)
                .putInt(KEY_FPS, fps)
                .putString(KEY_QUALITY, quality)
                .putBoolean(KEY_AUDIO, audio)
                .putInt(KEY_AUDIO_BITRATE, audioBitrate)
                .putInt(KEY_SPLIT, splitGb)
                .putInt(KEY_TIME_LIMIT, timeLimitMin)
                .apply();
    }

    void reset() {
        codec = CODEC_AUTO;
        scalePercent = DEFAULT_SCALE;
        fps = DEFAULT_FPS;
        quality = QUALITY_BALANCED;
        audio = true;
        audioBitrate = DEFAULT_AUDIO_BITRATE;
        splitGb = DEFAULT_SPLIT_GB;
        timeLimitMin = DEFAULT_TIME_LIMIT;
    }

    double qualityMultiplier() {
        if (QUALITY_SAVER.equals(quality))
            return 0.5;
        if (QUALITY_HIGH.equals(quality))
            return 1.5;
        if (QUALITY_MAXIMUM.equals(quality))
            return 2.0;
        return 1.0;
    }

    /** Auto keeps 128 kbps for stereo and 64 kbps for mono, as before. */
    int audioBitrateFor(int channels) {
        if (audioBitrate > 0)
            return audioBitrate;
        return channels == 2 ? 128000 : 64000;
    }

    long splitBytes() {
        return splitGb <= 2 ? 1900000000L : 3800000000L;
    }

    long timeLimitMs() {
        return timeLimitMin * 60000L;
    }

    private static String validCodec(String value) {
        return CODEC_H264.equals(value) ? CODEC_H264 : CODEC_AUTO;
    }

    private static String validQuality(String value) {
        if (QUALITY_SAVER.equals(value) || QUALITY_HIGH.equals(value)
                || QUALITY_MAXIMUM.equals(value))
            return value;
        return QUALITY_BALANCED;
    }

    private static int validInt(int value, int[] allowed, int fallback) {
        for (int item : allowed) {
            if (item == value)
                return value;
        }
        return fallback;
    }
}
