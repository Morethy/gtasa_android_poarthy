package mu.alma.gtasa.port;

import android.content.SharedPreferences;
import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The on-screen keyboard and mouse layout: every button is an independent PC key,
 * mouse button or wheel action, with its own name, place, size, opacity, mode and
 * situations. The optional joystick is kept apart.
 */
final class TouchLayout {

    static final int SIT_ON_FOOT = 1;
    static final int SIT_DRIVING = 2;
    static final int SIT_HYDRAULICS = 4;
    static final int SIT_MENU = 8;
    static final int SIT_MAP = 16;
    static final int SIT_CUTSCENE = 32;
    static final int SIT_CONVERSATION = 64;
    static final int SIT_ALL = 127;

    static final String[] SITUATION_NAMES = {
            "On foot", "Driving", "Hydraulics", "Menu", "Map", "Cutscene", "Talk"
    };
    static final String[] SITUATION_PROP_NAMES = {
            "On foot", "Driving", "Car with hydraulics", "Menu", "Map", "Cutscene", "Conversation"
    };
    static final int[] SITUATION_BITS = {
            SIT_ON_FOOT, SIT_DRIVING, SIT_HYDRAULICS, SIT_MENU, SIT_MAP, SIT_CUTSCENE, SIT_CONVERSATION
    };

    // DirectInput mouse button order: left, right, middle.
    static final int MOUSE_LEFT = 0;
    static final int MOUSE_RIGHT = 1;
    static final int MOUSE_MIDDLE = 2;

    static final class Button {
        String id = "";
        String label = "";
        int key;       // Android key code, 0 when this is not a key button
        int mouse = -1; // MOUSE_*, -1 when not a mouse button
        int wheel;      // +1 up, -1 down, 0 when not a wheel button
        float x = 0.5f, y = 0.5f;
        float w = 0.13f, h = 0.13f;
        float opacity = 0.65f;
        boolean toggle;
        int situations = SIT_ALL;

        boolean isKey() {
            return key != 0;
        }

        boolean isMouse() {
            return mouse >= 0;
        }

        boolean isWheel() {
            return wheel != 0;
        }

        Button copy() {
            Button b = new Button();
            b.id = id;
            b.label = label;
            b.key = key;
            b.mouse = mouse;
            b.wheel = wheel;
            b.x = x;
            b.y = y;
            b.w = w;
            b.h = h;
            b.opacity = opacity;
            b.toggle = toggle;
            b.situations = situations;
            return b;
        }
    }

    static final class Joystick {
        float x = 0.17f, y = 0.73f, size = 0.30f, opacity = 0.65f;

        Joystick copy() {
            Joystick j = new Joystick();
            j.x = x;
            j.y = y;
            j.size = size;
            j.opacity = opacity;
            return j;
        }
    }

    private final List<Button> buttons = new ArrayList<Button>();
    private Joystick joystick = new Joystick();

    List<Button> buttons() {
        return buttons;
    }

    void add(Button b) {
        buttons.add(b);
    }

    Joystick joystick() {
        return joystick;
    }

    Button find(String id) {
        if (id == null)
            return null;
        for (Button b : buttons) {
            if (id.equals(b.id))
                return b;
        }
        return null;
    }

    TouchLayout copy() {
        TouchLayout copy = new TouchLayout();
        for (Button b : buttons)
            copy.buttons.add(b.copy());
        copy.joystick = joystick.copy();
        return copy;
    }

    // ---- JSON ----------------------------------------------------------

