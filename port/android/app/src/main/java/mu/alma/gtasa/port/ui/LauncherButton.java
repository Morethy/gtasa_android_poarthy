package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityNodeInfo;

/** Reusable pill button used by dialogs, secondary actions and editor toolbars. */
public final class LauncherButton extends PressView {
    public static final int STYLE_PRIMARY = 0;
    public static final int STYLE_SECONDARY = 1;
    public static final int STYLE_GHOST = 2;
    public static final int STYLE_DESTRUCTIVE = 3;

    private final Paint fillPaint = Ui.fillPaint(Ui.BTN_PRIMARY);
    private final Paint textPaint = Ui.textPaint(14.5f, Ui.BTN_TEXT, Ui.SANS_SEMIBOLD);
    private final float radius;
    private final float padH;
    private String label = "";
    private String drawnLabel = "";
    private int style = STYLE_SECONDARY;

    public LauncherButton(Context context) {
        super(context);
        Ui.init(context);
        radius = Ui.dp(24f);
        padH = Ui.dp(16f);
        setElevation(0f);
        setFocusRingColor(Ui.TEXT_PRIMARY);
    }

    public void setLabel(String label) {
        this.label = label == null ? "" : label;
        setContentDescription(this.label);
        recompute();
        requestLayout();
        invalidate();
    }

    public void setStyle(int style) {
        this.style = style;
        boolean primary = style == STYLE_PRIMARY;
        setFocusRingColor(primary ? Ui.TEXT_ON_LIGHT : Ui.TEXT_PRIMARY);
        setRippleColor(primary ? 0x55111111 : 0x55FFFFFF);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float textWidth = Ui.measureSpaced(textPaint, label, 0.005f);
        int desiredWidth = (int) Math.ceil(textWidth + padH * 2f);
        int desiredHeight = Ui.dpi(48f);
        setMeasuredDimension(resolveSize(desiredWidth, widthMeasureSpec),
                resolveSize(desiredHeight, heightMeasureSpec));
        recompute();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        recompute();
    }

    private void recompute() {
        float maxWidth = getWidth() - padH * 2f;
        if (maxWidth <= 0f) {
            drawnLabel = label;
            return;
        }
        drawnLabel = Ui.ellipsize(label, textPaint, maxWidth, TextUtils.TruncateAt.END);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        boolean enabled = isEnabled();
        boolean primary = style == STYLE_PRIMARY;
        boolean destructive = style == STYLE_DESTRUCTIVE;
        boolean ghost = style == STYLE_GHOST;
        int fill;
        int fg;
        Typeface face = Ui.SANS_SEMIBOLD;
        boolean drawFill = true;
        if (!enabled) {
            fill = Ui.BTN_DISABLED;
            fg = Ui.BTN_DISABLED_TEXT;
            face = Ui.SANS_MEDIUM;
        } else if (primary) {
            fill = isPressed() ? Ui.BTN_PRIMARY_PRESSED : Ui.BTN_PRIMARY;
            fg = Ui.TEXT_ON_LIGHT;
            face = Ui.SANS_BOLD;
        } else if (destructive) {
            fill = isPressed() ? Ui.BTN_DESTRUCTIVE_PRESSED : Ui.BTN_DESTRUCTIVE;
            fg = 0xFFFFFFFF;
            face = Ui.SANS_BOLD;
        } else if (ghost) {
            if (isPressed()) {
                fill = Ui.BTN_LOW_PRESSED;
            } else if (isFocused()) {
                fill = Ui.BTN_LOW;
            } else {
                fill = 0x00000000;
                drawFill = false;
            }
            fg = Ui.BTN_TEXT_LOW;
            face = Ui.SANS_MEDIUM;
        } else {
            fill = isPressed() ? Ui.BTN_SECONDARY_PRESSED : Ui.BTN_SECONDARY;
            fg = Ui.BTN_TEXT_LOW;
            face = Ui.SANS_SEMIBOLD;
        }
        if (drawFill) {
            fillPaint.setColor(fill);
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fillPaint);
        }

        textPaint.setTypeface(face);
        textPaint.setColor(fg);
        float textWidth = Ui.measureSpaced(textPaint, drawnLabel, 0.005f);
        float startX = (w - textWidth) * 0.5f;
        float cy = h * 0.5f;
        Ui.drawSpaced(canvas, drawnLabel, startX, Ui.baselineForCenter(cy, textPaint), textPaint,
                0.005f);
        drawState(canvas, 24f, 24f, false);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        invalidate();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.Button.class.getName());
        info.setContentDescription(label);
    }
}
