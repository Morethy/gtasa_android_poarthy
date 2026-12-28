package mu.alma.gtasa.port;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Debug;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.view.Choreographer;
import android.view.Display;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import mu.alma.gtasa.port.ui.LauncherButton;
import mu.alma.gtasa.port.ui.LauncherDialog;
import mu.alma.gtasa.port.ui.SegmentedSelector;
import mu.alma.gtasa.port.ui.SliderView;
import mu.alma.gtasa.port.ui.Ui;

/**
 * Debug-only self-test. It clicks real controls, captures the window, records
 * frame pacing and builds one ZIP report. It never starts the game.
 */
final class LauncherSelfTest {
    private static final String TAG = "LauncherSelfTest";
    private static boolean sRunning;

    private interface Step {
        void run(Runnable done);
    }

    private static final class Metric {
        String label;
        int frames;
        double meanMs;
        double p50Ms;
        double p90Ms;
        double p99Ms;
        double maxMs;
        int jankFrames;
        long cpuMs;
        double cpuPercent;
        long pssBeforeKb;
        long pssAfterKb;
        long heapKb;
    }

    private final GateActivity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Step> steps = new ArrayList<Step>();
    private final List<String> results = new ArrayList<String>();
    private final List<Metric> metrics = new ArrayList<Metric>();
    private final List<String> shotFiles = new ArrayList<String>();
    private final String[] skippedNotes = {
            "Android system screens (All files access page, Import saves picker, Add music picker, Discord) are not opened.",
            "Play button start-game action is not clicked; the game must not start.",
            "Folder menu Find automatically, folder picker Use this folder, path dialog Save, and New folder Create are not clicked because they change the user's game folder.",
            "Save files Import and Copy path, User tracks Copy path, Community Join Discord and Copy log are not clicked because they write files, change the clipboard, or open other apps.",
            "Layout editor drag and resize on the canvas, Props panel, Add screen keycaps and tabs, Save layout, and the leave-without-saving dialog are not clicked; they need touch input or write the layout.",
            "Mission failed card preview is not available in this Stage 1 build. It arrives with the card in Stage 5."
    };
    private SharedPreferences prefs;
    private Map<String, Object> prefsSnapshot;
    private File shotDir;
    private String publishedPath;
    private boolean prefsChanged;
    private boolean prefsRestored;
    private int originalPreview = -1;
    private int originalResolutionIndex;
    private int stepIndex;
    private boolean finished;
    private String setupError;

    private LauncherSelfTest(GateActivity activity) {
        this.activity = activity;
    }

    static void start(GateActivity activity) {
        if (activity == null || sRunning)
            return;
        sRunning = true;
        new LauncherSelfTest(activity).begin();
    }

    private void begin() {
        try {
            prefs = activity.getSharedPreferences(LauncherSettings.PREFS, Context.MODE_PRIVATE);
            prefsSnapshot = new HashMap<String, Object>(prefs.getAll());
            originalPreview = ((Integer) getField("previewUiState")).intValue();
            originalResolutionIndex = ((Integer) getField("resolutionIndex")).intValue();
            shotDir = new File(activity.getCacheDir(), "selftest_shots");
            deleteRecursive(shotDir);
            if (!shotDir.mkdirs() && !shotDir.isDirectory())
                throw new IOException("Cannot create screenshot folder");
            setPreview(LauncherSceneView_STATE_READY());
        } catch (Throwable t) {
            setupError = t.toString();
            log("FAIL", "Self-test setup failed: " + setupError);
            finish();
            return;
        }
        Toast.makeText(activity, "Self-test is running. Do not touch the screen.", Toast.LENGTH_LONG)
                .show();
        buildSteps();
        log("INFO", "Self-test started. Debug build only. Game is not started.");
        next();
    }

    // Keep the constant local so this class does not depend on view state values in GateActivity.
    private static int LauncherSceneView_STATE_READY() {
        return 0;
    }

