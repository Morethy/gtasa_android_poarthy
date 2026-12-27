package mu.alma.gtasa.port;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.SparseBooleanArray;
import android.util.SparseIntArray;
import android.util.SparseLongArray;
import android.view.Choreographer;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import org.libsdl.app.SDLActivity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The on-screen PC keyboard and mouse buttons, drawn over SDL's surface. Keyboard
 * keys go through SDLActivity's Android key path, so SDL's keyboard state (Shift
 * included) is right. Mouse buttons and the wheel go through the native bridge
 * merged into the port's mouse reading. The optional joystick feeds the virtual
 * pad's left stick.
 */
public class TouchControlsView extends View implements Runnable {

    private static final int AXIS_LEFT_X = 0, AXIS_LEFT_Y = 1;

    private static final int STICK_NONE = 0, STICK_MENU = 1, STICK_TALK = 2, STICK_PLAY = 3;

    private static final float STICK_DEAD = 0.30f;
    private static final float MENU_ON = 0.34f;
    private static final float MENU_OFF = 0.22f;

    private static final int FORWARD = 0, BACK = 1, LEFT = 2, RIGHT = 3;
    private static final long MIN_HOLD_FALLBACK_MS = 250L;

    private static final class Control {
        final TouchLayout.Button button;
        final Set<Integer> pointers = new HashSet<Integer>();
        boolean latched;
        boolean toggled;
        boolean active;

        Control(TouchLayout.Button button) {
            this.button = button;
        }
    }

    private static native void nativePadAxis(int axis, int value);

    private static native void nativeMouseButton(int button, boolean down);

    private static native void nativeMouseWheel(int delta);

    private static native long nativeFrameCount();

    private final List<Control> controls = new ArrayList<Control>();
    private final TouchRenderer renderer = new TouchRenderer();
    private final List<Control> hitScratch = new ArrayList<Control>();
    private final TouchLayout layout;
    private final boolean joystickEnabled;
    private final float lookSensitivity;
    private final boolean invertLookX;
    private final boolean invertLookY;
    private final RectF stickBounds = new RectF();

