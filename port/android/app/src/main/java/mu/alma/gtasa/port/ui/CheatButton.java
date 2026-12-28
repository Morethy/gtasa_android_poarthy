package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityNodeInfo;

/** Solid, borderless button used by the in-game cheat overlay. */
public final class CheatButton extends PressView {
    public static final int STYLE_SECONDARY = 0;
    public static final int STYLE_PRIMARY = 1;
    public static final int STYLE_DESTRUCTIVE = 2;

    private final Paint fillPaint = Ui.fillPaint(Ui.BTN_SECONDARY);
    private final Paint textPaint = Ui.textPaint(12.5f, Ui.BTN_TEXT_LOW, Ui.SANS_SEMIBOLD);
    private final float radius = Ui.dp(8f);
    private float padH = Ui.dp(14f);
    private String label = "";
    private String drawnLabel = "";
    private int style = STYLE_SECONDARY;
    private boolean compact;

    public CheatButton(Context context, String label) {
        super(context);
        Ui.init(context);
        setFocusRingColor(Ui.TEXT_PRIMARY);
        setRippleColor(0x55FFFFFF);
        setLabel(label);
    }

    public void setLabel(String label) {
        this.label = label == null ? "" : label;
        updateDescription();
        recompute();
        requestLayout();
        invalidate();
    }

    public void setStyle(int style) {
        this.style = style;
        setRippleColor(style == STYLE_PRIMARY ? 0x55111111 : (style == STYLE_DESTRUCTIVE ? 0x55FFFFFF : 0x55FFFFFF));
        invalidate();
    }

    public void setCompact(boolean compact) {
        if (this.compact == compact)
            return;
        this.compact = compact;
        textPaint.setTextSize(Ui.sp(compact ? 11.2f : 12.5f));
        padH = Ui.dp(compact ? 8f : 14f);
        recompute();
        requestLayout();
        invalidate();
    }

    @Override
    public void setSelected(boolean selected) {
        super.setSelected(selected);
        updateDescription();
        invalidate();
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        updateDescription();
        invalidate();
    }

    private void updateDescription() {
        String description = label;
        if (isSelected())
            description = description + ", on";
        setContentDescription(description);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float textWidth = Ui.measureSpaced(textPaint, label, 0.005f);
        int desiredWidth = (int) Math.ceil(textWidth + padH * 2f);
        int desiredHeight = Ui.dpi(34f);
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
        boolean chosen = isSelected();
        int fill;
        int fg;
        Typeface face;
        if (!enabled) {
            fill = Ui.BTN_DISABLED;
            fg = Ui.BTN_DISABLED_TEXT;
            face = Ui.SANS_MEDIUM;
        } else if (chosen || primary) {
            fill = isPressed() ? Ui.BTN_PRIMARY_PRESSED : Ui.BTN_PRIMARY;
            fg = Ui.TEXT_ON_LIGHT;
            face = Ui.SANS_BOLD;
        } else if (destructive) {
            fill = isPressed() ? Ui.BTN_DESTRUCTIVE_PRESSED : Ui.BTN_DESTRUCTIVE;
            fg = 0xFFFFFFFF;
            face = Ui.SANS_BOLD;
        } else {
            fill = isPressed() ? Ui.BTN_SECONDARY_PRESSED : Ui.BTN_SECONDARY;
            fg = Ui.BTN_TEXT_LOW;
            face = Ui.SANS_SEMIBOLD;
        }

        fillPaint.setColor(fill);
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fillPaint);

        textPaint.setTypeface(face);
        textPaint.setColor(fg);
        float textWidth = Ui.measureSpaced(textPaint, drawnLabel, 0.005f);
        float startX = (w - textWidth) * 0.5f;
        float cy = h * 0.5f;
        Ui.drawSpaced(canvas, drawnLabel, startX, Ui.baselineForCenter(cy, textPaint), textPaint, 0.005f);
        drawState(canvas, 8f, 8f, false);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.Button.class.getName());
        info.setContentDescription(getContentDescription());
        info.setCheckable(true);
        info.setChecked(isSelected());
        info.setEnabled(isEnabled());
    }
}
