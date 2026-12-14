package mu.alma.gtasa.port;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import org.libsdl.app.SDLActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * The on-screen controls, drawn over SDL's surface. The port attaches a virtual
 * controller, so every button here feeds the same SDL pad the game already reads.
 */
public class TouchControlsView extends View implements Runnable {

    private static final int AXIS_LEFT_X = 0, AXIS_LEFT_Y = 1, AXIS_RIGHT_X = 2, AXIS_RIGHT_Y = 3;
    private static final int AXIS_TRIGGER_LEFT = 4, AXIS_TRIGGER_RIGHT = 5;

    private static final int PAD_MAP_MARK = 1;

    private static final int ACTION_NONE = 0, ACTION_KEY = 1, ACTION_AXIS = 2,
            ACTION_MAP_MARK = 3, ACTION_PAD = 4;
    private static final int STICK_NONE = 0, STICK_MENU = 1, STICK_TALK = 2, STICK_PLAY = 3;

    private static final int TRIGGER_RELEASED = -32768;
    private static final int TRIGGER_PRESSED = 32767;

    private static final float STICK_DEAD = 0.30f;
    private static final float MENU_ON = 0.34f;
    private static final float MENU_OFF = 0.22f;

    private static final int FORWARD = 0, BACK = 1, LEFT = 2, RIGHT = 3;
    private static final int[][] MENU_KEYS = {
            {KeyEvent.KEYCODE_DPAD_UP},
            {KeyEvent.KEYCODE_DPAD_DOWN},
            {KeyEvent.KEYCODE_DPAD_LEFT},
            {KeyEvent.KEYCODE_DPAD_RIGHT},
    };

    private static final class Control {
        final TouchLayout.Item item;
        int pointerId = -1;
        int actionMode = ACTION_NONE;
        boolean pressed;

        Control(TouchLayout.Item item) {
            this.item = item;
        }
    }

    private final List<Control> controls = new ArrayList<Control>();
    private final TouchRenderer renderer = new TouchRenderer();
    private final RectF bounds = new RectF();
    private final RectF stickBounds = new RectF();
    private final Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final float lookSensitivity;
    private final boolean invertLookX;
    private final boolean invertLookY;

    private float stickHomeX, stickHomeY, stickRadius;
    private float stickX, stickY, knobX, knobY;
    private float stickOriginX, stickOriginY;
    private int stickPointer = -1;
    private int leftAxisX, leftAxisY;
    private final boolean[] directionHeld = new boolean[4];

    private float lookLastX, lookLastY, lookAccX, lookAccY;
    private float mouseRemX, mouseRemY;
    private int lookPointer = -1;
    private int rightAxisX, rightAxisY;
    private boolean lookTicking;

    private int leftTrigger = TRIGGER_RELEASED, rightTrigger = TRIGGER_RELEASED;

    private boolean vehicle;
    private boolean frontend;
    private boolean mapScreen;
    private boolean conversation;
    private boolean playing;
    private boolean cutscene;

    public TouchControlsView(Context context, TouchLayout layout, float lookSensitivity,
                             boolean invertLookX, boolean invertLookY) {
        super(context);
        this.lookSensitivity = lookSensitivity;
        this.invertLookX = invertLookX;
        this.invertLookY = invertLookY;

        for (TouchLayout.Item item : layout.items())
            controls.add(new Control(item));

        setClickable(true);
        setFocusable(false);
        hintPaint.setTextAlign(Paint.Align.CENTER);
        hintPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    }

    private static native void nativePadAxis(int axis, int value);

    private static native void nativePadButton(int button, boolean down);

    private Control controlForStick() {
        for (Control control : controls) {
            if (control.item.isStick())
                return control;
        }
        return null;
    }

    private static boolean isMapMarker(TouchLayout.Item item) {
        return "circle".equals(item.id);
    }

    private static boolean isDpad(TouchLayout.Item item) {
        return item.id.startsWith("dpad_");
    }

    private static boolean isCross(TouchLayout.Item item) {
        return "cross".equals(item.id);
    }

    private static boolean isStart(TouchLayout.Item item) {
        return "start".equals(item.id);
    }

