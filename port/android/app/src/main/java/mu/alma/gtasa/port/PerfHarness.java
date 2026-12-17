package mu.alma.gtasa.port;

import android.app.Dialog;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.FrameMetrics;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import mu.alma.gtasa.port.ui.LauncherButton;
import mu.alma.gtasa.port.ui.LauncherDialog;
import mu.alma.gtasa.port.ui.OptionRow;
import mu.alma.gtasa.port.ui.TabBar;
import mu.alma.gtasa.port.ui.ValueRow;

public final class PerfHarness {
    private static final String TRIGGER_PATH = "/sdcard/poarthy_perf_enable";
    private static final String LOG_PATH = "/sdcard/poarthy_perf.log";
    private static final String SHOT_PREFIX = "/sdcard/poarthy_perf_";

    private static final long TAP_HOLD_MS = 50L;
    private static final long INITIAL_SETTLE_MS = 1200L;
    private static final long TAB_AFTER_UP_MS = 700L;
    private static final long TAB_GAP_MS = 100L;
    private static final long DIALOG_SETTLE_MS = 600L;
    private static final long DIALOG_GAP_MS = 250L;
    private static final long POST_CLOSE_MS = 400L;
    private static final long FLING_SETTLE_MS = 900L;

    private static final int[] TAB_TARGETS = {2, 3, 4, 5, 6, 2, 0, 1, 2};
    private static final String[] TAB_LABELS = {"FILES", "SAVES & MUSIC", "DISPLAY",
            "GRAPHICS", "AUDIO", "TOUCH CONTROLS", "COMMUNITY"};
    private static final String[] TAB_SCENARIOS = {
            "tab_files_to_display", "tab_display_to_graphics", "tab_graphics_to_audio",
            "tab_audio_to_touch", "tab_touch_to_community", "tab_community_to_display",
            "tab_display_to_files", "tab_files_to_saves", "tab_saves_to_display"
    };

    private static boolean active;
    private static GateActivity activity;
    private static Window activityWindow;
    private static View activityDecor;
    private static Handler mainHandler;
    private static HandlerThread metricsThread;
    private static Handler metricsHandler;
    private static HandlerThread shotsThread;
    private static Handler shotsHandler;
    private static Window.OnFrameMetricsAvailableListener gateFrameListener;
    private static Window.OnFrameMetricsAvailableListener dialogFrameListener;
    private static ViewTreeObserver.OnPreDrawListener activityPreDrawListener;
    private static ViewTreeObserver.OnPreDrawListener dialogPreDrawListener;

    private static LauncherDialog activeDialog;
    private static Dialog activeDialogImpl;
    private static Window dialogWindow;
    private static View dialogDecor;
    private static ViewGroup dialogPanel;
    private static ScrollView dialogScroll;
    private static List<OptionRow> dialogRows;
    private static long dialogFirstFrameNs;
    private static int dialogFrameCount;
    private static boolean dialogGeometrySampling;
    private static boolean dialogShownInPhase;

    private static int testPhase;
    private static int nextScenarioId;
    private static volatile int currentScenarioId;
    private static String currentScenarioName;
    private static long currentScenarioStartNs;
    private static boolean uiSampling;
    private static boolean startScheduled;
    private static long firstActivityFrameNs;
    private static int windowWidth;
    private static int windowHeight;

    private static int tabStep;
    private static int openCycle;
    private static int closeCycle;
    private static boolean shotOnOverlap;
    private static boolean shotOverlapRequested;
    private static final AtomicInteger PENDING_SHOTS = new AtomicInteger();

    private static String metaVersion = "";
    private static String metaDevice = "";
    private static String metaDisplay = "";
    private static float refreshRate;

    private static final Object EVENT_LOCK = new Object();
    private static final List<EventRec> EVENTS = new ArrayList<EventRec>();
    private static final List<String> NOTES = new ArrayList<String>();
    private static final Object FRAME_LOCK = new Object();
    private static final StringBuilder FRAMES = new StringBuilder();
    private static final List<ScenarioRec> SCENARIOS = new ArrayList<ScenarioRec>();
    private static final List<UiRec> UI_RECS = new ArrayList<UiRec>();
    private static final List<DialogRec> DIALOG_RECS = new ArrayList<DialogRec>();

    private static final class EventRec {
        long ns;
        int scen;
        String name;
        String detail;
    }

    private static final class ScenarioRec {
        int id;
        String name;
        long startNs;
        long endNs;

        ScenarioRec(int id, String name, long startNs, long endNs) {
            this.id = id;
            this.name = name;
            this.startNs = startNs;
            this.endNs = endNs;
        }
    }

    private static final class UiRec {
        long ns;
        int scen;
        int tab;
        int currentTab;
        int leftCount;
        int rightCount;
        float leftA0;
        float leftA1;
        float rightA0;
        float rightA1;
        int leftV0;
        int leftV1;
        int rightV0;
        int rightV1;
        int rowState;
        boolean dialogShowing;
        int bars;
        int statusTop;
        int navBottom;
    }

    private static final class DialogRec {
        long ns;
        int scen;
        int frame;
        int dialogWidth;
        int dialogHeight;
        int panelLeft;
        int panelTop;
        int panelWidth;
        int panelHeight;
        int scrollTop;
        int scrollHeight;
        int scrollY;
        int contentHeight;
        int fullRows;
        int partialRows;
        int firstRow;
        int lastRow;
        int barsDialog;
        int barsActivity;
        int statusTop;
        int navBottom;
        int activityStatusTop;
        int activityNavBottom;
    }

    private PerfHarness() {
    }