    String toJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("version", 3);
            JSONArray array = new JSONArray();
            for (Button b : buttons) {
                JSONObject e = new JSONObject();
                e.put("id", b.id);
                e.put("label", b.label);
                e.put("key", b.key);
                e.put("mouse", b.mouse);
                e.put("wheel", b.wheel);
                e.put("x", b.x);
                e.put("y", b.y);
                e.put("w", b.w);
                e.put("h", b.h);
                e.put("opacity", b.opacity);
                e.put("toggle", b.toggle);
                e.put("situations", b.situations);
                array.put(e);
            }
            root.put("buttons", array);
            JSONObject j = new JSONObject();
            j.put("x", joystick.x);
            j.put("y", joystick.y);
            j.put("size", joystick.size);
            j.put("opacity", joystick.opacity);
            root.put("joystick", j);
            return root.toString();
        } catch (JSONException e) {
            return "";
        }
    }

    static TouchLayout fromJson(String json) {
        if (json == null || json.isEmpty())
            return null;
        try {
            JSONObject root = new JSONObject(json);
            // Only version 3 layouts are keyboard and mouse layouts. A saved
            // PlayStation layout (version 2) is replaced by the default layout.
            if (root.optInt("version", 0) != 3)
                return null;
            JSONArray array = root.optJSONArray("buttons");
            if (array == null)
                return null;
            TouchLayout layout = new TouchLayout();
            for (int i = 0; i < array.length(); i++) {
                JSONObject e = array.optJSONObject(i);
                if (e == null)
                    continue;
                Button b = new Button();
                b.id = e.optString("id", "");
                if (b.id.isEmpty())
                    continue;
                b.label = e.optString("label", "?");
                b.key = e.optInt("key", 0);
                b.mouse = e.optInt("mouse", -1);
                b.wheel = e.optInt("wheel", 0);
                b.x = clamp((float) e.optDouble("x", 0.5), 0f, 1f);
                b.y = clamp((float) e.optDouble("y", 0.5), 0f, 1f);
                b.w = clamp((float) e.optDouble("w", 0.13), 0.02f, 0.9f);
                b.h = clamp((float) e.optDouble("h", 0.13), 0.02f, 0.9f);
                b.opacity = clamp((float) e.optDouble("opacity", 0.65), 0.1f, 1f);
                b.toggle = e.optBoolean("toggle", false);
                b.situations = e.optInt("situations", SIT_ALL) & SIT_ALL;
                if (!b.isKey() && !b.isMouse() && !b.isWheel()) {
                    // a button with no action would do nothing
                    b.key = KeyEvent.KEYCODE_SPACE;
                }
                layout.buttons.add(b);
            }
            JSONObject j = root.optJSONObject("joystick");
            if (j != null) {
                layout.joystick.x = clamp((float) j.optDouble("x", 0.17), 0f, 1f);
                layout.joystick.y = clamp((float) j.optDouble("y", 0.73), 0f, 1f);
                layout.joystick.size = clamp((float) j.optDouble("size", 0.30), 0.08f, 0.6f);
                layout.joystick.opacity = clamp((float) j.optDouble("opacity", 0.65), 0.1f, 1f);
            }
            return layout;
        } catch (JSONException e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    static TouchLayout load(SharedPreferences prefs) {
        String saved = prefs.getString(LauncherSettings.KEY_TOUCH_LAYOUT, "");
        TouchLayout layout = fromJson(saved);
        if (layout == null) {
            // Fresh install, or an old PlayStation layout (touch_layout_v2): start
            // from the default keyboard and mouse layout.
            layout = defaultLayout();
            if (prefs.contains("touch_layout_v2"))
                prefs.edit().remove("touch_layout_v2").apply();
        }
        return layout;
    }

    void save(SharedPreferences prefs) {
        prefs.edit().putString(LauncherSettings.KEY_TOUCH_LAYOUT, toJson()).apply();
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ---- the default layout --------------------------------------------

    static TouchLayout defaultLayout() {
        TouchLayout l = new TouchLayout();
        // Esc: pause and back, in every situation
        l.add(key("ESC", KeyEvent.KEYCODE_ESCAPE, 0.53f, 0.38f, 0.135f, 0.135f, SIT_ALL, false));

        // On foot and conversations
        l.add(key("W", KeyEvent.KEYCODE_W, 0.15f, 0.64f, 0.135f, 0.135f,
                SIT_ON_FOOT | SIT_CONVERSATION, false));
        l.add(key("A", KeyEvent.KEYCODE_A, 0.09f, 0.78f, 0.135f, 0.135f,
                SIT_ON_FOOT | SIT_CONVERSATION, false));
        l.add(key("S", KeyEvent.KEYCODE_S, 0.15f, 0.91f, 0.135f, 0.135f,
                SIT_ON_FOOT | SIT_CONVERSATION, false));
        l.add(key("D", KeyEvent.KEYCODE_D, 0.21f, 0.78f, 0.135f, 0.135f,
                SIT_ON_FOOT | SIT_CONVERSATION, false));
        l.add(key("SPACE", KeyEvent.KEYCODE_SPACE, 0.90f, 0.83f, 0.293f, 0.252f,
                SIT_ON_FOOT | SIT_CONVERSATION, false));
        l.add(key("L SHIFT", KeyEvent.KEYCODE_SHIFT_LEFT, 0.77f, 0.75f, 0.251f, 0.209f,
                SIT_ON_FOOT, false));
        l.add(key("C", KeyEvent.KEYCODE_C, 0.22f, 0.56f, 0.123f, 0.123f, SIT_ON_FOOT, false));
        l.add(key("F", KeyEvent.KEYCODE_F, 0.90f, 0.58f, 0.251f, 0.209f,
                SIT_ON_FOOT | SIT_DRIVING, false));
        l.add(mouse("LMB", MOUSE_LEFT, 0.71f, 0.42f, 0.335f, 0.293f,
                SIT_ON_FOOT | SIT_DRIVING, false));
        l.add(mouse("RMB\ntoggle", MOUSE_RIGHT, 0.22f, 0.33f, 0.376f, 0.294f,
                SIT_ON_FOOT, true));
        l.add(key("Q", KeyEvent.KEYCODE_Q, 0.08f, 0.37f, 0.123f, 0.123f,
                SIT_ON_FOOT | SIT_DRIVING, false));
        l.add(key("E", KeyEvent.KEYCODE_E, 0.08f, 0.51f, 0.123f, 0.123f,
                SIT_ON_FOOT | SIT_DRIVING, false));
        l.add(key("TAB", KeyEvent.KEYCODE_TAB, 0.08f, 0.24f, 0.135f, 0.135f,
                SIT_ON_FOOT | SIT_DRIVING, false));
        l.add(key("V", KeyEvent.KEYCODE_V, 0.40f, 0.65f, 0.123f, 0.123f,
                SIT_ON_FOOT | SIT_DRIVING, false));

        // Driving: separate copies of W, A, S, D and Space
        l.add(key("W", KeyEvent.KEYCODE_W, 0.90f, 0.83f, 0.293f, 0.252f, SIT_DRIVING, false));
        l.add(key("S", KeyEvent.KEYCODE_S, 0.76f, 0.83f, 0.251f, 0.233f, SIT_DRIVING, false));
        l.add(key("A", KeyEvent.KEYCODE_A, 0.09f, 0.80f, 0.233f, 0.233f, SIT_DRIVING, false));
        l.add(key("D", KeyEvent.KEYCODE_D, 0.23f, 0.80f, 0.233f, 0.233f, SIT_DRIVING, false));
        l.add(key("SPACE", KeyEvent.KEYCODE_SPACE, 0.62f, 0.72f, 0.242f, 0.187f,
                SIT_DRIVING, false));
        l.add(key("2", KeyEvent.KEYCODE_2, 0.57f, 0.90f, 0.123f, 0.123f, SIT_DRIVING, false));
        l.add(key("H", KeyEvent.KEYCODE_H, 0.33f, 0.68f, 0.123f, 0.123f, SIT_DRIVING, false));
        l.add(key("R", KeyEvent.KEYCODE_R, 0.33f, 0.84f, 0.123f, 0.123f, SIT_DRIVING, false));

        // Arrow keys: menus, map and vehicle control (lean and aircraft pitch)
        l.add(label("↑", KeyEvent.KEYCODE_DPAD_UP, 0.39f, 0.38f, 0.122f, 0.122f,
                SIT_MENU | SIT_MAP | SIT_DRIVING, false));
        l.add(label("↓", KeyEvent.KEYCODE_DPAD_DOWN, 0.39f, 0.50f, 0.122f, 0.122f,
                SIT_MENU | SIT_MAP | SIT_DRIVING, false));
        l.add(label("←", KeyEvent.KEYCODE_DPAD_LEFT, 0.34f, 0.42f, 0.122f, 0.122f,
                SIT_MENU | SIT_MAP | SIT_DRIVING, false));
        l.add(label("→", KeyEvent.KEYCODE_DPAD_RIGHT, 0.45f, 0.42f, 0.122f, 0.122f,
                SIT_MENU | SIT_MAP | SIT_DRIVING, false));

        // Enter: confirm in menus, skip cutscenes
        l.add(key("ENTER", KeyEvent.KEYCODE_ENTER, 0.90f, 0.83f, 0.293f, 0.252f,
                SIT_MENU | SIT_CUTSCENE, false));

        // Conversations: yes and no
        l.add(key("Y", KeyEvent.KEYCODE_Y, 0.70f, 0.78f, 0.169f, 0.169f,
                SIT_CONVERSATION, false));
        l.add(key("N", KeyEvent.KEYCODE_N, 0.79f, 0.78f, 0.169f, 0.169f,
                SIT_CONVERSATION, false));

        // Map: waypoint and zoom
        l.add(key("T", KeyEvent.KEYCODE_T, 0.90f, 0.83f, 0.251f, 0.209f, SIT_MAP, false));
        l.add(wheel("WHEEL\n▲", 1, 0.63f, 0.72f, 0.124f, 0.124f,
                SIT_ON_FOOT | SIT_MAP, false));
        l.add(wheel("WHEEL\n▼", -1, 0.63f, 0.87f, 0.124f, 0.124f,
                SIT_ON_FOOT | SIT_MAP, false));

        // Car with hydraulics: the numpad keys
        l.add(key("NUM 8", KeyEvent.KEYCODE_NUMPAD_8, 0.21f, 0.25f, 0.130f, 0.130f,
                SIT_HYDRAULICS, false));
        l.add(key("NUM 2", KeyEvent.KEYCODE_NUMPAD_2, 0.21f, 0.49f, 0.130f, 0.130f,
                SIT_HYDRAULICS, false));
        l.add(key("NUM 4", KeyEvent.KEYCODE_NUMPAD_4, 0.15f, 0.37f, 0.130f, 0.130f,
                SIT_HYDRAULICS, false));
        l.add(key("NUM 6", KeyEvent.KEYCODE_NUMPAD_6, 0.27f, 0.37f, 0.130f, 0.130f,
                SIT_HYDRAULICS, false));
        return l;
    }

    private static Button key(String label, int keyCode, float x, float y, float w, float h,
                              int situations, boolean toggle) {
        Button b = label(label, keyCode, x, y, w, h, situations, toggle);
        return b;
    }

    private static Button label(String label, int keyCode, float x, float y, float w, float h,
                                int situations, boolean toggle) {
        Button b = new Button();
        b.id = newId();
        b.label = label;
        b.key = keyCode;
        b.x = x;
        b.y = y;
        b.w = w;
        b.h = h;
        b.opacity = 0.65f;
        b.situations = situations;
        b.toggle = toggle;
        return b;
    }

    private static Button mouse(String label, int button, float x, float y, float w, float h,
                                int situations, boolean toggle) {
        Button b = new Button();
        b.id = newId();
        b.label = label;
        b.key = 0;
        b.mouse = button;
        b.x = x;
        b.y = y;
        b.w = w;
        b.h = h;
        b.opacity = 0.65f;
        b.situations = situations;
        b.toggle = toggle;
        return b;
    }

    private static Button wheel(String label, int direction, float x, float y, float w, float h,
                                int situations, boolean toggle) {
        Button b = new Button();
        b.id = newId();
        b.label = label;
        b.key = 0;
        b.mouse = -1;
        b.wheel = direction;
        b.x = x;
        b.y = y;
        b.w = w;
        b.h = h;
        b.opacity = 0.65f;
        b.situations = situations;
        b.toggle = toggle;
        return b;
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }

    static void addNewButton(TouchLayout layout, Button b) {
        b.id = newId();
        b.opacity = 0.65f;
        b.situations = SIT_ALL;
        layout.buttons.add(b);
    }
}