    private boolean isShown(TouchLayout.Item item) {
        if (!item.visible)
            return false;
        if (mapScreen)
            return item.isStick() || isDpad(item) || isMapMarker(item) ||
                    item.triggerAxis != -1 || isStart(item);
        if (frontend)
            return item.isStick() || isDpad(item) || isCross(item) ||
                    isMapMarker(item) || isStart(item);
        if (cutscene)
            return isCross(item);
        if (conversation)
            return item.isStick() || "dpad_left".equals(item.id) ||
                    "dpad_right".equals(item.id);
        if (!playing)
            return false;
        return !vehicle || !"r3".equals(item.id);
    }

    private boolean canUsePlayTouch() {
        return playing && !frontend && !mapScreen && !cutscene && !conversation;
    }

    private int stickMode() {
        if (frontend || mapScreen)
            return STICK_MENU;
        if (cutscene)
            return STICK_NONE;
        if (conversation)
            return STICK_TALK;
        if (playing)
            return STICK_PLAY;
        return STICK_NONE;
    }

    private int actionModeFor(TouchLayout.Item item) {
        if (item.alwaysKey)
            return ACTION_KEY;
        if (frontend) {
            if (mapScreen && isMapMarker(item))
                return ACTION_MAP_MARK;
            if (mapScreen && item.triggerAxis != -1)
                return ACTION_AXIS;
            if (item.menuKey != 0)
                return ACTION_KEY;
            return ACTION_NONE;
        }
        if (item.triggerAxis != -1)
            return ACTION_AXIS;
        if (item.padButton >= 0)
            return ACTION_PAD;
        return ACTION_NONE;
    }

    private static float hitDistance(RectF bounds, float x, float y) {
        float slop = Math.max(2f, Math.min(bounds.width(), bounds.height()) * 0.10f);
        float halfW = Math.max(1f, bounds.width() * 0.5f + slop);
        float halfH = Math.max(1f, bounds.height() * 0.5f + slop);
        return Math.max(Math.abs(x - bounds.centerX()) / halfW,
                Math.abs(y - bounds.centerY()) / halfH);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        Control stick = controlForStick();
        if (stick != null && stick.item.isStick()) {
            RectF rect = TouchRenderer.rect(stick.item, w, h);
            stickHomeX = rect.centerX();
            stickHomeY = rect.centerY();
            stickRadius = Math.min(rect.width(), rect.height()) * 0.5f;
        } else {
            stickHomeX = w * 0.170f;
            stickHomeY = h * 0.730f;
            stickRadius = Math.min(w, h) * 0.150f;
        }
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

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        for (Control control : controls) {
            TouchLayout.Item item = control.item;
            if (!isShown(item))
                continue;
            RectF rect = TouchRenderer.rect(item, width, height);
            if (item.isStick()) {
                renderer.drawStick(canvas, stickBounds, item.opacity, knobX, knobY, control.pressed);
            } else {
                renderer.draw(canvas, item, rect, control.pressed, 1f);
                String label = null;
                if (mapScreen && isMapMarker(item))
                    label = "MARK";
                else if (mapScreen && isStart(item))
                    label = "BACK";
                else if (frontend && isCross(item))
                    label = "OK";
                else if (frontend && (isMapMarker(item) || isStart(item)))
                    label = "BACK";
                else if (cutscene && isCross(item))
                    label = "SKIP";
                if (label != null)
                    drawMenuLabel(canvas, control, label, rect);
            }
        }
        if (conversation && !frontend)
            drawConversationHint(canvas);
    }

    private void drawMenuLabel(Canvas canvas, Control control, String label, RectF rect) {
        hintPaint.setTextSize(Math.max(8f, Math.min(rect.height() * 0.30f,
                rect.width() * 0.80f / (0.60f * Math.max(1, label.length())))));
        hintPaint.setColor(0xFFF3D27A);
        hintPaint.setAlpha((int) (255f * control.item.opacity));
        Paint.FontMetrics metrics = hintPaint.getFontMetrics();
        canvas.drawText(label, rect.centerX(),
                rect.top - (metrics.ascent + metrics.descent) * 0.5f - rect.height() * 0.08f,
                hintPaint);
        hintPaint.setAlpha(255);
    }

