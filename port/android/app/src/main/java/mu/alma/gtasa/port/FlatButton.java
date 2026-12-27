package mu.alma.gtasa.port;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import mu.alma.gtasa.port.ui.Ui;

/** A flat rounded button in the editor and Add screen palette. */
final class FlatButton extends View {

    static final int STYLE_GREY = 0;
    static final int STYLE_GREEN = 1;
    static final int STYLE_DARK = 2;
    static final int STYLE_RED = 3;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private String label = "";
    private int style = STYLE_GREY;
    private boolean pill;
    private boolean active;
    private boolean pressed;

    FlatButton(Context context) {
        super(context);
        Ui.init(context);
        density = context.getResources().getDisplayMetrics().density;
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Ui.SANS_SEMIBOLD);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(dp(1f));
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(dp(2f));
        ring.setColor(Ui.ACCENT);
        setClickable(true);
        setFocusable(true);
    }

    private float dp(float v) {
        return v * density;
    }

    void setLabel(String label) {
        this.label = label == null ? "" : label;
        setContentDescription(this.label);
        invalidate();
    }

    void setStyle(int style) {
        this.style = style;
        invalidate();
    }

    void setPill(boolean pill) {
        this.pill = pill;
        invalidate();
    }

    void setActive(boolean active) {
        this.active = active;
        invalidate();
    }

    boolean isActive() {
        return active;
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float radius = pill ? h * 0.5f : dp(9f);
        int bg;
        int borderColor = 0;
        int fg;
        if (!isEnabled()) {
            bg = Ui.DISABLED_SURFACE;
            borderColor = Ui.DISABLED_BORDER;
            fg = Ui.DISABLED_TEXT;
        } else if (style == STYLE_GREEN) {
            bg = pressed ? Ui.ACCENT_PRESSED : Ui.ACCENT;
            fg = Ui.TEXT_ON_LIGHT;
        } else if (style == STYLE_RED) {
            bg = pressed ? 0x33E8645A : Ui.DESTRUCTIVE_SURFACE;
            borderColor = Ui.DESTRUCTIVE_BORDER;
            fg = Ui.DESTRUCTIVE_TEXT;
        } else if (style == STYLE_DARK) {
            if (active) {
                bg = pressed ? Ui.CONTROL_SURFACE_ACTIVE_PRESSED : Ui.TAB_ACTIVE;
                fg = Ui.TEXT_ON_LIGHT;
            } else {
                bg = pressed ? Ui.TAB_PRESSED : Ui.TAB_INACTIVE;
                borderColor = Ui.BORDER_CONTROL;
                fg = Ui.TEXT_TAB_INACTIVE;
            }
        } else {
            if (active) {
                bg = Ui.TAB_ACTIVE;
                fg = Ui.TEXT_ON_LIGHT;
            } else {
                bg = pressed ? Ui.CONTROL_SURFACE_PRESSED : Ui.CONTROL_SURFACE;
                borderColor = Ui.BORDER_CONTROL;
                fg = Ui.TEXT_PRIMARY;
            }
        }
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(bg);
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fill);
        if (borderColor != 0) {
            border.setColor(borderColor);
            float inset = border.getStrokeWidth() * 0.5f;
            canvas.drawRoundRect(inset, inset, w - inset, h - inset, radius, radius, border);
        }

        float pad = dp(6f);
        float size = Math.min(dp(15f), h * 0.40f);
        textPaint.setTextSize(size);
        while (textPaint.measureText(label) > w - pad * 2f && size > dp(9f)) {
            size -= dp(0.5f);
            textPaint.setTextSize(size);
        }
        textPaint.setColor(fg);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        canvas.drawText(label, w * 0.5f, h * 0.5f - (fm.ascent + fm.descent) * 0.5f, textPaint);

        if (isFocused()) {
            float inset = dp(1.5f);
            canvas.drawRoundRect(inset, inset, w - inset, h - inset, radius, radius, ring);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled())
            return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = true;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                boolean in = event.getX() >= 0 && event.getX() <= getWidth()
                        && event.getY() >= 0 && event.getY() <= getHeight();
                if (pressed != in) {
                    pressed = in;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                boolean click = pressed;
                pressed = false;
                invalidate();
                if (click)
                    performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = false;
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
