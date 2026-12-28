package mu.alma.gtasa.port.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/** Large rounded Play card with a snow cap, round icon well and ready/searching/find states. */
public final class PlayButton extends PressView {
    public static final int MODE_PLAY = 0;
    public static final int MODE_FIND = 1;
    public static final int MODE_SEARCHING = 2;
    public static final float CAP_PAD_DP = 6f;

    private final Paint fillPaint = Ui.fillPaint(0xFF262626);
    private final Paint borderPaint = Ui.strokePaint(1f, 0xFF444444);
    private final Paint textPaint = Ui.textPaint(24f, Ui.TEXT_PRIMARY, Ui.SANS_BOLD);
    private final Paint circlePaint = Ui.fillPaint(Ui.TEXT_PRIMARY);
    private final Paint spinnerPaint = Ui.strokePaint(2.4f, Ui.TEXT_ON_LIGHT);
    private final Paint overlayPaint = Ui.fillPaint(Ui.STATE_PRESSED);
    private final Paint focusPaint = Ui.strokePaint(2f, Ui.TEXT_PRIMARY);
    private final Paint snowPaint = Ui.fillPaint(Ui.SNOW_GROUND);
    private final RectF cardRect = new RectF();
    private final RectF spinnerRect = new RectF();
    private final Path snowCap = new Path();
    private final float capPad;
    private boolean loading;
    private int mode = MODE_PLAY;
    private float spinAngle;
    private ValueAnimator spinAnimator;
    private ValueAnimator scaleAnimator;
    private float cardHeight;

    public PlayButton(Context context) {
        super(context);
        Ui.init(context);
        capPad = Ui.dp(CAP_PAD_DP);
        setFocusRingColor(Ui.TEXT_PRIMARY);
        setRippleColor(0x00FFFFFF);
        setContentDescription("Play");
        spinnerPaint.setStrokeCap(Paint.Cap.ROUND);
        spinnerPaint.setStyle(Paint.Style.STROKE);
        setElevation(0f);
    }

    public void setMode(int mode) {
        if (this.mode == mode)
            return;
        this.mode = mode;
        updateDescription();
        invalidate();
    }

    public void setLoading(boolean value) {
        if (loading == value)
            return;
        loading = value;
        updateDescription();
        if (loading)
            startSpinner();
        else
            stopSpinner();
        invalidate();
    }

    private void updateDescription() {
        String label = mode == MODE_FIND ? "Find files" : "Play";
        if (loading)
            label = label + ", opening";
        else if (mode == MODE_SEARCHING || !isEnabled())
            label = label + ", not available";
        setContentDescription(label);
    }

    private void startSpinner() {
        if (spinAnimator != null || getWindowVisibility() != VISIBLE
                || !Ui.animationsEnabled(getContext()))
            return;
        spinAnimator = ValueAnimator.ofFloat(0f, 360f);
        spinAnimator.setDuration(900L);
        spinAnimator.setRepeatCount(ValueAnimator.INFINITE);
        spinAnimator.setInterpolator(new LinearInterpolator());
        spinAnimator.addUpdateListener(animation -> {
            spinAngle = (Float) animation.getAnimatedValue();
            invalidate();
        });
        spinAnimator.start();
    }