    private void buildSteps() {
        addClick("tag:nav_files", "Open Game files screen for the test");
        addShot("main_ready", 500);
        addMeasure("main_ready", 2500);

        addClick("tag:folder_chip", "Open folder menu");
        addShot("folder_menu", 500);
        addMeasure("folder_menu", 1800);
        addClick("desc:Recheck files", "Folder menu: Recheck files");
        addClick("tag:folder_chip", "Open folder menu again");
        addClick("desc:Edit path", "Folder menu: Edit path");
        addShot("dialog_edit_path", 350);
        addClick("desc:Cancel", "Edit path dialog: Cancel");
        addClick("tag:folder_chip", "Open folder menu again");
        addClick("desc:Choose folder", "Folder menu: Choose folder");
        addShot("dialog_folder_picker", 500);
        addClick("desc:Cancel", "Folder picker: Cancel");

        addStep("Preview SEARCHING state", done -> {
            handler.postDelayed(() -> {
                setPreviewSafely(1);
                handler.postDelayed(done, 400);
            }, 180);
        });
        addShot("main_searching", 350);
        addMeasure("main_searching", 1500);
        addStep("Preview NOT_FOUND state", done -> {
            handler.postDelayed(() -> {
                setPreviewSafely(2);
                handler.postDelayed(done, 400);
            }, 180);
        });
        addShot("main_not_found", 350);
        addStep("Return to real state", done -> {
            handler.postDelayed(() -> {
                setPreviewSafely(-1);
                handler.postDelayed(done, 350);
            }, 180);
        });

        addStep("Open Storage access dialog (test hook)", done -> {
            handler.postDelayed(() -> {
                try {
                    invoke("showStorageDialog", new Class<?>[0]);
                    log("PASS", "Storage access dialog opened");
                } catch (Throwable t) {
                    log("FAIL", "Could not open Storage access dialog: " + t);
                }
                handler.postDelayed(done, 400);
            }, 180);
        });
        addShot("dialog_storage", 350);
        addClick("desc:Not now", "Storage access dialog: Not now");

        addStep("Open Game files needed dialog (test hook)", done -> {
            handler.postDelayed(() -> {
                try {
                    File dir = (File) invoke("currentDir", new Class<?>[0]);
                    invoke("showFilesDialog", new Class<?>[]{File.class}, dir);
                    log("PASS", "Game files needed dialog opened");
                } catch (Throwable t) {
                    log("FAIL", "Could not open Game files needed dialog: " + t);
                }
                handler.postDelayed(done, 400);
            }, 180);
        });
        addShot("dialog_files_needed", 350);
        addClick("desc:Close", "Game files needed dialog: Close");

        addClick("tag:nav_display", "Open DISPLAY");
        addShot("display", 650);
        addMeasure("display", 2500);

        final List<String> labels = resolutionLabels();
        if (labels.size() > 1) {
            final int alt = originalResolutionIndex == 0 ? 1 : 0;
            final String originalLabel = originalResolutionIndex < labels.size()
                    ? labels.get(originalResolutionIndex) : labels.get(0);
            final String altLabel = labels.get(alt);
            addClick("desc:Resolution", "Open Resolution list");
            addShot("dialog_resolution", 400);
            addStep("Pick another resolution", done -> {
                handler.postDelayed(() -> {
                    boolean clicked = click("desc:" + altLabel);
                    boolean changed = false;
                    try {
                        changed = ((Integer) getField("resolutionIndex")).intValue() == alt;
                    } catch (Throwable ignored) {
                    }
                    log(clicked && changed ? "PASS" : "FAIL",
                            "Resolution row selected: " + altLabel + (changed ? "" : " (value did not change)"));
                    handler.postDelayed(done, 350);
                }, 180);
            });
            addClick("desc:Resolution", "Open Resolution list again");
            addStep("Restore original resolution", done -> {
                handler.postDelayed(() -> {
                    boolean clicked = click("desc:" + originalLabel);
                    boolean restored = false;
                    try {
                        restored = ((Integer) getField("resolutionIndex")).intValue()
                                == originalResolutionIndex;
                    } catch (Throwable ignored) {
                    }
                    log(clicked && restored ? "PASS" : "FAIL",
                            "Resolution restored: " + originalLabel
                                    + (restored ? "" : " (value not restored)"));
                    handler.postDelayed(done, 350);
                }, 180);
            });
        } else {
            log("SKIP", "Resolution list has one entry; no alternative row to select.");
        }
        addClick("desc:Fullscreen", "Fullscreen toggle off");
        addClick("desc:Fullscreen", "Fullscreen toggle back on");
        addClick("desc:FPS counter", "FPS counter toggle off");
        addClick("desc:FPS counter", "FPS counter toggle back on");

        addClick("tag:nav_saves", "Open SAVES & MUSIC");
        addShot("saves_music", 650);
        addClick("desc:Save folder", "Open Save files dialog");
        addShot("dialog_save_files", 400);
        addClick("desc:Close", "Save files dialog: Close");
        addClick("desc:Music folder", "Open User tracks dialog");
        addShot("dialog_user_tracks", 400);
        addClick("desc:Close", "User tracks dialog: Close");

        addClick("tag:nav_graphics", "Open GRAPHICS");
        addShot("graphics", 650);
        addStep("Exercise Shadows segments and restore", done -> {
            handler.postDelayed(() -> {
                testSegmented();
                handler.postDelayed(done, 300);
            }, 180);
        });

        addClick("tag:nav_audio", "Open AUDIO");
        addShot("audio", 650);
        addClick("desc:Sound", "Sound toggle off");
        addClick("desc:Sound", "Sound toggle back on");

        addClick("tag:nav_touch", "Open TOUCH CONTROLS");
        addShot("touch_controls", 650);
        final String[] toggles = {
                "On-screen controls", "Joystick", "Invert camera left/right",
                "Invert camera up/down", "Gyro aiming", "Invert gyro left/right",
                "Invert gyro up/down"
        };
        for (int i = 0; i < toggles.length; i++) {
            addClick("desc:" + toggles[i], toggles[i] + " toggle off");
            addClick("desc:" + toggles[i], toggles[i] + " toggle back on");
        }
        addStep("Exercise sliders and restore", done -> {
            handler.postDelayed(() -> {
                testSliders();
                handler.postDelayed(done, 250);
            }, 180);
        });
        addClick("desc:Edit Layout", "Open layout editor");
        addShot("layout_editor", 700);
        addClick("desc:+ Add", "Editor: open Add button screen");
        addShot("add_button", 500);
        addStep("Close Add screen with Back", done -> {
            handler.postDelayed(() -> {
                activity.onBackPressed();
                boolean closed = find("desc:+ Add") == null;
                log(closed ? "PASS" : "FAIL", "Add screen closed with Back");
                handler.postDelayed(done, 350);
            }, 180);
        });
        addClick("desc:Restore default layout", "Editor: open Restore default layout dialog");
        addShot("dialog_restore_default", 400);
        addClick("desc:Cancel", "Restore default layout dialog: Cancel");
        addClick("desc:Driving", "Editor situation chip: Driving");
        addClick("desc:On foot", "Editor situation chip: On foot");
        addStep("Close layout editor without saving", done -> {
            handler.postDelayed(() -> {
                activity.onBackPressed();
                boolean closed = false;
                try {
                    closed = getField("layoutEditor") == null;
                } catch (Throwable ignored) {
                }
                log(closed ? "PASS" : "FAIL",
                        "Layout editor closed without saving" + (closed ? "" : " (still open)"));
                handler.postDelayed(done, 350);
            }, 180);
        });

        addClick("tag:nav_community", "Open COMMUNITY");
        addShot("community", 650);
        log("SKIP", "Community actions Join the official Discord and Copy log are not clicked.");

        addStep("Restore launcher state and return to FILES", done -> {
            handler.postDelayed(() -> {
                restoreLauncherState();
                click("tag:nav_files");
                handler.postDelayed(done, 600);
            }, 200);
        });
        addShot("main_final", 300);
    }