    public static void onGateReady(GateActivity gate) {
        if (active || gate == null)
            return;
        File trigger = new File(TRIGGER_PATH);
        if (!trigger.exists())
            return;
        try {
            trigger.delete();
        } catch (Throwable ignored) {
        }
        CrashLog.i("PerfHarness", "trigger consumed");
        activity = gate;
        activityWindow = gate.getWindow();
        activityDecor = activityWindow != null ? activityWindow.getDecorView() : null;
        if (activityDecor == null)
            return;
        mainHandler = new Handler(Looper.getMainLooper());
        active = true;
        testPhase = 0;
        currentScenarioId = 0;
        currentScenarioName = null;
        uiSampling = false;
        startScheduled = false;
        firstActivityFrameNs = 0L;
        collectMetadata(gate);
        metricsThread = new HandlerThread("PerfMetrics");
        metricsThread.start();
        metricsHandler = new Handler(metricsThread.getLooper());
        gateFrameListener = makeFrameListener("gate");
        try {
            activityWindow.addOnFrameMetricsAvailableListener(gateFrameListener, metricsHandler);
        } catch (Throwable t) {
            note("ERROR gate frame listener " + t);
        }
        activityPreDrawListener = new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!active)
                    return true;
                long now = System.nanoTime();
                if (firstActivityFrameNs == 0L) {
                    firstActivityFrameNs = now;
                    windowWidth = activityDecor.getWidth();
                    windowHeight = activityDecor.getHeight();
                    event("activity.firstFrame", windowWidth + "x" + windowHeight);
                    CrashLog.i("PerfHarness", "first frame " + windowWidth + "x" + windowHeight);
                    if (!startScheduled) {
                        startScheduled = true;
                        mainHandler.postDelayed(PerfHarness::beginPhase1, INITIAL_SETTLE_MS);
                        CrashLog.i("PerfHarness", "phase1 scheduled");
                    }
                }
                if (uiSampling) {
                    UiRec rec = captureUi(now);
                    synchronized (UI_RECS) {
                        UI_RECS.add(rec);
                    }
                    maybeCaptureOverlap(rec);
                }
                return true;
            }
        };
        activityDecor.getViewTreeObserver().addOnPreDrawListener(activityPreDrawListener);
        CrashLog.i("PerfHarness", "waiting for first frame");
    }

    public static boolean isActive() {
        return active;
    }

    public static void event(String name) {
        event(name, (String) null);
    }

    public static void event(String name, int arg) {
        event(name, Integer.toString(arg));
    }

    public static void event(String name, String detail) {
        if (!active)
            return;
        EventRec rec = new EventRec();
        rec.ns = System.nanoTime();
        rec.scen = currentScenarioId;
        rec.name = name;
        rec.detail = detail;
        synchronized (EVENT_LOCK) {
            EVENTS.add(rec);
        }
    }

    private static void note(String line) {
        synchronized (EVENT_LOCK) {
            NOTES.add(line);
        }
    }

    private static void collectMetadata(GateActivity gate) {
        try {
            PackageInfo info = gate.getPackageManager().getPackageInfo(gate.getPackageName(), 0);
            metaVersion = info.versionName + " (" + info.versionCode + ")";
        } catch (Throwable t) {
            metaVersion = "unknown";
        }
        metaDevice = Build.MANUFACTURER + " " + Build.MODEL + " device=" + Build.DEVICE
                + " hardware=" + Build.HARDWARE;
        Display display = null;
        try {
            if (Build.VERSION.SDK_INT >= 30)
                display = gate.getDisplay();
        } catch (Throwable ignored) {
        }
        if (display == null) {
            try {
                display = gate.getWindowManager().getDefaultDisplay();
            } catch (Throwable ignored) {
            }
        }
        StringBuilder sb = new StringBuilder();
        Display.Mode mode = null;
        float refresh = 0f;
        if (display != null) {
            try {
                mode = display.getMode();
            } catch (Throwable ignored) {
            }
            try {
                refresh = display.getRefreshRate();
            } catch (Throwable ignored) {
            }
            if (mode != null) {
                if (refresh <= 0f)
                    refresh = mode.getRefreshRate();
                sb.append("mode=").append(mode.getPhysicalWidth()).append('x')
                        .append(mode.getPhysicalHeight())
                        .append(" modeRefresh=").append(mode.getRefreshRate());
                try {
                    float[] alt = mode.getAlternativeRefreshRates();
                    if (alt != null && alt.length > 0) {
                        sb.append(" altRefresh=");
                        for (int i = 0; i < alt.length; i++) {
                            if (i > 0)
                                sb.append(',');
                            sb.append(alt[i]);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            sb.append(" refresh=").append(refresh);
            try {
                DisplayMetrics real = new DisplayMetrics();
                display.getRealMetrics(real);
                sb.append(" real=").append(real.widthPixels).append('x')
                        .append(real.heightPixels).append(" realDensity=").append(real.density);
            } catch (Throwable ignored) {
            }
        }
        refreshRate = refresh;
        DisplayMetrics dm = gate.getResources().getDisplayMetrics();
        sb.append(" res=").append(dm.widthPixels).append('x').append(dm.heightPixels)
                .append(" density=").append(dm.density).append(" dpi=").append(dm.densityDpi)
                .append(" orientation=").append(gate.getResources().getConfiguration().orientation);
        metaDisplay = sb.toString();
    }

    private static Window.OnFrameMetricsAvailableListener makeFrameListener(final String source) {
        return new Window.OnFrameMetricsAvailableListener() {
            @Override
            public void onFrameMetricsAvailable(Window window, FrameMetrics m,
                                                int dropCountSinceLastInvocation) {
                long ns = System.nanoTime();
                int scen = currentScenarioId;
                StringBuilder sb = new StringBuilder(190);
                sb.append("FRAME ").append(source)
                        .append(" ns=").append(ns)
                        .append(" scen=").append(scen)
                        .append(" total=").append(m.getMetric(FrameMetrics.TOTAL_DURATION))
                        .append(" input=").append(m.getMetric(FrameMetrics.INPUT_HANDLING_DURATION))
                        .append(" anim=").append(m.getMetric(FrameMetrics.ANIMATION_DURATION))
                        .append(" layout=").append(m.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION))
                        .append(" draw=").append(m.getMetric(FrameMetrics.DRAW_DURATION))
                        .append(" swap=").append(m.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION))
                        .append(" first=").append(m.getMetric(FrameMetrics.FIRST_DRAW_FRAME))
                        .append(" drop=").append(dropCountSinceLastInvocation)
                        .append('\n');
                synchronized (FRAME_LOCK) {
                    FRAMES.append(sb);
                }
            }
        };
    }

    private static UiRec captureUi(long now) {
        UiRec r = new UiRec();
        r.ns = now;
        r.scen = currentScenarioId;
        TabBar tb = activity.perfTabBar();
        r.tab = tb != null ? tb.perfSelectedIndex() : -1;
        r.currentTab = activity.perfCurrentTab();
        FrameLayout lh = activity.perfLeftHost();
        FrameLayout rh = activity.perfRightHost();
        r.leftCount = lh != null ? lh.getChildCount() : -1;
        r.rightCount = rh != null ? rh.getChildCount() : -1;
        r.leftA0 = -1f;
        r.leftA1 = -1f;
        r.rightA0 = -1f;
        r.rightA1 = -1f;
        r.leftV0 = -1;
        r.leftV1 = -1;
        r.rightV0 = -1;
        r.rightV1 = -1;
        if (lh != null) {
            if (lh.getChildCount() > 0) {
                View c = lh.getChildAt(0);
                r.leftA0 = c.getAlpha();
                r.leftV0 = c.getVisibility();
            }
            if (lh.getChildCount() > 1) {
                View c = lh.getChildAt(1);
                r.leftA1 = c.getAlpha();
                r.leftV1 = c.getVisibility();
            }
        }
        if (rh != null) {
            if (rh.getChildCount() > 0) {
                View c = rh.getChildAt(0);
                r.rightA0 = c.getAlpha();
                r.rightV0 = c.getVisibility();
            }
            if (rh.getChildCount() > 1) {
                View c = rh.getChildAt(1);
                r.rightA1 = c.getAlpha();
                r.rightV1 = c.getVisibility();
            }
        }
        ValueRow row = activity.perfResolutionRow();
        r.rowState = row != null ? row.perfStateMask() : -1;
        r.dialogShowing = activeDialogImpl != null && activeDialogImpl.isShowing();
        WindowInsets wi = rootInsets(activityDecor);
        r.bars = barMask(wi);
        r.statusTop = statusInset(wi);
        r.navBottom = navInset(wi);
        return r;
    }

    private static DialogRec captureDialogSample(long now) {
        DialogRec r = new DialogRec();
        r.ns = now;
        r.scen = currentScenarioId;
        r.frame = dialogFrameCount;
        if (dialogDecor != null) {
            r.dialogWidth = dialogDecor.getWidth();
            r.dialogHeight = dialogDecor.getHeight();
            WindowInsets wi = rootInsets(dialogDecor);
            r.barsDialog = barMask(wi);
            r.statusTop = statusInset(wi);
            r.navBottom = navInset(wi);
        } else {
            r.barsDialog = -1;
        }
        if (dialogPanel != null) {
            r.panelLeft = dialogPanel.getLeft();
            r.panelTop = dialogPanel.getTop();
            r.panelWidth = dialogPanel.getWidth();
            r.panelHeight = dialogPanel.getHeight();
        }
        if (dialogScroll != null) {
            r.scrollTop = dialogScroll.getTop();
            r.scrollHeight = dialogScroll.getHeight();
            r.scrollY = dialogScroll.getScrollY();
            if (dialogScroll.getChildCount() > 0)
                r.contentHeight = dialogScroll.getChildAt(0).getHeight();
            Rect sr = new Rect();
            boolean scrollVisible = dialogScroll.getGlobalVisibleRect(sr);
            int full = 0;
            int partial = 0;
            int first = -1;
            int last = -1;
            if (scrollVisible && dialogRows != null) {
                for (int i = 0; i < dialogRows.size(); i++) {
                    OptionRow row = dialogRows.get(i);
                    Rect rr = new Rect();
                    boolean vis = row.getGlobalVisibleRect(rr);
                    if (vis && rr.height() > 0) {
                        if (first < 0)
                            first = i;
                        last = i;
                        int h = row.getHeight();
                        if (h > 0 && rr.height() >= h - 2)
                            full++;
                        else
                            partial++;
                    }
                }
            }
            r.fullRows = full;
            r.partialRows = partial;
            r.firstRow = first;
            r.lastRow = last;
        }
        WindowInsets ai = rootInsets(activityDecor);
        r.barsActivity = barMask(ai);
        r.activityStatusTop = statusInset(ai);
        r.activityNavBottom = navInset(ai);
        synchronized (DIALOG_RECS) {
            DIALOG_RECS.add(r);
        }
        return r;
    }

    public static void onDialogShown(GateActivity gate, LauncherDialog wrapper) {
        if (!active || gate != activity || wrapper == null)
            return;
        event("dialog.shown");
        Dialog d = wrapper.perfDialog();
        if (d == null)
            return;
        Window w = d.getWindow();
        View decor = w != null ? w.getDecorView() : null;
        if (decor == null)
            return;
        List<OptionRow> rows = new ArrayList<OptionRow>();
        collect(decor, OptionRow.class, rows);
        if (rows.size() < 3) {
            note("dialog.nonresolution rows=" + rows.size());
            return;
        }
        activeDialog = wrapper;
        activeDialogImpl = d;
        dialogWindow = w;
        dialogDecor = decor;
        dialogRows = rows;
        dialogScroll = findAncestorScroll(rows.get(0));
        dialogPanel = dialogScroll != null && dialogScroll.getParent() instanceof ViewGroup
                ? (ViewGroup) dialogScroll.getParent() : null;
        CrashLog.i("PerfHarness", "dialog shown rows=" + rows.size()
                + " scroll=" + (dialogScroll != null)
                + " panel=" + (dialogPanel != null));
        dialogFrameCount = 0;
        dialogFirstFrameNs = 0L;
        dialogGeometrySampling = true;
        dialogFrameListener = makeFrameListener("dialog");
        try {
            w.addOnFrameMetricsAvailableListener(dialogFrameListener, metricsHandler);
        } catch (Throwable t) {
            note("ERROR dialog frame listener " + t);
        }
        dialogPreDrawListener = new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!active)
                    return true;
                long now = System.nanoTime();
                if (dialogFrameCount == 0) {
                    dialogFirstFrameNs = now;
                    event("dialog.firstPreDraw",
                            dialogDecor.getWidth() + "x" + dialogDecor.getHeight());
                    CrashLog.i("PerfHarness", "dialog first preDraw "
                            + dialogDecor.getWidth() + "x" + dialogDecor.getHeight());
                    if (testPhase == 1 && currentScenarioName != null
                            && currentScenarioName.startsWith("dialog_open_")) {
                        dialogShownInPhase = true;
                        mainHandler.postDelayed(PerfHarness::onDialogOpenSettled,
                                DIALOG_SETTLE_MS);
                    }
                }
                if (dialogGeometrySampling && dialogFrameCount < 1200)
                    captureDialogSample(now);
                dialogFrameCount++;
                return true;
            }
        };
        try {
            decor.getViewTreeObserver().addOnPreDrawListener(dialogPreDrawListener);
        } catch (Throwable t) {
            note("ERROR dialog preDraw " + t);
        }
    }

    public static void onDialogDismissed(LauncherDialog wrapper) {
        if (!active)
            return;
        event("dialog.dismissed");
        CrashLog.i("PerfHarness", "dialog dismissed");
        if (wrapper != activeDialog)
            return;
        if (dialogWindow != null && dialogFrameListener != null) {
            try {
                dialogWindow.removeOnFrameMetricsAvailableListener(dialogFrameListener);
            } catch (Throwable ignored) {
            }
        }
        if (dialogDecor != null && dialogPreDrawListener != null) {
            try {
                dialogDecor.getViewTreeObserver().removeOnPreDrawListener(dialogPreDrawListener);
            } catch (Throwable ignored) {
            }
        }
        activeDialog = null;
        activeDialogImpl = null;
        dialogWindow = null;
        dialogDecor = null;
        dialogPanel = null;
        dialogScroll = null;
        dialogRows = null;
        dialogFrameListener = null;
        dialogPreDrawListener = null;
        if (testPhase == 1 && currentScenarioName != null
                && currentScenarioName.startsWith("dialog_close_")) {
            final int cycle = closeCycle;
            mainHandler.postDelayed(() -> finishCloseScenario(cycle), POST_CLOSE_MS);
        }
    }

    private static void beginScenario(String name) {
        currentScenarioName = name;
        currentScenarioId = ++nextScenarioId;
        currentScenarioStartNs = System.nanoTime();
    }

    private static void endScenario() {
        if (currentScenarioId == 0 || currentScenarioName == null)
            return;
        synchronized (SCENARIOS) {
            SCENARIOS.add(new ScenarioRec(currentScenarioId, currentScenarioName,
                    currentScenarioStartNs, System.nanoTime()));
        }
        currentScenarioId = 0;
        currentScenarioName = null;
    }

    private static WindowInsets rootInsets(View decor) {
        if (decor == null)
            return null;
        try {
            return decor.getRootWindowInsets();
        } catch (Throwable t) {
            return null;
        }
    }

    private static int barMask(WindowInsets wi) {
        if (wi == null)
            return -1;
        if (Build.VERSION.SDK_INT >= 30) {
            int mask = 0;
            if (wi.isVisible(WindowInsets.Type.statusBars()))
                mask |= 1;
            if (wi.isVisible(WindowInsets.Type.navigationBars()))
                mask |= 2;
            if (wi.isVisible(WindowInsets.Type.ime()))
                mask |= 4;
            return mask;
        }
        int mask = 0;
        if (wi.getSystemWindowInsetTop() > 0)
            mask |= 1;
        if (wi.getSystemWindowInsetBottom() > 0)
            mask |= 2;
        return mask;
    }

    private static int statusInset(WindowInsets wi) {
        if (wi == null)
            return -1;
        if (Build.VERSION.SDK_INT >= 30)
            return wi.getInsets(WindowInsets.Type.statusBars()).top;
        return wi.getSystemWindowInsetTop();
    }

    private static int navInset(WindowInsets wi) {
        if (wi == null)
            return -1;
        if (Build.VERSION.SDK_INT >= 30)
            return wi.getInsets(WindowInsets.Type.navigationBars()).bottom;
        return wi.getSystemWindowInsetBottom();
    }

    private static <T extends View> void collect(View root, Class<T> type, List<T> out) {
        if (root == null)
            return;
        if (type.isInstance(root))
            out.add(type.cast(root));
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++)
                collect(group.getChildAt(i), type, out);
        }
    }

    private static ScrollView findAncestorScroll(View view) {
        ViewParent parent = view.getParent();
        while (parent instanceof View) {
            if (parent instanceof ScrollView)
                return (ScrollView) parent;
            parent = parent.getParent();
        }
        return null;
    }

    private static View findTabButton(TabBar bar, String label) {
        if (bar == null)
            return null;
        for (int i = 0; i < bar.getChildCount(); i++) {
            View child = bar.getChildAt(i);
            CharSequence cd = child.getContentDescription();
            if (cd != null && label.contentEquals(cd))
                return child;
        }
        return null;
    }

    private static View findLauncherButton(View root, String label) {
        List<LauncherButton> buttons = new ArrayList<LauncherButton>();
        collect(root, LauncherButton.class, buttons);
        for (LauncherButton b : buttons) {
            CharSequence cd = b.getContentDescription();
            if (cd != null && label.contentEquals(cd))
                return b;
        }
        return null;
    }

    private static float[] centerIn(View root, View target) {
        int[] rootLoc = new int[2];
        int[] targetLoc = new int[2];
        root.getLocationOnScreen(rootLoc);
        target.getLocationOnScreen(targetLoc);
        return new float[]{
                targetLoc[0] - rootLoc[0] + target.getWidth() * 0.5f,
                targetLoc[1] - rootLoc[1] + target.getHeight() * 0.5f
        };
    }

    private static void syntheticTap(final View root, final View target, final Runnable afterUp) {
        if (target == null) {
            if (afterUp != null)
                afterUp.run();
            return;
        }
        final float x = target.getWidth() * 0.5f;
        final float y = target.getHeight() * 0.5f;
        final long downMs = SystemClock.uptimeMillis();
        boolean downHandled = dispatchMotion(target, MotionEvent.ACTION_DOWN, downMs, downMs, x, y);
        event("tap.down", (downHandled ? "handled " : "unhandled ")
                + target.getClass().getSimpleName() + " size=" + target.getWidth() + "x"
                + target.getHeight() + " at=" + Math.round(x) + "," + Math.round(y));
        CrashLog.i("PerfHarness", "tap down " + target.getClass().getSimpleName()
                + " handled=" + downHandled + " size=" + target.getWidth() + "x"
                + target.getHeight());
        mainHandler.postDelayed(() -> {
            long upMs = SystemClock.uptimeMillis();
            boolean upHandled = dispatchMotion(target, MotionEvent.ACTION_UP, downMs, upMs, x, y);
            event("tap.up", (upHandled ? "handled " : "unhandled ")
                    + target.getClass().getSimpleName());
            CrashLog.i("PerfHarness", "tap up " + target.getClass().getSimpleName()
                    + " handled=" + upHandled);
            if (afterUp != null)
                afterUp.run();
        }, TAP_HOLD_MS);
    }

    private static boolean dispatchMotion(View root, int action, long downMs, long eventMs,
                                          float x, float y) {
        MotionEvent ev = null;
        try {
            ev = MotionEvent.obtain(downMs, eventMs, action, x, y, 0);
            ev.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            return root.dispatchTouchEvent(ev);
        } catch (Throwable t) {
            note("dispatch " + action + " error " + t);
            return false;
        } finally {
            if (ev != null)
                ev.recycle();
        }
    }

    private static boolean hasOverlap(UiRec r) {
        boolean left = r.leftCount > 1 && r.leftV0 == View.VISIBLE && r.leftV1 == View.VISIBLE
                && r.leftA0 > 0.01f && r.leftA1 > 0.01f;
        boolean right = r.rightCount > 1 && r.rightV0 == View.VISIBLE
                && r.rightV1 == View.VISIBLE && r.rightA0 > 0.01f && r.rightA1 > 0.01f;
        return left || right;
    }

    private static void maybeCaptureOverlap(UiRec r) {
        if (testPhase != 2 || !shotOnOverlap || shotOverlapRequested || !hasOverlap(r))
            return;
        shotOverlapRequested = true;
        final Window win = activityWindow;
        mainHandler.post(() -> requestScreenshot(win, "tab_overlap"));
    }

    private static void requestScreenshot(final Window window, final String name) {
        if (window == null || shotsHandler == null || Build.VERSION.SDK_INT < 26)
            return;
        View decor = window.getDecorView();
        int w = decor.getWidth();
        int h = decor.getHeight();
        if (w <= 0 || h <= 0)
            return;
        final Bitmap bitmap;
        try {
            bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        } catch (Throwable t) {
            note("SHOT " + name + " alloc failed " + t);
            return;
        }
        PENDING_SHOTS.incrementAndGet();
        try {
            PixelCopy.request(window, bitmap, new PixelCopy.OnPixelCopyFinishedListener() {
                @Override
                public void onPixelCopyFinished(int copyResult) {
                    try {
                        if (copyResult == PixelCopy.SUCCESS) {
                            File out = new File(SHOT_PREFIX + name + ".png");
                            FileOutputStream fos = new FileOutputStream(out);
                            try {
                                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
                                fos.flush();
                            } finally {
                                fos.close();
                            }
                            note("SHOT " + name + " ok " + out.getAbsolutePath());
                        } else {
                            note("SHOT " + name + " result=" + copyResult);
                        }
                    } catch (Throwable t) {
                        note("SHOT " + name + " failed " + t);
                    } finally {
                        try {
                            bitmap.recycle();
                        } catch (Throwable ignored) {
                        }
                        PENDING_SHOTS.decrementAndGet();
                    }
                }
            }, shotsHandler);
        } catch (Throwable t) {
            PENDING_SHOTS.decrementAndGet();
            try {
                bitmap.recycle();
            } catch (Throwable ignored) {
            }
            note("SHOT " + name + " request failed " + t);
        }
    }

    private static void beginPhase1() {
        if (!active)
            return;
        CrashLog.i("PerfHarness", "phase1 begin");
        testPhase = 1;
        tabStep = 0;
        startNextTab();
    }

    private static void startNextTab() {
        if (!active || testPhase != 1)
            return;
        if (tabStep >= TAB_TARGETS.length) {
            mainHandler.postDelayed(PerfHarness::startDialogCycle1, DIALOG_GAP_MS);
            return;
        }
        final int target = TAB_TARGETS[tabStep];
        final String scenario = TAB_SCENARIOS[tabStep];
        CrashLog.i("PerfHarness", "tab step " + tabStep + " target " + target);
        final View targetView = findTabButton(activity.perfTabBar(), TAB_LABELS[target]);
        if (targetView == null) {
            note("ERROR missing tab button " + TAB_LABELS[target]);
            tabStep++;
            mainHandler.post(PerfHarness::startNextTab);
            return;
        }
        beginScenario(scenario);
        uiSampling = true;
        syntheticTap(activityDecor, targetView, () -> {
            if (!active)
                return;
            mainHandler.postDelayed(() -> {
                if (!active || testPhase != 1)
                    return;
                uiSampling = false;
                endScenario();
                tabStep++;
                mainHandler.postDelayed(PerfHarness::startNextTab, TAB_GAP_MS);
            }, TAB_AFTER_UP_MS);
        });
    }

    private static void startDialogCycle1() {
        if (!active || testPhase != 1)
            return;
        openCycle = 1;
        startOpenDialog();
    }

    private static void startOpenDialog() {
        if (!active || testPhase != 1)
            return;
        ValueRow row = activity.perfResolutionRow();
        if (row == null) {
            abort("resolution row missing before dialog_open_" + openCycle);
            return;
        }
        beginScenario("dialog_open_" + openCycle);
        uiSampling = true;
        dialogShownInPhase = false;
        final int cycle = openCycle;
        syntheticTap(activityDecor, row, () -> {
            if (!active)
                return;
            mainHandler.postDelayed(() -> {
                if (!active || testPhase != 1)
                    return;
                if (!dialogShownInPhase) {
                    note("ERROR dialog_open_" + cycle + " not shown");
                    abort("dialog_open_" + cycle + " timeout");
                }
            }, 2500L);
        });
    }

    private static void onDialogOpenSettled() {
        if (!active || testPhase != 1)
            return;
        if (currentScenarioName == null || !currentScenarioName.startsWith("dialog_open_"))
            return;
        uiSampling = false;
        endScenario();
        if (openCycle == 1) {
            mainHandler.postDelayed(PerfHarness::startDialogClose, DIALOG_GAP_MS);
        } else {
            mainHandler.postDelayed(PerfHarness::startFlingDown, DIALOG_GAP_MS);
        }
    }

    private static void startDialogClose() {
        if (!active || testPhase != 1)
            return;
        if (activeDialog == null || dialogDecor == null) {
            abort("no dialog to close");
            return;
        }
        closeCycle = openCycle;
        View close = findLauncherButton(dialogDecor, "Close");
        if (close == null) {
            abort("close button missing");
            return;
        }
        beginScenario("dialog_close_" + closeCycle);
        uiSampling = true;
        final int cycle = closeCycle;
        syntheticTap(dialogDecor, close, () -> {
            if (!active)
                return;
            mainHandler.postDelayed(() -> {
                if (!active || testPhase != 1)
                    return;
                if (activeDialog != null && currentScenarioName != null
                        && currentScenarioName.equals("dialog_close_" + cycle)) {
                    note("ERROR dialog_close_" + cycle + " timeout");
                    abort("dialog close timeout");
                }
            }, 1500L);
        });
    }

    private static void finishCloseScenario(int cycle) {
        if (!active || testPhase != 1)
            return;
        if (currentScenarioName == null || !currentScenarioName.startsWith("dialog_close_"))
            return;
        ValueRow row = activity.perfResolutionRow();
        if (row != null) {
            event("row.afterClose", "state=" + row.perfStateMask()
                    + " focused=" + row.isFocused() + " pressed=" + row.isPressed()
                    + " hasFocus=" + row.hasFocus());
        } else {
            event("row.afterClose", "null");
        }
        uiSampling = false;
        endScenario();
        if (cycle == 1) {
            openCycle = 2;
            mainHandler.postDelayed(PerfHarness::startOpenDialog, DIALOG_GAP_MS);
        } else {
            mainHandler.postDelayed(PerfHarness::beginPhase2, DIALOG_GAP_MS);
        }
    }

    private static void startFlingDown() {
        if (!active || testPhase != 1)
            return;
        startFling("dialog_scroll_down", true,
                () -> mainHandler.postDelayed(PerfHarness::startFlingUp, 100L));
    }

    private static void startFlingUp() {
        if (!active || testPhase != 1)
            return;
        startFling("dialog_scroll_up", false,
                () -> mainHandler.postDelayed(PerfHarness::startDialogClose, 100L));
    }

    private static void startFling(final String name, final boolean fingerUp,
                                   final Runnable onDone) {
        if (!active || testPhase != 1)
            return;
        final ScrollView scroll = dialogScroll;
        if (scroll == null) {
            abort("scroll view missing");
            return;
        }
        beginScenario(name);
        uiSampling = true;
        event("scroll.startY", scroll.getScrollY());
        CrashLog.i("PerfHarness", "fling " + name + " startY=" + scroll.getScrollY());
        final float cx = scroll.getWidth() * 0.5f;
        final float topY = scroll.getHeight() * 0.28f;
        final float bottomY = scroll.getHeight() * 0.72f;
        final float startY = fingerUp ? bottomY : topY;
        final float endY = fingerUp ? topY : bottomY;
        final long downMs = SystemClock.uptimeMillis();
        dispatchMotion(scroll, MotionEvent.ACTION_DOWN, downMs, downMs, cx, startY);
        event("tap.down", "scroll");
        mainHandler.postDelayed(new Runnable() {
            int step = 1;
            final int steps = 12;

            @Override
            public void run() {
                if (!active || testPhase != 1 || activeDialog == null)
                    return;
                float t = (float) step / steps;
                float y = startY + (endY - startY) * t;
                long eventMs = SystemClock.uptimeMillis();
                dispatchMotion(scroll, MotionEvent.ACTION_MOVE, downMs, eventMs, cx, y);
                if (step < steps) {
                    step++;
                    mainHandler.postDelayed(this, 10L);
                } else {
                    long upMs = SystemClock.uptimeMillis();
                    dispatchMotion(scroll, MotionEvent.ACTION_UP, downMs, upMs, cx, y);
                    event("tap.up", "scroll");
                    mainHandler.postDelayed(() -> {
                        if (!active || testPhase != 1)
                            return;
                        event("scroll.endY", scroll.getScrollY());
                        CrashLog.i("PerfHarness", "fling " + name + " endY="
                                + scroll.getScrollY());
                        uiSampling = false;
                        endScenario();
                        if (onDone != null)
                            onDone.run();
                    }, FLING_SETTLE_MS);
                }
            }
        }, 10L);
    }

    private static void beginPhase2() {
        if (!active)
            return;
        CrashLog.i("PerfHarness", "phase2 begin");
        testPhase = 2;
        if (Build.VERSION.SDK_INT < 26) {
            finishTest();
            return;
        }
        shotsThread = new HandlerThread("PerfShots");
        shotsThread.start();
        shotsHandler = new Handler(shotsThread.getLooper());
        phase2TapTab(0, false, () -> mainHandler.postDelayed(() ->
                phase2TapTab(2, true, () -> mainHandler.postDelayed(
                        PerfHarness::phase2DisplayCleanShot, 150L)), 150L));
    }

    private static void phase2DisplayCleanShot() {
        if (!active || testPhase != 2)
            return;
        beginScenario("shot_display_clean");
        uiSampling = true;
        requestScreenshot(activityWindow, "display_clean");
        mainHandler.postDelayed(() -> {
            if (!active || testPhase != 2)
                return;
            uiSampling = false;
            endScenario();
            phase2RowRipple();
        }, 260L);
    }

    private static void phase2TapTab(final int target, final boolean captureOverlap,
                                     final Runnable after) {
        if (!active || testPhase != 2)
            return;
        View targetView = findTabButton(activity.perfTabBar(), TAB_LABELS[target]);
        if (targetView == null) {
            note("ERROR phase2 missing tab " + TAB_LABELS[target]);
            if (after != null)
                after.run();
            return;
        }
        beginScenario(captureOverlap ? "shot_tab_overlap" : "shot_tab_prep");
        uiSampling = true;
        shotOnOverlap = captureOverlap;
        shotOverlapRequested = false;
        syntheticTap(activityDecor, targetView, () -> mainHandler.postDelayed(() -> {
            if (!active || testPhase != 2)
                return;
            uiSampling = false;
            shotOnOverlap = false;
            endScenario();
            if (after != null)
                after.run();
        }, TAB_AFTER_UP_MS));
    }

    private static void phase2RowRipple() {
        if (!active || testPhase != 2)
            return;
        ValueRow row = activity.perfResolutionRow();
        if (row == null) {
            note("ERROR phase2 resolution row missing");
            phase2OpenDialog();
            return;
        }
        beginScenario("shot_row_ripple");
        uiSampling = true;
        final float x = row.getWidth() * 0.5f;
        final float y = row.getHeight() * 0.5f;
        final long downMs = SystemClock.uptimeMillis();
        dispatchMotion(row, MotionEvent.ACTION_DOWN, downMs, downMs, x, y);
        event("tap.down", "ripple");
        mainHandler.postDelayed(() -> {
            if (!active || testPhase != 2)
                return;
            requestScreenshot(activityWindow, "row_ripple");
            mainHandler.postDelayed(() -> {
                if (!active || testPhase != 2)
                    return;
                dispatchMotion(row, MotionEvent.ACTION_CANCEL,
                        downMs, SystemClock.uptimeMillis(), x, y);
                event("tap.cancel", "ripple");
                mainHandler.postDelayed(() -> {
                    if (!active || testPhase != 2)
                        return;
                    uiSampling = false;
                    endScenario();
                    phase2OpenDialog();
                }, 300L);
            }, 180L);
        }, 120L);
    }

    private static void phase2OpenDialog() {
        if (!active || testPhase != 2)
            return;
        ValueRow row = activity.perfResolutionRow();
        if (row == null) {
            finishTest();
            return;
        }
        beginScenario("shot_dialog_open");
        uiSampling = true;
        syntheticTap(activityDecor, row, () -> {
        });
        pollForDialog(0);
    }

    private static void pollForDialog(final int attempt) {
        if (!active || testPhase != 2)
            return;
        if (activeDialog != null) {
            uiSampling = false;
            endScenario();
            mainHandler.postDelayed(() -> {
                if (!active || testPhase != 2)
                    return;
                requestScreenshot(dialogWindow, "dialog_settled");
                mainHandler.postDelayed(PerfHarness::phase2DialogRipple, 250L);
            }, DIALOG_SETTLE_MS);
            return;
        }
        if (attempt >= 60) {
            note("ERROR phase2 dialog not shown");
            finishTest();
            return;
        }
        mainHandler.postDelayed(() -> pollForDialog(attempt + 1), 50L);
    }

    private static void phase2DialogRipple() {
        if (!active || testPhase != 2)
            return;
        if (activeDialog == null || dialogRows == null || dialogRows.isEmpty()) {
            phase2CloseDialog();
            return;
        }
        OptionRow row = dialogRows.size() > 1 ? dialogRows.get(1) : dialogRows.get(0);
        beginScenario("shot_dialog_ripple");
        final float x = row.getWidth() * 0.5f;
        final float y = row.getHeight() * 0.5f;
        final long downMs = SystemClock.uptimeMillis();
        dispatchMotion(row, MotionEvent.ACTION_DOWN, downMs, downMs, x, y);
        event("tap.down", "dialog ripple");
        mainHandler.postDelayed(() -> {
            if (!active || testPhase != 2 || activeDialog == null)
                return;
            requestScreenshot(dialogWindow, "dialog_ripple");
            mainHandler.postDelayed(() -> {
                if (!active || testPhase != 2 || activeDialog == null)
                    return;
                dispatchMotion(row, MotionEvent.ACTION_CANCEL,
                        downMs, SystemClock.uptimeMillis(), x, y);
                event("tap.cancel", "dialog ripple");
                mainHandler.postDelayed(() -> {
                    if (!active || testPhase != 2)
                        return;
                    endScenario();
                    phase2CloseDialog();
                }, 300L);
            }, 180L);
        }, 120L);
    }

    private static void phase2CloseDialog() {
        if (!active || testPhase != 2)
            return;
        if (activeDialog == null || dialogDecor == null) {
            phase2AfterCloseShot();
            return;
        }
        View close = findLauncherButton(dialogDecor, "Close");
        if (close == null) {
            note("ERROR phase2 close button missing");
            finishTest();
            return;
        }
        beginScenario("shot_dialog_close");
        uiSampling = true;
        syntheticTap(dialogDecor, close, () -> pollForDismiss(0));
    }

    private static void pollForDismiss(final int attempt) {
        if (!active || testPhase != 2)
            return;
        if (activeDialog == null) {
            uiSampling = false;
            endScenario();
            mainHandler.postDelayed(PerfHarness::phase2AfterCloseShot, 450L);
            return;
        }
        if (attempt >= 60) {
            note("ERROR phase2 dialog not dismissed");
            finishTest();
            return;
        }
        mainHandler.postDelayed(() -> pollForDismiss(attempt + 1), 50L);
    }

    private static void phase2AfterCloseShot() {
        if (!active || testPhase != 2)
            return;
        ValueRow row = activity.perfResolutionRow();
        if (row != null) {
            event("row.afterClose", "state=" + row.perfStateMask()
                    + " focused=" + row.isFocused() + " pressed=" + row.isPressed()
                    + " hasFocus=" + row.hasFocus());
        } else {
            event("row.afterClose", "null");
        }
        requestScreenshot(activityWindow, "after_close_row");
        mainHandler.postDelayed(PerfHarness::phase2AfterCloseLateShot, 700L);
    }

    private static void phase2AfterCloseLateShot() {
        if (!active || testPhase != 2)
            return;
        requestScreenshot(activityWindow, "after_close_row_late");
        mainHandler.postDelayed(PerfHarness::finishTest, 500L);
    }

    private static void abort(String reason) {
        note("ABORT " + reason);
        testPhase = 0;
        if (activeDialog != null) {
            try {
                activeDialog.dismiss();
            } catch (Throwable ignored) {
            }
        }
        finishTest();
    }

    private static void finishTest() {
        if (!active)
            return;
        CrashLog.i("PerfHarness", "finish test");
        testPhase = 3;
        uiSampling = false;
        active = false;
        if (activityWindow != null && gateFrameListener != null) {
            try {
                activityWindow.removeOnFrameMetricsAvailableListener(gateFrameListener);
            } catch (Throwable ignored) {
            }
        }
        if (activityDecor != null && activityPreDrawListener != null) {
            try {
                activityDecor.getViewTreeObserver().removeOnPreDrawListener(
                        activityPreDrawListener);
            } catch (Throwable ignored) {
            }
        }
        if (dialogWindow != null && dialogFrameListener != null) {
            try {
                dialogWindow.removeOnFrameMetricsAvailableListener(dialogFrameListener);
            } catch (Throwable ignored) {
            }
        }
        if (dialogDecor != null && dialogPreDrawListener != null) {
            try {
                dialogDecor.getViewTreeObserver().removeOnPreDrawListener(dialogPreDrawListener);
            } catch (Throwable ignored) {
            }
        }
        if (activeDialog != null) {
            try {
                activeDialog.dismiss();
            } catch (Throwable ignored) {
            }
            activeDialog = null;
            activeDialogImpl = null;
        }
        mainHandler.postDelayed(() -> waitForShots(0), 100L);
    }

    private static void waitForShots(final int attempt) {
        if (PENDING_SHOTS.get() == 0 || attempt >= 100) {
            final String logText = buildLogText();
            new Thread(() -> {
                String usedPath = LOG_PATH;
                boolean wrote = writeFile(usedPath, logText);
                if (!wrote) {
                    try {
                        File dir = activity != null ? activity.getExternalFilesDir(null) : null;
                        if (dir != null) {
                            File alt = new File(dir, "poarthy_perf.log");
                            if (writeFile(alt.getAbsolutePath(), logText)) {
                                usedPath = alt.getAbsolutePath();
                                wrote = true;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
                final boolean ok = wrote;
                final String path = usedPath;
                CrashLog.i("PerfHarness", "log write ok=" + ok + " path=" + path);
                if (mainHandler != null) {
                    mainHandler.post(() -> {
                        if (activity != null && !activity.isFinishing()) {
                            try {
                                Toast.makeText(activity, ok
                                        ? "Perf test complete: " + path
                                        : "Perf log write failed", Toast.LENGTH_LONG).show();
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                }
                if (metricsThread != null) {
                    try {
                        metricsThread.quitSafely();
                    } catch (Throwable ignored) {
                    }
                }
                if (shotsThread != null) {
                    try {
                        shotsThread.quitSafely();
                    } catch (Throwable ignored) {
                    }
                }
            }, "PerfWrite").start();
            return;
        }
        mainHandler.postDelayed(() -> waitForShots(attempt + 1), 100L);
    }

    private static String buildLogText() {
        StringBuilder sb = new StringBuilder(65536);
        sb.append("POARTHY PERF LOG v1\n");
        sb.append("app=").append(metaVersion).append('\n');
        sb.append("device=").append(metaDevice).append('\n');
        sb.append("android=").append(Build.VERSION.RELEASE).append(" sdk=")
                .append(Build.VERSION.SDK_INT).append('\n');
        sb.append("display=").append(metaDisplay).append('\n');
        sb.append("refreshRate=").append(refreshRate).append('\n');
        long budget = refreshRate > 0f ? Math.round(1000000000.0 / refreshRate) : 0L;
        sb.append("frameBudgetNs=").append(budget).append('\n');
        sb.append("window=").append(windowWidth).append('x').append(windowHeight).append('\n');
        sb.append("\n# SCENARIOS\n");
        synchronized (SCENARIOS) {
            for (ScenarioRec s : SCENARIOS) {
                sb.append("SCENARIO id=").append(s.id).append(" name=").append(s.name)
                        .append(" start=").append(s.startNs).append(" end=").append(s.endNs)
                        .append(" durationNs=").append(s.endNs - s.startNs).append('\n');
            }
        }
        sb.append("\n# EVENTS\n");
        List<EventRec> eventsCopy;
        List<String> notesCopy;
        synchronized (EVENT_LOCK) {
            eventsCopy = new ArrayList<EventRec>(EVENTS);
            notesCopy = new ArrayList<String>(NOTES);
        }
        for (EventRec e : eventsCopy) {
            sb.append("EVENT ns=").append(e.ns).append(" scen=").append(e.scen)
                    .append(" name=").append(e.name);
            if (e.detail != null)
                sb.append(" detail=").append(e.detail);
            sb.append('\n');
        }
        for (String n : notesCopy)
            sb.append("NOTE ").append(n).append('\n');
        sb.append("\n# UI\n");
        synchronized (UI_RECS) {
            for (UiRec r : UI_RECS) {
                sb.append("UI ns=").append(r.ns).append(" scen=").append(r.scen)
                        .append(" tab=").append(r.tab).append(" cur=").append(r.currentTab)
                        .append(" lN=").append(r.leftCount)
                        .append(" lA0=").append(fmt(r.leftA0))
                        .append(" lA1=").append(fmt(r.leftA1))
                        .append(" lV0=").append(r.leftV0).append(" lV1=").append(r.leftV1)
                        .append(" rN=").append(r.rightCount)
                        .append(" rA0=").append(fmt(r.rightA0))
                        .append(" rA1=").append(fmt(r.rightA1))
                        .append(" rV0=").append(r.rightV0).append(" rV1=").append(r.rightV1)
                        .append(" row=").append(r.rowState)
                        .append(" dialog=").append(r.dialogShowing ? 1 : 0)
                        .append(" bars=").append(r.bars)
                        .append(" sTop=").append(r.statusTop)
                        .append(" nBot=").append(r.navBottom).append('\n');
            }
        }
        sb.append("\n# DIALOG\n");
        synchronized (DIALOG_RECS) {
            for (DialogRec r : DIALOG_RECS) {
                sb.append("DIALOG ns=").append(r.ns).append(" scen=").append(r.scen)
                        .append(" frame=").append(r.frame)
                        .append(" dW=").append(r.dialogWidth).append(" dH=").append(r.dialogHeight)
                        .append(" pL=").append(r.panelLeft).append(" pT=").append(r.panelTop)
                        .append(" pW=").append(r.panelWidth).append(" pH=").append(r.panelHeight)
                        .append(" sT=").append(r.scrollTop).append(" sH=").append(r.scrollHeight)
                        .append(" sY=").append(r.scrollY).append(" cH=").append(r.contentHeight)
                        .append(" full=").append(r.fullRows).append(" part=").append(r.partialRows)
                        .append(" first=").append(r.firstRow).append(" last=").append(r.lastRow)
                        .append(" barsD=").append(r.barsDialog)
                        .append(" sTopD=").append(r.statusTop).append(" nBotD=").append(r.navBottom)
                        .append(" barsA=").append(r.barsActivity)
                        .append(" sTopA=").append(r.activityStatusTop)
                        .append(" nBotA=").append(r.activityNavBottom).append('\n');
            }
        }
        sb.append("\n# FRAMES\n");
        synchronized (FRAME_LOCK) {
            sb.append(FRAMES);
        }
        return sb.toString();
    }

    private static String fmt(float value) {
        return String.format(Locale.US, "%.3f", value);
    }

    private static boolean writeFile(String path, String text) {
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(path, false);
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
            try {
                out.getFD().sync();
            } catch (Throwable ignored) {
            }
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
