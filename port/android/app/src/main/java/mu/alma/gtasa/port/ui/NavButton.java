package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.accessibility.AccessibilityNodeInfo;

/** Icon-only navigation button used by the top and bottom bars. */
final class NavButton extends PressView {
    private final Paint fillPaint = Ui.fillPaint(Ui.NAV_BUTTON);
    private final Icons.Icon icon;
    private final String label;
    private final boolean topStyle;
    private float cornerRadiusDp;
    private boolean selected;

    NavButton(Context context, Icons.Icon icon, String label, String tag, boolean topStyle) {
        super(context);
        this.icon = icon;
        this.label = label == null ? "" : label;
        this.topStyle = topStyle;
        this.cornerRadiusDp = topStyle ? 17f : 25f;
        setTag(tag);
        setContentDescription(this.label);
        setRippleColor(0x00FFFFFF);
    }

    void setCornerRadiusDp(float radiusDp) {
        cornerRadiusDp = radiusDp;
        invalidate();
    }

    void setSelectedState(boolean value) {
        if (selected == value)
            return;
        selected = value;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float radius = Ui.dp(cornerRadiusDp);
        int fill;
        if (topStyle) {
            if (!isEnabled())
                fill = 0xFF232323;
            else if (isPressed())
                fill = Ui.NAV_BUTTON_PRESSED;
            else if (selected)
                fill = Ui.NAV_BUTTON_SELECTED;
            else
                fill = Ui.NAV_BUTTON;
            fillPaint.setColor(fill);
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fillPaint);
        } else {
            if (selected) {
                fillPaint.setColor(isPressed() ? Ui.NAV_BUTTON_PRESSED : Ui.NAV_PILL);
                canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fillPaint);
            } else if (isPressed()) {
                fillPaint.setColor(0xFF242424);
                canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fillPaint);
            }
        }
        int iconColor;
        if (!isEnabled())
            iconColor = Ui.DISABLED_TEXT;
        else if (topStyle || selected)
            iconColor = Ui.ICON_PRIMARY;
        else
            iconColor = 0xFF8A8A8A;
        float size = Math.min(w, h) * 0.40f;
        Icons.draw(canvas, icon, w * 0.5f, h * 0.5f, size, iconColor, 1.75f);
        if (isFocused())
            drawFocusRing(canvas, cornerRadiusDp, Ui.TEXT_PRIMARY, 2f);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.Button.class.getName());
        info.setSelected(selected);
        info.setContentDescription(label);
    }
}
