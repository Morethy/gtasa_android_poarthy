package mu.alma.gtasa.port;

import android.content.Context;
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

    private final Context context;
    private final RelativeLayout parent;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final CheatButton trigger;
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
    private int lastCommand;
    private int lastArg;

    public CheatMenu(Context context, RelativeLayout parent, boolean fpsVisible) {
        this.context = context;
        this.parent = parent;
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
        int result = (value >> 8) & 0xF;
        weatherMode = (value >> 12) & 0x1F;
        if (weatherMode < 0 || weatherMode > 7)
            weatherMode = 0;
        hour = (value >> 17) & 0x1F;
        if (hour < 0 || hour > 23)
            hour = 0;
        canOpen = newCanOpen;

        if (open && !canOpen) {
            close();
        } else if (open) {
            updateStateUi();
            if (result != 0)
                showResult(result);
        }
        trigger.setVisibility((canOpen && !open) ? View.VISIBLE : View.GONE);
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
        if (repairButton != null)
            repairButton.setEnabled(inVehicle);
        if (unbreakableButton != null) {
            unbreakableButton.setEnabled(inVehicle);
            unbreakableButton.setSelected(unbreakable);
        }
        if (swatches != null) {
            for (CheatSwatchView swatch : swatches)
                swatch.setEnabled(inVehicle);
        }
        if (vehicleStatus != null) {
            vehicleStatus.setText(inVehicle
                    ? "You are in a vehicle."
                    : "Get in a vehicle to change color and repair.");
        }
        if (weatherButtons != null) {
            for (int i = 0; i < weatherButtons.length; i++)
                weatherButtons[i].setSelected(i == weatherMode);
        }
        if (timeText != null)
            timeText.setText(String.format(Locale.US, "%02d:00", hour));
    }
}
