package mu.alma.gtasa.port;

/** Keys and defaults shared by the launcher and the game activity. */
final class LauncherSettings {
    static final String PREFS = "launcher";
    static final String PREFS_BACKUP = "launcher_first_run_backup";

    static final String KEY_DIR = "game_dir";
    static final String KEY_RESOLUTION = "resolution";
    static final String KEY_FULLSCREEN = "fullscreen";
    static final String KEY_RENDERER = "renderer";
    static final String KEY_CONTROLS = "show_controls";
    static final String KEY_FPS = "fps_counter";
    static final String KEY_CHEATS = "cheat_menu";
    static final String KEY_CHEAT_STATE = "cheat_state";
    static final String KEY_AUDIO = "audio";
    static final String KEY_TOUCH_LAYOUT = "touch_layout_v3";
    static final String KEY_JOYSTICK = "joystick";
    static final String KEY_LOOK_SENSITIVITY = "look_sensitivity";
    static final String KEY_LOOK_INVERT_X = "look_invert_x";
    static final String KEY_LOOK_INVERT_Y = "look_invert_y";
    static final String KEY_GYRO = "gyro_aim";
    static final String KEY_GYRO_SENSITIVITY_X = "gyro_sensitivity_x";
    static final String KEY_GYRO_SENSITIVITY_Y = "gyro_sensitivity_y";
    static final String KEY_GYRO_INVERT_X = "gyro_invert_x";
    static final String KEY_GYRO_INVERT_Y = "gyro_invert_y";
    static final String KEY_SHADOWS = "shadows";
    static final String KEY_FIRST_RUN_PREVIEW = "debug_first_run_preview";

    static final String DEFAULT_DIR = "/storage/emulated/0/GTA-SA";
    static final String DEFAULT_SHADOWS = "low";
    static final String RENDERER = "gles2";

    private LauncherSettings() {
    }
}