    private void next() {
        if (finished)
            return;
        if (stepIndex >= steps.size()) {
            finish();
            return;
        }
        Step step = steps.get(stepIndex++);
        try {
            step.run(this::next);
        } catch (Throwable t) {
            log("FAIL", "Step crashed: " + t);
            handler.postDelayed(this::next, 220);
        }
    }

    // ---- step helpers ----------------------------------------------------

    private void addStep(String label, Step step) {
        steps.add(step);
    }

    private void addShot(final String name, final long settleMs) {
        addStep("Screenshot " + name, done -> handler.postDelayed(
                () -> capture(name, done), settleMs));
    }

    private void addMeasure(final String name, final long durationMs) {
        addStep("Measure " + name, done -> measureFrames(name, durationMs, done));
    }

    private void addClick(final String query, final String note) {
        addStep("Click " + query, done -> handler.postDelayed(() -> {
            View view = find(query);
            if (view == null) {
                log("FAIL", note + ": control not found [" + query + "]");
                done.run();
                return;
            }
            if (view instanceof LauncherButton && !view.isEnabled()) {
                log("FAIL", note + ": control disabled [" + query + "]");
                done.run();
                return;
            }
            boolean ok = view.isEnabled() && view.performClick();
            log(ok ? "PASS" : "FAIL", note + (ok ? "" : " [performClick failed: " + query + "]"));
            handler.postDelayed(done, 240);
        }, 180));
    }

    private boolean click(String query) {
        View view = find(query);
        if (view == null || !view.isEnabled())
            return false;
        return view.performClick();
    }

    private void setPreviewSafely(int state) {
        try {
            setPreview(state);
        } catch (Throwable t) {
            log("FAIL", "Could not set preview state " + state + ": " + t);
        }
    }

    private void setPreview(int state) throws Exception {
        setField("previewUiState", Integer.valueOf(state));
        invoke("updateFilesUi", new Class<?>[0]);
    }

