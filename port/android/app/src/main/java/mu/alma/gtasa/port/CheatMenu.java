package mu.alma.gtasa.port;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

import mu.alma.gtasa.port.ui.CheatButton;
import mu.alma.gtasa.port.ui.CheatSwatchView;
import mu.alma.gtasa.port.ui.Ui;

/** The in-game cheat trigger and the dark right-side panel it opens. */
public final class CheatMenu {
    // Keep in step with platform/cheat_tools.cpp.
    private static final int CMD_TOGGLE_GOD = 1;
    private static final int CMD_TOGGLE_NEVER_WANTED = 2;
    private static final int CMD_TOGGLE_SPRINT = 3;
    private static final int CMD_MAX_HEALTH = 4;
    private static final int CMD_ADD_MONEY = 5;
    private static final int CMD_CLEAR_WANTED = 6;
    private static final int CMD_JETPACK = 7;
    private static final int CMD_TOGGLE_INF_AMMO = 8;
    private static final int CMD_GIVE_WEAPON = 9;
    private static final int CMD_GIVE_ALL_WEAPONS = 10;
    private static final int CMD_SPAWN_VEHICLE = 11;
    private static final int CMD_SET_VEHICLE_COLOR = 12;
    private static final int CMD_REPAIR_VEHICLE = 13;
    private static final int CMD_TOGGLE_UNBREAKABLE = 14;
    private static final int CMD_SET_WEATHER = 15;
    private static final int CMD_SET_HOUR = 16;
    private static final int CMD_RESET_ALL = 17;
    private static final int CMD_SET_WANTED = 18;
    private static final int CMD_TOGGLE_WANTED_LOCK = 19;
    private static final int CMD_TOGGLE_HEALTH_CAP = 20;
    private static final int CMD_TOGGLE_SUPER_PUNCH = 21;
    private static final int CMD_TOGGLE_NO_FALL_DROWN = 22;
    private static final int CMD_SET_RUN_SPEED = 23;
    private static final int CMD_TOGGLE_FREEZE = 24;
    private static final int CMD_FLIP_VEHICLE = 25;
    private static final int CMD_SPEED_BOOST = 26;
    private static final int CMD_HYDRAULIC_JUMP = 27;
    private static final int CMD_TOGGLE_FLY_CARS = 28;
    private static final int CMD_TOGGLE_LOCK_DOORS = 29;
    private static final int CMD_DELETE_SPAWNED_VEHICLE = 30;
    private static final int CMD_MAX_WEAPON_SKILL = 31;
    private static final int CMD_TOGGLE_NO_RELOAD = 32;
    private static final int CMD_TOGGLE_EXPLOSIVE_BULLETS = 33;
    private static final int CMD_TOGGLE_RAPID_FIRE = 34;
    private static final int CMD_GIVE_STARTER_KIT = 35;
    private static final int CMD_GIVE_FULL_KIT = 36;
    private static final int CMD_SET_PED_DENSITY = 37;
    private static final int CMD_SET_TRAFFIC_DENSITY = 38;
    private static final int CMD_TOGGLE_RIOT = 39;
    private static final int CMD_CLEAR_TRAFFIC = 40;
    private static final int CMD_SET_TIME_SPEED = 41;
    private static final int CMD_SHOW_ALL_MAP_ICONS = 42;
    private static final int CMD_SPAWN_HEALTH_PICKUP = 43;
    private static final int CMD_RESTORE_SAVED = 44;

    private static final int RESULT_OK = 1;
    private static final int RESULT_NO_VEHICLE = 2;
    private static final int RESULT_SPAWN_FAILED = 3;
    private static final int RESULT_UNAVAILABLE = 4;
    private static final int RESULT_LEAVE_VEHICLE = 5;
    private static final int RESULT_DISABLED = 6;

    // eWeaponType values from WeaponInfo.h.
    private static final int WEAPON_DESERT_EAGLE = 24;
    private static final int WEAPON_SHOTGUN = 25;
    private static final int WEAPON_MP5 = 29;
    private static final int WEAPON_AK47 = 30;
    private static final int WEAPON_M4 = 31;
    private static final int WEAPON_SNIPERRIFLE = 34;
    private static final int WEAPON_ROCKETLAUNCHER = 35;
    private static final int WEAPON_MINIGUN = 38;

    private static final int TAB_PLAYER = 0;
    private static final int TAB_VEHICLE = 1;
    private static final int TAB_WEAPONS = 2;
    private static final int TAB_WORLD = 3;
    private static final String[] TAB_LABELS = {"Player", "Vehicle", "Weapons", "World"};

    private static final String[] CATEGORY_LABELS = {"Sports", "Sedans", "Off-road", "Bikes", "Air & sea"};
    private static final String[][] VEHICLE_NAMES = {
        {"Infernus", "Cheetah", "Banshee", "Turismo", "Bullet", "Super GT", "Elegy", "Sultan"},
        {"Admiral", "Buffalo", "Esperanto", "Merit", "Premier", "Sentinel", "Stretch", "Taxi"},
        {"Bandito", "BF Injection", "Monster", "Quadbike", "Sandking", "Huntley", "Rancher", "Mesa"},
        {"Faggio", "NRG-500", "PCJ-600", "Sanchez", "Freeway", "Wayfarer", "Mountain Bike", "BMX"},
        {"Hydra", "Hunter", "Maverick", "Dodo", "Stunt Plane", "Jetmax", "Squalo", "Vortex"}
    };
    private static final int[][] VEHICLE_MODELS = {
        {411, 415, 429, 451, 541, 506, 562, 560},
        {445, 402, 419, 551, 426, 405, 409, 420},
        {568, 424, 444, 471, 495, 579, 489, 500},
        {462, 522, 461, 468, 463, 586, 510, 481},
        {520, 425, 487, 593, 513, 493, 446, 539}
    };

    private static final String[] SWATCH_LABELS = {"White", "Black", "Grey", "Red", "Orange", "Yellow", "Green", "Blue", "Purple"};
    private static final int[] SWATCH_COLORS = {
        0xFFF2F2F2, 0xFF1A1A1A, 0xFF808080, 0xFFC83232, 0xFFE67A1E,
        0xFFE6CD32, 0xFF32A050, 0xFF285AC8, 0xFF803EB4
    };

