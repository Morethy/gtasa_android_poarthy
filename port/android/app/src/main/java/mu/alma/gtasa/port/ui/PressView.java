package mu.alma.gtasa.port.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;

/** Shared press, hover, focus and ripple feedback for custom controls. */
public abstract class PressView extends View {
    private static final DecelerateInterpolator RIPPLE_INTERPOLATOR =
            new DecelerateInterpolator(1.6f);

    private final Paint overlayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint focusPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final Path rippleCircle = new Path();
    private final Path rippleClip = new Path();
    private final RectF clipRect = new RectF();
    private ValueAnimator rippleAnimator;
    private float clippedWidth = -1f;
    private float clippedHeight = -1f;
    private float clippedRadius = -1f;
    private float rippleX;
    private float rippleY;
    private float rippleProgress = -1f;
    private boolean hovered;
    private int focusColor = Ui.ACCENT;

    protected PressView(Context context) {
        super(context);
        Ui.init(context);
        setFocusable(true);
        setClickable(true);
        setSoundEffectsEnabled(false);
        overlayPaint.setStyle(Paint.Style.FILL);
        ripplePaint.setStyle(Paint.Style.FILL);
        ripplePaint.setColor(0xFFFFF0E1);
        focusPaint.setStyle(Paint.Style.STROKE);
        focusPaint.setStrokeWidth(Ui.dp(2f));
    }

    protected void drawState(Canvas canvas, float overlayRadiusDp, float focusRadiusDp) {
        drawState(canvas, overlayRadiusDp, focusRadiusDp, true);
    }

    protected void drawState(Canvas canvas, float overlayRadiusDp, float focusRadiusDp,
                             boolean pressOverlay) {
        float radius = Ui.dp(overlayRadiusDp);
        if (pressOverlay) {
            int overlay = 0;
            if (isEnabled() && isPressed())
                overlay = Ui.STATE_PRESSED;
            else if (isEnabled() && hovered)
                overlay = Ui.STATE_HOVER;
            else if (isFocused())
                overlay = Ui.STATE_FOCUS_WASH;
            if (overlay != 0) {
                overlayPaint.setColor(overlay);
                canvas.drawRoundRect(0f, 0f, getWidth(), getHeight(), radius, radius, overlayPaint);
            }
        }

        if (isEnabled() && rippleProgress >= 0f && getWidth() > 0 && getHeight() > 0) {
            float width = getWidth();
            float height = getHeight();
            float maxRadius = (float) Math.hypot(
                    Math.max(rippleX, width - rippleX),
                    Math.max(rippleY, height - rippleY));
            float current = maxRadius * rippleProgress;
            ripplePaint.setAlpha(Math.round(255f * 0.12f * (1f - rippleProgress)));
            float clipRadius = Math.min(radius, Math.min(width, height) * 0.5f);
            if (clipRadius <= 0.01f) {
                canvas.save();
                canvas.clipRect(0f, 0f, width, height);
                canvas.drawCircle(rippleX, rippleY, current, ripplePaint);
                canvas.restore();
            } else {
                boolean avoidsCorners =
                        cornerSquareDistanceSq(rippleX, rippleY, 0f, 0f, clipRadius, width, height)
                                >= current * current
                        && cornerSquareDistanceSq(rippleX, rippleY, width - clipRadius, 0f,
                                clipRadius, width, height) >= current * current
                        && cornerSquareDistanceSq(rippleX, rippleY, 0f, height - clipRadius,
                                clipRadius, width, height) >= current * current
                        && cornerSquareDistanceSq(rippleX, rippleY, width - clipRadius,
                                height - clipRadius, clipRadius, width, height)
                                >= current * current;
                if (avoidsCorners) {
                    if (rippleX - current >= 0f && rippleX + current <= width
                            && rippleY - current >= 0f && rippleY + current <= height) {
                        canvas.drawCircle(rippleX, rippleY, current, ripplePaint);
                    } else {
                        canvas.save();
                        canvas.clipRect(0f, 0f, width, height);
                        canvas.drawCircle(rippleX, rippleY, current, ripplePaint);
                        canvas.restore();
                    }
                } else if (coversRoundedRect(rippleX, rippleY, current, clipRadius,
                        width, height)) {
                    canvas.drawRoundRect(0f, 0f, width, height, clipRadius, clipRadius,
                            ripplePaint);
                } else {
                    if (clippedWidth != width || clippedHeight != height
                            || clippedRadius != clipRadius) {
                        clipRect.set(0f, 0f, width, height);
                        clipPath.reset();
                        clipPath.addRoundRect(clipRect, clipRadius, clipRadius, Path.Direction.CW);
                        clippedWidth = width;
                        clippedHeight = height;
                        clippedRadius = clipRadius;
                    }
                    rippleCircle.reset();
                    rippleCircle.addCircle(rippleX, rippleY, current, Path.Direction.CW);
                    if (rippleClip.op(rippleCircle, clipPath, Path.Op.INTERSECT))
                        canvas.drawPath(rippleClip, ripplePaint);
                }
            }
        }

        if (isFocused())
            drawFocusRing(canvas, focusRadiusDp, focusColor, 2f);
    }