    private List<String> resolutionLabels() {
        List<String> result = new ArrayList<String>();
        try {
            Object value = getField("resolutionLabels");
            if (value instanceof List<?>) {
                for (Object item : (List<?>) value)
                    result.add(String.valueOf(item));
            }
        } catch (Throwable t) {
            log("FAIL", "Could not read resolution list: " + t);
        }
        return result;
    }

    private void testSegmented() {
        List<View> found = new ArrayList<View>();
        collect(activity.getWindow().getDecorView(), SegmentedSelector.class, found);
        if (found.isEmpty()) {
            log("FAIL", "Segmented selector not found");
            return;
        }
        boolean any = false;
        for (View view : found) {
            SegmentedSelector selector = (SegmentedSelector) view;
            try {
                int count = selector.getChildCount();
                if (count < 2)
                    continue;
                int original = ((Integer) getField(selector, "selectedIndex")).intValue();
                int alt = (original + 1) % count;
                selector.getChildAt(alt).performClick();
                int afterAlt = ((Integer) getField(selector, "selectedIndex")).intValue();
                selector.getChildAt(original).performClick();
                int restored = ((Integer) getField(selector, "selectedIndex")).intValue();
                boolean ok = afterAlt == alt && restored == original;
                log(ok ? "PASS" : "FAIL",
                        "Segmented selector moved to " + alt + " and restored to " + original);
                any = true;
            } catch (Throwable t) {
                log("FAIL", "Segmented selector test failed: " + t);
            }
        }
        if (!any)
            log("SKIP", "No segmented selector with at least two options was found.");
    }

