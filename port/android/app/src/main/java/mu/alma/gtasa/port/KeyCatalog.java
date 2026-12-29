package mu.alma.gtasa.port;

import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Every key and mouse action the Add screen offers, and the names shown for them.
 * Keys that SDL's Android key path cannot deliver (Num Lock, shifted punctuation
 * and Android's KEYCODE_AT/PLUS) are left out.
 */
final class KeyCatalog {

    static final int ICON_NONE = 0;
    static final int ICON_BACKSPACE = 1;
    static final int ICON_UP = 2;
    static final int ICON_DOWN = 3;
    static final int ICON_LEFT = 4;
    static final int ICON_RIGHT = 5;

    static final class KeyCap {
        final String label;
        final String shift;
        final int key;      // Android key code, 0 for mouse actions
        final int mouse;    // DirectInput mouse button, -1 for keys
        final int wheel;    // +1 up, -1 down, 0 for keys and buttons
        final float weight; // relative width in the drawn row
        final int icon;
        final boolean dark;

        KeyCap(String label, String shift, int key, int mouse, int wheel, float weight,
               int icon, boolean dark) {
            this.label = label;
            this.shift = shift;
            this.key = key;
            this.mouse = mouse;
            this.wheel = wheel;
            this.weight = weight;
            this.icon = icon;
            this.dark = dark;
        }
    }

    static final class Row {
        final KeyCap[] caps;

        Row(KeyCap... caps) {
            this.caps = caps;
        }
    }

    private static final List<Row> KEYBOARD_ROWS = new ArrayList<Row>();

    private KeyCatalog() {
    }

    private static KeyCap k(String label, String shift, int key) {
        return new KeyCap(label, shift, key, -1, 0, 1f, ICON_NONE, false);
    }

    private static KeyCap k(String label, String shift, int key, float weight) {
        return new KeyCap(label, shift, key, -1, 0, weight, ICON_NONE, false);
    }

    private static KeyCap arrow(String label, int icon, int key) {
        return new KeyCap(label, null, key, -1, 0, 1f, icon, true);
    }

    private static KeyCap mouse(String label, int mouseButton, int icon) {
        return new KeyCap(label, null, 0, mouseButton, 0, 1f, icon, false);
    }

    private static KeyCap wheel(String label, int direction) {
        return new KeyCap(label, null, 0, -1, direction, 1f, ICON_NONE, false);
    }