    private static final String[] WEATHER_LABELS = {
        "Auto", "Extra sunny", "Sunny", "Cloudy", "Rain", "Storm", "Foggy", "Sandstorm"
    };
    private static final String[] RUN_SPEED_LABELS = {"Normal", "Fast", "Very fast"};
    private static final String[] DENSITY_LABELS = {"Off", "Low", "Normal", "High"};
    private static final String[] TIME_SPEED_LABELS = {"0.5x", "1x", "2x"};

    private final Context context;
    private final RelativeLayout parent;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final CheatButton trigger;
    private final SharedPreferences prefs;
    private final String footerDefault = "Tap outside the panel to close";
    private final Runnable resetFooter = new Runnable() {
        @Override
        public void run() {
            if (footerText != null)
                footerText.setText(footerDefault);
        }
    };

    private FrameLayout overlay;
    private LinearLayout panel;
    private TextView footerText;
    private FrameLayout contentHost;
    private CheatButton[] tabButtons;
    private View[] tabContents;
    private int currentTab = TAB_PLAYER;
    private int vehicleCategory;

    private CheatButton godButton;
    private CheatButton neverWantedButton;
    private CheatButton sprintButton;
    private CheatButton ammoButton;
    private CheatButton repairButton;
    private CheatButton unbreakableButton;
    private LinearLayout vehicleGrid;
    private TextView vehicleStatus;
    private CheatButton[] categoryButtons;
    private CheatSwatchView[] swatches;
    private CheatButton[] weatherButtons;
    private TextView timeText;
    private CheatButton wantedLockButton;
    private CheatButton superPunchButton;
    private CheatButton healthCapButton;
    private CheatButton noFallButton;
    private CheatButton freezeButton;
    private CheatButton flyCarsButton;
    private CheatButton lockDoorsButton;
    private CheatButton deleteSpawnedButton;
    private CheatButton flipButton;
    private CheatButton boostButton;
    private CheatButton hydraulicButton;
    private CheatButton noReloadButton;
    private CheatButton explosiveButton;
    private CheatButton rapidFireButton;
    private CheatButton riotButton;
    private TextView wantedText;
    private TextView runSpeedText;
    private TextView pedDensityText;
    private TextView trafficDensityText;
    private CheatButton[] timeSpeedButtons;

    private boolean open;
    private boolean canOpen;
    private boolean inVehicle;
    private boolean god;
    private boolean neverWanted;
    private boolean infiniteSprint;
    private boolean infiniteAmmo;
    private boolean unbreakable;
    private int weatherMode;
    private int hour;
    private boolean wantedLock;
    private int wantedLevel;
    private int runSpeed;
    private boolean freeze;
    private boolean superPunch;
    private boolean noFallDrown;
    private boolean noReload;
    private boolean explosiveBullets;
    private boolean rapidFire;
    private boolean flyCars;
    private boolean lockDoors;
    private boolean riot;
    private boolean healthUp;
    private int pedDensity = 2;
    private int trafficDensity = 2;
    private int timeSpeed = 1;
    private int vehicleHealth;
    private boolean hasSpawned;
    private boolean restored;
    private boolean restorePending;
    private int savedMask;
    private int lastCommand;
    private int lastArg;