    private void drawConversationHint(Canvas canvas) {
        hintPaint.setTextSize(Math.max(10f, getHeight() * 0.022f));
        hintPaint.setColor(0xFFF3F5F6);
        hintPaint.setAlpha(170);
        canvas.drawText("LEFT: NO     RIGHT: YES", getWidth() * 0.5f, getHeight() * 0.96f,
                hintPaint);
        hintPaint.setAlpha(255);
    }

    public void setGameState(boolean vehicle, boolean menu, boolean map, boolean talk,
                             boolean playing, boolean cutscene) {
        boolean changed = this.vehicle != vehicle || frontend != menu || mapScreen != map ||
                conversation != talk || this.playing != playing || this.cutscene != cutscene;
        if (!changed)
            return;
        int oldStickMode = stickMode();
        this.vehicle = vehicle;
        frontend = menu;
        mapScreen = map;
        conversation = talk;
        this.playing = playing;
        this.cutscene = cutscene;
        for (Control control : controls) {
            if (control.item.isStick())
                continue;
            if ((control.pointerId != -1 || control.pressed) &&
                    (!isShown(control.item) ||
                     control.actionMode != actionModeFor(control.item))) {
                release(control);
                control.pointerId = -1;
            }
        }
        Control stick = controlForStick();
        if (stick != null && stickPointer != -1 &&
                (oldStickMode != stickMode() || !isShown(stick.item)))
            releaseStick();
        if (!canUsePlayTouch())
            releaseLook();
        invalidate();
    }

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

