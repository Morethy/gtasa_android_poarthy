package mu.alma.gtasa.port;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/** A flat rounded button in the editor and Add screen palette. */
final class FlatButton extends View {

    static final int STYLE_GREY = 0;
    static final int STYLE_GREEN = 1;
    static final int STYLE_DARK = 2;
    static final int STYLE_RED = 3;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private String label = "";
    private int style = STYLE_GREY;
    private boolean pill;
    private boolean active;
    private boolean pressed;

    FlatButton(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(dp(2f));
        ring.setColor(TouchRenderer.GREEN);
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
        int fg = Color.WHITE;
        if (!isEnabled()) {
            bg = TouchRenderer.BUTTON_DISABLED;
            fg = 0xFF77777D;
        } else if (style == STYLE_GREEN) {
            bg = pressed ? 0xFF6CAB63 : TouchRenderer.GREEN;
            fg = TouchRenderer.GREEN_TEXT;
        } else if (style == STYLE_RED) {
            bg = pressed ? 0xFF7F3232 : TouchRenderer.DELETE_BG;
        } else if (style == STYLE_DARK) {
            bg = active ? TouchRenderer.GREEN
                    : (pressed ? 0xFF3A3A3F : TouchRenderer.CHIP_BG);
            if (active)
                fg = TouchRenderer.GREEN_TEXT;
        } else {
            bg = active ? TouchRenderer.BUTTON_ACTIVE
                    : (pressed ? 0xFF6B6B70 : TouchRenderer.BUTTON_BG);
        }
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(bg);
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fill);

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