    /** Modifier keys draw in the darker cap color in the keyboard and in game. */
    static boolean isModifierKey(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_TAB:
            case KeyEvent.KEYCODE_CAPS_LOCK:
            case KeyEvent.KEYCODE_DEL:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_SHIFT_LEFT:
            case KeyEvent.KEYCODE_SHIFT_RIGHT:
            case KeyEvent.KEYCODE_CTRL_LEFT:
            case KeyEvent.KEYCODE_CTRL_RIGHT:
            case KeyEvent.KEYCODE_ALT_LEFT:
            case KeyEvent.KEYCODE_ALT_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return true;
            default:
                break;
        }
        return keyCode >= KeyEvent.KEYCODE_F1 && keyCode <= KeyEvent.KEYCODE_F12;
    }

    static List<Row> keyboardRows() {
        if (!KEYBOARD_ROWS.isEmpty())
            return KEYBOARD_ROWS;
        KEYBOARD_ROWS.add(new Row(
                k("Esc", null, KeyEvent.KEYCODE_ESCAPE, 1.25f),
                k("F1", null, KeyEvent.KEYCODE_F1), k("F2", null, KeyEvent.KEYCODE_F2),
                k("F3", null, KeyEvent.KEYCODE_F3), k("F4", null, KeyEvent.KEYCODE_F4),
                k("F5", null, KeyEvent.KEYCODE_F5), k("F6", null, KeyEvent.KEYCODE_F6),
                k("F7", null, KeyEvent.KEYCODE_F7), k("F8", null, KeyEvent.KEYCODE_F8),
                k("F9", null, KeyEvent.KEYCODE_F9), k("F10", null, KeyEvent.KEYCODE_F10),
                k("F11", null, KeyEvent.KEYCODE_F11), k("F12", null, KeyEvent.KEYCODE_F12)));
        KEYBOARD_ROWS.add(new Row(
                k("`", "~", KeyEvent.KEYCODE_GRAVE),
                k("1", "!", KeyEvent.KEYCODE_1), k("2", "@", KeyEvent.KEYCODE_2),
                k("3", "#", KeyEvent.KEYCODE_3), k("4", "$", KeyEvent.KEYCODE_4),
                k("5", "%", KeyEvent.KEYCODE_5), k("6", "^", KeyEvent.KEYCODE_6),
                k("7", "&", KeyEvent.KEYCODE_7), k("8", "*", KeyEvent.KEYCODE_8),
                k("9", "(", KeyEvent.KEYCODE_9), k("0", ")", KeyEvent.KEYCODE_0),
                k("-", "_", KeyEvent.KEYCODE_MINUS), k("=", "+", KeyEvent.KEYCODE_EQUALS),
                backspace()));
        KEYBOARD_ROWS.add(new Row(
                k("Tab", null, KeyEvent.KEYCODE_TAB, 1.5f),
                k("Q", null, KeyEvent.KEYCODE_Q), k("W", null, KeyEvent.KEYCODE_W),
                k("E", null, KeyEvent.KEYCODE_E), k("R", null, KeyEvent.KEYCODE_R),
                k("T", null, KeyEvent.KEYCODE_T), k("Y", null, KeyEvent.KEYCODE_Y),
                k("U", null, KeyEvent.KEYCODE_U), k("I", null, KeyEvent.KEYCODE_I),
                k("O", null, KeyEvent.KEYCODE_O), k("P", null, KeyEvent.KEYCODE_P),
                k("[", "{", KeyEvent.KEYCODE_LEFT_BRACKET),
                k("]", "}", KeyEvent.KEYCODE_RIGHT_BRACKET),
                k("\\", "|", KeyEvent.KEYCODE_BACKSLASH)));
        KEYBOARD_ROWS.add(new Row(
                k("Caps", null, KeyEvent.KEYCODE_CAPS_LOCK, 1.75f),
                k("A", null, KeyEvent.KEYCODE_A), k("S", null, KeyEvent.KEYCODE_S),
                k("D", null, KeyEvent.KEYCODE_D), k("F", null, KeyEvent.KEYCODE_F),
                k("G", null, KeyEvent.KEYCODE_G), k("H", null, KeyEvent.KEYCODE_H),
                k("J", null, KeyEvent.KEYCODE_J), k("K", null, KeyEvent.KEYCODE_K),
                k("L", null, KeyEvent.KEYCODE_L),
                k(";", ":", KeyEvent.KEYCODE_SEMICOLON),
                k("'", "\"", KeyEvent.KEYCODE_APOSTROPHE),
                k("Enter", null, KeyEvent.KEYCODE_ENTER, 2.25f)));
        KEYBOARD_ROWS.add(new Row(
                k("L Shift", null, KeyEvent.KEYCODE_SHIFT_LEFT, 2.25f),
                k("Z", null, KeyEvent.KEYCODE_Z), k("X", null, KeyEvent.KEYCODE_X),
                k("C", null, KeyEvent.KEYCODE_C), k("V", null, KeyEvent.KEYCODE_V),
                k("B", null, KeyEvent.KEYCODE_B), k("N", null, KeyEvent.KEYCODE_N),
                k("M", null, KeyEvent.KEYCODE_M),
                k(",", "<", KeyEvent.KEYCODE_COMMA),
                k(".", ">", KeyEvent.KEYCODE_PERIOD),
                k("/", "?", KeyEvent.KEYCODE_SLASH),
                arrow("↑", ICON_UP, KeyEvent.KEYCODE_DPAD_UP),
                k("R Shift", null, KeyEvent.KEYCODE_SHIFT_RIGHT, 1.75f)));
        KEYBOARD_ROWS.add(new Row(
                k("L Ctrl", null, KeyEvent.KEYCODE_CTRL_LEFT, 1.5f),
                k("L Alt", null, KeyEvent.KEYCODE_ALT_LEFT, 1.25f),
                k("Space", null, KeyEvent.KEYCODE_SPACE, 6.25f),
                k("R Alt", null, KeyEvent.KEYCODE_ALT_RIGHT, 1.25f),
                k("R Ctrl", null, KeyEvent.KEYCODE_CTRL_RIGHT, 1.5f),
                arrow("←", ICON_LEFT, KeyEvent.KEYCODE_DPAD_LEFT),
                arrow("↓", ICON_DOWN, KeyEvent.KEYCODE_DPAD_DOWN),
                arrow("→", ICON_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT)));
        return KEYBOARD_ROWS;
    }

    private static KeyCap backspace() {
        return new KeyCap("", null, KeyEvent.KEYCODE_DEL, -1, 0, 2f, ICON_BACKSPACE, false);
    }

    // Navigation and numpad keys on the second Add tab.
    static KeyCap nav(String label, int key) {
        return new KeyCap(label, null, key, -1, 0, 1f, ICON_NONE, false);
    }

    static KeyCap numpad(String label, int key) {
        return new KeyCap(label, null, key, -1, 0, 1f, ICON_NONE, false);
    }

    static KeyCap numpadWide(String label, int key) {
        return new KeyCap(label, null, key, -1, 0, 2f, ICON_NONE, false);
    }

    static KeyCap mouseButton(String label, int mouseButton) {
        return mouse(label, mouseButton, ICON_NONE);
    }

    static KeyCap mouseWheel(String label, int direction) {
        return wheel(label, direction);
    }

    // ---- names ---------------------------------------------------------

    static String keyName(TouchLayout.Button b) {
        if (b.isMouse()) {
            switch (b.mouse) {
                case TouchLayout.MOUSE_LEFT:
                    return "LMB";
                case TouchLayout.MOUSE_RIGHT:
                    return "RMB";
                case TouchLayout.MOUSE_MIDDLE:
                    return "MMB";
                default:
                    return "Mouse";
            }
        }
        if (b.isWheel())
            return b.wheel > 0 ? "Wheel up" : "Wheel down";
        return keyName(b.key);
    }

    static String keyName(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_ESCAPE: return "Esc";
            case KeyEvent.KEYCODE_TAB: return "Tab";
            case KeyEvent.KEYCODE_CAPS_LOCK: return "Caps Lock";
            case KeyEvent.KEYCODE_SHIFT_LEFT: return "L Shift";
            case KeyEvent.KEYCODE_SHIFT_RIGHT: return "R Shift";
            case KeyEvent.KEYCODE_CTRL_LEFT: return "L Ctrl";
            case KeyEvent.KEYCODE_CTRL_RIGHT: return "R Ctrl";
            case KeyEvent.KEYCODE_ALT_LEFT: return "L Alt";
            case KeyEvent.KEYCODE_ALT_RIGHT: return "R Alt";
            case KeyEvent.KEYCODE_SPACE: return "Space";
            case KeyEvent.KEYCODE_ENTER: return "Enter";
            case KeyEvent.KEYCODE_DEL: return "Backspace";
            case KeyEvent.KEYCODE_FORWARD_DEL: return "Delete";
            case KeyEvent.KEYCODE_INSERT: return "Insert";
            case KeyEvent.KEYCODE_MOVE_HOME: return "Home";
            case KeyEvent.KEYCODE_MOVE_END: return "End";
            case KeyEvent.KEYCODE_PAGE_UP: return "PgUp";
            case KeyEvent.KEYCODE_PAGE_DOWN: return "PgDn";
            case KeyEvent.KEYCODE_DPAD_UP: return "↑";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "↓";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "←";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "→";
            case KeyEvent.KEYCODE_NUMPAD_0: return "Num 0";
            case KeyEvent.KEYCODE_NUMPAD_1: return "Num 1";
            case KeyEvent.KEYCODE_NUMPAD_2: return "Num 2";
            case KeyEvent.KEYCODE_NUMPAD_3: return "Num 3";
            case KeyEvent.KEYCODE_NUMPAD_4: return "Num 4";
            case KeyEvent.KEYCODE_NUMPAD_5: return "Num 5";
            case KeyEvent.KEYCODE_NUMPAD_6: return "Num 6";
            case KeyEvent.KEYCODE_NUMPAD_7: return "Num 7";
            case KeyEvent.KEYCODE_NUMPAD_8: return "Num 8";
            case KeyEvent.KEYCODE_NUMPAD_9: return "Num 9";
            case KeyEvent.KEYCODE_NUMPAD_DIVIDE: return "Num /";
            case KeyEvent.KEYCODE_NUMPAD_MULTIPLY: return "Num *";
            case KeyEvent.KEYCODE_NUMPAD_SUBTRACT: return "Num -";
            case KeyEvent.KEYCODE_NUMPAD_ADD: return "Num +";
            case KeyEvent.KEYCODE_NUMPAD_DOT: return "Num .";
            case KeyEvent.KEYCODE_NUMPAD_ENTER: return "Num Enter";
            case KeyEvent.KEYCODE_F1: return "F1";
            case KeyEvent.KEYCODE_F2: return "F2";
            case KeyEvent.KEYCODE_F3: return "F3";
            case KeyEvent.KEYCODE_F4: return "F4";
            case KeyEvent.KEYCODE_F5: return "F5";
            case KeyEvent.KEYCODE_F6: return "F6";
            case KeyEvent.KEYCODE_F7: return "F7";
            case KeyEvent.KEYCODE_F8: return "F8";
            case KeyEvent.KEYCODE_F9: return "F9";
            case KeyEvent.KEYCODE_F10: return "F10";
            case KeyEvent.KEYCODE_F11: return "F11";
            case KeyEvent.KEYCODE_F12: return "F12";
            case KeyEvent.KEYCODE_GRAVE: return "`";
            default:
                break;
        }
        if (keyCode >= KeyEvent.KEYCODE_A && keyCode <= KeyEvent.KEYCODE_Z)
            return String.valueOf((char) ('A' + keyCode - KeyEvent.KEYCODE_A));
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9)
            return String.valueOf((char) ('0' + keyCode - KeyEvent.KEYCODE_0));
        return "Key " + keyCode;
    }

    /** A new button for an Add screen key cap, with a default size for its kind. */
    static TouchLayout.Button newButton(KeyCap cap) {
        TouchLayout.Button b = new TouchLayout.Button();
        b.key = cap.key;
        b.mouse = cap.mouse;
        b.wheel = cap.wheel;
        if (cap.mouse >= 0) {
            b.label = cap.label;
            if (cap.mouse == TouchLayout.MOUSE_MIDDLE) {
                b.w = 0.16f;
                b.h = 0.16f;
            } else {
                b.w = 0.25f;
                b.h = 0.19f;
            }
        } else if (cap.wheel != 0) {
            b.label = cap.wheel > 0 ? "WHEEL\n▲" : "WHEEL\n▼";
            b.w = 0.13f;
            b.h = 0.15f;
        } else {
            b.label = cap.label;
            if (cap.key == KeyEvent.KEYCODE_SPACE) {
                b.w = 0.26f;
                b.h = 0.16f;
            } else if (cap.key == KeyEvent.KEYCODE_SHIFT_LEFT
                    || cap.key == KeyEvent.KEYCODE_SHIFT_RIGHT
                    || cap.key == KeyEvent.KEYCODE_CTRL_LEFT
                    || cap.key == KeyEvent.KEYCODE_CTRL_RIGHT
                    || cap.key == KeyEvent.KEYCODE_ALT_LEFT
                    || cap.key == KeyEvent.KEYCODE_ALT_RIGHT
                    || cap.key == KeyEvent.KEYCODE_TAB
                    || cap.key == KeyEvent.KEYCODE_CAPS_LOCK) {
                b.w = 0.19f;
                b.h = 0.15f;
            } else if (cap.key == KeyEvent.KEYCODE_ENTER
                    || cap.key == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                b.w = 0.20f;
                b.h = 0.16f;
            } else if (cap.icon != ICON_NONE) {
                b.w = 0.122f;
                b.h = 0.122f;
            } else {
                b.w = 0.13f;
                b.h = 0.13f;
            }
        }
        b.id = TouchLayout.newId();
        b.x = 0.5f;
        b.y = 0.5f;
        return b;
    }
}