    private static float cornerSquareDistanceSq(float x, float y, float left, float top,
                                                 float size, float width, float height) {
        float dx = 0f;
        if (x < left)
            dx = left - x;
        else if (x > left + size)
            dx = x - (left + size);
        float dy = 0f;
        if (y < top)
            dy = top - y;
        else if (y > top + size)
            dy = y - (top + size);
        return dx * dx + dy * dy;
    }

    private static boolean coversRoundedRect(float x, float y, float current, float radius,
                                             float width, float height) {
        float r = radius;
        return distanceWithinArc(x, y, r, r, current, r)
                && distanceWithinArc(x, y, width - r, r, current, r)
                && distanceWithinArc(x, y, r, height - r, current, r)
                && distanceWithinArc(x, y, width - r, height - r, current, r);
    }

    private static boolean distanceWithinArc(float x, float y, float cx, float cy,
                                              float current, float radius) {
        float dx = x - cx;
        float dy = y - cy;
        float limit = current - radius;
        return limit >= 0f && dx * dx + dy * dy <= limit * limit;
    }

    protected void setFocusRingColor(int color) {
        focusColor = color;
    }

    protected void setRippleColor(int color) {
        ripplePaint.setColor(color);
    }

    protected void drawFocusRing(Canvas canvas, float radiusDp, int color, float widthDp) {
        float inset = Ui.dp(widthDp * 0.5f + 0.5f);
        float radius = Math.max(0f, Ui.dp(radiusDp) - inset);
        focusPaint.setColor(color);
        focusPaint.setStrokeWidth(Ui.dp(widthDp));
        canvas.drawRoundRect(inset, inset, getWidth() - inset, getHeight() - inset,
                radius, radius, focusPaint);
    }

    private void startRipple(float x, float y) {
        rippleX = x;
        rippleY = y;
        rippleProgress = 0f;
        if (rippleAnimator != null)
            rippleAnimator.cancel();
        rippleAnimator = ValueAnimator.ofFloat(0f, 1f);
        rippleAnimator.setDuration(320L);
        rippleAnimator.setInterpolator(RIPPLE_INTERPOLATOR);
        rippleAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                rippleProgress = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        rippleAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                rippleProgress = -1f;
                invalidate();
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                rippleProgress = -1f;
            }
        });
        rippleAnimator.start();
        invalidate();
    }

    public void cancelPress() {
        if (rippleAnimator != null) {
            rippleAnimator.cancel();
            rippleAnimator = null;
        }
        boolean changed = false;
        if (rippleProgress >= 0f) {
            rippleProgress = -1f;
            changed = true;
        }
        if (isPressed()) {
            setPressed(false);
            changed = true;
        }
        if (changed)
            invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN && isClickable() && isEnabled())
            startRipple(event.getX(), event.getY());
        boolean handled = super.onTouchEvent(event);
        if (action == MotionEvent.ACTION_CANCEL) {
            cancelPress();
            return handled;
        }
        if (action == MotionEvent.ACTION_UP) {
            if (isPressed())
                setPressed(false);
            invalidate();
        }
        return handled;
    }

    @Override
    public boolean onHoverEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_HOVER_ENTER) {
            hovered = true;
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_HOVER_EXIT) {
            hovered = false;
            invalidate();
            return true;
        }
        return super.onHoverEvent(event);
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, Rect previouslyFocusedRect) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        invalidate();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (isClickable() && isEnabled() && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_SPACE)) {
            if (!isPressed())
                setPressed(true);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (isClickable() && isEnabled() && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_SPACE)) {
            if (isPressed()) {
                setPressed(false);
                performClick();
            }
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.Button.class.getName());
    }

    public int perfStateMask() {
        int mask = 0;
        if (isPressed())
            mask |= 1;
        if (isFocused())
            mask |= 2;
        if (hovered)
            mask |= 4;
        if (rippleProgress >= 0f)
            mask |= 8;
        return mask;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (rippleAnimator != null) {
            rippleAnimator.cancel();
            rippleAnimator = null;
        }
    }
}