    // key and mouse button state, shared by buttons that hold the same action
    private final SparseIntArray keyCounts = new SparseIntArray();
    private final SparseLongArray keyDownFrame = new SparseLongArray();
    private final SparseLongArray keyDownTime = new SparseLongArray();
    private final SparseBooleanArray keyPendingRelease = new SparseBooleanArray();
    private final int[] mouseCounts = new int[5];
    private final long[] mouseDownFrame = new long[5];
    private final long[] mouseDownTime = new long[5];
    private final boolean[] mousePendingRelease = new boolean[5];

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Choreographer choreographer = Choreographer.getInstance();
    private boolean holdCheckScheduled;
    private final Choreographer.FrameCallback holdCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            holdCheckScheduled = false;
            processPendingReleases();
        }
    };
    private final Runnable wheelRepeat = new Runnable() {
        @Override
        public void run() {
            boolean any = false;
            for (Control c : controls) {
                if (c.active && c.button.isWheel()) {
                    nativeMouseWheel(c.button.wheel * 120);
                    any = true;
                }
            }
            if (any)
                handler.postDelayed(this, 100L);
        }
    };

    // the optional joystick
    private float stickHomeX, stickHomeY, stickRadius;
    private float stickX, stickY, knobX, knobY;
    private float stickOriginX, stickOriginY;
    private int stickPointer = -1;
    private int leftAxisX, leftAxisY;
    private final boolean[] directionHeld = new boolean[4];

    // camera drag
    private float lookLastX, lookLastY, lookAccX, lookAccY;
    private float mouseRemX, mouseRemY;
    private int lookPointer = -1;
    private int rightAxisX, rightAxisY;
    private boolean lookTicking;

    // the current situation mask (TouchLayout.SIT_*)
    private int activeMask;

    public TouchControlsView(Context context, TouchLayout layout, boolean joystickEnabled,
                             float lookSensitivity, boolean invertLookX, boolean invertLookY) {
        super(context);
        this.layout = layout;
        this.joystickEnabled = joystickEnabled;
        this.lookSensitivity = lookSensitivity;
        this.invertLookX = invertLookX;
        this.invertLookY = invertLookY;
        for (TouchLayout.Button b : layout.buttons())
            controls.add(new Control(b));
        setClickable(true);
        setFocusable(false);
    }

    private void readStickHome(int width, int height) {
        RectF rect = TouchRenderer.joystickRect(layout.joystick(), width, height);
        stickHomeX = rect.centerX();
        stickHomeY = rect.centerY();
        stickRadius = Math.min(rect.width(), rect.height()) * 0.5f;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        readStickHome(w, h);
        if (stickPointer == -1) {
            stickX = stickHomeX;
            stickY = stickHomeY;
            knobX = stickX;
            knobY = stickY;
        }
        updateStickBounds();
    }

    private void updateStickBounds() {
        stickBounds.set(stickX - stickRadius, stickY - stickRadius,
                stickX + stickRadius, stickY + stickRadius);
    }

    @Override
    protected void onDetachedFromWindow() {
        releaseAll();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        if (visibility != VISIBLE)
            releaseAll();
        super.onWindowVisibilityChanged(visibility);
    }

    // ---- situations ----------------------------------------------------

    static int activeMaskFor(boolean vehicle, boolean hydraulics, boolean menu, boolean map,
                             boolean talk, boolean playing, boolean cutscene) {
        if (menu && map)
            return TouchLayout.SIT_MAP;
        if (menu)
            return TouchLayout.SIT_MENU;
        if (cutscene)
            return TouchLayout.SIT_CUTSCENE;
        if (talk)
            return TouchLayout.SIT_CONVERSATION;
        if (playing) {
            int mask = vehicle ? TouchLayout.SIT_DRIVING : TouchLayout.SIT_ON_FOOT;
            if (vehicle && hydraulics)
                mask |= TouchLayout.SIT_HYDRAULICS;
            return mask;
        }
        return 0;
    }

    public void setGameState(boolean vehicle, boolean hydraulics, boolean menu, boolean map,
                             boolean talk, boolean playing, boolean cutscene) {
        int mask = activeMaskFor(vehicle, hydraulics, menu, map, talk, playing, cutscene);
        if (mask == activeMask)
            return;
        int oldStickMode = stickMode();
        activeMask = mask;
        for (Control c : controls) {
            if (!isShown(c.button) && (!c.pointers.isEmpty() || c.latched || c.toggled)) {
                c.pointers.clear();
                c.latched = false;
                c.toggled = false;
            }
            updateControlActive(c);
        }
        if ((oldStickMode != stickMode() || !isJoystickShown()) && stickPointer != -1)
            releaseStick();
        if (!canLook())
            releaseLook();
        invalidate();
    }

    private boolean isShown(TouchLayout.Button b) {
        return (b.situations & activeMask) != 0;
    }

    private boolean canLook() {
        return (activeMask & (TouchLayout.SIT_ON_FOOT | TouchLayout.SIT_DRIVING)) != 0;
    }

    private int stickMode() {
        if ((activeMask & (TouchLayout.SIT_MENU | TouchLayout.SIT_MAP)) != 0)
            return STICK_MENU;
        if ((activeMask & TouchLayout.SIT_CUTSCENE) != 0)
            return STICK_NONE;
        if ((activeMask & TouchLayout.SIT_CONVERSATION) != 0)
            return STICK_TALK;
        if ((activeMask & (TouchLayout.SIT_ON_FOOT | TouchLayout.SIT_DRIVING)) != 0)
            return STICK_PLAY;
        return STICK_NONE;
    }

    private boolean isJoystickShown() {
        return joystickEnabled && stickMode() != STICK_NONE;
    }

    // ---- action state --------------------------------------------------

    private long frameCount() {
        long f = nativeFrameCount();
        return f < 0 ? 0 : f;
    }

    private void pressKey(int keyCode) {
        int old = keyCounts.get(keyCode, 0);
        keyCounts.put(keyCode, old + 1);
        if (old > 0)
            return;
        if (keyPendingRelease.get(keyCode, false)) {
            // still down; keep it held for the new press
            keyPendingRelease.delete(keyCode);
        } else {
            SDLActivity.onNativeKeyDown(keyCode);
        }
        keyDownFrame.put(keyCode, frameCount());
        keyDownTime.put(keyCode, SystemClock.uptimeMillis());
    }

    private void releaseKey(int keyCode) {
        int old = keyCounts.get(keyCode, 0);
        if (old <= 0)
            return;
        if (old > 1) {
            keyCounts.put(keyCode, old - 1);
            return;
        }
        keyCounts.delete(keyCode);
        if (canReleaseNow(keyDownFrame.get(keyCode, 0), keyDownTime.get(keyCode, 0))) {
            SDLActivity.onNativeKeyUp(keyCode);
            keyDownFrame.delete(keyCode);
            keyDownTime.delete(keyCode);
        } else {
            keyPendingRelease.put(keyCode, true);
            scheduleHoldCheck();
        }
    }

    private void pressMouse(int button) {
        if (button < 0 || button >= mouseCounts.length)
            return;
        if (mouseCounts[button]++ > 0)
            return;
        if (mousePendingRelease[button]) {
            mousePendingRelease[button] = false;
        } else {
            nativeMouseButton(button, true);
        }
        mouseDownFrame[button] = frameCount();
        mouseDownTime[button] = SystemClock.uptimeMillis();
    }

    private void releaseMouse(int button) {
        if (button < 0 || button >= mouseCounts.length)
            return;
        if (mouseCounts[button] <= 0)
            return;
        if (--mouseCounts[button] > 0)
            return;
        if (canReleaseNow(mouseDownFrame[button], mouseDownTime[button])) {
            nativeMouseButton(button, false);
            mouseDownFrame[button] = 0;
            mouseDownTime[button] = 0;
        } else {
            mousePendingRelease[button] = true;
            scheduleHoldCheck();
        }
    }

    private boolean canReleaseNow(long downFrame, long downTime) {
        if (downTime == 0)
            return true;
        long now = SystemClock.uptimeMillis();
        return frameCount() > downFrame || now - downTime >= MIN_HOLD_FALLBACK_MS;
    }

    private void scheduleHoldCheck() {
        if (!holdCheckScheduled) {
            holdCheckScheduled = true;
            choreographer.postFrameCallback(holdCallback);
        }
    }

    private void processPendingReleases() {
        long frame = frameCount();
        boolean waiting = false;
        for (int i = keyPendingRelease.size() - 1; i >= 0; i--) {
            int code = keyPendingRelease.keyAt(i);
            long downFrame = keyDownFrame.get(code, 0);
            long downTime = keyDownTime.get(code, 0);
            long now = SystemClock.uptimeMillis();
            if (frame > downFrame || now - downTime >= MIN_HOLD_FALLBACK_MS) {
                keyPendingRelease.delete(code);
                keyDownFrame.delete(code);
                keyDownTime.delete(code);
                SDLActivity.onNativeKeyUp(code);
            } else {
                waiting = true;
            }
        }
        for (int b = 0; b < mousePendingRelease.length; b++) {
            if (!mousePendingRelease[b])
                continue;
            long now = SystemClock.uptimeMillis();
            if (frame > mouseDownFrame[b] || now - mouseDownTime[b] >= MIN_HOLD_FALLBACK_MS) {
                mousePendingRelease[b] = false;
                mouseDownFrame[b] = 0;
                mouseDownTime[b] = 0;
                nativeMouseButton(b, false);
            } else {
                waiting = true;
            }
        }
        if (waiting)
            scheduleHoldCheck();
    }

    private void updateControlActive(Control c) {
        TouchLayout.Button b = c.button;
        boolean want = isShown(b) && (b.toggle ? c.toggled : (!c.pointers.isEmpty() || c.latched));
        if (want == c.active)
            return;
        c.active = want;
        if (want) {
            if (b.isKey())
                pressKey(b.key);
            else if (b.isMouse())
                pressMouse(b.mouse);
            else if (b.isWheel()) {
                nativeMouseWheel(b.wheel * 120);
                handler.removeCallbacks(wheelRepeat);
                handler.postDelayed(wheelRepeat, 400L);
            }
        } else {
            if (b.isKey())
                releaseKey(b.key);
            else if (b.isMouse())
                releaseMouse(b.mouse);
            else if (b.isWheel())
                updateWheelRepeat();
        }
    }

    private void updateWheelRepeat() {
        boolean any = false;
        for (Control c : controls) {
            if (c.active && c.button.isWheel()) {
                any = true;
                break;
            }
        }
        if (!any)
            handler.removeCallbacks(wheelRepeat);
    }

    // ---- drawing -------------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        for (Control c : controls) {
            TouchLayout.Button b = c.button;
            if (!isShown(b))
                continue;
            RectF rect = TouchRenderer.rect(b, width, height);
            renderer.draw(canvas, b, rect, c.active, 1f);
        }
        if (isJoystickShown()) {
            TouchLayout.Joystick j = layout.joystick();
            renderer.drawJoystick(canvas, stickBounds, j.opacity, knobX, knobY, stickPointer != -1);
        }
    }

    // ---- touch ---------------------------------------------------------

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                releaseAll();
                pointerDown(event, event.getActionIndex());
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                pointerDown(event, event.getActionIndex());
                break;
            case MotionEvent.ACTION_MOVE:
                pointerMove(event);
                releaseLostPointers(event);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                pointerUp(event, event.getActionIndex());
                break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_OUTSIDE:
                releaseAll();
                break;
            default:
                break;
        }
        invalidate();
        return true;
    }

    private void collectHits(float x, float y) {
        hitScratch.clear();
        int width = getWidth();
        int height = getHeight();
        float slop = Math.max(5f, Math.min(width, height) * 0.012f);
        for (Control c : controls) {
            if (!isShown(c.button))
                continue;
            RectF r = TouchRenderer.rect(c.button, width, height);
            float s = Math.max(slop, Math.min(r.width(), r.height()) * 0.12f);
            if (x >= r.left - s && x <= r.right + s && y >= r.top - s && y <= r.bottom + s)
                hitScratch.add(c);
        }
    }

    private void pointerDown(MotionEvent event, int index) {
        int id = event.getPointerId(index);
        float x = event.getX(index);
        float y = event.getY(index);
        int width = getWidth();
        int height = getHeight();

        collectHits(x, y);
        if (!hitScratch.isEmpty()) {
            // A drag that starts on a mouse button also turns the camera.
            if (canLook() && lookPointer == -1) {
                Control mouseControl = null;
                float best = Float.MAX_VALUE;
                for (Control c : hitScratch) {
                    if (!c.button.isMouse() || c.button.toggle)
                        continue;
                    RectF r = TouchRenderer.rect(c.button, width, height);
                    float d = Math.max(Math.abs(x - r.centerX()) / Math.max(1f, r.width()),
                            Math.abs(y - r.centerY()) / Math.max(1f, r.height()));
                    if (d < best) {
                        best = d;
                        mouseControl = c;
                    }
                }
                if (mouseControl != null) {
                    mouseControl.pointers.add(id);
                    mouseControl.latched = true;
                    updateControlActive(mouseControl);
                    lookPointer = id;
                    beginLook(x, y);
                    return;
                }
            }
            for (Control c : hitScratch) {
                if (c.button.toggle) {
                    c.toggled = !c.toggled;
                    updateControlActive(c);
                } else if (c.button.isMouse() && !c.latched && lookPointer != -1) {
                    c.pointers.add(id);
                    updateControlActive(c);
                } else {
                    c.pointers.add(id);
                    updateControlActive(c);
                }
            }
            return;
        }

        if (isJoystickShown() && stickPointer == -1) {
            boolean stickOnRight = stickHomeX >= width * 0.5f;
            boolean inStickHalf = stickOnRight ? x >= width * 0.5f : x < width * 0.5f;
            if (inStickHalf) {
                float margin = stickRadius * 0.75f;
                stickPointer = id;
                stickX = Math.max(margin, Math.min(x, width - margin));
                stickY = Math.max(margin, Math.min(y, height - margin));
                stickOriginX = stickX;
                stickOriginY = stickY;
                knobX = stickX;
                knobY = stickY;
                updateStickBounds();
                for (int d = 0; d < 4; d++)
                    setMenuDirection(d, false);
                return;
            }
        }

        if (canLook() && lookPointer == -1) {
            lookPointer = id;
            beginLook(x, y);
        }
    }

    private void pointerMove(MotionEvent event) {
        for (int i = 0; i < event.getPointerCount(); i++) {
            int id = event.getPointerId(i);
            float x = event.getX(i);
            float y = event.getY(i);
            if (id == stickPointer) {
                updateStick(x, y);
            } else if (id == lookPointer) {
                updateLook(x, y);
            } else {
                slide(id, x, y);
            }
        }
    }

    private void slide(int pointerId, float x, float y) {
        collectHits(x, y);
        for (Control c : controls) {
            if (!c.button.isMouse() && c.button.toggle)
                continue;
            if (c.button.toggle || c.latched)
                continue;
            boolean inside = hitScratch.contains(c);
            boolean had = c.pointers.contains(pointerId);
            if (inside && !had) {
                c.pointers.add(pointerId);
                updateControlActive(c);
            } else if (!inside && had) {
                c.pointers.remove(pointerId);
                updateControlActive(c);
            }
        }
    }

    private void pointerUp(MotionEvent event, int index) {
        int id = event.getPointerId(index);
        for (Control c : controls) {
            boolean had = c.pointers.remove(id);
            if (c.latched) {
                c.pointers.remove(id);
                c.latched = false;
                had = true;
            }
            if (had)
                updateControlActive(c);
        }
        if (id == stickPointer)
            releaseStick();
        if (id == lookPointer)
            releaseLook();
    }

    private void releaseLostPointers(MotionEvent event) {
        for (Control c : controls) {
            boolean changed = false;
            for (Integer id : new ArrayList<Integer>(c.pointers)) {
                if (event.findPointerIndex(id) == -1) {
                    c.pointers.remove(id);
                    c.latched = false;
                    changed = true;
                }
            }
            if (changed)
                updateControlActive(c);
        }
        if (stickPointer != -1 && event.findPointerIndex(stickPointer) == -1)
            releaseStick();
        if (lookPointer != -1 && event.findPointerIndex(lookPointer) == -1)
            releaseLook();
    }

    // ---- joystick ------------------------------------------------------

    private void releaseStick() {
        stickPointer = -1;
        stickX = stickHomeX;
        stickY = stickHomeY;
        knobX = stickX;
        knobY = stickY;
        updateStickBounds();
        for (int d = 0; d < 4; d++)
            setMenuDirection(d, false);
        setAxis(AXIS_LEFT_X, 0);
        setAxis(AXIS_LEFT_Y, 0);
        invalidate();
    }

    private void updateStick(float x, float y) {
        float dx = (x - stickOriginX) / Math.max(1f, stickRadius);
        float dy = (y - stickOriginY) / Math.max(1f, stickRadius);
        float length = (float) Math.hypot(dx, dy);

        float shownX = dx, shownY = dy;
        if (length > 1f) {
            shownX /= length;
            shownY /= length;
            length = 1f;
        }
        knobX = stickX + shownX * stickRadius * 0.62f;
        knobY = stickY + shownY * stickRadius * 0.62f;

        int mode = stickMode();
        if (mode == STICK_MENU) {
            updateMenuDirection(FORWARD, -dy);
            updateMenuDirection(BACK, dy);
            updateMenuDirection(LEFT, -dx);
            updateMenuDirection(RIGHT, dx);
            return;
        }
        if (mode == STICK_TALK) {
            updateMenuDirection(LEFT, -dx);
            updateMenuDirection(RIGHT, dx);
            return;
        }
        if (mode != STICK_PLAY)
            return;
        if (length < STICK_DEAD) {
            setAxis(AXIS_LEFT_X, 0);
            setAxis(AXIS_LEFT_Y, 0);
            return;
        }
        setAxis(AXIS_LEFT_X, (int) (shownX * 32767f));
        setAxis(AXIS_LEFT_Y, (int) (shownY * 32767f));
    }

    private void updateMenuDirection(int direction, float amount) {
        float threshold = directionHeld[direction] ? MENU_OFF : MENU_ON;
        setMenuDirection(direction, amount > threshold);
    }

    private void setMenuDirection(int direction, boolean on) {
        if (directionHeld[direction] == on)
            return;
        directionHeld[direction] = on;
        int key;
        int mode = stickMode();
        if (mode == STICK_TALK) {
            if (direction == LEFT)
                key = KeyEvent.KEYCODE_N;
            else if (direction == RIGHT)
                key = KeyEvent.KEYCODE_Y;
            else
                return;
        } else {
            switch (direction) {
                case FORWARD: key = KeyEvent.KEYCODE_DPAD_UP; break;
                case BACK: key = KeyEvent.KEYCODE_DPAD_DOWN; break;
                case LEFT: key = KeyEvent.KEYCODE_DPAD_LEFT; break;
                default: key = KeyEvent.KEYCODE_DPAD_RIGHT; break;
            }
        }
        if (on)
            pressKey(key);
        else
            releaseKey(key);
    }

    // ---- camera drag ---------------------------------------------------

    private void updateLook(float x, float y) {
        float dx = x - lookLastX;
        float dy = y - lookLastY;
        lookLastX = x;
        lookLastY = y;
        if (invertLookX)
            dx = -dx;
        if (invertLookY)
            dy = -dy;
        lookAccX += dx;
        lookAccY += dy;
    }

    private void beginLook(float x, float y) {
        lookLastX = x;
        lookLastY = y;
        lookAccX = lookAccY = 0f;
        mouseRemX = mouseRemY = 0f;
        if (!lookTicking) {
            lookTicking = true;
            postOnAnimation(this);
        }
    }

    @Override
    public void run() {
        if (lookPointer == -1) {
            lookTicking = false;
            return;
        }
        sendLookMouse(lookAccX, lookAccY);
        lookAccX = lookAccY = 0f;
        postOnAnimation(this);
    }

    private void releaseLook() {
        if (lookPointer == -1 && lookAccX == 0f && lookAccY == 0f)
            return;
        lookPointer = -1;
        lookTicking = false;
        removeCallbacks(this);
        if (lookAccX != 0f || lookAccY != 0f)
            sendLookMouse(lookAccX, lookAccY);
        lookAccX = lookAccY = 0f;
        setAxis(2, 0);
        setAxis(3, 0);
    }

    private void sendLookMouse(float dx, float dy) {
        dy = -dy;
        dx *= lookSensitivity;
        dy *= lookSensitivity;
        dx += mouseRemX;
        dy += mouseRemY;
        int ix = (int) dx;
        int iy = (int) dy;
        mouseRemX = dx - ix;
        mouseRemY = dy - iy;
        if (ix != 0 || iy != 0)
            SDLActivity.onNativeMouse(0, 2, ix, iy, true);
    }

    private void setAxis(int axis, int value) {
        if (axis == AXIS_LEFT_X) {
            if (leftAxisX == value)
                return;
            leftAxisX = value;
        } else if (axis == AXIS_LEFT_Y) {
            if (leftAxisY == value)
                return;
            leftAxisY = value;
        } else if (axis == 2) {
            if (rightAxisX == value)
                return;
            rightAxisX = value;
        } else if (axis == 3) {
            if (rightAxisY == value)
                return;
            rightAxisY = value;
        } else {
            return;
        }
        nativePadAxis(axis, value);
    }

    // ---- release everything --------------------------------------------

    public void releaseAll() {
        handler.removeCallbacks(wheelRepeat);
        choreographer.removeFrameCallback(holdCallback);
        holdCheckScheduled = false;
        for (int i = 0; i < keyCounts.size(); i++) {
            int code = keyCounts.keyAt(i);
            if (keyCounts.valueAt(i) > 0)
                SDLActivity.onNativeKeyUp(code);
        }
        for (int i = 0; i < keyPendingRelease.size(); i++) {
            if (keyPendingRelease.valueAt(i))
                SDLActivity.onNativeKeyUp(keyPendingRelease.keyAt(i));
        }
        keyCounts.clear();
        keyDownFrame.clear();
        keyDownTime.clear();
        keyPendingRelease.clear();
        for (int b = 0; b < mouseCounts.length; b++) {
            if (mouseCounts[b] > 0 || mousePendingRelease[b])
                nativeMouseButton(b, false);
            mouseCounts[b] = 0;
            mouseDownFrame[b] = 0;
            mouseDownTime[b] = 0;
            mousePendingRelease[b] = false;
        }
        for (Control c : controls) {
            c.pointers.clear();
            c.latched = false;
            c.toggled = false;
            c.active = false;
        }
        stickPointer = -1;
        stickX = stickHomeX;
        stickY = stickHomeY;
        knobX = stickX;
        knobY = stickY;
        updateStickBounds();
        for (int d = 0; d < 4; d++)
            directionHeld[d] = false;
        setAxis(AXIS_LEFT_X, 0);
        setAxis(AXIS_LEFT_Y, 0);
        releaseLook();
        setAxis(2, 0);
        setAxis(3, 0);
        invalidate();
    }
}