    private void stopSpinner() {
        if (spinAnimator != null) {
            spinAnimator.cancel();
            spinAnimator = null;
        }
        spinAngle = 0f;
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (!enabled)
            setPressed(false);
        updateDescription();
        invalidate();
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        if (scaleAnimator != null)
            scaleAnimator.cancel();
        float target = pressed && isEnabled() && !loading && mode != MODE_SEARCHING ? 0.985f : 1f;
        if (!isAttachedToWindow() || !Ui.animationsEnabled(getContext())) {
            setScaleX(target);
            setScaleY(target);
        } else {
            scaleAnimator = ValueAnimator.ofFloat(getScaleX(), target);
            scaleAnimator.setDuration(140L);
            scaleAnimator.setInterpolator(new DecelerateInterpolator(1.6f));
            scaleAnimator.addUpdateListener(animation -> {
                float value = (Float) animation.getAnimatedValue();
                setScaleX(value);
                setScaleY(value);
            });
            scaleAnimator.start();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredWidth = Ui.dpi(260f);
        int height = Math.round(Ui.dp(88f) + capPad);
        setMeasuredDimension(resolveSize(desiredWidth, widthMeasureSpec),
                resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float cardTop = capPad;
        cardHeight = h - cardTop;
        if (w <= 0 || cardHeight <= 0f) {
            snowCap.reset();
            return;
        }
        buildSnowCap(w, cardTop, cardHeight);
    }

    private void buildSnowCap(float w, float t, float ch) {
        snowCap.reset();
        // Snow sits on the card top and wraps over both rounded corners.
        // X is a fraction of card width; Y is a fraction of card height from the top.
        snowCap.moveTo(w * 0.019f, t + ch * 0.241f);
        snowCap.cubicTo(w * 0.035f, t + ch * 0.135f, w * 0.085f, t + ch * 0.020f,
                w * 0.156f, t + ch * 0.018f);
        snowCap.cubicTo(w * 0.230f, t + ch * 0.010f, w * 0.290f, t + ch * 0.000f,
                w * 0.344f, t - ch * 0.023f);
        snowCap.cubicTo(w * 0.400f, t - ch * 0.020f, w * 0.460f, t + ch * 0.025f,
                w * 0.500f, t + ch * 0.005f);
        snowCap.cubicTo(w * 0.540f, t - ch * 0.010f, w * 0.570f, t - ch * 0.023f,
                w * 0.594f, t - ch * 0.023f);
        snowCap.cubicTo(w * 0.640f, t - ch * 0.023f, w * 0.680f, t - ch * 0.010f,
                w * 0.719f, t + ch * 0.009f);
        snowCap.cubicTo(w * 0.745f, t + ch * 0.020f, w * 0.770f, t + ch * 0.010f,
                w * 0.800f, t + ch * 0.014f);
        snowCap.cubicTo(w * 0.860f, t + ch * 0.020f, w * 0.900f, t + ch * 0.050f,
                w * 0.9375f, t + ch * 0.118f);
        snowCap.cubicTo(w * 0.955f, t + ch * 0.155f, w * 0.972f, t + ch * 0.200f,
                w * 0.984f, t + ch * 0.259f);
        snowCap.cubicTo(w * 0.980f, t + ch * 0.280f, w * 0.970f, t + ch * 0.298f,
                w * 0.958f, t + ch * 0.288f);
        snowCap.cubicTo(w * 0.942f, t + ch * 0.268f, w * 0.928f, t + ch * 0.215f,
                w * 0.906f, t + ch * 0.173f);
        snowCap.cubicTo(w * 0.888f, t + ch * 0.155f, w * 0.870f, t + ch * 0.150f,
                w * 0.844f, t + ch * 0.141f);
        snowCap.cubicTo(w * 0.825f, t + ch * 0.136f, w * 0.805f, t + ch * 0.136f,
                w * 0.781f, t + ch * 0.123f);
        snowCap.cubicTo(w * 0.765f, t + ch * 0.116f, w * 0.742f, t + ch * 0.112f,
                w * 0.719f, t + ch * 0.114f);
        snowCap.cubicTo(w * 0.700f, t + ch * 0.112f, w * 0.675f, t + ch * 0.113f,
                w * 0.656f, t + ch * 0.118f);
        snowCap.cubicTo(w * 0.630f, t + ch * 0.128f, w * 0.618f, t + ch * 0.160f,
                w * 0.609f, t + ch * 0.195f);
        snowCap.cubicTo(w * 0.602f, t + ch * 0.222f, w * 0.588f, t + ch * 0.235f,
                w * 0.578f, t + ch * 0.214f);
        snowCap.cubicTo(w * 0.566f, t + ch * 0.180f, w * 0.558f, t + ch * 0.148f,
                w * 0.547f, t + ch * 0.127f);
        snowCap.cubicTo(w * 0.530f, t + ch * 0.112f, w * 0.505f, t + ch * 0.109f,
                w * 0.484f, t + ch * 0.109f);
        snowCap.cubicTo(w * 0.460f, t + ch * 0.109f, w * 0.445f, t + ch * 0.114f,
                w * 0.406f, t + ch * 0.118f);
        snowCap.cubicTo(w * 0.380f, t + ch * 0.120f, w * 0.365f, t + ch * 0.123f,
                w * 0.344f, t + ch * 0.123f);
        snowCap.cubicTo(w * 0.315f, t + ch * 0.123f, w * 0.295f, t + ch * 0.115f,
                w * 0.281f, t + ch * 0.114f);
        snowCap.cubicTo(w * 0.267f, t + ch * 0.114f, w * 0.258f, t + ch * 0.118f,
                w * 0.250f, t + ch * 0.127f);
        snowCap.cubicTo(w * 0.238f, t + ch * 0.140f, w * 0.232f, t + ch * 0.155f,
                w * 0.219f, t + ch * 0.245f);
        snowCap.cubicTo(w * 0.214f, t + ch * 0.257f, w * 0.203f, t + ch * 0.257f,
                w * 0.198f, t + ch * 0.235f);
        snowCap.cubicTo(w * 0.191f, t + ch * 0.210f, w * 0.190f, t + ch * 0.190f,
                w * 0.1875f, t + ch * 0.186f);
        snowCap.cubicTo(w * 0.178f, t + ch * 0.160f, w * 0.168f, t + ch * 0.145f,
                w * 0.156f, t + ch * 0.145f);
        snowCap.cubicTo(w * 0.140f, t + ch * 0.145f, w * 0.132f, t + ch * 0.150f,
                w * 0.125f, t + ch * 0.155f);
        snowCap.cubicTo(w * 0.108f, t + ch * 0.163f, w * 0.092f, t + ch * 0.178f,
                w * 0.078f, t + ch * 0.191f);
        snowCap.cubicTo(w * 0.062f, t + ch * 0.207f, w * 0.050f, t + ch * 0.235f,
                w * 0.041f, t + ch * 0.286f);
        snowCap.cubicTo(w * 0.038f, t + ch * 0.294f, w * 0.032f, t + ch * 0.294f,
                w * 0.027f, t + ch * 0.279f);
        snowCap.cubicTo(w * 0.023f, t + ch * 0.265f, w * 0.020f, t + ch * 0.250f,
                w * 0.019f, t + ch * 0.241f);
        snowCap.close();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0 || cardHeight <= 0f)
            return;
        float left = 0f;
        float top = capPad;
        float right = w;
        float bottom = h;
        float radius = cardHeight * 0.5f;
        cardRect.set(left + Ui.dp(0.75f), top + Ui.dp(0.75f),
                right - Ui.dp(0.75f), bottom - Ui.dp(0.75f));

        boolean unavailable = mode == MODE_SEARCHING || !isEnabled();
        int labelColor;
        int circleColor;
        int iconColor;
        float iconStroke;
        if (unavailable) {
            labelColor = 0xFF9A9A9A;
            circleColor = 0xFF3A3A3A;
            iconColor = 0xFF9A9A9A;
            iconStroke = 2.2f;
        } else {
            labelColor = Ui.TEXT_PRIMARY;
            circleColor = Ui.TEXT_PRIMARY;
            iconColor = Ui.TEXT_ON_LIGHT;
            iconStroke = 2.4f;
        }

        fillPaint.setColor(0xFF262626);
        canvas.drawRoundRect(cardRect, radius, radius, fillPaint);
        borderPaint.setColor(0xFF444444);
        canvas.drawRoundRect(cardRect, radius, radius, borderPaint);
        if (isPressed() && !unavailable) {
            overlayPaint.setColor(Ui.STATE_PRESSED);
            canvas.drawRoundRect(cardRect, radius, radius, overlayPaint);
        }

        canvas.drawPath(snowCap, snowPaint);

        float circleRadius = cardHeight * 0.37f;
        float circlePad = cardHeight * 0.12f;
        float circleCx = right - circlePad - circleRadius;
        float circleCy = top + cardHeight * 0.5f;
        String label = mode == MODE_FIND ? "Find files" : "Play";
        textPaint.setTypeface(Ui.SANS_BOLD);
        textPaint.setColor(labelColor);
        float textSize = cardHeight * 0.30f;
        float textLeft = left + cardHeight * 0.10f;
        float textRight = circleCx - circleRadius - cardHeight * 0.07f;
        float maxTextW = Math.max(1f, textRight - textLeft);
        textPaint.setTextSize(textSize);
        while (Ui.measureSpaced(textPaint, label, 0.005f) > maxTextW
                && textSize > cardHeight * 0.15f) {
            textSize *= 0.96f;
            textPaint.setTextSize(textSize);
        }
        Ui.drawCentered(canvas, label, (textLeft + textRight) * 0.5f, circleCy, textPaint, 0.005f);

        circlePaint.setColor(circleColor);
        canvas.drawCircle(circleCx, circleCy, circleRadius, circlePaint);
        if (loading) {
            spinnerPaint.setColor(unavailable ? labelColor : Ui.TEXT_ON_LIGHT);
            float r = circleRadius * 0.34f;
            spinnerRect.set(circleCx - r, circleCy - r, circleCx + r, circleCy + r);
            canvas.drawArc(spinnerRect, spinAngle, 270f, false, spinnerPaint);
        } else if (mode == MODE_FIND) {
            Icons.draw(canvas, Icons.Icon.SEARCH, circleCx, circleCy,
                    circleRadius * 1.20f, iconColor, iconStroke);
        } else {
            Icons.draw(canvas, Icons.Icon.PLAY, circleCx + circleRadius * 0.05f, circleCy,
                    circleRadius * 1.18f, iconColor, iconStroke);
        }

        if (isFocused()) {
            float inset = Ui.dp(1.5f);
            cardRect.set(left + inset, top + inset, right - inset, bottom - inset);
            canvas.drawRoundRect(cardRect, radius, radius, focusPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (loading || mode == MODE_SEARCHING)
            return true;
        return super.onTouchEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (loading || mode == MODE_SEARCHING)
            return true;
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (loading || mode == MODE_SEARCHING)
            return true;
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean performClick() {
        if (loading || mode == MODE_SEARCHING)
            return false;
        return super.performClick();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.Button.class.getName());
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            if (loading)
                startSpinner();
        } else {
            stopSpinner();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopSpinner();
        if (scaleAnimator != null) {
            scaleAnimator.cancel();
            scaleAnimator = null;
        }
    }
}