    private void testSliders() {
        List<View> found = new ArrayList<View>();
        collect(activity.getWindow().getDecorView(), SliderView.class, found);
        if (found.isEmpty()) {
            log("SKIP", "No sliders found on this screen.");
            return;
        }
        int tested = 0;
        for (View view : found) {
            SliderView slider = (SliderView) view;
            try {
                int before = ((Integer) getField(slider, "value")).intValue();
                int min = ((Integer) getField(slider, "min")).intValue();
                int max = ((Integer) getField(slider, "max")).intValue();
                boolean forwardFirst = before < max;
                int first = forwardFirst ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
                int second = forwardFirst ? AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                        : AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
                slider.performAccessibilityAction(first, null);
                int moved = ((Integer) getField(slider, "value")).intValue();
                slider.performAccessibilityAction(second, null);
                int after = ((Integer) getField(slider, "value")).intValue();
                boolean ok = after == before;
                if (!ok) {
                    Bundle args = new Bundle();
                    args.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, before);
                    slider.performAccessibilityAction(
                            AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),
                            args);
                    after = ((Integer) getField(slider, "value")).intValue();
                    ok = after == before;
                }
                log(ok ? "PASS" : "FAIL", "Slider moved " + before + " -> " + moved
                        + " -> " + after + " (range " + min + ".." + max + ")");
                tested++;
            } catch (Throwable t) {
                log("FAIL", "Slider test failed: " + t);
            }
        }
        log("INFO", "Sliders exercised: " + tested);
    }

    // ---- frame and memory measurement -----------------------------------

    private void measureFrames(final String label, final long durationMs, final Runnable done) {
        final long startCpu = Process.getElapsedCpuTime();
        final Debug.MemoryInfo before = new Debug.MemoryInfo();
        Debug.getMemoryInfo(before);
        final long pssBefore = before.getTotalPss();
        final long startNanos = SystemClock.elapsedRealtimeNanos();
        final long[] times = new long[4096];
        final int[] count = new int[1];
        final long[] last = new long[1];
        Choreographer.FrameCallback callback = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                if (last[0] != 0L && count[0] < times.length)
                    times[count[0]++] = frameTimeNanos - last[0];
                last[0] = frameTimeNanos;
                long now = SystemClock.elapsedRealtimeNanos();
                if (now - startNanos < durationMs * 1000000L) {
                    Choreographer.getInstance().postFrameCallback(this);
                } else {
                    finishMeasure(label, times, count[0], startCpu, pssBefore, startNanos);
                    done.run();
                }
            }
        };
        Choreographer.getInstance().postFrameCallback(callback);
    }

    private void finishMeasure(String label, long[] raw, int count, long startCpu,
                               long pssBefore, long startNanos) {
        long wallNs = Math.max(1L, SystemClock.elapsedRealtimeNanos() - startNanos);
        long cpuMs = Math.max(0L, Process.getElapsedCpuTime() - startCpu);
        Debug.MemoryInfo after = new Debug.MemoryInfo();
        Debug.getMemoryInfo(after);
        Metric m = new Metric();
        m.label = label;
        m.frames = count;
        m.cpuMs = cpuMs;
        m.cpuPercent = cpuMs * 100.0 / (wallNs / 1e6);
        m.pssBeforeKb = pssBefore;
        m.pssAfterKb = after.getTotalPss();
        Runtime rt = Runtime.getRuntime();
        m.heapKb = (rt.totalMemory() - rt.freeMemory()) / 1024L;
        if (count > 0) {
            long[] copy = Arrays.copyOf(raw, count);
            Arrays.sort(copy);
            double sum = 0.0;
            for (int i = 0; i < count; i++)
                sum += copy[i];
            m.meanMs = sum / count / 1e6;
            m.p50Ms = copy[count / 2] / 1e6;
            m.p90Ms = copy[Math.min(count - 1, (int) Math.round(count * 0.90))] / 1e6;
            m.p99Ms = copy[Math.min(count - 1, (int) Math.round(count * 0.99))] / 1e6;
            m.maxMs = copy[count - 1] / 1e6;
            long threshold = Math.round(copy[count / 2] * 1.5);
            for (int i = 0; i < count; i++) {
                if (copy[i] > threshold)
                    m.jankFrames++;
            }
        }
        metrics.add(m);
        log("INFO", "Metric " + label + ": frames=" + m.frames
                + ", mean=" + fmt(m.meanMs) + "ms, p50=" + fmt(m.p50Ms) + "ms, p90="
                + fmt(m.p90Ms) + "ms, p99=" + fmt(m.p99Ms) + "ms, max=" + fmt(m.maxMs)
                + "ms, slowFrames=" + m.jankFrames + ", cpu=" + m.cpuMs + "ms ("
                + fmt(m.cpuPercent) + "% of one core), pss=" + m.pssBeforeKb + "->"
                + m.pssAfterKb + "KB, heap=" + m.heapKb + "KB");
    }

    // ---- screenshots -----------------------------------------------------

    private void capture(final String name, final Runnable done) {
        final View decor = activity.getWindow().getDecorView();
        final int w = decor.getWidth();
        final int h = decor.getHeight();
        if (w <= 0 || h <= 0) {
            log("FAIL", "Screenshot " + name + ": window has no size yet");
            done.run();
            return;
        }
        final Bitmap bitmap;
        try {
            bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        } catch (Throwable t) {
            log("FAIL", "Screenshot " + name + ": " + t);
            done.run();
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                PixelCopy.request(activity.getWindow(), bitmap,
                        new PixelCopy.OnPixelCopyFinishedListener() {
                            @Override
                            public void onPixelCopyFinished(int result) {
                                if (result == PixelCopy.SUCCESS) {
                                    saveScreenshot(name, bitmap);
                                } else {
                                    log("FAIL", "Screenshot " + name
                                            + ": PixelCopy result " + result);
                                }
                                bitmap.recycle();
                                done.run();
                            }
                        }, handler);
                return;
            } catch (Throwable t) {
                // Fall through to a software draw of the view tree.
            }
        }
        try {
            Canvas canvas = new Canvas(bitmap);
            decor.draw(canvas);
            saveScreenshot(name, bitmap);
        } catch (Throwable t) {
            log("FAIL", "Screenshot " + name + ": " + t);
        }
        bitmap.recycle();
        done.run();
    }

    private void saveScreenshot(String name, Bitmap bitmap) {
        String fileName = String.format(Locale.US, "%02d_%s.png", shotFiles.size() + 1, name);
        File out = new File(shotDir, fileName);
        OutputStream stream = null;
        try {
            stream = new FileOutputStream(out);
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
                throw new IOException("PNG encoder failed");
            shotFiles.add(fileName);
            log("PASS", "Screenshot " + fileName + " (" + bitmap.getWidth() + "x"
                    + bitmap.getHeight() + ", " + out.length() + " bytes)");
        } catch (Throwable t) {
            log("FAIL", "Screenshot " + fileName + ": " + t);
        } finally {
            if (stream != null) {
                try {
                    stream.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    // ---- view lookup -----------------------------------------------------

    private View find(String query) {
        View root = activity.getWindow().getDecorView();
        if (query.startsWith("tag:"))
            return findTag(root, query.substring(4));
        if (query.startsWith("desc:"))
            return findDesc(root, query.substring(5));
        if (query.startsWith("text:"))
            return findText(root, query.substring(5));
        return null;
    }

    private static View findTag(View root, String tag) {
        if (root.getVisibility() != View.VISIBLE)
            return null;
        if (root.getTag() instanceof String && tag.equals(root.getTag()))
            return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View found = findTag(group.getChildAt(i), tag);
                if (found != null)
                    return found;
            }
        }
        return null;
    }

    private static View findDesc(View root, String query) {
        if (root.getVisibility() != View.VISIBLE)
            return null;
        CharSequence cd = root.getContentDescription();
        String value = cd == null ? null : cd.toString();
        if (value != null && (value.equals(query) || value.startsWith(query)))
            return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View found = findDesc(group.getChildAt(i), query);
                if (found != null)
                    return found;
            }
        }
        return null;
    }

    private static View findText(View root, String query) {
        if (root.getVisibility() != View.VISIBLE)
            return null;
        if (root instanceof TextView) {
            String value = ((TextView) root).getText().toString();
            if (value.equals(query) || value.startsWith(query))
                return root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View found = findText(group.getChildAt(i), query);
                if (found != null)
                    return found;
            }
        }
        return null;
    }

    private static void collect(View root, Class<?> type, List<View> out) {
        if (root.getVisibility() != View.VISIBLE)
            return;
        if (type.isInstance(root))
            out.add(root);
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++)
                collect(group.getChildAt(i), type, out);
        }
    }

    // ---- state access via reflection -------------------------------------

    private Object getField(String name) throws Exception {
        Field field = GateActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(activity);
    }

    private void setField(String name, Object value) throws Exception {
        Field field = GateActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(activity, value);
    }

    private Object invoke(String name, Class<?>[] types, Object... args) throws Exception {
        Method method = GateActivity.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method.invoke(activity, args);
    }

    private static Object getField(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private void restoreLauncherState() {
        try {
            setPreviewSafely(originalPreview);
            int now = ((Integer) getField("resolutionIndex")).intValue();
            if (now != originalResolutionIndex)
                setField("resolutionIndex", Integer.valueOf(originalResolutionIndex));
            invoke("updateStatus", new Class<?>[0]);
            log("PASS", "Preview state, tab, and settings values restored in memory");
        } catch (Throwable t) {
            log("FAIL", "Restore state failed: " + t);
        }
    }

    // ---- report and ZIP --------------------------------------------------

    private void finish() {
        if (finished)
            return;
        finished = true;
        if (setupError == null) {
            try {
                restoreLauncherState();
            } catch (Throwable t) {
                log("FAIL", "Final restore failed: " + t);
            }
        }
        try {
            prefsChanged = prefsSnapshot != null && prefs != null
                    && !prefsSnapshot.equals(new HashMap<String, Object>(prefs.getAll()));
            if (prefsChanged)
                restorePrefs();
            prefsRestored = !prefsChanged
                    || prefsSnapshot.equals(new HashMap<String, Object>(prefs.getAll()));
            log(prefsChanged ? "WARN" : "PASS", prefsChanged
                    ? "SharedPreferences changed during the test; restored=" + prefsRestored
                    : "SharedPreferences unchanged");
        } catch (Throwable t) {
            log("FAIL", "SharedPreferences check failed: " + t);
        }
        final String json = buildJson();
        final String text = buildText();
        final String publishError = setupError;
        new Thread(() -> {
            String resultPath = null;
            String resultError = null;
            try {
                if (publishError != null)
                    throw new IOException(publishError);
                resultPath = publishZip(json, text);
            } catch (Throwable t) {
                resultError = t.toString();
            }
            final String path = resultPath;
            final String error = resultError;
            handler.post(() -> {
                publishedPath = path;
                sRunning = false;
                showResult(path, error);
            });
        }, "selftest-zip").start();
    }

    private void restorePrefs() {
        if (prefs == null || prefsSnapshot == null)
            return;
        SharedPreferences.Editor editor = prefs.edit().clear();
        for (Map.Entry<String, Object> entry : prefsSnapshot.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof Boolean)
                editor.putBoolean(key, ((Boolean) value).booleanValue());
            else if (value instanceof Integer)
                editor.putInt(key, ((Integer) value).intValue());
            else if (value instanceof Long)
                editor.putLong(key, ((Long) value).longValue());
            else if (value instanceof Float)
                editor.putFloat(key, ((Float) value).floatValue());
            else if (value instanceof String)
                editor.putString(key, (String) value);
            else if (value instanceof Set<?>) {
                Set<String> strings = new java.util.HashSet<String>();
                for (Object item : (Set<?>) value)
                    strings.add(String.valueOf(item));
                editor.putStringSet(key, strings);
            }
        }
        editor.commit();
    }

    private String publishZip(String json, String text) throws IOException {
        File zipCache = new File(activity.getCacheDir(), "selftest_report.zip");
        byte[] reportJson = json.getBytes(StandardCharsets.UTF_8);
        byte[] reportText = text.getBytes(StandardCharsets.UTF_8);
        ZipOutputStream zos = null;
        try {
            zos = new ZipOutputStream(new FileOutputStream(zipCache));
            zos.putNextEntry(new ZipEntry("report.json"));
            zos.write(reportJson);
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("report.txt"));
            zos.write(reportText);
            zos.closeEntry();
            File[] files = shotDir == null ? null : shotDir.listFiles();
            if (files != null) {
                Arrays.sort(files, (a, b) -> a.getName().compareTo(b.getName()));
                for (File file : files) {
                    if (!file.isFile())
                        continue;
                    zos.putNextEntry(new ZipEntry("screenshots/" + file.getName()));
                    byte[] data = readAll(file);
                    zos.write(data);
                    zos.closeEntry();
                }
            }
        } finally {
            if (zos != null) {
                try {
                    zos.close();
                } catch (IOException ignored) {
                }
            }
        }
        String name = "GTA-SA-Port_selftest_"
                + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".zip";
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "application/zip");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/GTA-SA-Port");
            Uri uri = null;
            try {
                uri = activity.getContentResolver().insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri != null) {
                    OutputStream out = activity.getContentResolver().openOutputStream(uri);
                    if (out != null) {
                        try {
                            copyFile(zipCache, out);
                        } finally {
                            out.close();
                        }
                        return "Downloads/GTA-SA-Port/" + name;
                    }
                }
            } catch (Throwable ignored) {
                // Fall back to the app's external files folder below.
            }
        }
        File dir = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (dir == null)
            dir = new File(activity.getFilesDir(), "selftest");
        if (!dir.isDirectory() && !dir.mkdirs())
            throw new IOException("Cannot create report folder " + dir);
        File out = new File(dir, name);
        OutputStream os = null;
        try {
            os = new FileOutputStream(out);
            copyFile(zipCache, os);
        } finally {
            if (os != null)
                os.close();
        }
        return out.getAbsolutePath();
    }

    private static void copyFile(File file, OutputStream out) throws IOException {
        InputStream in = null;
        try {
            in = new FileInputStream(file);
            byte[] buffer = new byte[32768];
            int n;
            while ((n = in.read(buffer)) > 0)
                out.write(buffer, 0, n);
        } finally {
            if (in != null)
                in.close();
        }
    }

    private static byte[] readAll(File file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        InputStream in = null;
        try {
            in = new FileInputStream(file);
            byte[] buffer = new byte[32768];
            int n;
            while ((n = in.read(buffer)) > 0)
                out.write(buffer, 0, n);
        } finally {
            if (in != null)
                in.close();
        }
        return out.toByteArray();
    }

    private void showResult(String path, String error) {
        try {
            String title = "Self-test finished";
            String message;
            if (error != null || path == null) {
                message = "Could not save the ZIP.\n\n" + error;
            } else {
                message = "ZIP saved to:\n" + path + "\n\n" + summary();
            }
            LauncherDialog dialog = new LauncherDialog(activity)
                    .setTitle(title)
                    .setMessage(message)
                    .addAction("Close", LauncherButton.STYLE_PRIMARY, null);
            invoke("showDialog", new Class<?>[]{LauncherDialog.class}, dialog);
        } catch (Throwable t) {
            Toast.makeText(activity, "Self-test finished. " + summary(), Toast.LENGTH_LONG).show();
        }
    }

    private String summary() {
        int pass = 0, fail = 0, warn = 0, skip = 0;
        for (String line : results) {
            if (line.startsWith("PASS"))
                pass++;
            else if (line.startsWith("FAIL"))
                fail++;
            else if (line.startsWith("WARN"))
                warn++;
            else if (line.startsWith("SKIP"))
                skip++;
        }
        return "Checks: " + pass + " passed, " + fail + " failed, " + warn + " warnings, "
                + skip + " skipped.\nScreenshots: " + shotFiles.size() + ". Metrics: "
                + metrics.size() + ".";
    }

    private String buildJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("tool", "GTA-SA-Port launcher self-test");
            root.put("timestamp", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US)
                    .format(new Date()));
            root.put("package", activity.getPackageName());
            root.put("versionName", versionName());
            root.put("debugBuild", true);
            root.put("device", Build.MANUFACTURER + " " + Build.MODEL);
            root.put("androidSdk", Build.VERSION.SDK_INT);
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            root.put("windowPixelsAtStart", dm.widthPixels + "x" + dm.heightPixels);
            root.put("density", dm.density);
            try {
                Display display = activity.getWindowManager().getDefaultDisplay();
                root.put("displayRefreshRateHz", display.getRefreshRate());
            } catch (Throwable ignored) {
            }
            root.put("animationsEnabled", Ui.animationsEnabled(activity));
            root.put("publishedPath", publishedPath == null ? JSONObject.NULL : publishedPath);
            root.put("prefsChanged", prefsChanged);
            root.put("prefsRestored", prefsRestored);
            JSONArray resultArray = new JSONArray();
            for (String line : results)
                resultArray.put(line);
            root.put("results", resultArray);
            JSONArray metricArray = new JSONArray();
            for (Metric m : metrics) {
                JSONObject o = new JSONObject();
                o.put("label", m.label);
                o.put("frames", m.frames);
                o.put("meanMs", round3(m.meanMs));
                o.put("p50Ms", round3(m.p50Ms));
                o.put("p90Ms", round3(m.p90Ms));
                o.put("p99Ms", round3(m.p99Ms));
                o.put("maxMs", round3(m.maxMs));
                o.put("slowFrames", m.jankFrames);
                o.put("cpuTimeMs", m.cpuMs);
                o.put("cpuPercentOfOneCore", round3(m.cpuPercent));
                o.put("pssBeforeKb", m.pssBeforeKb);
                o.put("pssAfterKb", m.pssAfterKb);
                o.put("javaHeapKb", m.heapKb);
                metricArray.put(o);
            }
            root.put("metrics", metricArray);
            JSONArray skipped = new JSONArray();
            for (String note : skippedNotes)
                skipped.put(note);
            root.put("notTested", skipped);
            JSONArray shots = new JSONArray();
            for (String shot : shotFiles)
                shots.put("screenshots/" + shot);
            root.put("screenshots", shots);
            root.put("notes", "cpuPercentOfOneCore can exceed 100 on multi-core devices because it is process CPU time divided by wall time. Frame timing is from Choreographer on the UI thread.");
            return root.toString(2);
        } catch (Throwable t) {
            return "{\"error\":\"report build failed\",\"detail\":\"" + escapeJson(t.toString())
                    + "\"}";
        }
    }

    private String buildText() {
        StringBuilder out = new StringBuilder();
        out.append("GTA-SA-Port launcher self-test\n");
        out.append("Debug build only. The game was not started.\n\n");
        out.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" (Android SDK ").append(Build.VERSION.SDK_INT).append(")\n");
        out.append("Version: ").append(versionName()).append("\n");
        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        out.append("Window pixels at start: ").append(dm.widthPixels).append('x')
                .append(dm.heightPixels).append(", density ").append(dm.density).append('\n');
        out.append("Animations enabled: ").append(Ui.animationsEnabled(activity)).append("\n");
        out.append("ZIP: ").append(publishedPath == null ? "(not saved)" : publishedPath).append("\n");
        out.append("Settings unchanged: ").append(!prefsChanged)
                .append(", restored: ").append(prefsRestored).append("\n\n");
        out.append("RESULTS\n");
        for (String line : results)
            out.append(line).append('\n');
        out.append("\nFRAME AND RESOURCE METRICS\n");
        for (Metric m : metrics) {
            out.append(m.label).append(": frames=").append(m.frames)
                    .append(", mean=").append(fmt(m.meanMs)).append("ms")
                    .append(", p50=").append(fmt(m.p50Ms)).append("ms")
                    .append(", p90=").append(fmt(m.p90Ms)).append("ms")
                    .append(", p99=").append(fmt(m.p99Ms)).append("ms")
                    .append(", max=").append(fmt(m.maxMs)).append("ms")
                    .append(", slowFrames=").append(m.jankFrames)
                    .append(", cpu=").append(m.cpuMs).append("ms (")
                    .append(fmt(m.cpuPercent)).append("% of one core)")
                    .append(", pss=").append(m.pssBeforeKb).append("->").append(m.pssAfterKb)
                    .append("KB, javaHeap=").append(m.heapKb).append("KB\n");
        }
        out.append("\nSCREENSHOTS\n");
        for (String shot : shotFiles)
            out.append("screenshots/").append(shot).append('\n');
        out.append("\nNOT TESTED\n");
        for (String note : skippedNotes)
            out.append("- ").append(note).append('\n');
        out.append("\nNote: cpuPercentOfOneCore can exceed 100 on multi-core devices because it is process CPU time divided by wall time.\n");
        return out.toString();
    }

    private String versionName() {
        try {
            return activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private void log(String status, String message) {
        results.add(status + " | " + message);
        android.util.Log.i(TAG, status + " " + message);
    }

    private static String fmt(double value) {
        return String.format(Locale.US, "%.2f", value);
    }

    private static double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    private static String escapeJson(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static void deleteRecursive(File file) {
        if (file == null || !file.exists())
            return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children)
                    deleteRecursive(child);
            }
        }
        file.delete();
    }
}
