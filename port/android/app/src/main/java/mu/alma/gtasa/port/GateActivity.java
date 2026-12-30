package mu.alma.gtasa.port;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import mu.alma.gtasa.port.ui.ActionRow;
import mu.alma.gtasa.port.ui.BackdropFrameLayout;
import mu.alma.gtasa.port.ui.BottomNavBar;
import mu.alma.gtasa.port.ui.ChecklistRow;
import mu.alma.gtasa.port.ui.CommunityServerView;
import mu.alma.gtasa.port.ui.FolderChip;
import mu.alma.gtasa.port.ui.Icons;
import mu.alma.gtasa.port.ui.InfoRow;
import mu.alma.gtasa.port.ui.LauncherButton;
import mu.alma.gtasa.port.ui.LauncherSceneView;
import mu.alma.gtasa.port.ui.LauncherDialog;
import mu.alma.gtasa.port.ui.LauncherEditText;
import mu.alma.gtasa.port.ui.LauncherToast;
import mu.alma.gtasa.port.ui.MainFilesView;
import mu.alma.gtasa.port.ui.MenuRow;
import mu.alma.gtasa.port.ui.OptionRow;
import mu.alma.gtasa.port.ui.PathBoxView;
import mu.alma.gtasa.port.ui.PlayButton;
import mu.alma.gtasa.port.ui.SegmentedSelector;
import mu.alma.gtasa.port.ui.SliderView;
import mu.alma.gtasa.port.ui.SnowfallView;
import mu.alma.gtasa.port.ui.ToggleRow;
import mu.alma.gtasa.port.ui.TopNavBar;
import mu.alma.gtasa.port.ui.Ui;
import mu.alma.gtasa.port.ui.ValueRow;

/**
 * The launcher. It checks the player's own game files and storage access, and
 * offers the settings the game cannot show before it starts: the game folder,
 * the resolution, fullscreen, the graphics driver and the on-screen controls.
 * PLAY writes those settings to launcher.conf and starts GameActivity.
 */
public class GateActivity extends Activity {

    private static final int REQUEST_STORAGE = 1;
    private static final int REQUEST_IMPORT_SAVES = 2;
    private static final int REQUEST_ADD_MUSIC = 3;
    private static final String DISCORD_INVITE = "JERenbhD52";
    private static final String ORIGINAL_DISCORD_INVITE = "q7F2nTwqey";

    private static final int TAB_FILES = 0;
    private static final int TAB_SAVES_MUSIC = 1;
    private static final int TAB_DISPLAY = 2;
    private static final int TAB_GRAPHICS = 3;
    private static final int TAB_AUDIO = 4;
    private static final int TAB_TOUCH = 5;
    private static final int TAB_COMMUNITY = 6;
    private static final int TAB_COUNT = 7;
    private static final int TAB_RECORDER = -1;

    private SharedPreferences prefs;

    private String gameFolderPath;
    private int resolutionIndex;
    private boolean fullscreen;
    private boolean fpsCounter;
    private boolean cheatsEnabled;
    private boolean showControls;
    private boolean audio;
    private boolean invertX;
    private boolean invertY;
    private int lookSensitivity;
    private boolean joystickEnabled;
    private ToggleRow joystickRow;
    private boolean gyroAim;
    private boolean gyroInvertX;
    private boolean gyroInvertY;
    private int gyroSensitivityX;
    private int gyroSensitivityY;
    private int shadowsIndex;
    private RecorderSettings recorderSettings;
    private ValueRow recorderCodecRow;
    private ValueRow recorderScaleRow;
    private ValueRow recorderFpsRow;
    private ValueRow recorderQualityRow;
    private ToggleRow recorderAudioRow;
    private ValueRow recorderAudioBitrateRow;
    private ValueRow recorderSplitRow;
    private ValueRow recorderLimitRow;

    private boolean filesReady;
    private boolean accessGranted;
    private boolean launching;
    private int currentTab = -1;

    private final List<int[]> resolutions = new ArrayList<int[]>();
    private final List<String> resolutionLabels = new ArrayList<String>();
    private int nativeWidth, nativeHeight;

    private BackdropFrameLayout rootFrame;
    private FrameLayout launcherBackdrop;
    private FrameLayout shellHost;
    private FrameLayout pageHost;
    private LauncherSceneView sceneView;
    private SnowfallView snowView;
    private TopNavBar topNavBar;
    private BottomNavBar bottomNavBar;
    private MainFilesView filesView;
    private FolderChip folderChip;
    private TextView statusLine;
    private int contentGeneration;
    private PlayButton playButton;
    private LauncherToast toast;

    private PathBoxView pathBox;
    private TextView filesReadyHeader;
    private ChecklistRow checkFiles;
    private ChecklistRow checkStorage;
    private ChecklistRow checkUnmodded;
    private ValueRow resolutionRow;

    private int currentUiState = LauncherSceneView.STATE_NOT_FOUND;
    private boolean searching;
    private boolean autoSearchRunning;
    private int autoSearchGeneration;
    private ExecutorService autoSearchExecutor;

    private final List<LauncherDialog> openDialogs = new ArrayList<LauncherDialog>();

    private TouchLayoutEditorView layoutEditor;
    private FrameLayout editorChromeHost;
    private FlatButton undoButton;
    private FlatButton redoButton;
    private FlatButton propsButton;
    private FlatButton addButton;
    private FlatButton saveButton;
    private FlatButton restoreButton;
    private final List<FlatButton> chipButtons = new ArrayList<FlatButton>();
    private PropsPanelView propsPanel;
    private boolean propsOpen;
    private String panelBoundKey;
    private KeyAddView addView;
    private LauncherDialog editorDialog;

    private int insetLeft;
    private int insetTop;
    private int insetRight;
    private int insetBottom;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashReporter.install(this);
        Ui.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setupWindow();

        prefs = getSharedPreferences(LauncherSettings.PREFS, MODE_PRIVATE);
        loadState();
        buildResolutions();
        resolutionIndex = clampResolutionIndex(savedResolutionIndex());

        rootFrame = new BackdropFrameLayout(this);

        launcherBackdrop = new FrameLayout(this);
        rootFrame.addView(launcherBackdrop, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rootFrame.setBackdrop(launcherBackdrop);

        sceneView = new LauncherSceneView(this);
        launcherBackdrop.addView(sceneView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        snowView = new SnowfallView(this);
        launcherBackdrop.addView(snowView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        shellHost = new FrameLayout(this);
        launcherBackdrop.addView(shellHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        buildShell();

        toast = new LauncherToast(this);
        FrameLayout.LayoutParams toastLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.START);
        rootFrame.addView(toast, toastLp);

        rootFrame.setOnApplyWindowInsetsListener((v, insets) -> {
            readInsets(insets);
            applyChromeInsets();
            return insets;
        });
        rootFrame.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot)
                applyChromeInsets();
        });