    public CheatMenu(Context context, RelativeLayout parent, boolean fpsVisible) {
        this.context = context;
        this.parent = parent;
        prefs = context.getSharedPreferences(LauncherSettings.PREFS, Context.MODE_PRIVATE);
        savedMask = prefs.getInt(LauncherSettings.KEY_CHEAT_STATE, 0);
        Ui.init(context);
        trigger = new CheatButton(context, "Cheats");
        trigger.setStyle(CheatButton.STYLE_SECONDARY);
        trigger.setOnClickListener(v -> {
            if (canOpen)
                openMenu();
        });
        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(30f));
        lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        lp.addRule(RelativeLayout.ALIGN_PARENT_LEFT);
        lp.leftMargin = dp(8f);
        lp.topMargin = dp(fpsVisible ? 36f : 6f);
        trigger.setVisibility(View.GONE);
        parent.addView(trigger, lp);
        updateStateUi();
    }

    public boolean isOpen() {
        return open;
    }

    public void onPause() {
        if (open)
            close();
    }

    public void destroy() {
        close();
        handler.removeCallbacks(resetFooter);
        if (trigger.getParent() != null)
            parent.removeView(trigger);
    }

    public void onState(int value) {
        boolean newCanOpen = (value & 1) != 0;
        inVehicle = (value & 2) != 0;
        god = (value & 4) != 0;
        neverWanted = (value & 8) != 0;
        infiniteSprint = (value & 16) != 0;
        infiniteAmmo = (value & 32) != 0;
        unbreakable = (value & 64) != 0;
        wantedLock = (value & 128) != 0;
        int result = (value >> 8) & 0xF;
        weatherMode = (value >> 12) & 0x1F;
        if (weatherMode < 0 || weatherMode > 7)
            weatherMode = 0;
        hour = (value >> 17) & 0x1F;
        if (hour < 0 || hour > 23)
            hour = 0;
        wantedLevel = (value >> 22) & 7;
        if (wantedLevel > 6)
            wantedLevel = 6;
        runSpeed = (value >> 25) & 3;
        if (runSpeed > 2)
            runSpeed = 0;
        freeze = (value & (1 << 27)) != 0;
        superPunch = (value & (1 << 28)) != 0;
        noFallDrown = (value & (1 << 29)) != 0;
        noReload = (value & (1 << 30)) != 0;
        explosiveBullets = (value & (1 << 31)) != 0;
        canOpen = newCanOpen;

        boolean pendingBefore = restorePending;
        if (canOpen && !restored) {
            restored = true;
            int saved = prefs.getInt(LauncherSettings.KEY_CHEAT_STATE, 0);
            if (saved != 0) {
                savedMask = saved;
                restorePending = true;
                send(CMD_RESTORE_SAVED, saved);
            }
        }

        if (open && !canOpen) {
            close();
        } else if (open && result != 0) {
            showResult(result);
        }
        if (pendingBefore && result != 0)
            restorePending = false;
        updateStateUi();
        trigger.setVisibility((canOpen && !open) ? View.VISIBLE : View.GONE);
        if (canOpen && !pendingBefore && !restorePending)
            saveToggles();
    }

    public void onState2(int value) {
        rapidFire = (value & 1) != 0;
        flyCars = (value & 2) != 0;
        lockDoors = (value & 4) != 0;
        riot = (value & 8) != 0;
        pedDensity = (value >> 5) & 3;
        trafficDensity = (value >> 7) & 3;
        timeSpeed = (value >> 9) & 3;
        if (timeSpeed > 2)
            timeSpeed = 1;
        healthUp = (value & (1 << 11)) != 0;
        vehicleHealth = (value >> 12) & 0x7F;
        if (vehicleHealth > 100)
            vehicleHealth = 100;
        hasSpawned = (value & (1 << 19)) != 0;
        updateStateUi();
        if (canOpen && !restorePending)
            saveToggles();
    }

    private int toggleMask() {
        int mask = 0;
        if (neverWanted)
            mask |= 1;
        if (infiniteSprint)
            mask |= 2;
        if (infiniteAmmo)
            mask |= 4;
        if (unbreakable)
            mask |= 8;
        if (wantedLock) {
            mask |= 16;
            mask |= (wantedLevel & 7) << 5;
        }
        if (superPunch)
            mask |= 1 << 8;
        if (noFallDrown)
            mask |= 1 << 9;
        mask |= (runSpeed & 3) << 10;
        if (freeze)
            mask |= 1 << 12;
        if (flyCars)
            mask |= 1 << 13;
        if (lockDoors)
            mask |= 1 << 14;
        if (noReload)
            mask |= 1 << 15;
        if (explosiveBullets)
            mask |= 1 << 16;
        if (rapidFire)
            mask |= 1 << 17;
        if (riot)
            mask |= 1 << 18;
        mask |= (pedDensity & 3) << 19;
        mask |= (trafficDensity & 3) << 21;
        mask |= (timeSpeed & 3) << 23;
        if (healthUp)
            mask |= 1 << 25;
        return mask;
    }

    private void saveToggles() {
        if (!canOpen)
            return;
        int mask = toggleMask();
        if (mask == savedMask)
            return;
        savedMask = mask;
        prefs.edit().putInt(LauncherSettings.KEY_CHEAT_STATE, mask).apply();
    }

    private int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private void openMenu() {
        if (open || !canOpen || parent == null)
            return;
        open = true;
        trigger.setVisibility(View.GONE);
        buildOverlay();
        selectTab(currentTab);
        updateStateUi();
    }

    public void close() {
        if (!open && overlay == null)
            return;
        open = false;
        handler.removeCallbacks(resetFooter);
        if (overlay != null && overlay.getParent() != null)
            parent.removeView(overlay);
        overlay = null;
        panel = null;
        footerText = null;
        contentHost = null;
        tabButtons = null;
        tabContents = null;
        godButton = null;
        neverWantedButton = null;
        sprintButton = null;
        ammoButton = null;
        repairButton = null;
        unbreakableButton = null;
        vehicleGrid = null;
        vehicleStatus = null;
        categoryButtons = null;
        swatches = null;
        weatherButtons = null;
        timeText = null;
        wantedLockButton = null;
        superPunchButton = null;
        healthCapButton = null;
        noFallButton = null;
        freezeButton = null;
        flyCarsButton = null;
        lockDoorsButton = null;
        deleteSpawnedButton = null;
        flipButton = null;
        boostButton = null;
        hydraulicButton = null;
        noReloadButton = null;
        explosiveButton = null;
        rapidFireButton = null;
        riotButton = null;
        wantedText = null;
        runSpeedText = null;
        pedDensityText = null;
        trafficDensityText = null;
        timeSpeedButtons = null;
        trigger.setVisibility((canOpen && !open) ? View.VISIBLE : View.GONE);
    }

    private void send(int command, int arg) {
        lastCommand = command;
        lastArg = arg;
        GameActivity.nativeCheatCommand(command, arg);
    }

    private void showStatus(String text) {
        if (footerText == null)
            return;
        handler.removeCallbacks(resetFooter);
        footerText.setText(text);
        handler.postDelayed(resetFooter, 2500L);
    }

    private void showResult(int result) {
        if (result == RESULT_OK) {
            showSuccess();
            return;
        }
        String message;
        switch (result) {
            case RESULT_NO_VEHICLE:
                message = "Get in a vehicle first.";
                break;
            case RESULT_SPAWN_FAILED:
                message = "Could not spawn the vehicle here.";
                break;
            case RESULT_LEAVE_VEHICLE:
                message = "Leave the vehicle first.";
                break;
            case RESULT_DISABLED:
                message = "Cheats are off in the launcher.";
                break;
            case RESULT_UNAVAILABLE:
            default:
                message = "That cheat is not available now.";
                break;
        }
        showStatus(message);
    }

    private void showSuccess() {
        String message;
        switch (lastCommand) {
            case CMD_TOGGLE_GOD:
                message = god ? "God mode on." : "God mode off.";
                break;
            case CMD_TOGGLE_NEVER_WANTED:
                message = neverWanted ? "Never wanted on." : "Never wanted off.";
                break;
            case CMD_TOGGLE_SPRINT:
                message = infiniteSprint ? "Infinite sprint on." : "Infinite sprint off.";
                break;
            case CMD_MAX_HEALTH:
                message = "Health and armor restored.";
                break;
            case CMD_ADD_MONEY:
                message = "Added $100,000.";
                break;
            case CMD_CLEAR_WANTED:
                message = "Wanted level cleared.";
                break;
            case CMD_JETPACK:
                message = "Jetpack ready.";
                break;
            case CMD_TOGGLE_INF_AMMO:
                message = infiniteAmmo ? "Infinite ammo on." : "Infinite ammo off.";
                break;
            case CMD_GIVE_WEAPON:
                message = "Weapon added.";
                break;
            case CMD_GIVE_ALL_WEAPONS:
                message = "All weapons added.";
                break;
            case CMD_SPAWN_VEHICLE:
                message = "Spawned " + vehicleName(lastArg) + ".";
                break;
            case CMD_SET_VEHICLE_COLOR:
                message = "Vehicle color changed.";
                break;
            case CMD_REPAIR_VEHICLE:
                message = "Vehicle repaired.";
                break;
            case CMD_TOGGLE_UNBREAKABLE:
                message = unbreakable ? "Unbreakable car on." : "Unbreakable car off.";
                break;
            case CMD_SET_WEATHER:
                message = "Weather set to " + weatherName(lastArg) + ".";
                break;
            case CMD_SET_HOUR:
                message = String.format(Locale.US, "Time set to %02d:00.", hour);
                break;
            case CMD_RESET_ALL:
                message = "All cheats reset.";
                break;
            case CMD_SET_WANTED:
                message = "Wanted level set to " + lastArg + ".";
                break;
            case CMD_TOGGLE_WANTED_LOCK:
                message = wantedLock ? "Wanted level locked." : "Wanted level unlocked.";
                break;
            case CMD_TOGGLE_HEALTH_CAP:
                message = healthUp ? "Health cap raised to 200." : "Health cap back to 100.";
                break;
            case CMD_TOGGLE_SUPER_PUNCH:
                message = superPunch ? "Super punch on." : "Super punch off.";
                break;
            case CMD_TOGGLE_NO_FALL_DROWN:
                message = noFallDrown ? "Fall and drowning protection on." : "Fall and drowning protection off.";
                break;
            case CMD_SET_RUN_SPEED:
                message = "Run speed set to " + RUN_SPEED_LABELS[runSpeed] + ".";
                break;
            case CMD_TOGGLE_FREEZE:
                message = freeze ? "Position frozen." : "Position unfrozen.";
                break;
            case CMD_FLIP_VEHICLE:
                message = "Vehicle flipped upright.";
                break;
            case CMD_SPEED_BOOST:
                message = "Speed boost applied.";
                break;
            case CMD_HYDRAULIC_JUMP:
                message = "Hydraulic jump.";
                break;
            case CMD_TOGGLE_FLY_CARS:
                message = flyCars ? "Flying cars on." : "Flying cars off.";
                break;
            case CMD_TOGGLE_LOCK_DOORS:
                message = lockDoors ? "Doors locked." : "Doors unlocked.";
                break;
            case CMD_DELETE_SPAWNED_VEHICLE:
                message = "Spawned vehicle removed.";
                break;
            case CMD_MAX_WEAPON_SKILL:
                message = "Weapon skill maxed.";
                break;
            case CMD_TOGGLE_NO_RELOAD:
                message = noReload ? "No reload on." : "No reload off.";
                break;
            case CMD_TOGGLE_EXPLOSIVE_BULLETS:
                message = explosiveBullets ? "Explosive bullets on." : "Explosive bullets off.";
                break;
            case CMD_TOGGLE_RAPID_FIRE:
                message = rapidFire ? "Rapid fire on." : "Rapid fire off.";
                break;
            case CMD_GIVE_STARTER_KIT:
                message = "Starter kit added.";
                break;
            case CMD_GIVE_FULL_KIT:
                message = "Full kit added.";
                break;
            case CMD_SET_PED_DENSITY:
                message = "Pedestrians set to " + DENSITY_LABELS[pedDensity] + ".";
                break;
            case CMD_SET_TRAFFIC_DENSITY:
                message = "Traffic set to " + DENSITY_LABELS[trafficDensity] + ".";
                break;
            case CMD_TOGGLE_RIOT:
                message = riot ? "Riot mode on." : "Riot mode off.";
                break;
            case CMD_CLEAR_TRAFFIC:
                message = "Traffic cleared.";
                break;
            case CMD_SET_TIME_SPEED:
                message = "Game speed set to " + TIME_SPEED_LABELS[timeSpeed] + ".";
                break;
            case CMD_SHOW_ALL_MAP_ICONS:
                message = "Map icons revealed.";
                break;
            case CMD_SPAWN_HEALTH_PICKUP:
                message = "Health pickup spawned.";
                break;
            case CMD_RESTORE_SAVED:
                message = "Cheats restored.";
                break;
            default:
                message = "Done.";
                break;
        }
        showStatus(message);
    }

    private static String vehicleName(int model) {
        for (int c = 0; c < VEHICLE_MODELS.length; c++) {
            for (int i = 0; i < VEHICLE_MODELS[c].length; i++) {
                if (VEHICLE_MODELS[c][i] == model)
                    return VEHICLE_NAMES[c][i];
            }
        }
        return "vehicle";
    }

    private static String weatherName(int mode) {
        if (mode < 0 || mode >= WEATHER_LABELS.length)
            return "Auto";
        return WEATHER_LABELS[mode];
    }

    private void buildOverlay() {
        overlay = new FrameLayout(context);
        overlay.setBackgroundColor(0xB3000000);
        overlay.setClickable(true);
        overlay.setOnClickListener(v -> close());

        panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true);
        panel.setBackgroundColor(0xFF181818);
        final int baseLeft = dp(14f);
        final int baseTop = dp(9f);
        final int baseRight = dp(14f);
        final int baseBottom = dp(9f);
        panel.setPadding(baseLeft, baseTop, baseRight, baseBottom);
        panel.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(
                    baseLeft + insets.getSystemWindowInsetLeft(),
                    baseTop + insets.getSystemWindowInsetTop(),
                    baseRight + insets.getSystemWindowInsetRight(),
                    baseBottom + insets.getSystemWindowInsetBottom());
            return insets;
        });

        int width = parent.getWidth();
        if (width <= 0)
            width = context.getResources().getDisplayMetrics().widthPixels;
        int panelWidth = Math.min(dp(470f), Math.round(width * 0.64f));
        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(
                panelWidth, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
        overlay.addView(panel, panelLp);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = textView("Cheats", 16f, Ui.SANS_SEMIBOLD, Ui.TEXT_PRIMARY);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CheatButton resetButton = new CheatButton(context, "Reset all");
        resetButton.setCompact(true);
        resetButton.setStyle(CheatButton.STYLE_SECONDARY);
        resetButton.setOnClickListener(v -> send(CMD_RESET_ALL, 0));
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(30f));
        resetLp.rightMargin = dp(6f);
        header.addView(resetButton, resetLp);
        CheatButton closeButton = new CheatButton(context, "Close");
        closeButton.setCompact(true);
        closeButton.setStyle(CheatButton.STYLE_SECONDARY);
        closeButton.setOnClickListener(v -> close());
        header.addView(closeButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(30f)));
        panel.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(32f)));

        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        bodyLp.topMargin = dp(6f);
        panel.addView(body, bodyLp);

        LinearLayout tabs = new LinearLayout(context);
        tabs.setOrientation(LinearLayout.VERTICAL);
        body.addView(tabs, new LinearLayout.LayoutParams(
                dp(88f), ViewGroup.LayoutParams.MATCH_PARENT));
        tabButtons = new CheatButton[TAB_LABELS.length];
        tabContents = new View[TAB_LABELS.length];
        for (int i = 0; i < TAB_LABELS.length; i++) {
            final int index = i;
            CheatButton tab = new CheatButton(context, TAB_LABELS[i]);
            tab.setStyle(CheatButton.STYLE_SECONDARY);
            tab.setOnClickListener(v -> selectTab(index));
            LinearLayout.LayoutParams tabLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(34f));
            if (i > 0)
                tabLp.topMargin = dp(6f);
            tabs.addView(tab, tabLp);
            tabButtons[i] = tab;
        }

        contentHost = new FrameLayout(context);
        LinearLayout.LayoutParams hostLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        hostLp.leftMargin = dp(8f);
        body.addView(contentHost, hostLp);

        footerText = textView(footerDefault, 11f, Ui.SANS_REGULAR, Ui.TEXT_SECONDARY);
        footerText.setMaxLines(1);
        footerText.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = dp(6f);
        panel.addView(footerText, footerLp);

        parent.addView(overlay, new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void selectTab(int index) {
        if (index < 0 || index >= TAB_LABELS.length || contentHost == null)
            return;
        currentTab = index;
        for (int i = 0; i < tabButtons.length; i++)
            tabButtons[i].setSelected(i == index);
        if (tabContents[index] == null) {
            View content = buildTab(index);
            tabContents[index] = content;
            contentHost.addView(content, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        for (int i = 0; i < tabContents.length; i++) {
            if (tabContents[i] != null)
                tabContents[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        updateStateUi();
    }

    private View buildTab(int index) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(column, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        switch (index) {
            case TAB_PLAYER:
                buildPlayerTab(column);
                break;
            case TAB_VEHICLE:
                buildVehicleTab(column);
                break;
            case TAB_WEAPONS:
                buildWeaponsTab(column);
                break;
            case TAB_WORLD:
                buildWorldTab(column);
                break;
            default:
                break;
        }
        return scroll;
    }

    private void buildPlayerTab(LinearLayout column) {
        CheatButton godBtn = actionButton("God mode", CMD_TOGGLE_GOD, 0);
        godButton = godBtn;
        CheatButton neverBtn = actionButton("Never wanted", CMD_TOGGLE_NEVER_WANTED, 0);
        neverWantedButton = neverBtn;
        addButtonRow(column, godBtn, neverBtn, 32);
        CheatButton sprintBtn = actionButton("Infinite sprint", CMD_TOGGLE_SPRINT, 0);
        sprintButton = sprintBtn;
        addButtonRow(column, sprintBtn, actionButton("Max health + armor", CMD_MAX_HEALTH, 0), 32);
        addButtonRow(column, actionButton("Add $100,000", CMD_ADD_MONEY, 0),
                actionButton("Clear wanted", CMD_CLEAR_WANTED, 0), 32);
        CheatButton jetpack = actionButton("Jetpack", CMD_JETPACK, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(32f));
        lp.topMargin = dp(6f);
        column.addView(jetpack, lp);

        addSection(column, "WANTED", dp(8f));
        wantedText = textView("0 / 6", 14f, Ui.MONO_MEDIUM, Ui.TEXT_PRIMARY);
        wantedText.setGravity(Gravity.CENTER);
        CheatButton wantedMinus = new CheatButton(context, "-");
        wantedMinus.setCompact(true);
        wantedMinus.setOnClickListener(v -> send(CMD_SET_WANTED, Math.max(0, wantedLevel - 1)));
        CheatButton wantedPlus = new CheatButton(context, "+");
        wantedPlus.setCompact(true);
        wantedPlus.setOnClickListener(v -> send(CMD_SET_WANTED, Math.min(6, wantedLevel + 1)));
        stepperRow(column, wantedMinus, wantedText, wantedPlus);
        CheatButton lockBtn = actionButton("Lock wanted", CMD_TOGGLE_WANTED_LOCK, 0);
        wantedLockButton = lockBtn;
        CheatButton punchBtn = actionButton("Super punch", CMD_TOGGLE_SUPER_PUNCH, 0);
        superPunchButton = punchBtn;
        addButtonRow(column, lockBtn, punchBtn, 32);
        CheatButton healthBtn = actionButton("Health cap 200", CMD_TOGGLE_HEALTH_CAP, 0);
        healthCapButton = healthBtn;
        CheatButton noFallBtn = actionButton("No fall or drown", CMD_TOGGLE_NO_FALL_DROWN, 0);
        noFallButton = noFallBtn;
        addButtonRow(column, healthBtn, noFallBtn, 32);

        addSection(column, "RUN SPEED", dp(8f));
        runSpeedText = textView(RUN_SPEED_LABELS[0], 12.5f, Ui.SANS_SEMIBOLD, Ui.TEXT_PRIMARY);
        runSpeedText.setGravity(Gravity.CENTER);
        CheatButton speedMinus = new CheatButton(context, "-");
        speedMinus.setCompact(true);
        speedMinus.setOnClickListener(v -> send(CMD_SET_RUN_SPEED, Math.max(0, runSpeed - 1)));
        CheatButton speedPlus = new CheatButton(context, "+");
        speedPlus.setCompact(true);
        speedPlus.setOnClickListener(v -> send(CMD_SET_RUN_SPEED, Math.min(2, runSpeed + 1)));
        stepperRow(column, speedMinus, runSpeedText, speedPlus);
        CheatButton freezeBtn = actionButton("Freeze position", CMD_TOGGLE_FREEZE, 0);
        freezeButton = freezeBtn;
        LinearLayout.LayoutParams freezeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(32f));
        freezeLp.topMargin = dp(6f);
        column.addView(freezeBtn, freezeLp);
    }

    private void buildVehicleTab(LinearLayout column) {
        LinearLayout categories = new LinearLayout(context);
        categories.setOrientation(LinearLayout.HORIZONTAL);
        column.addView(categories, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(30f)));
        categoryButtons = new CheatButton[CATEGORY_LABELS.length];
        for (int i = 0; i < CATEGORY_LABELS.length; i++) {
            final int index = i;
            CheatButton button = new CheatButton(context, CATEGORY_LABELS[i]);
            button.setCompact(true);
            button.setStyle(CheatButton.STYLE_SECONDARY);
            button.setOnClickListener(v -> {
                vehicleCategory = index;
                updateCategoryButtons();
                populateVehicleGrid();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0)
                lp.leftMargin = dp(4f);
            categories.addView(button, lp);
            categoryButtons[i] = button;
        }

        vehicleGrid = new LinearLayout(context);
        vehicleGrid.setOrientation(LinearLayout.VERTICAL);
        column.addView(vehicleGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        populateVehicleGrid();

        TextView colorLabel = sectionLabel("VEHICLE COLOR");
        LinearLayout.LayoutParams colorLabelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        colorLabelLp.topMargin = dp(8f);
        column.addView(colorLabel, colorLabelLp);

        LinearLayout swatchRow = new LinearLayout(context);
        swatchRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams swatchRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(26f));
        swatchRowLp.topMargin = dp(4f);
        column.addView(swatchRow, swatchRowLp);
        swatches = new CheatSwatchView[SWATCH_LABELS.length];
        for (int i = 0; i < SWATCH_LABELS.length; i++) {
            final int index = i;
            CheatSwatchView swatch = new CheatSwatchView(context, SWATCH_COLORS[i], SWATCH_LABELS[i]);
            swatch.setOnClickListener(v -> send(CMD_SET_VEHICLE_COLOR, index));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            lp.leftMargin = dp(2f);
            lp.rightMargin = dp(2f);
            swatchRow.addView(swatch, lp);
            swatches[i] = swatch;
        }

        vehicleStatus = textView("", 10.5f, Ui.SANS_REGULAR, Ui.TEXT_SECONDARY);
        vehicleStatus.setMaxLines(1);
        vehicleStatus.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = dp(4f);
        column.addView(vehicleStatus, statusLp);

        CheatButton repair = actionButton("Repair vehicle", CMD_REPAIR_VEHICLE, 0);
        repairButton = repair;
        CheatButton unbreakableBtn = actionButton("Unbreakable car", CMD_TOGGLE_UNBREAKABLE, 0);
        unbreakableButton = unbreakableBtn;
        addButtonRow(column, repair, unbreakableBtn, 34);
        CheatButton flipBtn = actionButton("Flip upright", CMD_FLIP_VEHICLE, 0);
        flipButton = flipBtn;
        CheatButton boostBtn = actionButton("Speed boost", CMD_SPEED_BOOST, 0);
        boostButton = boostBtn;
        addButtonRow(column, flipBtn, boostBtn, 32);
        CheatButton hydraulicBtn = actionButton("Hydraulic jump", CMD_HYDRAULIC_JUMP, 0);
        hydraulicButton = hydraulicBtn;
        CheatButton flyBtn = actionButton("Fly cars", CMD_TOGGLE_FLY_CARS, 0);
        flyCarsButton = flyBtn;
        addButtonRow(column, hydraulicBtn, flyBtn, 32);
        CheatButton lockBtn = actionButton("Lock doors", CMD_TOGGLE_LOCK_DOORS, 0);
        lockDoorsButton = lockBtn;
        CheatButton deleteBtn = actionButton("Delete spawned", CMD_DELETE_SPAWNED_VEHICLE, 0);
        deleteSpawnedButton = deleteBtn;
        addButtonRow(column, lockBtn, deleteBtn, 32);
    }

    private void updateCategoryButtons() {
        if (categoryButtons == null)
            return;
        for (int i = 0; i < categoryButtons.length; i++)
            categoryButtons[i].setSelected(i == vehicleCategory);
    }

    private void populateVehicleGrid() {
        if (vehicleGrid == null)
            return;
        vehicleGrid.removeAllViews();
        int category = Math.max(0, Math.min(VEHICLE_NAMES.length - 1, vehicleCategory));
        String[] names = VEHICLE_NAMES[category];
        int[] models = VEHICLE_MODELS[category];
        for (int i = 0; i < names.length; i += 2) {
            CheatButton left = actionButton(names[i], CMD_SPAWN_VEHICLE, models[i]);
            CheatButton right = i + 1 < names.length
                    ? actionButton(names[i + 1], CMD_SPAWN_VEHICLE, models[i + 1]) : null;
            addButtonRow(vehicleGrid, left, right, 32);
        }
        updateCategoryButtons();
    }

    private void buildWeaponsTab(LinearLayout column) {
        CheatButton all = actionButton("All weapons", CMD_GIVE_ALL_WEAPONS, 0);
        CheatButton infinite = actionButton("Infinite ammo", CMD_TOGGLE_INF_AMMO, 0);
        ammoButton = infinite;
        addButtonRow(column, all, infinite, 32);
        addButtonRow(column, actionButton("Starter kit", CMD_GIVE_STARTER_KIT, 0),
                actionButton("Full kit", CMD_GIVE_FULL_KIT, 0), 32);
        CheatButton skillBtn = actionButton("Max weapon skill", CMD_MAX_WEAPON_SKILL, 0);
        CheatButton noReloadBtn = actionButton("No reload", CMD_TOGGLE_NO_RELOAD, 0);
        noReloadButton = noReloadBtn;
        addButtonRow(column, skillBtn, noReloadBtn, 32);
        CheatButton explosiveBtn = actionButton("Explosive bullets", CMD_TOGGLE_EXPLOSIVE_BULLETS, 0);
        explosiveButton = explosiveBtn;
        CheatButton rapidBtn = actionButton("Rapid fire", CMD_TOGGLE_RAPID_FIRE, 0);
        rapidFireButton = rapidBtn;
        addButtonRow(column, explosiveBtn, rapidBtn, 32);
        addButtonRow(column,
                actionButton("Desert Eagle", CMD_GIVE_WEAPON, WEAPON_DESERT_EAGLE),
                actionButton("Shotgun", CMD_GIVE_WEAPON, WEAPON_SHOTGUN), 32);
        addButtonRow(column,
                actionButton("MP5", CMD_GIVE_WEAPON, WEAPON_MP5),
                actionButton("AK-47", CMD_GIVE_WEAPON, WEAPON_AK47), 32);
        addButtonRow(column,
                actionButton("M4", CMD_GIVE_WEAPON, WEAPON_M4),
                actionButton("Sniper Rifle", CMD_GIVE_WEAPON, WEAPON_SNIPERRIFLE), 32);
        addButtonRow(column,
                actionButton("Rocket Launcher", CMD_GIVE_WEAPON, WEAPON_ROCKETLAUNCHER),
                actionButton("Minigun", CMD_GIVE_WEAPON, WEAPON_MINIGUN), 32);
    }

    private void buildWorldTab(LinearLayout column) {
        addSection(column, "WEATHER", 0);
        weatherButtons = new CheatButton[WEATHER_LABELS.length];
        for (int i = 0; i < WEATHER_LABELS.length; i += 2) {
            final int leftIndex = i;
            CheatButton left = new CheatButton(context, WEATHER_LABELS[i]);
            left.setOnClickListener(v -> send(CMD_SET_WEATHER, leftIndex));
            weatherButtons[i] = left;
            CheatButton right = null;
            if (i + 1 < WEATHER_LABELS.length) {
                final int rightIndex = i + 1;
                right = new CheatButton(context, WEATHER_LABELS[i + 1]);
                right.setOnClickListener(v -> send(CMD_SET_WEATHER, rightIndex));
                weatherButtons[i + 1] = right;
            }
            addButtonRow(column, left, right, 32);
        }

        addSection(column, "TIME", dp(8f));
        LinearLayout timeRow = new LinearLayout(context);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams timeRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(34f));
        timeRowLp.topMargin = dp(6f);
        column.addView(timeRow, timeRowLp);

        CheatButton minus = new CheatButton(context, "-");
        minus.setCompact(true);
        minus.setOnClickListener(v -> send(CMD_SET_HOUR, (hour + 23) % 24));
        LinearLayout.LayoutParams sideLp = new LinearLayout.LayoutParams(dp(42f), ViewGroup.LayoutParams.MATCH_PARENT);
        timeRow.addView(minus, sideLp);

        timeText = textView("00:00", 14f, Ui.MONO_MEDIUM, Ui.TEXT_PRIMARY);
        timeText.setGravity(Gravity.CENTER);
        timeRow.addView(timeText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        CheatButton plus = new CheatButton(context, "+");
        plus.setCompact(true);
        plus.setOnClickListener(v -> send(CMD_SET_HOUR, (hour + 1) % 24));
        timeRow.addView(plus, new LinearLayout.LayoutParams(dp(42f), ViewGroup.LayoutParams.MATCH_PARENT));

        String[] presets = {"Dawn", "Noon", "Dusk", "Midnight"};
        int[] presetHours = {6, 12, 20, 0};
        LinearLayout presetRow = new LinearLayout(context);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams presetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(30f));
        presetLp.topMargin = dp(6f);
        column.addView(presetRow, presetLp);
        for (int i = 0; i < presets.length; i++) {
            final int presetHour = presetHours[i];
            CheatButton button = new CheatButton(context, presets[i]);
            button.setCompact(true);
            button.setOnClickListener(v -> send(CMD_SET_HOUR, presetHour));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0)
                lp.leftMargin = dp(4f);
            presetRow.addView(button, lp);
        }

        addSection(column, "POPULATION", dp(8f));
        pedDensityText = textView(DENSITY_LABELS[pedDensity], 12.5f, Ui.SANS_SEMIBOLD, Ui.TEXT_PRIMARY);
        pedDensityText.setGravity(Gravity.CENTER);
        CheatButton pedMinus = new CheatButton(context, "-");
        pedMinus.setCompact(true);
        pedMinus.setOnClickListener(v -> send(CMD_SET_PED_DENSITY, Math.max(0, pedDensity - 1)));
        CheatButton pedPlus = new CheatButton(context, "+");
        pedPlus.setCompact(true);
        pedPlus.setOnClickListener(v -> send(CMD_SET_PED_DENSITY, Math.min(3, pedDensity + 1)));
        stepperRow(column, pedMinus, pedDensityText, pedPlus);

        trafficDensityText = textView(DENSITY_LABELS[trafficDensity], 12.5f, Ui.SANS_SEMIBOLD, Ui.TEXT_PRIMARY);
        trafficDensityText.setGravity(Gravity.CENTER);
        CheatButton trafficMinus = new CheatButton(context, "-");
        trafficMinus.setCompact(true);
        trafficMinus.setOnClickListener(v -> send(CMD_SET_TRAFFIC_DENSITY, Math.max(0, trafficDensity - 1)));
        CheatButton trafficPlus = new CheatButton(context, "+");
        trafficPlus.setCompact(true);
        trafficPlus.setOnClickListener(v -> send(CMD_SET_TRAFFIC_DENSITY, Math.min(3, trafficDensity + 1)));
        stepperRow(column, trafficMinus, trafficDensityText, trafficPlus);

        CheatButton riotBtn = actionButton("Riot mode", CMD_TOGGLE_RIOT, 0);
        riotButton = riotBtn;
        addButtonRow(column, riotBtn, actionButton("Clear traffic", CMD_CLEAR_TRAFFIC, 0), 32);

        addSection(column, "GAME SPEED", dp(8f));
        LinearLayout speedRow = new LinearLayout(context);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams speedRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(32f));
        speedRowLp.topMargin = dp(6f);
        column.addView(speedRow, speedRowLp);
        timeSpeedButtons = new CheatButton[TIME_SPEED_LABELS.length];
        for (int i = 0; i < TIME_SPEED_LABELS.length; i++) {
            final int index = i;
            CheatButton button = new CheatButton(context, TIME_SPEED_LABELS[i]);
            button.setCompact(true);
            button.setOnClickListener(v -> send(CMD_SET_TIME_SPEED, index));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0)
                lp.leftMargin = dp(4f);
            speedRow.addView(button, lp);
            timeSpeedButtons[i] = button;
        }
        addButtonRow(column,
                actionButton("Show map icons", CMD_SHOW_ALL_MAP_ICONS, 0),
                actionButton("Health pickup", CMD_SPAWN_HEALTH_PICKUP, 0), 32);
    }

    private void stepperRow(LinearLayout column, CheatButton minus, TextView value, CheatButton plus) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(34f));
        rowLp.topMargin = dp(6f);
        column.addView(row, rowLp);
        row.addView(minus, new LinearLayout.LayoutParams(dp(42f), ViewGroup.LayoutParams.MATCH_PARENT));
        row.addView(value, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        row.addView(plus, new LinearLayout.LayoutParams(dp(42f), ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void addSection(LinearLayout column, String text, int extraTop) {
        TextView label = sectionLabel(text);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (extraTop > 0)
            lp.topMargin = extraTop;
        column.addView(label, lp);
    }

    private CheatButton actionButton(String label, int command, int arg) {
        CheatButton button = new CheatButton(context, label);
        button.setOnClickListener(v -> send(command, arg));
        return button;
    }

    private void addButtonRow(LinearLayout column, View left, View right, int heightDp) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp));
        rowLp.topMargin = dp(6f);
        column.addView(row, rowLp);
        if (left != null) {
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            row.addView(left, leftLp);
        }
        if (right != null) {
            LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            rightLp.leftMargin = dp(6f);
            row.addView(right, rightLp);
        }
    }

    private TextView sectionLabel(String text) {
        return textView(text, 10.5f, Ui.SANS_SEMIBOLD, Ui.TEXT_SECONDARY);
    }

    private TextView textView(String text, float sizeSp, Typeface typeface, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(color);
        view.setTypeface(typeface, Typeface.NORMAL);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(sizeSp));
        view.setIncludeFontPadding(false);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    private void updateStateUi() {
        if (trigger != null)
            trigger.setEnabled(canOpen);
        if (!open)
            return;
        if (godButton != null)
            godButton.setSelected(god);
        if (neverWantedButton != null)
            neverWantedButton.setSelected(neverWanted);
        if (sprintButton != null)
            sprintButton.setSelected(infiniteSprint);
        if (ammoButton != null)
            ammoButton.setSelected(infiniteAmmo);
        if (wantedLockButton != null)
            wantedLockButton.setSelected(wantedLock);
        if (superPunchButton != null)
            superPunchButton.setSelected(superPunch);
        if (healthCapButton != null)
            healthCapButton.setSelected(healthUp);
        if (noFallButton != null)
            noFallButton.setSelected(noFallDrown);
        if (freezeButton != null)
            freezeButton.setSelected(freeze);
        if (wantedText != null)
            wantedText.setText(String.format(Locale.US, "%d / 6", wantedLevel));
        if (runSpeedText != null)
            runSpeedText.setText(RUN_SPEED_LABELS[runSpeed]);
        if (repairButton != null)
            repairButton.setEnabled(inVehicle);
        if (unbreakableButton != null) {
            unbreakableButton.setEnabled(inVehicle);
            unbreakableButton.setSelected(unbreakable);
        }
        if (flipButton != null)
            flipButton.setEnabled(inVehicle);
        if (boostButton != null)
            boostButton.setEnabled(inVehicle);
        if (hydraulicButton != null)
            hydraulicButton.setEnabled(inVehicle);
        if (flyCarsButton != null)
            flyCarsButton.setSelected(flyCars);
        if (lockDoorsButton != null) {
            lockDoorsButton.setEnabled(inVehicle);
            lockDoorsButton.setSelected(lockDoors);
        }
        if (deleteSpawnedButton != null)
            deleteSpawnedButton.setEnabled(hasSpawned);
        if (swatches != null) {
            for (CheatSwatchView swatch : swatches)
                swatch.setEnabled(inVehicle);
        }
        if (vehicleStatus != null) {
            vehicleStatus.setText(inVehicle
                    ? String.format(Locale.US, "Vehicle health: %d%%.", vehicleHealth)
                    : "Get in a vehicle to change color and repair.");
        }
        if (noReloadButton != null)
            noReloadButton.setSelected(noReload);
        if (explosiveButton != null)
            explosiveButton.setSelected(explosiveBullets);
        if (rapidFireButton != null)
            rapidFireButton.setSelected(rapidFire);
        if (weatherButtons != null) {
            for (int i = 0; i < weatherButtons.length; i++)
                weatherButtons[i].setSelected(i == weatherMode);
        }
        if (timeText != null)
            timeText.setText(String.format(Locale.US, "%02d:00", hour));
        if (pedDensityText != null)
            pedDensityText.setText(DENSITY_LABELS[pedDensity]);
        if (trafficDensityText != null)
            trafficDensityText.setText(DENSITY_LABELS[trafficDensity]);
        if (riotButton != null)
            riotButton.setSelected(riot);
        if (timeSpeedButtons != null) {
            for (int i = 0; i < timeSpeedButtons.length; i++)
                timeSpeedButtons[i].setSelected(i == timeSpeed);
        }
    }
}
