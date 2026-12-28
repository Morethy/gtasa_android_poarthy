package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.accessibility.AccessibilityNodeInfo;

/** Solid paint swatch for the vehicle color row. */
public final class CheatSwatchView extends PressView {
    private final Paint fillPaint = Ui.fillPaint(0xFFEFEFEF);
    private final float radius = Ui.dp(6f);
    private String label = "";
    private int color = 0xFFEFEFEF;

    public CheatSwatchView(Context context, int color, String label) {
        super(context);
        Ui.init(context);
        this.color = color;
        this.label = label == null ? "" : label;
        setFocusRingColor(Ui.TEXT_PRIMARY);
        updateDescription();
    }

    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        invalidate();
    }

    @Override
    public void setSelected(boolean selected) {
        super.setSelected(selected);
        updateDescription();
        invalidate();
    }

    private void updateDescription() {
        setContentDescription(label + (isSelected() ? ", selected" : ""));
    }

    private static float luminance(int value) {
        float r = ((value >> 16) & 0xFF) / 255f;
        float g = ((value >> 8) & 0xFF) / 255f;
        float b = (value & 0xFF) / 255f;
        return 0.299f * r + 0.587f * g + 0.114f * b;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        int shown = color;
        if (!isEnabled())
            shown = (shown & 0x00FFFFFF) | 0x66000000;
        fillPaint.setColor(shown);
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fillPaint);

        if (isSelected() && isEnabled()) {
            int mark = luminance(color) > 0.58f ? 0xFF111111 : 0xFFFFFFFF;
            float size = Math.min(w, h) * 0.62f;
            Icons.draw(canvas, Icons.Icon.CHECK, w * 0.5f, h * 0.5f, size, mark, 2.2f);
        }
        drawState(canvas, 6f, 6f, false);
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