        setContentView(rootFrame);
        getWindow().setBackgroundDrawable(null);
        applyChromeInsets();
        rootFrame.requestApplyInsets();
        startAutoSearch(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (launching)
            launching = false;
        Ui.hideSystemBars(getWindow());
        if (snowView != null)
            snowView.resume();
        if (sceneView != null)
            sceneView.invalidate();
        updateStatus();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus)
            Ui.hideSystemBars(getWindow());
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        Ui.hideSystemBars(getWindow());
        if (rootFrame != null)
            rootFrame.requestApplyInsets();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (snowView != null)
            snowView.pause();
        saveSettings();
        dismissDialogs();
    }

    @Override
    protected void onDestroy() {
        cancelAutoSearch();
        if (autoSearchExecutor != null) {
            autoSearchExecutor.shutdownNow();
            autoSearchExecutor = null;
        }
        if (sceneView != null)
            sceneView.releaseCache();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (editorDialog != null) {
            dismissEditorDialog();
            return;
        }
        if (addView != null) {
            closeAddScreen();
            return;
        }
        if (!openDialogs.isEmpty()) {
            openDialogs.get(openDialogs.size() - 1).dismiss();
            return;
        }
        if (layoutEditor != null) {
            requestLeaveEditor();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (layoutEditor == null && openDialogs.isEmpty()
                && event.getRepeatCount() == 0
                && (keyCode == KeyEvent.KEYCODE_BUTTON_L1
                || keyCode == KeyEvent.KEYCODE_BUTTON_R1)) {
            int direction = keyCode == KeyEvent.KEYCODE_BUTTON_R1 ? 1 : -1;
            int next = Math.max(0, Math.min(TAB_COUNT - 1, currentTab + direction));
            if (next != currentTab)
                switchTab(next);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ---- window, insets and state ---------------------------------------

    private void setupWindow() {
        Ui.configureFullscreenWindow(getWindow());
    }

    private void readInsets(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            insetLeft = bars.left;
            insetTop = bars.top;
            insetRight = bars.right;
            insetBottom = bars.bottom;
        } else {
            insetLeft = insets.getSystemWindowInsetLeft();
            insetTop = insets.getSystemWindowInsetTop();
            insetRight = insets.getSystemWindowInsetRight();
            insetBottom = insets.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= 28) {
                DisplayCutout cutout = insets.getDisplayCutout();
                if (cutout != null) {
                    insetLeft = Math.max(insetLeft, cutout.getSafeInsetLeft());
                    insetTop = Math.max(insetTop, cutout.getSafeInsetTop());
                    insetRight = Math.max(insetRight, cutout.getSafeInsetRight());
                    insetBottom = Math.max(insetBottom, cutout.getSafeInsetBottom());
                }
            }
        }
    }

    private void applyChromeInsets() {
        if (shellHost == null)
            return;
        int width = rootFrame != null ? rootFrame.getWidth() : 0;
        if (width <= 0)
            width = getResources().getDisplayMetrics().widthPixels;
        int height = rootFrame != null ? rootFrame.getHeight() : 0;
        if (height <= 0)
            height = getResources().getDisplayMetrics().heightPixels;
        float density = getResources().getDisplayMetrics().density;
        float widthDp = density > 0f ? width / density : 800f;
        int sideDp = widthDp >= 1200f ? 32 : (widthDp >= 900f ? 28 : 24);
        int side = Ui.dpi(sideDp);
        int maxContent = Ui.dpi(1000f);
        int available = Math.max(0, width - insetLeft - insetRight - side * 2);
        int contentWidth = Math.min(available, maxContent);
        int extra = Math.max(0, available - maxContent) / 2;
        int contentLeft = insetLeft + side + extra;
        int contentRight = width - insetRight - side - extra;
        if (contentRight < contentLeft) {
            contentLeft = insetLeft;
            contentRight = Math.max(contentLeft, width - insetRight);
            contentWidth = contentRight - contentLeft;
        }
        int topMargin = insetTop + Ui.dpi(10f);
        int topH = Ui.dpi(52f);
        int panelTop = Math.max(topMargin + topH + Ui.dpi(8f), Math.round(height * 0.178f));
        int bottomMargin = insetBottom + Ui.dpi(12f);
        int bottomH = Ui.dpi(50f);
        int bottomTop = height - bottomMargin - bottomH;
        int padTop = panelTop + Ui.dpi(14f);
        int padBottom = height - bottomTop + Ui.dpi(12f);

        if (sceneView != null)
            sceneView.setPanelTop(panelTop);
        if (topNavBar != null) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) topNavBar.getLayoutParams();
            lp.width = Math.max(0, contentRight - contentLeft);
            lp.height = topH;
            lp.leftMargin = contentLeft;
            lp.topMargin = topMargin;
            lp.gravity = Gravity.TOP | Gravity.START;
            topNavBar.setLayoutParams(lp);
        }
        if (bottomNavBar != null) {
            FrameLayout.LayoutParams lp =
                    (FrameLayout.LayoutParams) bottomNavBar.getLayoutParams();
            lp.width = Math.max(0, contentRight - contentLeft);
            lp.height = bottomH;
            lp.leftMargin = contentLeft;
            lp.topMargin = bottomTop;
            lp.gravity = Gravity.TOP | Gravity.START;
            bottomNavBar.setLayoutParams(lp);
        }
        if (filesView != null) {
            filesView.setPanelTop(panelTop);
            filesView.setBottomLimit(bottomTop);
        }
        if (pageHost != null) {
            int pageLeft = contentLeft;
            int pageRight = width - contentRight;
            for (int i = 0; i < pageHost.getChildCount(); i++) {
                View child = pageHost.getChildAt(i);
                if (child == filesView)
                    continue;
                if (child.getPaddingLeft() != pageLeft || child.getPaddingTop() != padTop
                        || child.getPaddingRight() != pageRight
                        || child.getPaddingBottom() != padBottom) {
                    child.setPadding(pageLeft, padTop, pageRight, padBottom);
                }
            }
        }
        if (editorChromeHost != null && layoutEditor != null) {
            editorChromeHost.setPadding(insetLeft + Ui.dpi(16f), insetTop + Ui.dpi(6f),
                    insetRight + Ui.dpi(16f), insetBottom + Ui.dpi(6f));
            updatePropsPanelSize();
        }
        if (addView != null)
            addView.setSafeInsets(insetLeft, insetTop, insetRight, insetBottom);
        if (toast != null) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) toast.getLayoutParams();
            lp.leftMargin = contentLeft;
            lp.rightMargin = Math.max(0, width - contentRight);
            lp.bottomMargin = insetBottom + Ui.dpi(68f);
            lp.gravity = Gravity.BOTTOM | Gravity.START;
            toast.setLayoutParams(lp);
            toast.setMaxWidth(Math.max(Ui.dpi(160f),
                    Math.round(contentWidth * 0.58f)));
        }
    }

    private void loadState() {
        gameFolderPath = prefs.getString(LauncherSettings.KEY_DIR, LauncherSettings.DEFAULT_DIR);
        if (gameFolderPath == null || gameFolderPath.trim().isEmpty())
            gameFolderPath = LauncherSettings.DEFAULT_DIR;
        fullscreen = prefs.getBoolean(LauncherSettings.KEY_FULLSCREEN, true);
        fpsCounter = prefs.getBoolean(LauncherSettings.KEY_FPS, true);
        cheatsEnabled = prefs.getBoolean(LauncherSettings.KEY_CHEATS, false);
        showControls = prefs.getBoolean(LauncherSettings.KEY_CONTROLS, true);
        joystickEnabled = prefs.getBoolean(LauncherSettings.KEY_JOYSTICK, true);
        audio = prefs.getBoolean(LauncherSettings.KEY_AUDIO, true);
        invertX = prefs.getBoolean(LauncherSettings.KEY_LOOK_INVERT_X, false);
        invertY = prefs.getBoolean(LauncherSettings.KEY_LOOK_INVERT_Y, false);
        lookSensitivity = Math.max(30, Math.min(250,
                prefs.getInt(LauncherSettings.KEY_LOOK_SENSITIVITY, 100)));
        gyroAim = prefs.getBoolean(LauncherSettings.KEY_GYRO, false);
        gyroInvertX = prefs.getBoolean(LauncherSettings.KEY_GYRO_INVERT_X, false);
        gyroInvertY = prefs.getBoolean(LauncherSettings.KEY_GYRO_INVERT_Y, false);
        gyroSensitivityX = Math.max(30, Math.min(250,
                prefs.getInt(LauncherSettings.KEY_GYRO_SENSITIVITY_X, 100)));
        gyroSensitivityY = Math.max(30, Math.min(250,
                prefs.getInt(LauncherSettings.KEY_GYRO_SENSITIVITY_Y, 100)));
        shadowsIndex = shadowsIndex(prefs.getString(LauncherSettings.KEY_SHADOWS,
                LauncherSettings.DEFAULT_SHADOWS));
        recorderSettings = RecorderSettings.load(prefs);
    }

    private void refreshStateFields() {
        filesReady = gameFilesPresent(currentDir());
        accessGranted = hasStorageAccess();
    }

    private void updateStatus() {
        refreshStateFields();
        updateFilesUi();
        updatePlayState();
    }

    private void updateFilesUi() {
        int state;
        if (searching)
            state = LauncherSceneView.STATE_SEARCHING;
        else if (filesReady && accessGranted)
            state = LauncherSceneView.STATE_READY;
        else
            state = LauncherSceneView.STATE_NOT_FOUND;
        currentUiState = state;
        if (sceneView != null)
            sceneView.setState(state);
        if (folderChip != null) {
            String name = currentDir().getName();
            if (name == null || name.trim().isEmpty())
                name = currentDir().getAbsolutePath();
            folderChip.setFolderName(name);
            folderChip.setAction(state == LauncherSceneView.STATE_NOT_FOUND ? "Choose" : "Change");
        }
        if (statusLine != null) {
            boolean storageAction = !accessGranted;
            String text;
            if (storageAction)
                text = "Storage access needed. Tap to grant.";
            else
                text = "Uses your own copy of GTA San Andreas v1.0. Unmodded, modloader removed.";
            statusLine.setText(text);
            statusLine.setTextColor(storageAction ? Ui.TEXT_PRIMARY : Ui.TEXT_SECONDARY);
            statusLine.setClickable(storageAction);
            statusLine.setFocusable(storageAction);
            statusLine.setTag(storageAction ? "files_status_action" : "files_status");
            if (storageAction) {
                statusLine.setPaintFlags(statusLine.getPaintFlags()
                        | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
            } else {
                statusLine.setPaintFlags(statusLine.getPaintFlags()
                        & ~android.graphics.Paint.UNDERLINE_TEXT_FLAG);
            }
            statusLine.setContentDescription(text);
        }
        updatePlayState();
    }

    private void updatePlayState() {
        if (playButton == null)
            return;
        if (launching) {
            playButton.setMode(PlayButton.MODE_PLAY);
            playButton.setEnabled(true);
            playButton.setLoading(true);
        } else if (searching) {
            playButton.setLoading(false);
            playButton.setMode(PlayButton.MODE_SEARCHING);
            playButton.setEnabled(false);
        } else if (currentUiState == LauncherSceneView.STATE_NOT_FOUND) {
            playButton.setLoading(false);
            playButton.setMode(PlayButton.MODE_FIND);
            playButton.setEnabled(true);
        } else {
            playButton.setLoading(false);
            playButton.setMode(PlayButton.MODE_PLAY);
            playButton.setEnabled(filesReady && accessGranted);
        }
    }

    private void onPlayAction() {
        if (launching || searching)
            return;
        if (currentUiState == LauncherSceneView.STATE_NOT_FOUND) {
            startAutoSearch(false);
            return;
        }
        startGame();
    }

    private void showFolderMenu() {
        final LauncherDialog dialog = new LauncherDialog(this)
                .setPaneTitle("Folder menu")
                .setPanelWidthDp(430f)
                .setPanelPaddingDp(12f);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        addMenuRow(list, Icons.Icon.FOLDER, "Choose folder", "Pick the game folder yourself",
                () -> {
                    dialog.dismiss();
                    showFolderPicker();
                });
        addMenuRow(list, Icons.Icon.SEARCH, "Find automatically",
                "Search this phone for the game files", () -> {
                    dialog.dismiss();
                    startAutoSearch(false);
                });
        addMenuRow(list, Icons.Icon.REFRESH, "Recheck files", "Scan the current folder again",
                () -> {
                    dialog.dismiss();
                    cancelAutoSearch();
                    updateStatus();
                });
        addMenuRow(list, Icons.Icon.PENCIL, "Edit path", "Type the game folder path by hand",
                () -> {
                    dialog.dismiss();
                    showPathDialog();
                });
        dialog.setContentView(list);
        showDialog(dialog);
    }

    private void addMenuRow(LinearLayout parent, Icons.Icon icon, String title, String subtitle,
                            Runnable action) {
        MenuRow row = new MenuRow(this, icon, title, subtitle);
        row.setOnClickListener(v -> action.run());
        parent.addView(row, matchWrap());
    }

    private void startAutoSearch(final boolean silentIfNone) {
        if (autoSearchRunning)
            return;
        refreshStateFields();
        if (gameFilesPresent(currentDir())) {
            searching = false;
            updateStatus();
            if (!silentIfNone)
                toast("Game files are already in this folder");
            return;
        }
        if (!accessGranted) {
            searching = false;
            updateStatus();
            if (!silentIfNone)
                showStorageDialog();
            return;
        }
        autoSearchRunning = true;
        searching = true;
        updateStatus();
        final int generation = ++autoSearchGeneration;
        if (autoSearchExecutor == null)
            autoSearchExecutor = Executors.newSingleThreadExecutor();
        autoSearchExecutor.execute(() -> {
            final File found = findGameFolder();
            runOnUiThread(() -> {
                if (generation != autoSearchGeneration || isFinishing() || isDestroyed())
                    return;
                autoSearchRunning = false;
                searching = false;
                if (found != null) {
                    gameFolderPath = found.getAbsolutePath();
                    toastLong("Found the game files in " + found.getAbsolutePath());
                } else if (!silentIfNone) {
                    toastLong("No game folder found. Tap Choose folder and pick the folder "
                            + "that contains models/ and data/.");
                }
                updateStatus();
            });
        });
    }

    private void cancelAutoSearch() {
        autoSearchGeneration++;
        autoSearchRunning = false;
        searching = false;
    }

    private void toast(String message) {
        if (toast != null)
            toast.show(message, false);
    }

    private void toastLong(String message) {
        if (toast != null)
            toast.show(message, true);
    }

    private void showDialog(LauncherDialog dialog) {
        openDialogs.add(dialog);
        // Snow keeps running behind the dialog, so never freeze the backdrop in a layer.
        dialog.setScrimBaked(false);
        dialog.setOnDismissListener(() -> {
            openDialogs.remove(dialog);
            rootFrame.setExclusion(null);
            Ui.hideSystemBars(getWindow());
            if (resolutionRow != null) {
                resolutionRow.setPressed(false);
                resolutionRow.clearFocus();
                resolutionRow.invalidate();
                resolutionRow.postInvalidateOnAnimation();
            }
            if (rootFrame != null) {
                rootFrame.invalidate();
                rootFrame.postInvalidateOnAnimation();
            }
        });
        dialog.setOverlayHost(rootFrame);
        dialog.show();
    }

    private void dismissDialogs() {
        List<LauncherDialog> copy = new ArrayList<LauncherDialog>(openDialogs);
        openDialogs.clear();
        for (LauncherDialog dialog : copy)
            dialog.dismiss();
    }

    // ---- shell and tabs --------------------------------------------------

    private void buildShell() {
        pageHost = new FrameLayout(this);
        shellHost.addView(pageHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        topNavBar = new TopNavBar(this);
        topNavBar.addItem("Community", Icons.Icon.PEOPLE, TAB_COMMUNITY, "nav_community", true);
        topNavBar.addItem("Display", Icons.Icon.MONITOR, TAB_DISPLAY, "nav_display", false);
        topNavBar.addItem("Graphics", Icons.Icon.IMAGE, TAB_GRAPHICS, "nav_graphics", false);
        topNavBar.addItem("Audio", Icons.Icon.SPEAKER, TAB_AUDIO, "nav_audio", false);
        topNavBar.addItem("Recorder", Icons.Icon.RECORD, TAB_RECORDER, "nav_recorder", false);
        topNavBar.setOnTabSelectedListener(tab -> {
            if (tab == TAB_RECORDER)
                showRecorderDialog();
            else
                switchTab(tab);
        });
        shellHost.addView(topNavBar, new FrameLayout.LayoutParams(0, 0, Gravity.TOP));

        bottomNavBar = new BottomNavBar(this);
        bottomNavBar.addItem("Game files", Icons.Icon.FOLDER, TAB_FILES, "nav_files");
        bottomNavBar.addItem("Saves and music", Icons.Icon.FLOPPY, TAB_SAVES_MUSIC, "nav_saves");
        bottomNavBar.addItem("Touch controls", Icons.Icon.GAMEPAD, TAB_TOUCH, "nav_touch");
        bottomNavBar.setOnTabSelectedListener(this::switchTab);
        shellHost.addView(bottomNavBar, new FrameLayout.LayoutParams(0, 0, Gravity.TOP));

        installTab(TAB_FILES, false);
    }

    private void updateNavSelection() {
        if (topNavBar != null)
            topNavBar.setSelectedTab(currentTab);
        if (bottomNavBar != null)
            bottomNavBar.setSelectedTab(currentTab);
    }

    private void switchTab(int index) {
        if (index == currentTab)
            return;
        installTab(index, true);
    }

    private void installTab(int tab, boolean animate) {
        if (tab < 0 || tab >= TAB_COUNT)
            return;
        currentTab = tab;
        clearTabFields();
        refreshStateFields();
        if (sceneView != null)
            sceneView.setSettingsMode(tab != TAB_FILES);
        View newPage = buildPage(tab);
        final int generation = ++contentGeneration;
        if (animate)
            transitionPage(newPage, generation);
        else
            replaceContentImmediately(pageHost, newPage);
        updateFilesUi();
        updatePlayState();
        updateNavSelection();
        applyChromeInsets();
    }

    private View buildPage(int tab) {
        if (tab == TAB_FILES)
            return buildFilesPage();
        return buildLegacyPage(tab);
    }

    private View buildFilesPage() {
        playButton = new PlayButton(this);
        playButton.setTag("play_button");
        playButton.setOnClickListener(v -> onPlayAction());

        folderChip = new FolderChip(this);
        folderChip.setTag("folder_chip");
        folderChip.setOnClickListener(v -> showFolderMenu());

        statusLine = new TextView(this);
        statusLine.setTag("files_status");
        statusLine.setGravity(Gravity.CENTER);
        statusLine.setTypeface(Ui.SANS_REGULAR);
        statusLine.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(12.5f));
        statusLine.setIncludeFontPadding(false);
        statusLine.setLineSpacing(Ui.dp(2f), 1.18f);
        statusLine.setMaxLines(1);
        statusLine.setEllipsize(android.text.TextUtils.TruncateAt.END);
        statusLine.setPadding(Ui.dpi(4f), 0, Ui.dpi(4f), 0);
        statusLine.setOnClickListener(v -> {
            if (!accessGranted)
                showStorageDialog();
        });

        filesView = new MainFilesView(this, playButton, folderChip, statusLine);
        return filesView;
    }

    private View buildLegacyPage(int tab) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClipToPadding(true);
        View left = buildLeftContent(tab);
        View right = buildRightContent(tab);
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 0.56f);
        leftLp.setMarginEnd(Ui.dpi(18f));
        row.addView(left, leftLp);
        View divider = new View(this);
        divider.setBackgroundColor(Ui.DIVIDER);
        row.addView(divider, new LinearLayout.LayoutParams(
                Math.max(1, Ui.dpi(1f)), ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 0.44f);
        rightLp.setMarginStart(Ui.dpi(18f));
        row.addView(right, rightLp);
        return row;
    }

    private void clearTabFields() {
        pathBox = null;
        filesReadyHeader = null;
        checkFiles = null;
        checkStorage = null;
        checkUnmodded = null;
        resolutionRow = null;
        filesView = null;
        folderChip = null;
        statusLine = null;
        playButton = null;
    }

    private FrameLayout.LayoutParams fill() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private void replaceContentImmediately(FrameLayout host, View newView) {
        for (int i = 0; i < host.getChildCount(); i++)
            host.getChildAt(i).animate().cancel();
        host.removeAllViews();
        newView.setAlpha(1f);
        host.addView(newView, fill());
    }

    private void transitionPage(final View newView, final int generation) {
        for (int i = 0; i < pageHost.getChildCount(); i++)
            pageHost.getChildAt(i).animate().cancel();
        pageHost.removeAllViews();
        long duration = Ui.animDuration(this, 120L);
        if (duration <= 0L) {
            newView.setAlpha(1f);
            pageHost.addView(newView, fill());
            return;
        }
        newView.setAlpha(0f);
        pageHost.addView(newView, fill());
        newView.animate().alpha(1f).setDuration(duration).withEndAction(() -> {
            if (generation == contentGeneration)
                newView.setAlpha(1f);
        }).start();
    }

    private LinearLayout newColumnContent() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, 0, 0, Ui.dpi(8f));
        return content;
    }

    private View wrapInScroll(LinearLayout content) {
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(true);
        scroll.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private TextView sectionLabel(String text, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(color);
        view.setTypeface(Ui.SANS_BOLD);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(13.5f));
        view.setLetterSpacing(0.06f);
        view.setIncludeFontPadding(false);
        return view;
    }

    private void addSectionHeader(LinearLayout parent, String title, int topDp, int bottomDp,
                                  int color) {
        TextView view = sectionLabel(title, color);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = Ui.dpi(topDp);
        lp.bottomMargin = Ui.dpi(bottomDp);
        parent.addView(view, lp);
    }

    private TextView rowTitle(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(Ui.TEXT_PRIMARY);
        view.setTypeface(Ui.SANS_SEMIBOLD);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(16.5f));
        view.setIncludeFontPadding(false);
        return view;
    }

    private TextView rowSubtitle(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(Ui.TEXT_MUTED);
        view.setTypeface(Ui.SANS_REGULAR);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(13f));
        view.setIncludeFontPadding(false);
        return view;
    }

    private TextView footnote(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(Ui.TEXT_FOOTNOTE);
        view.setTypeface(Ui.SANS_REGULAR);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(12.5f));
        view.setIncludeFontPadding(false);
        view.setLineSpacing(Ui.dp(2f), 1.22f);
        return view;
    }

    private void addActionRow(LinearLayout parent, Icons.Icon icon, String title, String subtitle,
                              Runnable action) {
        ActionRow row = new ActionRow(this, icon, title, subtitle);
        row.setOnClickListener(v -> action.run());
        parent.addView(row, matchWrap());
    }

    private ToggleRow addToggleRow(LinearLayout parent, String title, String subtitle,
                                   boolean checked, ToggleRow.OnCheckedChangeListener listener) {
        ToggleRow row = new ToggleRow(this, title, subtitle, checked);
        row.setOnCheckedChangeListener(listener);
        parent.addView(row, matchWrap());
        return row;
    }

    private View buildLeftContent(int tab) {
        LinearLayout content = newColumnContent();
        switch (tab) {
            case TAB_FILES:
                buildFilesLeft(content);
                break;
            case TAB_SAVES_MUSIC:
                buildSavesLeft(content);
                break;
            case TAB_DISPLAY:
                buildDisplayLeft(content);
                break;
            case TAB_GRAPHICS:
                buildGraphicsLeft(content);
                break;
            case TAB_AUDIO:
                buildAudioLeft(content);
                break;
            case TAB_TOUCH:
                buildTouchLeft(content);
                break;
            case TAB_COMMUNITY:
                buildCommunityLeft(content);
                break;
            default:
                break;
        }
        return wrapInScroll(content);
    }

    private View buildRightContent(int tab) {
        LinearLayout content = newColumnContent();
        switch (tab) {
            case TAB_FILES:
                buildFilesRight(content);
                break;
            case TAB_SAVES_MUSIC:
                buildSavesRight(content);
                break;
            case TAB_DISPLAY:
                buildDisplayRight(content);
                break;
            case TAB_GRAPHICS:
                buildGraphicsRight(content);
                break;
            case TAB_AUDIO:
                buildAudioRight(content);
                break;
            case TAB_TOUCH:
                buildTouchRight(content);
                break;
            case TAB_COMMUNITY:
                buildCommunityRight(content);
                break;
            default:
                break;
        }
        return wrapInScroll(content);
    }

    // ---- tab: FILES ------------------------------------------------------

    private void buildFilesLeft(LinearLayout content) {
        addSectionHeader(content, "GAME FOLDER", 0, 12, Ui.ACCENT_HEADER);
        pathBox = new PathBoxView(this);
        pathBox.setPath(currentDir().getAbsolutePath());
        pathBox.setOnClickListener(v -> showPathDialog());
        LinearLayout.LayoutParams pathLp = matchWrap();
        pathLp.bottomMargin = Ui.dpi(14f);
        content.addView(pathBox, pathLp);

        addActionRow(content, Icons.Icon.FOLDER, "Choose folder",
                "Pick the game folder yourself", this::showFolderPicker);
        addActionRow(content, Icons.Icon.SEARCH, "Find automatically",
                "Search this phone for the game files", () -> {
                    if (!autoDetectGameFolder())
                        toastLong("No game folder found. Tap Choose folder and pick the folder "
                                + "that contains models/ and data/.");
                    updateStatus();
                });
        addActionRow(content, Icons.Icon.REFRESH, "Recheck files",
                "Scan the current folder again", this::updateStatus);
    }

    private void buildFilesRight(LinearLayout content) {
        filesReadyHeader = sectionLabel("READY TO PLAY", Ui.ACCENT_HEADER);
        LinearLayout.LayoutParams hp = matchWrap();
        hp.bottomMargin = Ui.dpi(12f);
        content.addView(filesReadyHeader, hp);

        checkFiles = new ChecklistRow(this, "Game files found");
        checkFiles.setOnClickListener(v -> {
            if (!filesReady)
                showFolderPicker();
        });
        content.addView(checkFiles, matchWrap());

        checkStorage = new ChecklistRow(this, "Storage access granted");
        checkStorage.setOnClickListener(v -> {
            if (!accessGranted)
                requestStorageAccess();
        });
        LinearLayout.LayoutParams sp = matchWrap();
        sp.topMargin = Ui.dpi(12f);
        content.addView(checkStorage, sp);

        checkUnmodded = new ChecklistRow(this, "Unmodded, modloader removed");
        checkUnmodded.setActionable(false);
        LinearLayout.LayoutParams up = matchWrap();
        up.topMargin = Ui.dpi(12f);
        content.addView(checkUnmodded, up);

        TextView footnote = footnote(
                "Uses your own copy of GTA San Andreas v1.0.\nThe APK ships no game files.");
        LinearLayout.LayoutParams fp = matchWrap();
        fp.topMargin = Ui.dpi(24f);
        content.addView(footnote, fp);
    }

    // ---- tab: SAVES & MUSIC ----------------------------------------------

    private void buildSavesLeft(LinearLayout content) {
        addSectionHeader(content, "SAVE FILES", 0, 8, Ui.ACCENT_HEADER);
        addActionRow(content, Icons.Icon.FOLDER, "Save folder",
                "Open the folder that holds your saves", this::showSaveFolder);
        addActionRow(content, Icons.Icon.DOWNLOAD, "Import saves",
                "Bring saves into the game", this::importSaves);
        addActionRow(content, Icons.Icon.UPLOAD, "Export saves",
                "Copy your saves out as a backup", this::exportSaves);
    }

    private void buildSavesRight(LinearLayout content) {
        addSectionHeader(content, "MUSIC (USER TRACKS)", 0, 8, Ui.ACCENT_HEADER);
        addActionRow(content, Icons.Icon.PLUS, "Add music",
                "Add your own tracks", this::addMusic);
        addActionRow(content, Icons.Icon.FOLDER, "Music folder",
                "Open your user tracks", this::showMusicFolder);
    }

    // ---- tab: DISPLAY ----------------------------------------------------

    private void buildDisplayLeft(LinearLayout content) {
        addSectionHeader(content, "DISPLAY", 0, 8, Ui.ACCENT_HEADER);
        resolutionRow = new ValueRow(this, "Resolution",
                "Output size for the next launch", resolutionSizeText());
        resolutionRow.setOnClickListener(v -> showResolutionDialog());
        content.addView(resolutionRow, matchWrap());
        addToggleRow(content, "Fullscreen", "Fill the display when the game starts", fullscreen,
                (row, checked) -> fullscreen = checked);
        addToggleRow(content, "FPS counter", "Show frame rate while playing", fpsCounter,
                (row, checked) -> fpsCounter = checked);
        addToggleRow(content, "Cheat menu", "Show the Cheats button in game", cheatsEnabled,
                (row, checked) -> cheatsEnabled = checked);
    }

    private void buildDisplayRight(LinearLayout content) {
        addSectionHeader(content, "DISPLAY INFO", 0, 8, Ui.ACCENT_HEADER);
        content.addView(new InfoRow(this, "Native display", "Physical screen size",
                nativeWidth + " x " + nativeHeight), matchWrap());
        content.addView(new InfoRow(this, "Graphics driver",
                "System driver, no Vulkan", "OpenGL ES 2"), matchWrap());
        TextView note = footnote(
                "Resolution and fullscreen changes are applied the next time you tap Play.");
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = Ui.dpi(20f);
        content.addView(note, lp);
    }

    // ---- tab: GRAPHICS ---------------------------------------------------

    private void buildGraphicsLeft(LinearLayout content) {
        addSectionHeader(content, "GRAPHICS", 0, 8, Ui.ACCENT_HEADER);
        content.addView(new InfoRow(this, "Driver", "OpenGL ES 2 (system driver)", "GLES2"),
                matchWrap());

        LinearLayout segmentBox = new LinearLayout(this);
        segmentBox.setOrientation(LinearLayout.VERTICAL);
        int padH = Ui.dpi(16f);
        segmentBox.setPadding(padH, Ui.dpi(12f), padH, Ui.dpi(12f));
        segmentBox.addView(rowTitle("Shadows"), matchWrap());
        TextView subtitle = rowSubtitle("Ground shadow quality and update rate");
        LinearLayout.LayoutParams subtitleLp = matchWrap();
        subtitleLp.topMargin = Ui.dpi(3f);
        segmentBox.addView(subtitle, subtitleLp);
        String[] labels = {"LOW (DEFAULT)", "OFF", "HIGH"};
        SegmentedSelector selector = new SegmentedSelector(this, labels, shadowsIndex);
        LinearLayout.LayoutParams selectorLp = matchWrap();
        selectorLp.topMargin = Ui.dpi(10f);
        segmentBox.addView(selector, selectorLp);
        selector.setOnSelectedListener(index -> shadowsIndex = index);
        content.addView(segmentBox, matchWrap());

        View divider = new View(this);
        divider.setBackgroundColor(Ui.DIVIDER);
        content.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dpi(1f))));
    }

    private void buildGraphicsRight(LinearLayout content) {
        addSectionHeader(content, "RENDERER", 0, 8, Ui.ACCENT_HEADER);
        content.addView(footnote(
                "This build carries the GL ES 2 renderer. Vulkan is not compiled in."),
                matchWrap());
        addSectionHeader(content, "SHADOWS", 22, 8, Ui.ACCENT_HEADER);
        content.addView(footnote(
                "Low draws the object, tree and light shadows but skips the map's baked ones, "
                        + "keeps 8 real-time casters instead of 16 and updates them every other "
                        + "frame. Off removes ground shadows entirely for the most frames; High "
                        + "is the PC path."), matchWrap());
    }

    // ---- tab: AUDIO ------------------------------------------------------

    private void buildAudioLeft(LinearLayout content) {
        addSectionHeader(content, "AUDIO", 0, 8, Ui.ACCENT_HEADER);
        addToggleRow(content, "Sound", "Game audio output", audio,
                (row, checked) -> audio = checked);
    }

    private void buildAudioRight(LinearLayout content) {
        addSectionHeader(content, "TROUBLESHOOTING", 0, 8, Ui.ACCENT_HEADER);
        content.addView(footnote(
                "Turn Sound off if the game freezes while a cutscene or the radio loads: the "
                        + "audio engine then runs silently instead of waiting on the output."),
                matchWrap());
    }

    // ---- tab: TOUCH CONTROLS ---------------------------------------------

    private void buildTouchLeft(LinearLayout content) {
        addSectionHeader(content, "TOUCH CONTROLS", 0, 8, Ui.ACCENT_HEADER);
        addToggleRow(content, "On-screen controls", "Draw the keyboard and mouse buttons over the game",
                showControls, (row, checked) -> showControls = checked);
        joystickRow = addToggleRow(content, "Joystick", "Show the analog joystick on screen",
                joystickEnabled, (row, checked) -> joystickEnabled = checked);
        SliderView sensitivity = new SliderView(this, "Screen touch sensitivity",
                "Camera drag speed when touching the screen", 30, 250, lookSensitivity, 1, "%");
        sensitivity.setOnValueChangedListener((view, value) -> lookSensitivity = value);
        content.addView(sensitivity, matchWrap());
        addToggleRow(content, "Invert camera left/right", "Reverse horizontal camera drag",
                invertX, (row, checked) -> invertX = checked);
        addToggleRow(content, "Invert camera up/down", "Reverse vertical camera drag",
                invertY, (row, checked) -> invertY = checked);

        addSectionHeader(content, "GYROSCOPE AIM", 20, 8, Ui.ACCENT_HEADER);
        addToggleRow(content, "Gyro aiming", "Tilt the phone to aim while holding aim",
                gyroAim, (row, checked) -> gyroAim = checked);
        SliderView gyroX = new SliderView(this, "Gyro horizontal sensitivity",
                "Turn speed for tilting left or right", 30, 250, gyroSensitivityX, 1, "%");
        gyroX.setOnValueChangedListener((view, value) -> gyroSensitivityX = value);
        content.addView(gyroX, matchWrap());
        SliderView gyroY = new SliderView(this, "Gyro vertical sensitivity",
                "Turn speed for tilting up or down", 30, 250, gyroSensitivityY, 1, "%");
        gyroY.setOnValueChangedListener((view, value) -> gyroSensitivityY = value);
        content.addView(gyroY, matchWrap());
        addToggleRow(content, "Invert gyro left/right", "Reverse horizontal gyro aim",
                gyroInvertX, (row, checked) -> gyroInvertX = checked);
        addToggleRow(content, "Invert gyro up/down", "Reverse vertical gyro aim",
                gyroInvertY, (row, checked) -> gyroInvertY = checked);
    }

    private void buildTouchRight(LinearLayout content) {
        addSectionHeader(content, "LAYOUT EDITOR", 0, 10, Ui.ACCENT_HEADER);
        LauncherButton editLayout = new LauncherButton(this);
        editLayout.setStyle(LauncherButton.STYLE_SECONDARY);
        editLayout.setLabel("Edit Layout");
        editLayout.setOnClickListener(v -> showLayoutEditor());
        content.addView(editLayout, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dpi(48f)));

        TextView layoutNote = footnote(
                "Open the layout editor to move and resize every button, change its name, size, "
                        + "opacity and mode, choose the situations where it shows, and add any "
                        + "PC key or mouse action. The saved layout is used by the game the next "
                        + "time it starts.");
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = Ui.dpi(12f);
        content.addView(layoutNote, lp);

        addSectionHeader(content, "CONTROLS", 20, 8, Ui.ACCENT_HEADER);
        content.addView(footnote(
                "Buttons send real PC keys and mouse actions: a button named F sends the F key, "
                        + "and in-game help shows PC key names. Drag on empty screen to turn the "
                        + "camera, or drag from a mouse button while it stays held. The optional "
                        + "joystick adds analog movement on the left stick. A paired controller "
                        + "works too."), matchWrap());
    }

    // ---- tab: COMMUNITY --------------------------------------------------

    private void buildCommunityLeft(LinearLayout content) {
        addSectionHeader(content, "COMMUNITY", 0, 8, Ui.ACCENT_HEADER);
        CommunityServerView mainServer = new CommunityServerView(this,
                R.drawable.discord_parethy, "OFFICIAL DISCORD", "Parethy",
                "Updates, new builds and support", "Join server", Ui.DISCORD_ACCENT, false);
        mainServer.setContentDescription("Join the Parethy Discord server. Official server. "
                + "Updates, new builds and support.");
        mainServer.setOnClickListener(v -> openInvite(DISCORD_INVITE));
        content.addView(mainServer, matchWrap());

        addBasedOnLink(content);

        CommunityServerView originalServer = new CommunityServerView(this,
                R.drawable.discord_gta_sa_ports, "ORIGINAL PORT", "GTA SA Ports",
                "Original port by Yexclsv", "Visit original server",
                Ui.DISCORD_CREDIT_ACCENT, true);
        originalServer.setContentDescription("Based on GTA SA Ports, the original port by Yexclsv. "
                + "Open the original Discord server.");
        originalServer.setOnClickListener(v -> openInvite(ORIGINAL_DISCORD_INVITE));
        content.addView(originalServer, matchWrap());

        ActionRow logRow = new ActionRow(this, Icons.Icon.FILE_TEXT, "Copy log (port.log)",
                "Copy the latest game log to the clipboard");
        logRow.setOnClickListener(v -> copyLog());
        LinearLayout.LayoutParams logLp = matchWrap();
        logLp.topMargin = Ui.dpi(18f);
        content.addView(logRow, logLp);
    }

    private void addBasedOnLink(LinearLayout content) {
        addCommunityLine(content);
        TextView pill = new TextView(this);
        pill.setText("BASED ON");
        pill.setTextColor(Ui.DISCORD_CREDIT_ACCENT);
        pill.setTypeface(Ui.SANS_SEMIBOLD);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(9.5f));
        pill.setLetterSpacing(0.12f);
        pill.setIncludeFontPadding(false);
        pill.setPadding(Ui.dpi(11f), Ui.dpi(4f), Ui.dpi(11f), Ui.dpi(4f));
        pill.setBackground(Ui.rounded(Ui.withAlpha(Ui.DISCORD_CREDIT_ACCENT, 0.12f),
                Ui.withAlpha(Ui.DISCORD_CREDIT_ACCENT, 0.45f), 999f, 1f));
        pill.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(pill, pillLp);
        addCommunityLine(content);
    }

    private void addCommunityLine(LinearLayout content) {
        View line = new View(this);
        line.setBackgroundColor(Ui.DIVIDER);
        line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Math.max(1, Ui.dpi(1f)), Ui.dpi(13f));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(line, lp);
    }

    private void buildCommunityRight(LinearLayout content) {
        addSectionHeader(content, "ABOUT", 0, 8, Ui.ACCENT_HEADER);
        content.addView(new InfoRow(this, "Build", null, installedVersion()), matchWrap());
        content.addView(new InfoRow(this, "Renderer", null, "OpenGL ES 2"), matchWrap());
        TextView about = footnote(
                "Uses your own copy of GTA San Andreas v1.0. The APK ships no game files."
                        + "\n\nSupport and updates: discord.gg/" + DISCORD_INVITE);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = Ui.dpi(20f);
        content.addView(about, lp);
    }

    // ---- resolutions and dialogs ----------------------------------------

    private void buildResolutions() {
        Display display = getWindowManager().getDefaultDisplay();
        DisplayMetrics metrics = new DisplayMetrics();
        display.getRealMetrics(metrics);
        nativeWidth = Math.max(metrics.widthPixels, metrics.heightPixels);
        nativeHeight = Math.min(metrics.widthPixels, metrics.heightPixels);

        Set<String> seen = new HashSet<String>();
        addResolution(nativeWidth, nativeHeight, "Native", seen);

        List<int[]> extra = new ArrayList<int[]>();
        if (Build.VERSION.SDK_INT >= 23) {
            try {
                for (Display.Mode mode : display.getSupportedModes()) {
                    int w = Math.max(mode.getPhysicalWidth(), mode.getPhysicalHeight());
                    int h = Math.min(mode.getPhysicalWidth(), mode.getPhysicalHeight());
                    extra.add(new int[]{w, h});
                }
            } catch (Exception ignored) {
                // some drivers report none
            }
        }
        int[][] common = {
                {1920, 1080}, {1600, 900}, {1366, 768}, {1280, 720}, {1280, 800},
                {1024, 768}, {960, 540}, {800, 600},
        };
        for (int[] size : common)
            extra.add(size);

        Collections.sort(extra, (a, b) -> {
            if (a[0] != b[0])
                return b[0] - a[0];
            return b[1] - a[1];
        });
        for (int[] size : extra)
            addResolution(size[0], size[1], null, seen);

        if (resolutions.isEmpty()) {
            resolutions.add(new int[]{nativeWidth, nativeHeight});
            resolutionLabels.add("Native (" + nativeWidth + " x " + nativeHeight + ")");
        }
    }

    private void addResolution(int w, int h, String prefix, Set<String> seen) {
        if (w < 640 || h < 480 || w > nativeWidth || h > nativeHeight)
            return;
        String value = w + "x" + h;
        if (!seen.add(value))
            return;
        resolutions.add(new int[]{w, h});
        resolutionLabels.add(prefix == null ? w + " x " + h : prefix + " (" + w + " x " + h + ")");
    }

    private int savedResolutionIndex() {
        String saved = prefs.getString(LauncherSettings.KEY_RESOLUTION, "");
        for (int i = 0; i < resolutions.size(); i++) {
            int[] size = resolutions.get(i);
            if (saved.equals(size[0] + "x" + size[1]))
                return i;
        }
        return 0;
    }

    private int clampResolutionIndex(int index) {
        if (resolutions.isEmpty())
            return 0;
        return Math.max(0, Math.min(resolutions.size() - 1, index));
    }

    private int[] selectedResolution() {
        if (resolutions.isEmpty() || resolutionIndex < 0)
            return new int[]{nativeWidth, nativeHeight};
        return resolutions.get(Math.min(resolutions.size() - 1, resolutionIndex));
    }

    private String resolutionSizeText() {
        int[] size = selectedResolution();
        return size[0] + " x " + size[1];
    }

    private static int shadowsIndex(String value) {
        if ("off".equals(value))
            return 1;
        if ("high".equals(value))
            return 2;
        return 0;
    }

    private String selectedShadows() {
        if (shadowsIndex == 1)
            return "off";
        if (shadowsIndex == 2)
            return "high";
        return "low";
    }

    private void showPathDialog() {
        if (searching) {
            cancelAutoSearch();
            updateStatus();
        }
        final LauncherEditText input = new LauncherEditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint(LauncherSettings.DEFAULT_DIR);
        input.setText(currentDir().getAbsolutePath());
        LauncherDialog dialog = new LauncherDialog(this)
                .setTitle("Game folder")
                .setMessage("Enter the folder that contains models/ and data/.")
                .setContentView(input)
                .addAction("Cancel", LauncherButton.STYLE_GHOST, null)
                .addAction("Save", LauncherButton.STYLE_PRIMARY, () -> {
                    String value = input.getText().toString().trim();
                    cancelAutoSearch();
                    gameFolderPath = value.isEmpty() ? LauncherSettings.DEFAULT_DIR : value;
                    updateStatus();
                })
                .setInitialFocus(input, true);
        showDialog(dialog);
    }

    private void showResolutionDialog() {
        final LauncherDialog dialog = new LauncherDialog(this).setTitle("Resolution");
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < resolutionLabels.size(); i++) {
            final int index = i;
            OptionRow row = new OptionRow(this, resolutionLabels.get(i));
            row.setSelected(i == resolutionIndex);
            row.setShowDivider(i < resolutionLabels.size() - 1);
            row.setOnClickListener(v -> {
                resolutionIndex = clampResolutionIndex(index);
                if (resolutionRow != null)
                    resolutionRow.setValue(resolutionSizeText());
                dialog.dismiss();
            });
            list.addView(row, matchWrap());
        }
        dialog.setContentView(list);
        dialog.addAction("Close", LauncherButton.STYLE_GHOST, null);
        showDialog(dialog);
    }

    // ---- recorder settings ----------------------------------------------

    private interface RecorderChoice {
        void onChosen(int index);
    }

    private void showRecorderDialog() {
        final LauncherDialog dialog = new LauncherDialog(this)
                .setTitle("Screen recorder")
                .setMessage("Settings for the F9 recorder. Changes apply to the next recording.")
                .setPanelWidthDp(540f);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        addSectionHeader(content, "VIDEO", 0, 6, Ui.ACCENT_HEADER);
        recorderCodecRow = new ValueRow(this, "Video codec",
                "HEVC is smaller, H.264 plays on more devices", codecText());
        recorderCodecRow.setOnClickListener(v -> showRecorderChoice("Video codec",
                new String[]{"Auto (HEVC when supported)", "H.264"}, codecIndex(), index -> {
                    recorderSettings.codec = index == 0
                            ? RecorderSettings.CODEC_AUTO : RecorderSettings.CODEC_H264;
                }));
        content.addView(recorderCodecRow, matchWrap());

        recorderScaleRow = new ValueRow(this, "Recording size",
                "Share of the game's display resolution", scaleText());
        recorderScaleRow.setOnClickListener(v -> showRecorderChoice("Recording size",
                new String[]{"Full (100%)", "75%", "50%", "25%"},
                indexOf(RecorderSettings.SCALE_PERCENTS, recorderSettings.scalePercent),
                index -> recorderSettings.scalePercent = RecorderSettings.SCALE_PERCENTS[index]));
        content.addView(recorderScaleRow, matchWrap());

        recorderFpsRow = new ValueRow(this, "Frame rate", "Frames per second", fpsText());
        recorderFpsRow.setOnClickListener(v -> showRecorderChoice("Frame rate",
                new String[]{"60 fps", "30 fps", "24 fps"},
                indexOf(RecorderSettings.FPS_VALUES, recorderSettings.fps),
                index -> recorderSettings.fps = RecorderSettings.FPS_VALUES[index]));
        content.addView(recorderFpsRow, matchWrap());

        recorderQualityRow = new ValueRow(this, "Video quality",
                "Video bitrate and file size", qualityText());
        recorderQualityRow.setOnClickListener(v -> showRecorderChoice("Video quality",
                new String[]{"Data saver (50% bitrate)", "Balanced (100% bitrate)",
                        "High (150% bitrate)", "Maximum (200% bitrate)"}, qualityIndex(),
                index -> recorderSettings.quality = new String[]{RecorderSettings.QUALITY_SAVER,
                        RecorderSettings.QUALITY_BALANCED, RecorderSettings.QUALITY_HIGH,
                        RecorderSettings.QUALITY_MAXIMUM}[index]));
        content.addView(recorderQualityRow, matchWrap());

        addSectionHeader(content, "AUDIO", 18, 6, Ui.ACCENT_HEADER);
        recorderAudioRow = addToggleRow(content, "Record game sound",
                "Include the game's mixed sound in the video", recorderSettings.audio,
                (row, checked) -> {
                    recorderSettings.audio = checked;
                    recorderSettings.save(prefs);
                });

        recorderAudioBitrateRow = new ValueRow(this, "Audio quality", "AAC audio bitrate",
                audioBitrateText());
        recorderAudioBitrateRow.setOnClickListener(v -> showRecorderChoice("Audio quality",
                new String[]{"Auto (128 kbps stereo, 64 mono)", "64 kbps", "96 kbps",
                        "128 kbps", "192 kbps"},
                indexOf(RecorderSettings.AUDIO_BITRATES, recorderSettings.audioBitrate),
                index -> recorderSettings.audioBitrate = RecorderSettings.AUDIO_BITRATES[index]));
        content.addView(recorderAudioBitrateRow, matchWrap());

        addSectionHeader(content, "STORAGE AND LIMITS", 18, 6, Ui.ACCENT_HEADER);
        recorderSplitRow = new ValueRow(this, "Split long recordings",
                "Start a new file before the MP4 limit", splitText());
        recorderSplitRow.setOnClickListener(v -> showRecorderChoice("Split long recordings",
                new String[]{"4 GB", "2 GB"}, indexOf(RecorderSettings.SPLIT_GIGABYTES,
                        recorderSettings.splitGb),
                index -> recorderSettings.splitGb = RecorderSettings.SPLIT_GIGABYTES[index]));
        content.addView(recorderSplitRow, matchWrap());

        recorderLimitRow = new ValueRow(this, "Stop after", "Stop cleanly and save the file",
                limitText());
        recorderLimitRow.setOnClickListener(v -> showRecorderChoice("Stop after",
                new String[]{"Off", "1 minute", "5 minutes", "10 minutes", "30 minutes",
                        "60 minutes"},
                indexOf(RecorderSettings.TIME_LIMIT_MINUTES, recorderSettings.timeLimitMin),
                index -> recorderSettings.timeLimitMin =
                        RecorderSettings.TIME_LIMIT_MINUTES[index]));
        content.addView(recorderLimitRow, matchWrap());

        TextView note = footnote(
                "Size is a percentage of the game's display resolution, set on the Display tab. "
                        + "Recordings are saved to GTA-SA/Recordings as MP4 files. The REC indicator "
                        + "is drawn on screen but not in the video. Recording stops by itself when "
                        + "free storage is low. Sound is recorded only when game Sound is on; the "
                        + "microphone is not used.");
        LinearLayout.LayoutParams noteLp = matchWrap();
        noteLp.topMargin = Ui.dpi(18f);
        content.addView(note, noteLp);
        TextView fallbackNote = footnote(
                "If the phone's encoder cannot use a chosen size or frame rate, the recorder uses "
                        + "a smaller size or lower rate and tells you what it used.");
        LinearLayout.LayoutParams fallbackLp = matchWrap();
        fallbackLp.topMargin = Ui.dpi(10f);
        content.addView(fallbackNote, fallbackLp);

        dialog.setContentView(content);
        dialog.addAction("Reset to defaults", LauncherButton.STYLE_SECONDARY, () -> {
            recorderSettings.reset();
            recorderSettings.save(prefs);
            refreshRecorderRows();
            if (toast != null)
                toast.bringToFront();
            toast("Recorder settings reset to defaults");
        }, true);
        dialog.addAction("Close", LauncherButton.STYLE_PRIMARY, null);
        showDialog(dialog);
    }

    private void showRecorderChoice(String title, String[] labels, int selected,
                                    final RecorderChoice action) {
        final LauncherDialog dialog = new LauncherDialog(this).setTitle(title);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            OptionRow row = new OptionRow(this, labels[i]);
            row.setSelected(i == selected);
            row.setShowDivider(i < labels.length - 1);
            row.setOnClickListener(v -> {
                dialog.dismiss();
                if (index != selected) {
                    action.onChosen(index);
                    recorderSettings.save(prefs);
                    refreshRecorderRows();
                }
            });
            list.addView(row, matchWrap());
        }
        dialog.setContentView(list);
        dialog.addAction("Close", LauncherButton.STYLE_GHOST, null);
        showDialog(dialog);
    }

    private void refreshRecorderRows() {
        if (recorderCodecRow != null)
            recorderCodecRow.setValue(codecText());
        if (recorderScaleRow != null)
            recorderScaleRow.setValue(scaleText());
        if (recorderFpsRow != null)
            recorderFpsRow.setValue(fpsText());
        if (recorderQualityRow != null)
            recorderQualityRow.setValue(qualityText());
        if (recorderAudioRow != null)
            recorderAudioRow.setChecked(recorderSettings.audio);
        if (recorderAudioBitrateRow != null)
            recorderAudioBitrateRow.setValue(audioBitrateText());
        if (recorderSplitRow != null)
            recorderSplitRow.setValue(splitText());
        if (recorderLimitRow != null)
            recorderLimitRow.setValue(limitText());
    }

    private String codecText() {
        return RecorderSettings.CODEC_H264.equals(recorderSettings.codec) ? "H.264" : "Auto (HEVC)";
    }

    private int codecIndex() {
        return RecorderSettings.CODEC_H264.equals(recorderSettings.codec) ? 1 : 0;
    }

    private String scaleText() {
        int percent = recorderSettings.scalePercent;
        return percent >= 100 ? "Full (100%)" : percent + "%";
    }

    private String fpsText() {
        return recorderSettings.fps + " fps";
    }

    private int qualityIndex() {
        if (RecorderSettings.QUALITY_SAVER.equals(recorderSettings.quality))
            return 0;
        if (RecorderSettings.QUALITY_HIGH.equals(recorderSettings.quality))
            return 2;
        if (RecorderSettings.QUALITY_MAXIMUM.equals(recorderSettings.quality))
            return 3;
        return 1;
    }

    private String qualityText() {
        if (RecorderSettings.QUALITY_SAVER.equals(recorderSettings.quality))
            return "Data saver";
        if (RecorderSettings.QUALITY_HIGH.equals(recorderSettings.quality))
            return "High";
        if (RecorderSettings.QUALITY_MAXIMUM.equals(recorderSettings.quality))
            return "Maximum";
        return "Balanced";
    }

    private String audioBitrateText() {
        if (recorderSettings.audioBitrate <= 0)
            return "Auto";
        return recorderSettings.audioBitrate / 1000 + " kbps";
    }

    private String splitText() {
        return recorderSettings.splitGb + " GB";
    }

    private String limitText() {
        int minutes = recorderSettings.timeLimitMin;
        if (minutes <= 0)
            return "Off";
        return minutes == 1 ? "1 minute" : minutes + " minutes";
    }

    private static int indexOf(int[] values, int value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == value)
                return i;
        }
        return 0;
    }

    private void showSaveFolder() {
        final String path = saveFolder().getAbsolutePath();
        LauncherDialog dialog = new LauncherDialog(this)
                .setTitle("Save files")
                .setMessage(path + "\n\n"
                        + "The game reads GTASAsf1.b \u2026 GTASAsf8.b from this folder when "
                        + "LOAD GAME opens, and writes your saves here. Copy a PC save into it "
                        + "with any file manager, or tap Import saves.")
                .addAction("Close", LauncherButton.STYLE_GHOST, null)
                .addAction("Import", LauncherButton.STYLE_SECONDARY, this::importSaves)
                .addAction("Copy path", LauncherButton.STYLE_PRIMARY, () -> {
                    ClipboardManager clipboard =
                            (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null)
                        clipboard.setPrimaryClip(ClipData.newPlainText(
                                "GTA SA Port saves", path));
                    toast("Save folder path copied");
                });
        showDialog(dialog);
    }

    private void showMusicFolder() {
        final String path = musicFolder().getAbsolutePath();
        LauncherDialog dialog = new LauncherDialog(this)
                .setTitle("User tracks")
                .setMessage(path + "\n\n"
                        + "Put MP3, OGG or WAV files here (or tap Add music). In the game, "
                        + "choose the User Track Player radio station. The list is rebuilt every "
                        + "time the game starts.")
                .addAction("Close", LauncherButton.STYLE_GHOST, null)
                .addAction("Copy path", LauncherButton.STYLE_PRIMARY, () -> {
                    ClipboardManager clipboard =
                            (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null)
                        clipboard.setPrimaryClip(ClipData.newPlainText(
                                "GTA SA Port user tracks", path));
                    toast("Music folder path copied");
                });
        showDialog(dialog);
    }

    private void showStorageDialog() {
        LauncherDialog dialog = new LauncherDialog(this)
                .setTitle("Storage access")
                .setMessage("GTA SA Port reads your own game files from:\n\n"
                        + currentDir().getAbsolutePath()
                        + "\n\nAndroid needs \"All files access\" for that folder.")
                .addAction("Not now", LauncherButton.STYLE_GHOST, null)
                .addAction("Grant", LauncherButton.STYLE_PRIMARY, this::requestStorageAccess);
        showDialog(dialog);
    }

    private void showFilesDialog(File dir) {
        LauncherDialog dialog = new LauncherDialog(this)
                .setTitle("Game files needed")
                .setMessage("GTA SA Port does not include the game.\n\n"
                        + "Copy your own GTA San Andreas PC v1.0 files into any folder you "
                        + "like, then point the port at it. The default is:\n\n"
                        + dir.getAbsolutePath()
                        + "\n\nThe folder must contain models/, data/, audio/, anim/, text/ and "
                        + "movies/ (at least models/gta3.img and data/gta.dat).\n\n"
                        + "Use a USB cable from a PC or a file manager to copy them, then tap "
                        + "Recheck. If you already put them somewhere else, tap Choose folder.")
                .addAction("Close", LauncherButton.STYLE_GHOST, null)
                .addAction("Choose folder", LauncherButton.STYLE_SECONDARY,
                        this::showFolderPicker)
                .addAction("Recheck", LauncherButton.STYLE_PRIMARY, this::updateStatus);
        showDialog(dialog);
    }

    // ---- touch layout editor --------------------------------------------

    private void showLayoutEditor() {
        if (layoutEditor != null)
            return;
        saveSettings();
        final TouchLayoutEditorView editor =
                new TouchLayoutEditorView(this, TouchLayout.load(prefs), joystickEnabled);
        layoutEditor = editor;
        previewSituation = TouchLayout.SIT_ON_FOOT;
        editor.setPreviewSituation(previewSituation);
        editor.setListener(this::updateEditorChrome);
        rootFrame.addView(editor, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        buildEditorChrome(editor);
        applyChromeInsets();
        updateEditorChrome();
        if (toast != null)
            toast.bringToFront();
        editor.requestFocus();
    }

    private int previewSituation = TouchLayout.SIT_ON_FOOT;

    private void buildEditorChrome(final TouchLayoutEditorView editor) {
        editorChromeHost = new FrameLayout(this);
        editorChromeHost.setClipChildren(false);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        undoButton = new FlatButton(this);
        undoButton.setStyle(FlatButton.STYLE_GREY);
        undoButton.setLabel("Undo");
        undoButton.setOnClickListener(v -> editor.undo());
        redoButton = new FlatButton(this);
        redoButton.setStyle(FlatButton.STYLE_GREY);
        redoButton.setLabel("Redo");
        redoButton.setOnClickListener(v -> editor.redo());
        propsButton = new FlatButton(this);
        propsButton.setStyle(FlatButton.STYLE_GREY);
        propsButton.setLabel("Props");
        propsButton.setOnClickListener(v -> toggleProps());
        addButton = new FlatButton(this);
        addButton.setStyle(FlatButton.STYLE_GREY);
        addButton.setLabel("+ Add");
        addButton.setOnClickListener(v -> showAddScreen());
        saveButton = new FlatButton(this);
        saveButton.setStyle(FlatButton.STYLE_GREEN);
        saveButton.setLabel("Save");
        saveButton.setOnClickListener(v -> saveLayoutAndClose());
        addTopButton(topRow, undoButton);
        addTopButton(topRow, redoButton);
        addTopButton(topRow, propsButton);
        addTopButton(topRow, addButton);
        addTopButton(topRow, saveButton);
        header.addView(topRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dpi(44f)));

        LinearLayout secondRow = new LinearLayout(this);
        secondRow.setOrientation(LinearLayout.HORIZONTAL);
        secondRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams secondLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dpi(34f));
        secondLp.topMargin = Ui.dpi(6f);

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);
        int[] chipWidths = {58, 58, 78, 48, 44, 64, 44};
        chipButtons.clear();
        for (int i = 0; i < TouchLayout.SITUATION_BITS.length; i++) {
            final int bit = TouchLayout.SITUATION_BITS[i];
            FlatButton chip = new FlatButton(this);
            chip.setStyle(FlatButton.STYLE_DARK);
            chip.setPill(true);
            chip.setLabel(TouchLayout.SITUATION_NAMES[i]);
            chip.setActive(bit == previewSituation);
            chip.setOnClickListener(v -> {
                if (layoutEditor != null)
                    layoutEditor.setPreviewSituation(bit);
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    Ui.dpi(chipWidths[i]), ViewGroup.LayoutParams.MATCH_PARENT);
            clp.setMarginEnd(Ui.dpi(5f));
            chipRow.addView(chip, clp);
            chipButtons.add(chip);
        }
        scroll.addView(chipRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        secondRow.addView(scroll, scrollLp);

        restoreButton = new FlatButton(this);
        restoreButton.setStyle(FlatButton.STYLE_DARK);
        restoreButton.setPill(true);
        restoreButton.setLabel("Restore default layout");
        restoreButton.setOnClickListener(v -> confirmRestoreDefault());
        LinearLayout.LayoutParams restoreLp = new LinearLayout.LayoutParams(
                Ui.dpi(152f), ViewGroup.LayoutParams.MATCH_PARENT);
        restoreLp.setMarginStart(Ui.dpi(6f));
        secondRow.addView(restoreButton, restoreLp);

        header.addView(secondRow, secondLp);
        editorChromeHost.addView(header, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP));

        propsPanel = new PropsPanelView(this);
        propsPanel.setVisibility(View.GONE);
        propsPanel.setListener(new PropsPanelView.Listener() {
            @Override
            public void onBeginEdit() {
                if (layoutEditor != null)
                    layoutEditor.beginEdit();
            }

            @Override
            public void onEndEdit() {
                if (layoutEditor != null)
                    layoutEditor.endEdit();
                updateEditorChrome();
            }

            @Override
            public void onLabelChanged(String label) {
                if (layoutEditor != null)
                    layoutEditor.setLabelLive(label);
            }

            @Override
            public void onSizeChanged(float heightFraction) {
                if (layoutEditor == null)
                    return;
                layoutEditor.setSizeLive(heightFraction);
                if (layoutEditor.isJoystickSelected())
                    propsPanel.setJoystickSize(heightFraction);
            }

            @Override
            public void onOpacityChanged(float opacity) {
                if (layoutEditor == null)
                    return;
                layoutEditor.setOpacityLive(opacity);
                if (layoutEditor.isJoystickSelected())
                    propsPanel.setJoystickOpacity(opacity);
            }

            @Override
            public void onToggleChanged(boolean toggle) {
                if (layoutEditor != null)
                    layoutEditor.setToggleLive(toggle);
            }

            @Override
            public void onSituationChanged(int bit, boolean on) {
                if (layoutEditor != null)
                    layoutEditor.setSituationLive(bit, on);
                updateEditorChrome();
            }

            @Override
            public void onDuplicate() {
                if (layoutEditor != null) {
                    layoutEditor.duplicateSelected();
                    updateEditorChrome();
                }
            }

            @Override
            public void onDelete() {
                if (layoutEditor != null) {
                    layoutEditor.deleteSelected();
                    closePropsPanel();
                    updateEditorChrome();
                }
            }
        });
        editorChromeHost.addView(propsPanel, new FrameLayout.LayoutParams(
                Ui.dpi(340f), Ui.dpi(260f), Gravity.BOTTOM | Gravity.END));
        editorChromeHost.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob)
                -> updatePropsPanelSize());

        rootFrame.addView(editorChromeHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void addTopButton(LinearLayout row, FlatButton button) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp.setMarginStart(Ui.dpi(3f));
        lp.setMarginEnd(Ui.dpi(3f));
        row.addView(button, lp);
    }

    private void updatePropsPanelSize() {
        if (editorChromeHost == null || propsPanel == null)
            return;
        int w = editorChromeHost.getWidth();
        int h = editorChromeHost.getHeight();
        if (w <= 0 || h <= 0)
            return;
        int headerH = Ui.dpi(44f) + Ui.dpi(6f) + Ui.dpi(34f);
        int availW = w - editorChromeHost.getPaddingLeft() - editorChromeHost.getPaddingRight();
        int availH = h - editorChromeHost.getPaddingTop() - editorChromeHost.getPaddingBottom()
                - headerH - Ui.dpi(8f);
        int panelW = Math.max(Ui.dpi(250f), Math.min(Ui.dpi(360f), Math.round(availW * 0.44f)));
        int panelH = Math.max(Ui.dpi(180f), availH);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                panelW, panelH, Gravity.BOTTOM | Gravity.END);
        propsPanel.setLayoutParams(lp);
    }

    private void updateEditorChrome() {
        if (layoutEditor == null || editorChromeHost == null)
            return;
        undoButton.setEnabled(layoutEditor.canUndo());
        redoButton.setEnabled(layoutEditor.canRedo());
        propsButton.setEnabled(layoutEditor.hasSelection());
        for (int i = 0; i < chipButtons.size(); i++)
            chipButtons.get(i).setActive(
                    TouchLayout.SITUATION_BITS[i] == layoutEditor.previewSituation());
        if (propsOpen) {
            if (!layoutEditor.hasSelection()) {
                closePropsPanel();
            } else {
                String key = layoutEditor.isJoystickSelected()
                        ? "joystick" : layoutEditor.selectedButton().id;
                if (!key.equals(panelBoundKey) || propsPanel.getVisibility() != View.VISIBLE) {
                    panelBoundKey = key;
                    if (layoutEditor.isJoystickSelected()) {
                        propsPanel.setJoystickSize(layoutEditor.layout().joystick().size);
                        propsPanel.setJoystickOpacity(layoutEditor.layout().joystick().opacity);
                        propsPanel.bind(null, true);
                    } else {
                        propsPanel.bind(layoutEditor.selectedButton(), false);
                    }
                    propsPanel.setVisibility(View.VISIBLE);
                    updatePropsPanelSize();
                } else if (layoutEditor.isJoystickSelected()) {
                    propsPanel.setJoystickSize(layoutEditor.layout().joystick().size);
                    propsPanel.setJoystickOpacity(layoutEditor.layout().joystick().opacity);
                    propsPanel.invalidate();
                } else {
                    propsPanel.invalidate();
                }
            }
        } else if (propsPanel != null) {
            propsPanel.setVisibility(View.GONE);
        }
        propsButton.setActive(propsOpen);
    }

    private void toggleProps() {
        if (layoutEditor == null || !layoutEditor.hasSelection())
            return;
        propsOpen = !propsOpen;
        if (propsOpen) {
            panelBoundKey = null;
            propsPanel.setVisibility(View.VISIBLE);
        } else {
            closePropsPanel();
        }
        updateEditorChrome();
    }

    private void closePropsPanel() {
        propsOpen = false;
        panelBoundKey = null;
        if (propsPanel != null) {
            propsPanel.finishNameEdit();
            propsPanel.setVisibility(View.GONE);
        }
        if (propsButton != null)
            propsButton.setActive(false);
    }

    private void saveLayoutAndClose() {
        if (layoutEditor == null)
            return;
        if (!layoutEditor.layout().save(prefs)) {
            toastLong("Could not save the touch layout. Try again.");
            return;
        }
        layoutEditor.markSaved();
        closeLayoutEditor();
        toast("Touch layout saved");
    }

    private void requestLeaveEditor() {
        if (layoutEditor == null)
            return;
        if (!layoutEditor.hasUnsavedChanges()) {
            closeLayoutEditor();
            return;
        }
        showEditorDialog("Leave without saving?",
                "Your changes to the layout are not saved.",
                new String[]{"Keep editing", "Discard", "Save"},
                new int[]{LauncherButton.STYLE_GHOST, LauncherButton.STYLE_DESTRUCTIVE,
                        LauncherButton.STYLE_PRIMARY},
                new Runnable[]{
                        this::dismissEditorDialog,
                        () -> {
                            dismissEditorDialog();
                            closeLayoutEditor();
                        },
                        () -> {
                            dismissEditorDialog();
                            saveLayoutAndClose();
                        }
                });
    }

    private void confirmRestoreDefault() {
        if (layoutEditor == null)
            return;
        showEditorDialog("Restore default layout?",
                "Every button is replaced by the default keyboard and mouse layout. You can Undo this.",
                new String[]{"Cancel", "Restore"},
                new int[]{LauncherButton.STYLE_GHOST, LauncherButton.STYLE_PRIMARY},
                new Runnable[]{
                        this::dismissEditorDialog,
                        () -> {
                            dismissEditorDialog();
                            if (layoutEditor != null) {
                                closePropsPanel();
                                joystickEnabled = true;
                                if (joystickRow != null)
                                    joystickRow.setChecked(true);
                                layoutEditor.setJoystickEnabled(true);
                                layoutEditor.restoreDefault();
                                updateEditorChrome();
                            }
                        }
                });
    }

    private void showEditorDialog(String title, String message, String[] labels, int[] styles,
                                  Runnable[] actions) {
        dismissEditorDialog();
        final LauncherDialog dialog = new LauncherDialog(this)
                .setTitle(title)
                .setMessage(message)
                .setOverlayHost(rootFrame);
        dialog.setOnDismissListener(() -> {
            if (editorDialog == dialog)
                editorDialog = null;
        });
        if (labels != null) {
            for (int i = 0; i < labels.length; i++) {
                int style = styles != null && i < styles.length ? styles[i]
                        : LauncherButton.STYLE_SECONDARY;
                Runnable action = actions != null && i < actions.length ? actions[i] : null;
                dialog.addAction(labels[i], style, action);
            }
        }
        editorDialog = dialog;
        dialog.show();
    }

    private void dismissEditorDialog() {
        if (editorDialog != null) {
            LauncherDialog dialog = editorDialog;
            editorDialog = null;
            dialog.dismiss();
        }
    }

    private void closeLayoutEditor() {
        if (layoutEditor == null)
            return;
        dismissEditorDialog();
        closeAddScreen();
        if (propsPanel != null)
            propsPanel.finishNameEdit();
        if (editorChromeHost != null)
            rootFrame.removeView(editorChromeHost);
        rootFrame.removeView(layoutEditor);
        layoutEditor = null;
        editorChromeHost = null;
        propsPanel = null;
        propsOpen = false;
        panelBoundKey = null;
        undoButton = null;
        redoButton = null;
        propsButton = null;
        addButton = null;
        saveButton = null;
        restoreButton = null;
        chipButtons.clear();
        if (toast != null)
            toast.bringToFront();
    }

    private void showAddScreen() {
        if (layoutEditor == null || addView != null)
            return;
        if (propsPanel != null)
            propsPanel.finishNameEdit();
        final KeyAddView view = new KeyAddView(this);
        addView = view;
        view.setSafeInsets(insetLeft, insetTop, insetRight, insetBottom);
        view.setListener(new KeyAddView.Listener() {
            @Override
            public void onPick(KeyCatalog.KeyCap cap) {
                if (layoutEditor != null)
                    layoutEditor.addButton(KeyCatalog.newButton(cap));
                closeAddScreen();
                updateEditorChrome();
            }

            @Override
            public void onClose() {
                closeAddScreen();
            }
        });
        rootFrame.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (toast != null)
            toast.bringToFront();
    }

    private void closeAddScreen() {
        if (addView != null) {
            KeyAddView view = addView;
            addView = null;
            rootFrame.removeView(view);
        }
    }

    // ---- game files and access -------------------------------------------

    private File currentDir() {
        String path = gameFolderPath != null ? gameFolderPath.trim() : "";
        if (path.isEmpty())
            path = LauncherSettings.DEFAULT_DIR;
        return new File(path);
    }

    private boolean gameFilesPresent(File dir) {
        return new File(dir, "models/gta3.img").isFile()
                && new File(dir, "data/gta.dat").isFile();
    }

    private boolean hasStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30)
            return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void startGame() {
        if (launching)
            return;
        saveSettings();
        File dir = currentDir();
        if (!hasStorageAccess()) {
            updateStatus();
            showStorageDialog();
            return;
        }
        if (!gameFilesPresent(dir)) {
            updateStatus();
            showFilesDialog(dir);
            return;
        }
        if (!writeLauncherConf(dir))
            return;
        launching = true;
        if (snowView != null)
            snowView.pause();
        if (sceneView != null)
            sceneView.releaseCache();
        updatePlayState();
        startActivity(new Intent(this, GameActivity.class));
    }

    private void saveSettings() {
        if (prefs == null)
            return;
        int[] size = selectedResolution();
        prefs.edit()
                .putString(LauncherSettings.KEY_DIR, currentDir().getAbsolutePath())
                .putString(LauncherSettings.KEY_RESOLUTION, size[0] + "x" + size[1])
                .putBoolean(LauncherSettings.KEY_FULLSCREEN, fullscreen)
                .putString(LauncherSettings.KEY_RENDERER, LauncherSettings.RENDERER)
                .putBoolean(LauncherSettings.KEY_FPS, fpsCounter)
                .putBoolean(LauncherSettings.KEY_CHEATS, cheatsEnabled)
                .putBoolean(LauncherSettings.KEY_CONTROLS, showControls)
                .putBoolean(LauncherSettings.KEY_JOYSTICK, joystickEnabled)
                .putBoolean(LauncherSettings.KEY_AUDIO, audio)
                .putInt(LauncherSettings.KEY_LOOK_SENSITIVITY, lookSensitivity)
                .putBoolean(LauncherSettings.KEY_LOOK_INVERT_X, invertX)
                .putBoolean(LauncherSettings.KEY_LOOK_INVERT_Y, invertY)
                .putBoolean(LauncherSettings.KEY_GYRO, gyroAim)
                .putInt(LauncherSettings.KEY_GYRO_SENSITIVITY_X, gyroSensitivityX)
                .putInt(LauncherSettings.KEY_GYRO_SENSITIVITY_Y, gyroSensitivityY)
                .putBoolean(LauncherSettings.KEY_GYRO_INVERT_X, gyroInvertX)
                .putBoolean(LauncherSettings.KEY_GYRO_INVERT_Y, gyroInvertY)
                .putString(LauncherSettings.KEY_SHADOWS, selectedShadows())
                .apply();
        recorderSettings.save(prefs);
    }

    /** The native entry point (main.c) reads these before starting the game. */
    private boolean writeLauncherConf(File dir) {
        int[] size = selectedResolution();
        StringBuilder out = new StringBuilder();
        out.append("datadir=").append(dir.getAbsolutePath()).append('\n');
        out.append("resolution=").append(size[0]).append('x').append(size[1]).append('\n');
        out.append("fullscreen=").append(fullscreen ? 1 : 0).append('\n');
        out.append("renderer=").append(LauncherSettings.RENDERER).append('\n');
        out.append("audio=").append(audio ? "on" : "off").append('\n');
        out.append("shadows=").append(selectedShadows()).append('\n');
        try (FileWriter writer = new FileWriter(new File(getFilesDir(), "launcher.conf"))) {
            writer.write(out.toString());
            return true;
        } catch (IOException e) {
            toastLong("Could not write the launcher settings: " + e.getMessage());
            return false;
        }
    }

    // ---- the community servers --------------------------------------------

    private void openInvite(String invite) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://discord.gg/" + invite)));
        } catch (ActivityNotFoundException e) {
            toastLong("No browser or Discord app found. The invite is discord.gg/" + invite);
        }
    }

    // ---- save files ---------------------------------------------------------

    private File saveFolder() {
        return new File(currentDir(), "user");
    }

    private void importSaves() {
        if (!hasStorageAccess()) {
            updateStatus();
            showStorageDialog();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(intent, REQUEST_IMPORT_SAVES);
        } catch (ActivityNotFoundException e) {
            toastLong("No file picker found on this device");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode != REQUEST_IMPORT_SAVES && requestCode != REQUEST_ADD_MUSIC)
                || resultCode != RESULT_OK || data == null)
            return;
        List<Uri> uris = new ArrayList<Uri>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++)
                uris.add(clip.getItemAt(i).getUri());
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (requestCode == REQUEST_IMPORT_SAVES) {
            int copied = copySaves(uris);
            if (copied > 0)
                toastLong("Imported " + copied + " save" + (copied == 1 ? "" : "s")
                        + " into " + saveFolder().getAbsolutePath());
        } else {
            int[] copied = copyMusic(uris);
            String text = copied[0] == 0 ? "No music added"
                    : "Added " + copied[0] + " track" + (copied[0] == 1 ? "" : "s");
            if (copied[1] > 0)
                text += " \u00b7 skipped " + copied[1] + " file"
                        + (copied[1] == 1 ? "" : "s") + " (only MP3, OGG and WAV play)";
            toastLong(text);
        }
    }

    /** Copies picked files into the save folder as GTASAsf1.b … GTASAsf8.b. */
    private int copySaves(List<Uri> uris) {
        File folder = saveFolder();
        if (!folder.isDirectory() && !folder.mkdirs()) {
            toastLong("Could not create " + folder.getAbsolutePath()
                    + ". Grant storage access.");
            return 0;
        }
        int copied = 0;
        for (Uri uri : uris) {
            String name = displayName(uri);
            int slot = saveSlot(name);
            if (slot < 0)
                slot = firstFreeSlot(folder);
            if (slot < 0) {
                toastLong("All eight save slots are full. Delete one first.");
                break;
            }
            File target = new File(folder, "GTASAsf" + slot + ".b");
            InputStream in = null;
            OutputStream out = null;
            try {
                in = getContentResolver().openInputStream(uri);
                if (in == null)
                    throw new IOException("no stream");
                out = new FileOutputStream(target);
                byte[] buffer = new byte[16384];
                int count;
                while ((count = in.read(buffer)) > 0)
                    out.write(buffer, 0, count);
                copied++;
            } catch (IOException e) {
                toastLong("Could not read " + name + ": " + e.getMessage());
            } finally {
                closeQuietly(in);
                closeQuietly(out);
            }
        }
        return copied;
    }

    private void exportSaves() {
        File folder = saveFolder();
        File outDir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), "GTA-SA-Port/saves");
        if (!outDir.isDirectory() && !outDir.mkdirs()) {
            toastLong("Could not create " + outDir.getAbsolutePath());
            return;
        }
        File[] files = folder.listFiles();
        int copied = 0;
        if (files != null) {
            for (File file : files) {
                if (!file.isFile() || saveSlot(file.getName()) < 0)
                    continue;
                InputStream in = null;
                OutputStream out = null;
                try {
                    in = new FileInputStream(file);
                    out = new FileOutputStream(new File(outDir, file.getName()));
                    byte[] buffer = new byte[16384];
                    int count;
                    while ((count = in.read(buffer)) > 0)
                        out.write(buffer, 0, count);
                    copied++;
                } catch (IOException e) {
                    // one unreadable save must not stop the rest
                } finally {
                    closeQuietly(in);
                    closeQuietly(out);
                }
            }
        }
        toastLong(copied == 0 ? "No saves to export yet"
                : "Exported " + copied + " save" + (copied == 1 ? "" : "s") + " to "
                        + outDir.getAbsolutePath());
    }

    // ---- music (the PC's User Track Player) ---------------------------------

    private File musicFolder() {
        return new File(saveFolder(), "User Tracks");
    }

    private void addMusic() {
        if (!hasStorageAccess()) {
            updateStatus();
            showStorageDialog();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "audio/mpeg", "audio/mp3", "audio/ogg", "application/ogg",
                "audio/wav", "audio/wave", "audio/x-wav"});
        try {
            startActivityForResult(intent, REQUEST_ADD_MUSIC);
        } catch (ActivityNotFoundException e) {
            toastLong("No file picker found on this device");
        }
    }

    /** Copies picked audio files into User Tracks: {added, skipped}. */
    private int[] copyMusic(List<Uri> uris) {
        File folder = musicFolder();
        if (!folder.isDirectory() && !folder.mkdirs()) {
            toastLong("Could not create " + folder.getAbsolutePath()
                    + ". Grant storage access.");
            return new int[]{0, uris.size()};
        }
        int copied = 0;
        int skipped = 0;
        for (Uri uri : uris) {
            String name = displayName(uri);
            if (!isMusicFile(name)) {
                skipped++;
                continue;
            }
            String clean = new File(name).getName().replace('\\', '_');
            if (clean.isEmpty() || clean.equals(".") || clean.equals(".."))
                clean = "track" + (copied + 1) + ".mp3";
            File target = uniqueMusicFile(folder, clean);
            InputStream in = null;
            OutputStream out = null;
            try {
                in = getContentResolver().openInputStream(uri);
                if (in == null)
                    throw new IOException("no stream");
                out = new FileOutputStream(target);
                byte[] buffer = new byte[16384];
                int count;
                while ((count = in.read(buffer)) > 0)
                    out.write(buffer, 0, count);
                copied++;
            } catch (IOException e) {
                skipped++;
                if (target.isFile())
                    target.delete();
                toastLong("Could not read " + name + ": " + e.getMessage());
            } finally {
                closeQuietly(in);
                closeQuietly(out);
            }
        }
        return new int[]{copied, skipped};
    }

    private static boolean isMusicFile(String name) {
        if (name == null)
            return false;
        String lower = name.toLowerCase(Locale.US);
        return lower.endsWith(".mp3") || lower.endsWith(".ogg") || lower.endsWith(".wav");
    }

    /** "song.mp3", then "song (2).mp3" if it is already there. */
    private static File uniqueMusicFile(File folder, String name) {
        File target = new File(folder, name);
        if (!target.exists())
            return target;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        for (int i = 2; i < 1000; i++) {
            target = new File(folder, base + " (" + i + ")" + extension);
            if (!target.exists())
                return target;
        }
        return new File(folder, base + " (new)" + extension);
    }

    /** GTASAsfN.b (any case) -> N, though GTASA's own are 1…8; -1 for anything else. */
    private static int saveSlot(String name) {
        if (name == null)
            return -1;
        String lower = name.toLowerCase(Locale.US);
        if (!lower.startsWith("gtasasf") || !lower.endsWith(".b"))
            return -1;
        String digits = lower.substring(7, lower.length() - 2);
        if (digits.length() != 1)
            return -1;
        char digit = digits.charAt(0);
        if (digit < '1' || digit > '8')
            return -1;
        return digit - '0';
    }

    private static int firstFreeSlot(File folder) {
        for (int slot = 1; slot <= 8; slot++) {
            if (!new File(folder, "GTASAsf" + slot + ".b").exists())
                return slot;
        }
        return -1;
    }

    private String displayName(Uri uri) {
        String name = null;
        android.database.Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, null, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (column >= 0)
                    name = cursor.getString(column);
            }
        } catch (Exception e) {
            // fall through to the URI's own name
        } finally {
            if (cursor != null)
                cursor.close();
        }
        return name != null ? name : uri.getLastPathSegment();
    }

    private static void closeQuietly(java.io.Closeable stream) {
        if (stream != null) {
            try {
                stream.close();
            } catch (IOException e) {
                // nothing to do
            }
        }
    }

    // ---- the installed build and the log ----------------------------------

    private String installedVersion() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName + " (" + info.versionCode + ")";
        } catch (Exception e) {
            return "unknown";
        }
    }

    private File logFile() {
        File inGame = new File(currentDir(), "port.log");
        File fallback = new File(LauncherSettings.DEFAULT_DIR, "port.log");
        if (inGame.isFile() && (!fallback.isFile() || inGame.length() >= fallback.length()))
            return inGame;
        return fallback.isFile() ? fallback : inGame;
    }

    private void copyLog() {
        File file = logFile();
        if (!file.isFile() || file.length() == 0) {
            toastLong("No log yet. Start the game once, then copy it.");
            return;
        }
        StringBuilder out = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            char[] buffer = new char[8192];
            int n;
            while ((n = reader.read(buffer)) > 0)
                out.append(buffer, 0, n);
        } catch (IOException e) {
            toastLong("Could not read " + file + ": " + e.getMessage());
            return;
        }
        if (out.length() > 200000)
            out.delete(0, out.length() - 200000);
        ClipboardManager clipboard = (ClipboardManager) getSystemService(
                Context.CLIPBOARD_SERVICE);
        if (clipboard != null)
            clipboard.setPrimaryClip(ClipData.newPlainText("GTA SA Port log", out.toString()));
        toastLong("Log copied (" + out.length() + " chars) from " + file.getAbsolutePath());
    }

    // ---- storage access --------------------------------------------------

    private void requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
            intent.setData(Uri.parse("package:" + getPackageName()));
            try {
                startActivity(intent);
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                    REQUEST_STORAGE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQUEST_STORAGE)
            updateStatus();
    }

    // ---- choosing the game folder ----------------------------------------

    private File pickerStart() {
        File dir = currentDir();
        while (dir != null && !dir.isDirectory())
            dir = dir.getParentFile();
        if (dir == null)
            dir = Environment.getExternalStorageDirectory();
        return dir;
    }

    private void showFolderPicker() {
        if (searching) {
            cancelAutoSearch();
            updateStatus();
        }
        dismissDialogs();
        new FolderPicker().show(pickerStart());
    }

    /**
     * The game folder if it is already somewhere obvious, so a player who
     * extracted the files into Download or made "GTA San Andreas" does not have
     * to type the path. Looks at the usual names first, then one level deep.
     */
    private File findGameFolder() {
        File ext = Environment.getExternalStorageDirectory();
        String[] names = {"GTA-SA", "GTA SA", "GTA San Andreas", "GTASA", "gta-sa",
                "gta sa", "GTA_SA", "San Andreas", "GTA", "gtasa"};
        List<File> candidates = new ArrayList<File>();
        candidates.add(ext);
        for (String name : names)
            candidates.add(new File(ext, name));
        for (String parent : new String[]{"Download", "Documents", "Games", "GTA"}) {
            File dir = new File(ext, parent);
            candidates.add(dir);
            for (String name : names)
                candidates.add(new File(dir, name));
        }
        for (File dir : candidates) {
            if (dir.isDirectory() && gameFilesPresent(dir))
                return dir;
        }
        int[] budget = {300};
        for (String parent : new String[]{"", "Download", "Documents"}) {
            File found = scanForGameFolder(parent.isEmpty() ? ext : new File(ext, parent),
                    1, budget);
            if (found != null)
                return found;
        }
        return null;
    }

    private static boolean skipWhenScanning(String name) {
        return name.startsWith(".") || name.equals("Android") || name.equals("DCIM")
                || name.equals("Music") || name.equals("Movies") || name.equals("Pictures")
                || name.equals("Podcasts") || name.equals("Ringtones") || name.equals("Alarms")
                || name.equals("Notifications") || name.equals("Recordings");
    }

    private File scanForGameFolder(File dir, int depth, int[] budget) {
        File[] entries = dir.listFiles();
        if (entries == null)
            return null;
        for (File entry : entries) {
            if (budget[0]-- <= 0)
                return null;
            String name = entry.getName();
            if (!entry.isDirectory() || skipWhenScanning(name))
                continue;
            if (gameFilesPresent(entry))
                return entry;
            if (depth > 0) {
                File found = scanForGameFolder(entry, depth - 1, budget);
                if (found != null)
                    return found;
            }
        }
        return null;
    }

    /** Prefills the current folder when the saved folder is wrong but the files are obvious. */
    private boolean autoDetectGameFolder() {
        if (gameFilesPresent(currentDir()))
            return true;
        File found = findGameFolder();
        if (found == null)
            return false;
        gameFolderPath = found.getAbsolutePath();
        toastLong("Found the game files in " + found.getAbsolutePath());
        return true;
    }

    /** A simple in-app folder browser, so nobody has to type a path by hand. */
    private final class FolderPicker {
        private final File[] dir = new File[1];
        private PathBoxView pathView;
        private ChecklistRow stateView;
        private LauncherButton upButton;
        private LinearLayout listView;
        private LauncherDialog dialog;

        void show(File start) {
            dir[0] = start;

            LinearLayout content = new LinearLayout(GateActivity.this);
            content.setOrientation(LinearLayout.VERTICAL);

            LinearLayout topRow = new LinearLayout(GateActivity.this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);
            pathView = new PathBoxView(GateActivity.this);
            pathView.setClickable(false);
            pathView.setFocusable(false);
            LinearLayout.LayoutParams pathLp = new LinearLayout.LayoutParams(
                    0, Ui.dpi(54f), 1f);
            pathLp.setMarginEnd(Ui.dpi(8f));
            topRow.addView(pathView, pathLp);

            upButton = new LauncherButton(GateActivity.this);
            upButton.setStyle(LauncherButton.STYLE_SECONDARY);
            upButton.setLabel("Up");
            upButton.setOnClickListener(v -> {
                File parent = dir[0].getParentFile();
                if (parent != null) {
                    dir[0] = parent;
                    refresh();
                }
            });
            LinearLayout.LayoutParams upLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dpi(54f));
            upLp.setMarginEnd(Ui.dpi(8f));
            topRow.addView(upButton, upLp);
            LauncherButton newFolder = new LauncherButton(GateActivity.this);
            newFolder.setStyle(LauncherButton.STYLE_SECONDARY);
            newFolder.setLabel("New folder");
            newFolder.setOnClickListener(v -> newFolderDialog());
            topRow.addView(newFolder, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dpi(54f)));
            content.addView(topRow, matchWrap());

            stateView = new ChecklistRow(GateActivity.this, "");
            stateView.setActionable(false);
            LinearLayout.LayoutParams stateLp = matchWrap();
            stateLp.topMargin = Ui.dpi(8f);
            stateLp.bottomMargin = Ui.dpi(8f);
            content.addView(stateView, stateLp);

            listView = new LinearLayout(GateActivity.this);
            listView.setOrientation(LinearLayout.VERTICAL);
            content.addView(listView, matchWrap());

            dialog = new LauncherDialog(GateActivity.this)
                    .setTitle("Choose the game folder")
                    .setContentView(content)
                    .addAction("Cancel", LauncherButton.STYLE_GHOST, null)
                    .addAction("Use this folder", LauncherButton.STYLE_PRIMARY, () -> {
                        cancelAutoSearch();
                        gameFolderPath = dir[0].getAbsolutePath();
                        updateStatus();
                    });
            refresh();
            showDialog(dialog);
        }

        void refresh() {
            pathView.setPath(dir[0].getAbsolutePath());
            pathView.setContentDescription("Current folder: " + dir[0].getAbsolutePath());
            boolean valid = gameFilesPresent(dir[0]);
            stateView.setState(valid ? ChecklistRow.STATE_SUCCESS : ChecklistRow.STATE_WARNING,
                    valid ? "Game files found here"
                            : "No models/gta3.img and data/gta.dat here yet");
            upButton.setEnabled(dir[0].getParentFile() != null);
            listView.removeAllViews();
            if (dialog != null)
                dialog.scrollToTop();

            File[] entries = dir[0].listFiles();
            if (entries == null) {
                addMessage("Cannot read this folder \u2014 grant storage access first");
                return;
            }
            List<File> dirs = new ArrayList<File>();
            for (File entry : entries) {
                if (entry.isDirectory() && !entry.getName().startsWith("."))
                    dirs.add(entry);
            }
            Collections.sort(dirs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            if (dirs.size() > 300)
                dirs = new ArrayList<File>(dirs.subList(0, 300));
            if (dirs.isEmpty()) {
                addMessage("No subfolders here");
                return;
            }
            for (final File entry : dirs) {
                OptionRow row = new OptionRow(GateActivity.this, entry.getName());
                if (gameFilesPresent(entry)) {
                    row.setCaption("GAME FILES");
                    row.setTrailingCheck(Ui.STATUS_SUCCESS);
                }
                row.setOnClickListener(v -> {
                    dir[0] = entry;
                    refresh();
                });
                listView.addView(row, matchWrap());
            }
        }

        private void addMessage(String message) {
            OptionRow row = new OptionRow(GateActivity.this, message);
            row.setActionable(false);
            row.setShowDivider(false);
            listView.addView(row, matchWrap());
        }

        void newFolderDialog() {
            final File parent = dir[0];
            final LauncherEditText input = new LauncherEditText(GateActivity.this);
            input.setHint("Folder name, e.g. GTA-SA");
            LauncherDialog create = new LauncherDialog(GateActivity.this)
                    .setTitle("New folder")
                    .setMessage("Create a folder in\n" + parent.getAbsolutePath())
                    .setContentView(input)
                    .addAction("Cancel", LauncherButton.STYLE_GHOST, null)
                    .addAction("Create", LauncherButton.STYLE_PRIMARY, () -> {
                        String name = input.getText().toString().trim();
                        if (name.isEmpty()) {
                            showCreateError("Enter a folder name.");
                            return;
                        }
                        if (name.contains("/") || name.contains("\\") || name.equals(".")
                                || name.equals("..")) {
                            showCreateError("Use a plain folder name without slashes.");
                            return;
                        }
                        File created = new File(parent, name);
                        if (created.isDirectory() || created.mkdir()) {
                            dir[0] = created;
                            refresh();
                        } else {
                            showCreateError("Could not create the folder here. Grant storage "
                                    + "access or pick another place.");
                        }
                    })
                    .setInitialFocus(input, true);
            showDialog(create);
        }

        private void showCreateError(String message) {
            LauncherDialog error = new LauncherDialog(GateActivity.this)
                    .setTitle("Could not create folder")
                    .setMessage(message)
                    .addAction("OK", LauncherButton.STYLE_PRIMARY, null);
            showDialog(error);
        }
    }
}