    private void pointerDown(MotionEvent event, int index) {
        int id = event.getPointerId(index);
        float x = event.getX(index);
        float y = event.getY(index);
        int width = getWidth();
        int height = getHeight();

        Control hit = null;
        float best = Float.MAX_VALUE;
        for (Control control : controls) {
            if (control.item.isStick() || !isShown(control.item))
                continue;
            RectF rect = TouchRenderer.rect(control.item, width, height);
            float distance = hitDistance(rect, x, y);
            if (distance <= 1f && distance < best) {
                hit = control;
                best = distance;
            }
        }
        if (hit != null) {
            if (hit.pointerId == -1 && press(hit)) {
                hit.pointerId = id;
                hit.pressed = true;
            }
            return;
        }

        Control stick = controlForStick();
        boolean stickOnRight = stickHomeX >= width * 0.5f;
        boolean inStickHalf = stickOnRight ? x >= width * 0.5f : x < width * 0.5f;
        if (stick != null && stick.item.isStick() && isShown(stick.item) && inStickHalf) {
            if (stickPointer == -1) {
                float margin = stickRadius * 0.75f;
                stickPointer = id;
                stickX = Math.max(margin, Math.min(x, width - margin));
                stickY = Math.max(margin, Math.min(y, height - margin));
                stickOriginX = stickX;
                stickOriginY = stickY;
                knobX = stickX;
                knobY = stickY;
                updateStickBounds();
                stick.pressed = true;
                for (int d = 0; d < 4; d++)
                    setMenuDirection(d, false);
            }
            return;
        }

        if (canUsePlayTouch() && lookPointer == -1) {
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
            }
        }
    }

    private void pointerUp(MotionEvent event, int index) {
        int id = event.getPointerId(index);
        for (Control control : controls) {
            if (control.pointerId == id) {
                release(control);
                control.pointerId = -1;
                control.pressed = false;
            }
        }
        if (id == stickPointer) {
            releaseStick();
        }
        if (id == lookPointer) {
            releaseLook();
        }
    }

    private void releaseLostPointers(MotionEvent event) {
        for (Control control : controls) {
            if (control.pointerId != -1 && event.findPointerIndex(control.pointerId) == -1) {
                release(control);
                control.pointerId = -1;
                control.pressed = false;
            }
        }
        if (stickPointer != -1 && event.findPointerIndex(stickPointer) == -1)
            releaseStick();
        if (lookPointer != -1 && event.findPointerIndex(lookPointer) == -1)
            releaseLook();
    }

    private void releaseStick() {
        stickPointer = -1;
        stickX = stickHomeX;
        stickY = stickHomeY;
        knobX = stickX;
        knobY = stickY;
        updateStickBounds();
        Control stick = controlForStick();
        if (stick != null)
            stick.pressed = false;
        for (int d = 0; d < 4; d++)
            setMenuDirection(d, false);
        setAxis(AXIS_LEFT_X, 0);
        setAxis(AXIS_LEFT_Y, 0);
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
        setAxis(AXIS_RIGHT_X, 0);
        setAxis(AXIS_RIGHT_Y, 0);
    }

    private boolean press(Control control) {
        TouchLayout.Item item = control.item;
        control.actionMode = actionModeFor(item);
        switch (control.actionMode) {
            case ACTION_KEY:
                SDLActivity.onNativeKeyDown(item.menuKey);
                break;
            case ACTION_AXIS:
                setAxis(item.triggerAxis, TRIGGER_PRESSED);
                break;
            case ACTION_MAP_MARK:
                nativePadButton(PAD_MAP_MARK, true);
                break;
            case ACTION_PAD:
                nativePadButton(item.padButton, true);
                break;
            default:
                break;
        }
        return true;
    }

    private void release(Control control) {
        if (!control.pressed)
            return;
        TouchLayout.Item item = control.item;
        switch (control.actionMode) {
            case ACTION_KEY:
                SDLActivity.onNativeKeyUp(item.menuKey);
                break;
            case ACTION_AXIS:
                setAxis(item.triggerAxis, TRIGGER_RELEASED);
                break;
            case ACTION_MAP_MARK:
                nativePadButton(PAD_MAP_MARK, false);
                break;
            case ACTION_PAD:
                nativePadButton(item.padButton, false);
                break;
            default:
                break;
        }
        control.actionMode = ACTION_NONE;
        control.pressed = false;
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

        if (frontend) {
            updateMenuDirection(FORWARD, -dy);
            updateMenuDirection(BACK, dy);
            updateMenuDirection(LEFT, -dx);
            updateMenuDirection(RIGHT, dx);
            return;
        }
        if (conversation) {
            updateMenuDirection(LEFT, -dx);
            updateMenuDirection(RIGHT, dx);
            return;
        }

        if (length < STICK_DEAD) {
            setAxis(AXIS_LEFT_X, 0);
            setAxis(AXIS_LEFT_Y, 0);
            return;
        }
        setAxis(AXIS_LEFT_X, (int) (shownX * 32767f));
        setAxis(AXIS_LEFT_Y, (int) (shownY * 32767f));
    }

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
        } else if (axis == AXIS_RIGHT_X) {
            if (rightAxisX == value)
                return;
            rightAxisX = value;
        } else if (axis == AXIS_RIGHT_Y) {
            if (rightAxisY == value)
                return;
            rightAxisY = value;
        } else if (axis == AXIS_TRIGGER_LEFT) {
            if (leftTrigger == value)
                return;
            leftTrigger = value;
        } else if (axis == AXIS_TRIGGER_RIGHT) {
            if (rightTrigger == value)
                return;
            rightTrigger = value;
        }
        nativePadAxis(axis, value);
    }

    private void updateMenuDirection(int direction, float amount) {
        float threshold = directionHeld[direction] ? MENU_OFF : MENU_ON;
        setMenuDirection(direction, amount > threshold);
    }

    private void setMenuDirection(int direction, boolean on) {
        if (directionHeld[direction] == on)
            return;
        directionHeld[direction] = on;
        for (int key : MENU_KEYS[direction]) {
            if (on)
                SDLActivity.onNativeKeyDown(key);
            else
                SDLActivity.onNativeKeyUp(key);
        }
    }

    public void releaseAll() {
        for (Control control : controls) {
            if (control.pointerId != -1 || control.pressed) {
                release(control);
                control.pointerId = -1;
                control.pressed = false;
            }
        }
        releaseStick();
        releaseLook();
        for (int d = 0; d < 4; d++)
            setMenuDirection(d, false);
        setAxis(AXIS_TRIGGER_LEFT, TRIGGER_RELEASED);
        setAxis(AXIS_TRIGGER_RIGHT, TRIGGER_RELEASED);
        invalidate();
    }
}
