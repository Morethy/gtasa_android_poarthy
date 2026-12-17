package mu.alma.gtasa.port;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import mu.alma.gtasa.port.ui.ActionRow;
import mu.alma.gtasa.port.ui.ChecklistRow;
import mu.alma.gtasa.port.ui.LauncherButton;
import mu.alma.gtasa.port.ui.LauncherDialog;
import mu.alma.gtasa.port.ui.LauncherToast;
import mu.alma.gtasa.port.ui.OptionRow;
import mu.alma.gtasa.port.ui.PathBoxView;
import mu.alma.gtasa.port.ui.SegmentedSelector;
import mu.alma.gtasa.port.ui.SliderView;
import mu.alma.gtasa.port.ui.TabBar;
import mu.alma.gtasa.port.ui.ToggleRow;
import mu.alma.gtasa.port.ui.Ui;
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
    private static final List<String> AUDIT_RESULTS = new ArrayList<String>();
    private static final List<String> AUDIT_SKIPS = new ArrayList<String>();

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
                        .append(" unknown=").append(m.getMetric(FrameMetrics.UNKNOWN_DELAY_DURATION))
                        .append(" input=").append(m.getMetric(FrameMetrics.INPUT_HANDLING_DURATION))
                        .append(" anim=").append(m.getMetric(FrameMetrics.ANIMATION_DURATION))
                        .append(" layout=").append(m.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION))
                        .append(" draw=").append(m.getMetric(FrameMetrics.DRAW_DURATION))
                        .append(" sync=").append(m.getMetric(FrameMetrics.SYNC_DURATION))
                        .append(" cmd=").append(m.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION))
                        .append(" swap=").append(m.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION))
                        .append(" gpu=").append(Build.VERSION.SDK_INT >= 31
                                ? m.getMetric(FrameMetrics.GPU_DURATION) : 0L)
                        .append(" vsync=").append(Build.VERSION.SDK_INT >= 26
                                ? m.getMetric(FrameMetrics.VSYNC_TIMESTAMP) : 0L)
                        .append(" intended=").append(Build.VERSION.SDK_INT >= 26
                                ? m.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP) : 0L)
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
        String dialogTitle = wrapper.perfTitle();
        activeDialog = wrapper;
        activeDialogImpl = d;
        dialogWindow = w;
        dialogDecor = decor;
        dialogRows = null;
        dialogScroll = null;
        dialogPanel = null;
        dialogGeometrySampling = "Resolution".equals(dialogTitle);
        if (dialogGeometrySampling) {
            List<OptionRow> rows = new ArrayList<OptionRow>();
            collect(decor, OptionRow.class, rows);
            if (rows.isEmpty()) {
                note("dialog.resolution rows=0");
            } else {
                dialogRows = rows;
                dialogScroll = findAncestorScroll(rows.get(0));
                dialogPanel = dialogScroll != null && dialogScroll.getParent() instanceof ViewGroup
                        ? (ViewGroup) dialogScroll.getParent() : null;
            }
        }
        CrashLog.i("PerfHarness", "dialog shown title=" + dialogTitle
                + " rows=" + (dialogRows != null ? dialogRows.size() : 0)
                + " scroll=" + (dialogScroll != null)
                + " panel=" + (dialogPanel != null));
        dialogFrameCount = 0;
        dialogFirstFrameNs = 0L;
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
        dialogGeometrySampling = false;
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

    private static boolean syntheticTap(final View root, final View target,
                                        final Runnable afterUp) {
        if (target == null) {
            if (afterUp != null)
                afterUp.run();
            return false;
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
        return downHandled;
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
                () -> mainHandler.postDelayed(PerfHarness::startFlingDown2, 100L));
    }

    private static void startFlingDown2() {
        if (!active || testPhase != 1)
            return;
        startFling("dialog_scroll_down_2", true,
                () -> mainHandler.postDelayed(PerfHarness::startFlingUp2, 100L));
    }

    private static void startFlingUp2() {
        if (!active || testPhase != 1)
            return;
        startFling("dialog_scroll_up_2", false,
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
            ButtonAudit.begin();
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
        mainHandler.postDelayed(ButtonAudit::begin, 500L);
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
        testPhase = 4;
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
        sb.append("\n# AUDIT\n");
        synchronized (AUDIT_RESULTS) {
            for (String line : AUDIT_RESULTS)
                sb.append(line).append('\n');
        }
        synchronized (AUDIT_SKIPS) {
            for (String line : AUDIT_SKIPS)
                sb.append("SKIP ").append(line).append('\n');
        }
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

    private interface AuditCondition {
        boolean ok();
    }

    private interface AuditFinder {
        View find();
    }

    private interface AuditText {
        String get();
    }

    private interface AuditBody {
        void run(AuditFlow flow);
    }

    private interface OptionCallback {
        void run(int index, String label);
    }

    private static final class AuditTask {
        final String name;
        final AuditBody body;

        AuditTask(String name, AuditBody body) {
            this.name = name;
            this.body = body;
        }
    }

    private static final class AuditFlow {
        final String name;
        final long startNs = System.nanoTime();
        final List<Runnable> cleanups = new ArrayList<Runnable>();
        boolean finished;

        final Runnable timeoutRunnable = new Runnable() {
            @Override
            public void run() {
                if (!finished && active && testPhase == 3)
                    fail("watchdog timeout " + ButtonAudit.TASK_TIMEOUT_MS + "ms");
            }
        };

        AuditFlow(String name) {
            this.name = name;
        }

        void addCleanup(Runnable cleanup) {
            if (cleanup != null)
                cleanups.add(cleanup);
        }

        void later(long delayMs, final Runnable action) {
            if (finished)
                return;
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (finished || !active || testPhase != 3)
                        return;
                    try {
                        action.run();
                    } catch (Throwable t) {
                        fail("exception=" + t);
                    }
                }
            }, delayMs);
        }

        void waitFor(final String failDetail, final long timeoutMs,
                     final AuditCondition condition, final Runnable onReady) {
            final long deadline = SystemClock.uptimeMillis() + timeoutMs;
            poll(failDetail, condition, onReady, deadline);
        }

        private void poll(final String failDetail, final AuditCondition condition,
                          final Runnable onReady, final long deadline) {
            if (finished || !active || testPhase != 3)
                return;
            boolean ready;
            try {
                ready = condition.ok();
            } catch (Throwable t) {
                fail(failDetail + " exception=" + t);
                return;
            }
            if (ready) {
                if (onReady != null) {
                    try {
                        onReady.run();
                    } catch (Throwable t) {
                        fail("callback exception=" + t);
                    }
                }
                return;
            }
            if (SystemClock.uptimeMillis() >= deadline) {
                fail(failDetail);
                return;
            }
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    poll(failDetail, condition, onReady, deadline);
                }
            }, ButtonAudit.POLL_MS);
        }

        void pass(String detail) {
            finish(true, detail);
        }

        void fail(String detail) {
            finish(false, detail);
        }

        private void finish(boolean ok, String detail) {
            if (finished || !active || testPhase != 3)
                return;
            finished = true;
            if (!ok) {
                try {
                    ButtonAudit.auditCleanup();
                } catch (Throwable ignored) {
                }
            }
            for (int i = 0; i < cleanups.size(); i++) {
                try {
                    cleanups.get(i).run();
                } catch (Throwable ignored) {
                }
            }
            cleanups.clear();
            try {
                ButtonAudit.auditCleanup();
            } catch (Throwable ignored) {
            }
            long elapsedMs = (System.nanoTime() - startNs) / 1000000L;
            String safeDetail = detail == null ? "" : detail;
            String line = (ok ? "PASS " : "FAIL ") + name
                    + (safeDetail.isEmpty() ? "" : " " + safeDetail)
                    + " elapsedMs=" + elapsedMs;
            synchronized (AUDIT_RESULTS) {
                AUDIT_RESULTS.add(line);
            }
            event("audit.result", line);
            CrashLog.i("PerfHarness", "audit " + line);
            if (!ok)
                note("AUDIT FAIL " + name + " " + safeDetail);
            uiSampling = false;
            endScenario();
            mainHandler.postDelayed(ButtonAudit::runNext, ButtonAudit.TASK_GAP_MS);
        }
    }

    private static final class ButtonAudit {
        private static final long TASK_TIMEOUT_MS = 9000L;
        private static final long TASK_GAP_MS = 120L;
        private static final long POLL_MS = 20L;
        private static final List<AuditTask> TASKS = new ArrayList<AuditTask>();
        private static int taskIndex;
        private static int cleanupRetries;
        private static boolean running;

        private static final class ClipSnapshot {
            boolean captured;
            boolean hadClip;
            ClipData clip;
        }

        private ButtonAudit() {
        }

        static void begin() {
            if (!active || running || testPhase == 3 || testPhase == 4)
                return;
            running = true;
            taskIndex = 0;
            cleanupRetries = 0;
            TASKS.clear();
            synchronized (AUDIT_RESULTS) {
                AUDIT_RESULTS.clear();
            }
            synchronized (AUDIT_SKIPS) {
                AUDIT_SKIPS.clear();
            }
            auditCleanup();
            buildTasks();
            testPhase = 3;
            uiSampling = false;
            event("audit.begin", "tasks=" + TASKS.size());
            CrashLog.i("PerfHarness", "audit begin tasks=" + TASKS.size());
            mainHandler.postDelayed(ButtonAudit::runNext, 120L);
        }

        private static void runNext() {
            if (!active || testPhase != 3 || !running)
                return;
            if (activeDialog != null || (activity != null && activity.perfLayoutEditor() != null)) {
                auditCleanup();
                if (++cleanupRetries > 15) {
                    String before = taskIndex < TASKS.size()
                            ? TASKS.get(taskIndex).name : "end";
                    String detail = "audit_cleanup stuck before=" + before
                            + " dialog=" + (activeDialog != null)
                            + " editor=" + (activity != null
                            && activity.perfLayoutEditor() != null);
                    synchronized (AUDIT_RESULTS) {
                        AUDIT_RESULTS.add("FAIL " + detail);
                    }
                    note("AUDIT FAIL " + detail);
                    event("audit.result", "FAIL " + detail);
                    cleanupRetries = 0;
                    running = false;
                    mainHandler.postDelayed(PerfHarness::finishTest, 150L);
                    return;
                }
                mainHandler.postDelayed(ButtonAudit::runNext, 80L);
                return;
            }
            cleanupRetries = 0;
            if (taskIndex >= TASKS.size()) {
                finishAudit();
                return;
            }
            AuditTask task = TASKS.get(taskIndex++);
            AuditFlow flow = new AuditFlow(task.name);
            beginScenario("audit_" + task.name);
            uiSampling = true;
            event("audit.task.start", task.name + " index=" + taskIndex + "/" + TASKS.size());
            CrashLog.i("PerfHarness", "audit task " + task.name + " " + taskIndex
                    + "/" + TASKS.size());
            mainHandler.postDelayed(flow.timeoutRunnable, TASK_TIMEOUT_MS);
            try {
                task.body.run(flow);
            } catch (Throwable t) {
                flow.fail("exception=" + t);
            }
        }

        private static void finishAudit() {
            if (!active || testPhase != 3)
                return;
            running = false;
            auditCleanup();
            int pass = 0;
            int fail = 0;
            synchronized (AUDIT_RESULTS) {
                for (String line : AUDIT_RESULTS) {
                    if (line.startsWith("PASS "))
                        pass++;
                    else if (line.startsWith("FAIL "))
                        fail++;
                }
            }
            int skip;
            synchronized (AUDIT_SKIPS) {
                skip = AUDIT_SKIPS.size();
            }
            String summary = "pass=" + pass + " fail=" + fail + " skip=" + skip
                    + " tasks=" + TASKS.size();
            event("audit.end", summary);
            CrashLog.i("PerfHarness", "audit end " + summary);
            note("AUDIT SUMMARY " + summary);
            mainHandler.postDelayed(PerfHarness::finishTest, 350L);
        }

        private static void auditCleanup() {
            if (activeDialog != null) {
                try {
                    activeDialog.dismiss();
                } catch (Throwable ignored) {
                }
                if (activeDialogImpl != null) {
                    try {
                        if (activeDialogImpl.isShowing())
                            activeDialogImpl.dismiss();
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (activity != null) {
                try {
                    if (activity.perfLayoutEditor() != null)
                        activity.perfDiscardLayoutEditor();
                } catch (Throwable ignored) {
                }
            }
        }

        private static void addTask(String name, AuditBody body) {
            TASKS.add(new AuditTask(name, body));
        }

        private static void appendSkip(String name, String reason) {
            synchronized (AUDIT_SKIPS) {
                AUDIT_SKIPS.add(name + " - " + reason);
            }
        }

        private static void buildTasks() {
            addTabTask(0, "FILES", "tab_to_files_setup");
            addTabTask(2, "DISPLAY", "tab_to_display");
            addResolutionTasks();
            addToggleTask("Fullscreen", "display_toggle_fullscreen");
            addToggleTask("FPS counter", "display_toggle_fps_counter");
            addTabTask(3, "GRAPHICS", "tab_to_graphics");
            addSegmentTasks();
            addTabTask(4, "AUDIO", "tab_to_audio");
            addToggleTask("Sound", "audio_toggle_sound");
            addTabTask(5, "TOUCH CONTROLS", "tab_to_touch");
            addToggleTask("On-screen controls", "touch_toggle_controls");
            addTouchSliderTask();
            addToggleTask("Invert camera left/right", "touch_toggle_invert_x");
            addToggleTask("Invert camera up/down", "touch_toggle_invert_y");
            addLayoutEditorTask();
            addTabTask(1, "SAVES & MUSIC", "tab_to_saves_music");
            addSavesMusicTasks();
            addTabTask(6, "COMMUNITY", "tab_to_community");
            addCopyLogTask();
            addTabTask(0, "FILES", "tab_to_files");
            addFilesTasks();
            addRapidTabStress();
            addRapidDialogStress();

            appendSkip("play_button", "starts the native game");
            appendSkip("join_discord", "launches external browser/Discord");
            appendSkip("saves_import", "launches external document picker");
            appendSkip("saves_export", "launches external document picker");
            appendSkip("music_add", "launches external document picker");
            appendSkip("files_storage_checklist", "launches system All files access settings");
            appendSkip("files_folder_picker_rows", "device directory contents vary; Up/Cancel covered");
            appendSkip("files_folder_picker_use_this_folder", "changes the selected game folder");
            appendSkip("files_folder_picker_new_folder", "nested modal dialog not tracked by PerfHarness");
            appendSkip("layout_props_apply_remove", "commits or mutates the touch layout");
            appendSkip("layout_props_controls", "sliders/toggle inside Props dialog are not committed");
        }

        private static View findView(View root, Class<?> type, String label) {
            if (root == null || root.getVisibility() != View.VISIBLE)
                return null;
            if ((type == null || type.isInstance(root)) && matchesLabel(root, label))
                return root;
            if (root instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) root;
                for (int i = group.getChildCount() - 1; i >= 0; i--) {
                    View found = findView(group.getChildAt(i), type, label);
                    if (found != null)
                        return found;
                }
            }
            return null;
        }

        private static boolean matchesLabel(View view, String label) {
            if (label == null)
                return true;
            CharSequence cd = view.getContentDescription();
            if (cd == null)
                return false;
            String text = cd.toString();
            return text.equals(label) || text.startsWith(label + ",");
        }

        private static ChecklistRow findChecklist(View root, String text) {
            List<ChecklistRow> rows = new ArrayList<ChecklistRow>();
            collect(root, ChecklistRow.class, rows);
            for (ChecklistRow row : rows) {
                if (row.getVisibility() != View.VISIBLE)
                    continue;
                CharSequence cd = row.getContentDescription();
                if (cd != null && cd.toString().contains(text))
                    return row;
            }
            return null;
        }

        private static String toastText() {
            if (activityDecor == null)
                return null;
            List<LauncherToast> toasts = new ArrayList<LauncherToast>();
            collect(activityDecor, LauncherToast.class, toasts);
            for (LauncherToast toast : toasts) {
                if (toast.getVisibility() == View.VISIBLE)
                    return toast.getText().toString();
            }
            return null;
        }

        private static ClipboardManager clipboard() {
            if (activity == null)
                return null;
            try {
                return (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            } catch (Throwable t) {
                return null;
            }
        }

        private static ClipSnapshot snapshotClipboard() {
            ClipSnapshot snapshot = new ClipSnapshot();
            ClipboardManager cm = clipboard();
            if (cm == null)
                return snapshot;
            try {
                snapshot.hadClip = cm.hasPrimaryClip();
                if (snapshot.hadClip)
                    snapshot.clip = cm.getPrimaryClip();
                snapshot.captured = true;
            } catch (Throwable t) {
                note("audit clipboard snapshot failed " + t);
            }
            return snapshot;
        }

        private static void restoreClipboard(ClipSnapshot snapshot) {
            if (snapshot == null || !snapshot.captured)
                return;
            ClipboardManager cm = clipboard();
            if (cm == null)
                return;
            try {
                if (snapshot.hadClip && snapshot.clip != null) {
                    cm.setPrimaryClip(snapshot.clip);
                } else if (Build.VERSION.SDK_INT >= 28) {
                    cm.clearPrimaryClip();
                } else {
                    cm.setPrimaryClip(ClipData.newPlainText("audit", ""));
                }
            } catch (Throwable t) {
                note("audit clipboard restore failed " + t);
            }
        }

        private static void primeClipboard(String value) {
            ClipboardManager cm = clipboard();
            if (cm == null)
                return;
            try {
                cm.setPrimaryClip(ClipData.newPlainText("audit", value));
            } catch (Throwable t) {
                note("audit clipboard prime failed " + t);
            }
        }

        private static String clipboardText() {
            ClipboardManager cm = clipboard();
            if (cm == null)
                return null;
            try {
                if (!cm.hasPrimaryClip())
                    return null;
                ClipData clip = cm.getPrimaryClip();
                if (clip == null || clip.getItemCount() <= 0)
                    return null;
                ClipData.Item item = clip.getItemAt(0);
                if (item == null)
                    return null;
                CharSequence text = item.coerceToText(activity);
                return text == null ? null : text.toString();
            } catch (Throwable t) {
                return null;
            }
        }

        private static void addTabTask(final int tab, final String label, final String name) {
            addTask(name, f -> {
                View tabView = findTabButton(activity.perfTabBar(), label);
                if (tabView == null) {
                    f.fail("missing tab button " + label);
                    return;
                }
                if (activity.perfCurrentTab() == tab) {
                    f.fail("already on tab " + label);
                    return;
                }
                final long startMs = System.nanoTime();
                if (!syntheticTap(activityDecor, tabView, () -> f.waitFor(
                        "tab did not activate " + label, 1800L,
                        () -> activity.perfCurrentTab() == tab
                                && activity.perfTabBar().perfSelectedIndex() == tab,
                        () -> f.later(470L, () -> {
                            long elapsedMs = (System.nanoTime() - startMs) / 1000000L;
                            f.pass("tab=" + tab + " label=" + label
                                    + " settledMs=" + elapsedMs);
                        })))) {
                    f.fail("tap down unhandled tab " + label);
                }
            });
        }

        private static void addToggleTask(final String label, final String name) {
            addTask(name, f -> {
                ToggleRow row = (ToggleRow) findView(activityDecor, ToggleRow.class, label);
                if (row == null) {
                    f.fail("missing ToggleRow " + label);
                    return;
                }
                if (!row.isEnabled()) {
                    f.fail("disabled ToggleRow " + label);
                    return;
                }
                final ToggleRow target = row;
                final boolean before = target.perfChecked();
                final long startMs = System.nanoTime();
                if (!syntheticTap(activityDecor, target, () -> f.waitFor(
                        "toggle did not change " + label, 650L,
                        () -> target.perfChecked() != before, () -> {
                            final boolean after = target.perfChecked();
                            final long changeMs = (System.nanoTime() - startMs) / 1000000L;
                            f.later(160L, () -> {
                                if (!syntheticTap(activityDecor, target, () -> f.waitFor(
                                        "toggle did not restore " + label, 750L,
                                        () -> target.perfChecked() == before, () -> f.later(140L,
                                        () -> f.pass("checked=" + before + "->" + after
                                                + "->" + before + " changeMs=" + changeMs))))) {
                                    f.fail("restore tap down unhandled " + label);
                                }
                            });
                        }))) {
                    f.fail("tap down unhandled ToggleRow " + label);
                }
            });
        }

        private static void addResolutionTasks() {
            addTask("display_resolution_close", f -> {
                final int before = activity.perfResolutionIndex();
                openResolutionDialog(f, () -> {
                    View close = findLauncherButton(dialogDecor, "Close");
                    if (close == null) {
                        f.fail("missing Resolution Close");
                        return;
                    }
                    if (!close.isEnabled()) {
                        f.fail("disabled Resolution Close");
                        return;
                    }
                    if (!syntheticTap(dialogDecor, close, () -> f.waitFor(
                            "Resolution dialog did not close", 1800L,
                            () -> activeDialog == null, () -> {
                                int after = activity.perfResolutionIndex();
                                if (after != before) {
                                    f.fail("Close changed resolution index=" + after
                                            + " before=" + before);
                                    return;
                                }
                                f.pass("index=" + before);
                            }))) {
                        f.fail("tap down unhandled Resolution Close");
                    }
                });
            });
            final int count = activity.perfResolutionCount();
            final int original = activity.perfResolutionIndex();
            if (count <= 0) {
                appendSkip("display_resolution_options", "no resolution choices reported");
                return;
            }
            for (int i = 0; i < count; i++)
                addResolutionOptionTask(i, count, original);
        }

        private static void openResolutionDialog(final AuditFlow f, final Runnable onOpen) {
            if (activeDialog != null) {
                f.fail("dialog already open title=" + activeDialog.perfTitle());
                return;
            }
            final ValueRow row = activity.perfResolutionRow();
            if (row == null) {
                f.fail("missing Resolution row");
                return;
            }
            if (!row.isEnabled()) {
                f.fail("disabled Resolution row");
                return;
            }
            if (!syntheticTap(activityDecor, row, () -> f.waitFor(
                    "Resolution dialog did not open", 2600L,
                    () -> activeDialog != null && dialogDecor != null
                            && dialogDecor.getWidth() > 0 && dialogFrameCount > 0,
                    () -> {
                        String title = activeDialog != null ? activeDialog.perfTitle() : null;
                        if (!"Resolution".equals(title)) {
                            f.fail("dialog title=" + title + " expected=Resolution");
                            return;
                        }
                        f.later(120L, onOpen);
                    }))) {
                f.fail("tap down unhandled Resolution row");
            }
        }

        private static void addResolutionOptionTask(final int index, final int count,
                                                    final int original) {
            addTask("display_resolution_option_" + index, f -> {
                f.addCleanup(() -> {
                    if (activity != null && activity.perfResolutionIndex() != original)
                        activity.perfRestoreResolutionIndex(original);
                });
                openResolutionDialog(f, () -> tapResolutionOption(f, index, count,
                        (chosen, label) -> {
                            if (chosen != index) {
                                f.fail("selected index=" + chosen + " expected=" + index);
                                return;
                            }
                            final String tested = "index=" + index + " label=" + label;
                            if (index == original) {
                                f.pass(tested + " (original)");
                                return;
                            }
                            f.later(100L, () -> openResolutionDialog(f, () ->
                                    tapResolutionOption(f, original, count, (restored, rlabel) -> {
                                        if (restored != original) {
                                            f.fail("restore selected=" + restored
                                                    + " expected=" + original);
                                            return;
                                        }
                                        f.pass(tested + " restored=" + original
                                                + " restoreLabel=" + rlabel);
                                    })));
                        }));
            });
        }

        private static void tapResolutionOption(final AuditFlow f, final int index,
                                                final int count, final OptionCallback callback) {
            if (activeDialog == null || dialogDecor == null) {
                f.fail("Resolution dialog not open for option " + index);
                return;
            }
            List<OptionRow> rows = new ArrayList<OptionRow>();
            collect(dialogDecor, OptionRow.class, rows);
            if (rows.size() != count) {
                f.fail("resolution rows=" + rows.size() + " expected=" + count);
                return;
            }
            int selected = -1;
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).perfSelected()) {
                    if (selected != -1) {
                        f.fail("multiple selected resolution rows");
                        return;
                    }
                    selected = i;
                }
            }
            if (selected != activity.perfResolutionIndex()) {
                f.fail("dialog selected=" + selected + " state="
                        + activity.perfResolutionIndex());
                return;
            }
            if (index < 0 || index >= rows.size()) {
                f.fail("resolution index out of range " + index);
                return;
            }
            final OptionRow row = rows.get(index);
            if (!row.isEnabled() || !row.isClickable()) {
                f.fail("resolution option not actionable index=" + index);
                return;
            }
            CharSequence cd = row.getContentDescription();
            final String label = cd == null ? "" : cd.toString();
            if (!syntheticTap(dialogDecor, row, () -> f.waitFor(
                    "resolution option did not close dialog index=" + index, 1800L,
                    () -> activeDialog == null, () -> {
                        int actual = activity.perfResolutionIndex();
                        if (actual != index) {
                            f.fail("selected index=" + actual + " expected=" + index
                                    + " label=" + label);
                            return;
                        }
                        callback.run(index, label);
                    }))) {
                f.fail("tap down unhandled resolution option " + label);
            }
        }

        private static void addSegmentTasks() {
            addSegmentTask(0, "LOW (DEFAULT)", "graphics_shadow_low_default");
            addSegmentTask(1, "OFF", "graphics_shadow_off");
            addSegmentTask(2, "HIGH", "graphics_shadow_high");
        }

        private static void addSegmentTask(final int index, final String label,
                                           final String name) {
            addTask(name, f -> {
                SegmentedSelector selector = (SegmentedSelector) findView(
                        activityDecor, SegmentedSelector.class, null);
                if (selector == null) {
                    f.fail("missing SegmentedSelector");
                    return;
                }
                if (index < 0 || index >= selector.getChildCount()) {
                    f.fail("missing segment index=" + index + " children="
                            + selector.getChildCount());
                    return;
                }
                final SegmentedSelector targetSelector = selector;
                final View option = targetSelector.getChildAt(index);
                CharSequence cd = option.getContentDescription();
                String actualLabel = cd == null ? "" : cd.toString();
                if (!label.equals(actualLabel)) {
                    f.fail("segment label=" + actualLabel + " expected=" + label);
                    return;
                }
                if (!option.isEnabled()) {
                    f.fail("segment disabled " + label);
                    return;
                }
                final int before = targetSelector.perfSelectedIndex();
                if (!syntheticTap(activityDecor, option, () -> f.waitFor(
                        "segment did not select " + label, 650L,
                        () -> targetSelector.perfSelectedIndex() == index, () -> {
                            if (before == index) {
                                f.pass("index=" + index + " label=" + label
                                        + " (already selected)");
                                return;
                            }
                            final View restore = targetSelector.getChildAt(before);
                            if (restore == null) {
                                f.fail("missing segment restore index=" + before);
                                return;
                            }
                            if (!syntheticTap(activityDecor, restore, () -> f.waitFor(
                                    "segment did not restore " + before, 750L,
                                    () -> targetSelector.perfSelectedIndex() == before,
                                    () -> f.later(110L, () -> f.pass(
                                            "index=" + before + "->" + index + "->" + before
                                                    + " label=" + label))))) {
                                f.fail("restore tap down unhandled segment " + label);
                            }
                        }))) {
                    f.fail("tap down unhandled segment " + label);
                }
            });
        }

        private static float sliderXFor(SliderView slider, int value) {
            float start = Ui.dp(16f) + Ui.dp(8f);
            float end = slider.getWidth() - Ui.dp(16f) - Ui.dp(8f);
            int min = slider.perfMin();
            int max = slider.perfMax();
            float fraction = max == min ? 0f : (value - min) / (float) (max - min);
            return start + (end - start) * fraction;
        }

        private static float sliderYFor(SliderView slider) {
            return Math.max(1f, slider.getHeight() - Ui.dp(2f));
        }

        private static void dragSlider(final AuditFlow f, final SliderView slider,
                                       final int targetValue, final Runnable after) {
            if (slider == null || !slider.isAttachedToWindow()) {
                f.fail("slider not attached");
                return;
            }
            final float startX = sliderXFor(slider, slider.perfValue());
            final float endX = sliderXFor(slider, targetValue);
            final float y = sliderYFor(slider);
            final long downMs = SystemClock.uptimeMillis();
            boolean down = dispatchMotion(slider, MotionEvent.ACTION_DOWN, downMs, downMs,
                    startX, y);
            event("slider.down", (down ? "handled " : "unhandled ")
                    + slider.perfValue() + " target=" + targetValue);
            if (!down) {
                f.fail("slider ACTION_DOWN not handled");
                return;
            }
            f.later(50L, () -> {
                boolean move = dispatchMotion(slider, MotionEvent.ACTION_MOVE, downMs,
                        SystemClock.uptimeMillis(), endX, y);
                if (!move) {
                    f.fail("slider ACTION_MOVE not handled");
                    return;
                }
                f.later(60L, () -> {
                    boolean up = dispatchMotion(slider, MotionEvent.ACTION_UP, downMs,
                            SystemClock.uptimeMillis(), endX, y);
                    event("slider.up", (up ? "handled " : "unhandled ")
                            + slider.perfValue() + " target=" + targetValue);
                    if (!up) {
                        f.fail("slider ACTION_UP not handled");
                        return;
                    }
                    if (after != null)
                        after.run();
                });
            });
        }

        private static void setSliderValueSync(SliderView slider, int value) {
            if (slider == null || !slider.isAttachedToWindow())
                return;
            float x = sliderXFor(slider, value);
            float y = sliderYFor(slider);
            long now = SystemClock.uptimeMillis();
            dispatchMotion(slider, MotionEvent.ACTION_DOWN, now, now, x, y);
            dispatchMotion(slider, MotionEvent.ACTION_MOVE, now, now + 1, x, y);
            dispatchMotion(slider, MotionEvent.ACTION_UP, now, now + 2, x, y);
        }

        private static void addTouchSliderTask() {
            addTask("touch_sensitivity_slider", f -> {
                final SliderView slider = (SliderView) findView(
                        activityDecor, SliderView.class, "Screen touch sensitivity");
                if (slider == null) {
                    f.fail("missing Screen touch sensitivity slider");
                    return;
                }
                if (!slider.isEnabled()) {
                    f.fail("sensitivity slider disabled");
                    return;
                }
                final int before = slider.perfValue();
                final int min = slider.perfMin();
                final int max = slider.perfMax();
                final int step = Math.max(1, slider.perfStep());
                int desired = before - step * 10;
                if (desired < min)
                    desired = before + step * 10;
                if (desired > max)
                    desired = max;
                if (desired == before) {
                    f.pass("single value=" + before + " range=" + min + ".." + max);
                    return;
                }
                final int targetValue = desired;
                f.addCleanup(() -> {
                    if (slider.perfValue() != before)
                        setSliderValueSync(slider, before);
                });
                dragSlider(f, slider, targetValue, () -> f.waitFor(
                        "slider did not reach " + targetValue, 700L,
                        () -> slider.perfValue() == targetValue, () -> f.later(100L, () ->
                                dragSlider(f, slider, before, () -> f.waitFor(
                                        "slider did not restore " + before, 700L,
                                        () -> slider.perfValue() == before, () -> f.later(100L,
                                        () -> f.pass("value=" + before + "->" + targetValue
                                                + "->" + before + " range=" + min + ".." + max
                                                + " step=" + step)))))));
            });
        }

        private static void addLayoutEditorTask() {
            addTask("touch_layout_editor_flow", f -> {
                f.addCleanup(() -> {
                    if (activity != null && activity.perfLayoutEditor() != null)
                        activity.perfDiscardLayoutEditor();
                });
                final View edit = findView(activityDecor, LauncherButton.class, "Edit Layout");
                if (edit == null) {
                    f.fail("missing Edit Layout button");
                    return;
                }
                if (!edit.isEnabled()) {
                    f.fail("Edit Layout button disabled");
                    return;
                }
                if (!syntheticTap(activityDecor, edit, () -> f.waitFor(
                        "layout editor did not open", 1600L,
                        () -> activity.perfLayoutEditor() != null,
                        () -> f.later(170L, () -> layoutEditorBegin(f))))) {
                    f.fail("tap down unhandled Edit Layout");
                }
            });
        }

        private static void layoutEditorBegin(final AuditFlow f) {
            TouchLayoutEditorView editor = activity.perfLayoutEditor();
            if (editor == null) {
                f.fail("layout editor vanished");
                return;
            }
            final int originalCount = editor.layout().items().size();
            boolean missing = false;
            for (String id : TouchLayoutEditorView.ALL_IDS) {
                if (editor.layout().find(id) == null) {
                    missing = true;
                    break;
                }
            }
            if (!missing) {
                appendSkip("layout_editor_add_props_undo_redo",
                        "persisted layout already has every optional control");
                layoutEditorSave(f, originalCount, "all controls present");
                return;
            }
            openAddDialog(f, originalCount, true);
        }

        private static void openAddDialog(final AuditFlow f, final int originalCount,
                                          final boolean testCancel) {
            View add = findView(activityDecor, LauncherButton.class, "+ Add");
            if (add == null) {
                f.fail("missing + Add button");
                return;
            }
            if (!add.isEnabled()) {
                f.fail("+ Add button disabled");
                return;
            }
            if (!syntheticTap(activityDecor, add, () -> f.waitFor(
                    "Add control dialog did not open", 2000L,
                    () -> activeDialog != null && dialogDecor != null
                            && dialogDecor.getWidth() > 0 && dialogFrameCount > 0,
                    () -> {
                        String title = activeDialog != null ? activeDialog.perfTitle() : null;
                        if (!"Add control".equals(title)) {
                            f.fail("Add dialog title=" + title);
                            return;
                        }
                        f.later(120L, () -> {
                            if (testCancel)
                                layoutEditorAddCancel(f, originalCount);
                            else
                                layoutEditorAddChoose(f, originalCount);
                        });
                    }))) {
                f.fail("tap down unhandled + Add");
            }
        }

        private static void layoutEditorAddCancel(final AuditFlow f, final int originalCount) {
            View cancel = findLauncherButton(dialogDecor, "Cancel");
            if (cancel == null) {
                f.fail("missing Add control Cancel");
                return;
            }
            if (!syntheticTap(dialogDecor, cancel, () -> f.waitFor(
                    "Add control Cancel did not close dialog", 1600L,
                    () -> activeDialog == null, () -> {
                        TouchLayoutEditorView editor = activity.perfLayoutEditor();
                        if (editor == null) {
                            f.fail("editor vanished after Add Cancel");
                            return;
                        }
                        if (editor.layout().items().size() != originalCount) {
                            f.fail("Add Cancel changed item count="
                                    + editor.layout().items().size());
                            return;
                        }
                        openAddDialog(f, originalCount, false);
                    }))) {
                f.fail("tap down unhandled Add control Cancel");
            }
        }

        private static void layoutEditorAddChoose(final AuditFlow f, final int originalCount) {
            List<OptionRow> rows = new ArrayList<OptionRow>();
            collect(dialogDecor, OptionRow.class, rows);
            OptionRow option = null;
            for (OptionRow row : rows) {
                if (row.isClickable() && row.isEnabled()) {
                    option = row;
                    break;
                }
            }
            if (option == null) {
                f.fail("Add control dialog has no selectable options");
                return;
            }
            final OptionRow target = option;
            CharSequence cd = target.getContentDescription();
            final String optionLabel = cd == null ? "" : cd.toString();
            if (!syntheticTap(dialogDecor, target, () -> f.waitFor(
                    "Add option did not close dialog", 1800L,
                    () -> activeDialog == null, () -> f.waitFor(
                    "control was not added", 800L,
                    () -> {
                        TouchLayoutEditorView editor = activity.perfLayoutEditor();
                        return editor != null
                                && editor.layout().items().size() == originalCount + 1
                                && editor.hasSelection()
                                && editor.selectedItem() != null;
                    },
                    () -> layoutEditorProps(f, originalCount, optionLabel))))) {
                f.fail("tap down unhandled Add option " + optionLabel);
            }
        }

        private static void layoutEditorProps(final AuditFlow f, final int originalCount,
                                              final String optionLabel) {
            TouchLayoutEditorView editor = activity.perfLayoutEditor();
            if (editor == null) {
                f.fail("editor vanished before Props");
                return;
            }
            TouchLayout.Item selected = editor.selectedItem();
            if (selected == null) {
                f.fail("no selected control before Props");
                return;
            }
            final String selectedLabel = selected.label;
            View props = findView(activityDecor, LauncherButton.class, "Props");
            if (props == null) {
                f.fail("missing Props button");
                return;
            }
            if (!props.isEnabled()) {
                f.fail("Props button disabled after Add");
                return;
            }
            if (!syntheticTap(activityDecor, props, () -> f.waitFor(
                    "Props dialog did not open", 2000L,
                    () -> activeDialog != null && dialogDecor != null
                            && dialogDecor.getWidth() > 0 && dialogFrameCount > 0,
                    () -> {
                        String title = activeDialog != null ? activeDialog.perfTitle() : null;
                        if (!selectedLabel.equals(title)) {
                            f.fail("Props title=" + title + " expected=" + selectedLabel);
                            return;
                        }
                        List<SliderView> sliders = new ArrayList<SliderView>();
                        collect(dialogDecor, SliderView.class, sliders);
                        List<ToggleRow> toggles = new ArrayList<ToggleRow>();
                        collect(dialogDecor, ToggleRow.class, toggles);
                        if (sliders.size() < 2 || toggles.isEmpty()) {
                            f.fail("Props controls missing sliders=" + sliders.size()
                                    + " toggles=" + toggles.size());
                            return;
                        }
                        f.later(100L, () -> {
                            View cancel = findLauncherButton(dialogDecor, "Cancel");
                            if (cancel == null) {
                                f.fail("missing Props Cancel");
                                return;
                            }
                            if (!syntheticTap(dialogDecor, cancel, () -> f.waitFor(
                                    "Props Cancel did not close dialog", 1600L,
                                    () -> activeDialog == null, () -> layoutEditorUndoRedo(f,
                                    originalCount, optionLabel, selectedLabel,
                                    sliders.size(), toggles.size())))) {
                                f.fail("tap down unhandled Props Cancel");
                            }
                        });
                    }))) {
                f.fail("tap down unhandled Props");
            }
        }

        private static void layoutEditorUndoRedo(final AuditFlow f, final int originalCount,
                                                 final String optionLabel,
                                                 final String selectedLabel,
                                                 final int propSliders,
                                                 final int propToggles) {
            TouchLayoutEditorView editor = activity.perfLayoutEditor();
            if (editor == null) {
                f.fail("editor vanished before Undo");
                return;
            }
            final View undo = findView(activityDecor, LauncherButton.class, "Undo");
            if (undo == null || !undo.isEnabled()) {
                f.fail("Undo missing or disabled after Add");
                return;
            }
            if (!syntheticTap(activityDecor, undo, () -> f.waitFor(
                    "Undo did not revert Add", 900L,
                    () -> {
                        TouchLayoutEditorView ed = activity.perfLayoutEditor();
                        return ed != null && ed.layout().items().size() == originalCount
                                && ed.selectedItem() == null && !ed.canUndo();
                    }, () -> {
                        final View redo = findView(activityDecor, LauncherButton.class, "Redo");
                        if (redo == null || !redo.isEnabled()) {
                            f.fail("Redo missing or disabled after Undo");
                            return;
                        }
                        if (!syntheticTap(activityDecor, redo, () -> f.waitFor(
                                "Redo did not restore Add", 900L,
                                () -> {
                                    TouchLayoutEditorView ed = activity.perfLayoutEditor();
                                    return ed != null
                                            && ed.layout().items().size() == originalCount + 1
                                            && ed.selectedItem() == null && !ed.canRedo();
                                }, () -> {
                                    final View undo2 = findView(activityDecor,
                                            LauncherButton.class, "Undo");
                                    if (undo2 == null || !undo2.isEnabled()) {
                                        f.fail("Undo missing or disabled after Redo");
                                        return;
                                    }
                                    if (!syntheticTap(activityDecor, undo2, () -> f.waitFor(
                                            "second Undo did not restore original", 900L,
                                            () -> {
                                                TouchLayoutEditorView ed =
                                                        activity.perfLayoutEditor();
                                                return ed != null
                                                        && ed.layout().items().size()
                                                        == originalCount
                                                        && ed.selectedItem() == null
                                                        && !ed.canUndo();
                                            }, () -> layoutEditorSave(f, originalCount,
                                            "added=" + optionLabel + " selectedLabel="
                                                    + selectedLabel + " propsControls="
                                                    + propSliders + "sliders/"
                                                    + propToggles + "toggles"
                                                    + " addCancel=ok undoRedo=2/1/2")))) {
                                        f.fail("tap down unhandled second Undo");
                                    }
                                }))) {
                            f.fail("tap down unhandled Redo");
                        }
                    }))) {
                f.fail("tap down unhandled Undo");
            }
        }

        private static void layoutEditorSave(final AuditFlow f, final int originalCount,
                                             final String detail) {
            View save = findView(activityDecor, LauncherButton.class, "Save");
            if (save == null) {
                f.fail("missing Save button");
                return;
            }
            if (!save.isEnabled()) {
                f.fail("Save button disabled");
                return;
            }
            if (!syntheticTap(activityDecor, save, () -> f.waitFor(
                    "editor did not close after Save", 1700L,
                    () -> activity.perfLayoutEditor() == null
                            && "Touch layout saved".equals(toastText()),
                    () -> f.later(130L, () -> f.pass("originalCount=" + originalCount
                            + " " + detail))))) {
                f.fail("tap down unhandled Save");
            }
        }

        private static void addSavesMusicTasks() {
            final AuditFinder saveFolder = () ->
                    findView(activityDecor, ActionRow.class, "Save folder");
            final AuditFinder musicFolder = () ->
                    findView(activityDecor, ActionRow.class, "Music folder");
            addDialogCloseTask("saves_dialog_close", saveFolder, "Save files", "Close");
            addCopyPathTask("saves_dialog_copy_path", saveFolder, "Save files",
                    () -> activity.perfSaveFolderPath(), "Copy path",
                    "Save folder path copied");
            addDialogCloseTask("music_dialog_close", musicFolder, "User tracks", "Close");
            addCopyPathTask("music_dialog_copy_path", musicFolder, "User tracks",
                    () -> activity.perfMusicFolderPath(), "Copy path",
                    "Music folder path copied");
        }

        private static void openDialogTrigger(final AuditFlow f, final View trigger,
                                              final String expectedTitle,
                                              final Runnable onOpen) {
            if (activeDialog != null) {
                f.fail("dialog already open title=" + activeDialog.perfTitle());
                return;
            }
            if (trigger == null) {
                f.fail("missing trigger for " + expectedTitle);
                return;
            }
            if (!trigger.isEnabled()) {
                f.fail("disabled trigger for " + expectedTitle);
                return;
            }
            if (!syntheticTap(activityDecor, trigger, () -> f.waitFor(
                    "dialog did not open title=" + expectedTitle, 2600L,
                    () -> activeDialog != null && dialogDecor != null
                            && dialogDecor.getWidth() > 0 && dialogFrameCount > 0,
                    () -> {
                        String title = activeDialog != null ? activeDialog.perfTitle() : null;
                        if (!expectedTitle.equals(title)) {
                            f.fail("dialog title=" + title + " expected=" + expectedTitle);
                            return;
                        }
                        f.later(120L, onOpen);
                    }))) {
                f.fail("tap down unhandled trigger for " + expectedTitle);
            }
        }

        private static void addDialogCloseTask(final String name, final AuditFinder triggerFinder,
                                               final String expectedTitle,
                                               final String actionLabel) {
            addTask(name, f -> openDialogTrigger(f, triggerFinder.find(), expectedTitle, () -> {
                final View action = findLauncherButton(dialogDecor, actionLabel);
                if (action == null) {
                    f.fail("missing dialog action " + actionLabel);
                    return;
                }
                if (!action.isEnabled()) {
                    f.fail("disabled dialog action " + actionLabel);
                    return;
                }
                if (!syntheticTap(dialogDecor, action, () -> f.waitFor(
                        "dialog did not close via " + actionLabel, 1800L,
                        () -> activeDialog == null, () -> f.pass("dialog=" + expectedTitle
                                + " action=" + actionLabel)))) {
                    f.fail("tap down unhandled dialog action " + actionLabel);
                }
            }));
        }

        private static void addCopyPathTask(final String name, final AuditFinder triggerFinder,
                                            final String expectedTitle, final AuditText expectedPath,
                                            final String actionLabel, final String expectedToast) {
            addTask(name, f -> openDialogTrigger(f, triggerFinder.find(), expectedTitle, () -> {
                final ClipSnapshot snapshot = snapshotClipboard();
                f.addCleanup(() -> restoreClipboard(snapshot));
                primeClipboard("poarthy_audit_not_copied");
                final View action = findLauncherButton(dialogDecor, actionLabel);
                if (action == null) {
                    f.fail("missing dialog action " + actionLabel);
                    return;
                }
                if (!action.isEnabled()) {
                    f.fail("disabled dialog action " + actionLabel);
                    return;
                }
                if (!syntheticTap(dialogDecor, action, () -> f.waitFor(
                        "dialog did not close via " + actionLabel, 1800L,
                        () -> activeDialog == null, () -> {
                            final String want = expectedPath.get();
                            f.waitFor("clipboard did not receive expected path", 1000L,
                                    () -> want != null && want.equals(clipboardText()),
                                    () -> f.waitFor("copy path toast missing", 600L,
                                            () -> expectedToast.equals(toastText()),
                                            () -> f.pass("path=" + want + " toast="
                                                    + expectedToast)));
                        }))) {
                    f.fail("tap down unhandled dialog action " + actionLabel);
                }
            }));
        }

        private static String expectedCopiedLog(File file) {
            if (file == null)
                return null;
            StringBuilder out = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                char[] buffer = new char[8192];
                int n;
                while ((n = reader.read(buffer)) > 0)
                    out.append(buffer, 0, n);
            } catch (Throwable t) {
                return null;
            }
            if (out.length() > 200000)
                out.delete(0, out.length() - 200000);
            return out.toString();
        }

        private static void addCopyLogTask() {
            addTask("community_copy_log", f -> {
                final View row = findView(activityDecor, ActionRow.class,
                        "Copy log (port.log)");
                if (row == null) {
                    f.fail("missing Copy log row");
                    return;
                }
                if (!row.isEnabled()) {
                    f.fail("Copy log row disabled");
                    return;
                }
                final ClipSnapshot snapshot = snapshotClipboard();
                f.addCleanup(() -> restoreClipboard(snapshot));
                primeClipboard("poarthy_audit_not_copied");
                final File log = activity.perfLogFile();
                final boolean hasLog = log != null && log.isFile() && log.length() > 0;
                final String expected = hasLog ? expectedCopiedLog(log) : null;
                if (hasLog && expected == null) {
                    f.fail("could not read log " + log.getAbsolutePath()
                            + " for audit verification");
                    return;
                }
                if (!syntheticTap(activityDecor, row, () -> {
                    if (hasLog) {
                        f.waitFor("Log copied toast missing", 800L,
                                () -> {
                                    String toast = toastText();
                                    return toast != null && toast.startsWith("Log copied (");
                                }, () -> f.waitFor("clipboard log mismatch", 1000L,
                                () -> expected != null && expected.equals(clipboardText()),
                                () -> f.pass("chars=" + expected.length()
                                        + " source=" + log.getAbsolutePath())));
                    } else {
                        f.waitFor("No log toast missing", 800L,
                                () -> {
                                    String toast = toastText();
                                    return toast != null && toast.startsWith("No log yet.");
                                }, () -> f.pass("noLogPath="
                                + (log != null ? log.getAbsolutePath() : "null")));
                    }
                })) {
                    f.fail("tap down unhandled Copy log");
                }
            });
        }

        private static void addFilesTasks() {
            final AuditFinder pathBox = () ->
                    findView(activityDecor, PathBoxView.class, null);
            final AuditFinder chooseFolder = () ->
                    findView(activityDecor, ActionRow.class, "Choose folder");
            addDialogCloseTask("files_path_dialog_cancel", pathBox, "Game folder", "Cancel");
            addDialogCloseTask("files_path_dialog_save", pathBox, "Game folder", "Save");
            addDialogCloseTask("files_folder_picker_cancel", chooseFolder,
                    "Choose the game folder", "Cancel");
            addFolderPickerUpTask();
            addFindAutomaticallyTask();
            addSimpleFileActionTask("files_recheck", "Recheck files");
            addFilesChecklistTask();
        }

        private static void addRapidTabStress() {
            addTask("stress_rapid_tabs", f -> {
                final int[] targets = {2, 3, 4, 5, 6, 1, 0, 2, 4, 6, 2};
                final int[] index = {0};
                final Runnable[] step = new Runnable[1];
                step[0] = () -> {
                    if (index[0] >= targets.length) {
                        f.later(350L, () -> {
                            int last = targets[targets.length - 1];
                            int current = activity.perfCurrentTab();
                            int selected = activity.perfTabBar().perfSelectedIndex();
                            int left = activity.perfLeftHost().getChildCount();
                            int right = activity.perfRightHost().getChildCount();
                            String detail = "taps=" + targets.length + " tab=" + current
                                    + " selected=" + selected + " left=" + left
                                    + " right=" + right;
                            if (current != last || selected != last || left != 1 || right != 1)
                                f.fail(detail);
                            else
                                f.pass(detail);
                        });
                        return;
                    }
                    int target = targets[index[0]++];
                    View tabView = findTabButton(activity.perfTabBar(),
                            TAB_LABELS[target]);
                    if (tabView == null) {
                        f.fail("missing rapid tab " + TAB_LABELS[target]);
                        return;
                    }
                    if (!syntheticTap(activityDecor, tabView,
                            () -> mainHandler.postDelayed(step[0], 30L))) {
                        f.fail("tap down unhandled rapid tab " + TAB_LABELS[target]);
                    }
                };
                step[0].run();
            });
        }

        private static void addRapidDialogStress() {
            addTask("stress_rapid_dialog", f -> {
                if (activity.perfCurrentTab() != 2) {
                    f.fail("not on DISPLAY tab before rapid dialog stress");
                    return;
                }
                final int cycles = 5;
                final int[] done = {0};
                final Runnable[] next = new Runnable[1];
                next[0] = () -> {
                    if (done[0] >= cycles) {
                        f.later(120L, () -> {
                            ValueRow row = activity.perfResolutionRow();
                            boolean ok = activeDialog == null && row != null
                                    && row.perfStateMask() == 0 && !row.isPressed()
                                    && !row.isFocused();
                            String detail = "cycles=" + cycles + " dialog="
                                    + (activeDialog != null) + " row="
                                    + (row == null ? -1 : row.perfStateMask());
                            if (!ok)
                                f.fail(detail);
                            else
                                f.pass(detail);
                        });
                        return;
                    }
                    final ValueRow row = activity.perfResolutionRow();
                    if (row == null) {
                        f.fail("missing Resolution row in rapid dialog stress");
                        return;
                    }
                    if (!syntheticTap(activityDecor, row, () -> f.waitFor(
                            "rapid dialog open " + done[0], 1200L,
                            () -> activeDialog != null, () -> f.later(40L, () -> {
                                if (activeDialog == null || dialogDecor == null) {
                                    f.fail("dialog vanished before rapid close " + done[0]);
                                    return;
                                }
                                View close = findLauncherButton(dialogDecor, "Close");
                                if (close == null) {
                                    f.fail("missing Close in rapid dialog " + done[0]);
                                    return;
                                }
                                if (!syntheticTap(dialogDecor, close, () -> f.waitFor(
                                        "rapid dialog close " + done[0], 1200L,
                                        () -> activeDialog == null, () -> {
                                            done[0]++;
                                            f.later(60L, next[0]);
                                        }))) {
                                    f.fail("rapid close tap down unhandled " + done[0]);
                                }
                            })))) {
                        f.fail("rapid open tap down unhandled " + done[0]);
                    }
                };
                next[0].run();
            });
        }

        private static void addFolderPickerUpTask() {
            addTask("files_folder_picker_up_cancel", f -> {
                final View trigger = findView(activityDecor, ActionRow.class, "Choose folder");
                openDialogTrigger(f, trigger, "Choose the game folder", () -> {
                    final PathBoxView path = (PathBoxView) findView(dialogDecor,
                            PathBoxView.class, null);
                    final View up = findLauncherButton(dialogDecor, "Up");
                    if (path == null || up == null) {
                        f.fail("folder picker missing pathView=" + (path != null)
                                + " up=" + (up != null));
                        return;
                    }
                    final String before = String.valueOf(path.getContentDescription());
                    if (!up.isEnabled()) {
                        cancelFolderPicker(f, "Up disabled at root; path=" + before);
                        return;
                    }
                    if (!syntheticTap(dialogDecor, up, () -> f.waitFor(
                            "Up did not change folder", 1200L,
                            () -> {
                                CharSequence cd = path.getContentDescription();
                                return cd != null && !before.contentEquals(cd);
                            }, () -> {
                                String after = String.valueOf(path.getContentDescription());
                                f.later(100L, () -> cancelFolderPicker(f,
                                        "pathChanged=" + before + " -> " + after));
                            }))) {
                        f.fail("tap down unhandled Up");
                    }
                });
            });
        }

        private static void cancelFolderPicker(final AuditFlow f, final String detail) {
            View cancel = findLauncherButton(dialogDecor, "Cancel");
            if (cancel == null) {
                f.fail("missing folder picker Cancel");
                return;
            }
            if (!cancel.isEnabled()) {
                f.fail("folder picker Cancel disabled");
                return;
            }
            if (!syntheticTap(dialogDecor, cancel, () -> f.waitFor(
                    "folder picker did not close", 1700L,
                    () -> activeDialog == null, () -> f.pass(detail + " Cancel=closed")))) {
                f.fail("tap down unhandled folder picker Cancel");
            }
        }

        private static void addFindAutomaticallyTask() {
            addTask("files_find_automatically", f -> {
                final View row = findView(activityDecor, ActionRow.class,
                        "Find automatically");
                if (row == null) {
                    f.fail("missing Find automatically row");
                    return;
                }
                if (!row.isEnabled()) {
                    f.fail("Find automatically row disabled");
                    return;
                }
                final String pathBefore = activity.perfGameFolderPath();
                final boolean filesBefore = activity.perfFilesReady();
                f.addCleanup(() -> {
                    if (activity != null
                            && !pathBefore.equals(activity.perfGameFolderPath()))
                        activity.perfRestoreGameFolderPath(pathBefore);
                });
                if (!syntheticTap(activityDecor, row, () -> {
                    if (filesBefore) {
                        f.later(160L, () -> {
                            if (activeDialog != null) {
                                f.fail("Find automatically opened a dialog");
                                return;
                            }
                            if (!pathBefore.equals(activity.perfGameFolderPath())) {
                                f.fail("Find automatically changed path while ready");
                                return;
                            }
                            f.pass("already ready path=" + pathBefore);
                        });
                        return;
                    }
                    f.waitFor("Find automatically gave no result toast", 1400L,
                            () -> {
                                String toast = toastText();
                                return toast != null
                                        && (toast.startsWith("Found the game files in ")
                                        || toast.startsWith("No game folder found."));
                            }, () -> {
                                String toast = String.valueOf(toastText());
                                String pathAfter = activity.perfGameFolderPath();
                                boolean filesAfter = activity.perfFilesReady();
                                boolean pathChanged = !pathBefore.equals(pathAfter);
                                if (activeDialog != null) {
                                    f.fail("Find automatically opened a dialog");
                                    return;
                                }
                                if (toast.startsWith("Found the game files in ")) {
                                    if (!filesAfter) {
                                        f.fail("found toast but files not ready path="
                                                + pathAfter);
                                        return;
                                    }
                                    if (!pathChanged) {
                                        f.fail("found toast but path unchanged");
                                        return;
                                    }
                                } else {
                                    if (filesAfter) {
                                        f.fail("no-folder toast but files ready path="
                                                + pathAfter);
                                        return;
                                    }
                                    if (pathChanged) {
                                        f.fail("no-folder toast changed path to " + pathAfter);
                                        return;
                                    }
                                }
                                f.pass("files=" + filesBefore + "->" + filesAfter
                                        + " pathChanged=" + pathChanged + " toast=" + toast);
                            });
                })) {
                    f.fail("tap down unhandled Find automatically");
                }
            });
        }

        private static void addSimpleFileActionTask(final String name, final String label) {
            addTask(name, f -> {
                final View row = findView(activityDecor, ActionRow.class, label);
                if (row == null) {
                    f.fail("missing ActionRow " + label);
                    return;
                }
                if (!row.isEnabled()) {
                    f.fail("disabled ActionRow " + label);
                    return;
                }
                final int tabBefore = activity.perfCurrentTab();
                final boolean filesBefore = activity.perfFilesReady();
                final boolean accessBefore = activity.perfAccessGranted();
                if (!syntheticTap(activityDecor, row, () -> f.later(300L, () -> {
                    if (activeDialog != null) {
                        f.fail("unexpected dialog " + activeDialog.perfTitle());
                        return;
                    }
                    if (activity.perfCurrentTab() != tabBefore) {
                        f.fail("tab changed " + tabBefore + "->" + activity.perfCurrentTab());
                        return;
                    }
                    f.pass("label=" + label + " files=" + filesBefore + "->"
                            + activity.perfFilesReady() + " access=" + accessBefore + "->"
                            + activity.perfAccessGranted());
                }))) {
                    f.fail("tap down unhandled " + label);
                }
            });
        }

        private static void addFilesChecklistTask() {
            addTask("files_checklist_game_files", f -> {
                final ChecklistRow row = findChecklist(activityDecor, "Game files");
                if (row == null) {
                    f.fail("missing Game files checklist row");
                    return;
                }
                if (!row.isClickable()) {
                    f.pass("state=ready actionable=false description="
                            + String.valueOf(row.getContentDescription()));
                    return;
                }
                if (!row.isEnabled()) {
                    f.fail("Game files checklist clickable but disabled");
                    return;
                }
                final String before = String.valueOf(row.getContentDescription());
                if (!syntheticTap(activityDecor, row, () -> f.waitFor(
                        "Game files checklist did not open picker", 1900L,
                        () -> activeDialog != null && dialogDecor != null
                                && dialogDecor.getWidth() > 0 && dialogFrameCount > 0,
                        () -> {
                            String title = activeDialog != null
                                    ? activeDialog.perfTitle() : null;
                            if (!"Choose the game folder".equals(title)) {
                                f.fail("checklist dialog title=" + title);
                                return;
                            }
                            f.later(110L, () -> cancelFolderPicker(f,
                                    "checklistOpenedPicker=true before=" + before));
                        }))) {
                    f.fail("tap down unhandled Game files checklist");
                }
            });
        }
    }

}
