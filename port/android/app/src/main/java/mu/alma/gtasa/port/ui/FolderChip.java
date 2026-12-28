package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityNodeInfo;

/** Pill showing the selected game folder and the Change or Choose action. */
public final class FolderChip extends PressView {
    private final Paint fillPaint = Ui.fillPaint(Ui.CHIP);
    private final Paint folderPaint = Ui.textPaint(15f, Ui.TEXT_SECONDARY, Ui.SANS_REGULAR);
    private final Paint actionPaint = Ui.textPaint(15.5f, Ui.TEXT_PRIMARY, Ui.SANS_SEMIBOLD);
    private final Paint dotPaint = Ui.fillPaint(Ui.TEXT_SECONDARY);
    private String folderName = "Game folder";
    private String action = "Change";
    private String drawnFolder = "Game folder";
    private float measuredTextWidth;
    private final float padH;
    private final float iconSize;
    private final float iconGap;
    private final float dotGap;

    public FolderChip(Context context) {
        super(context);
        Ui.init(context);
        padH = Ui.dp(18f);
        iconSize = Ui.dp(20f);
        iconGap = Ui.dp(10f);
        dotGap = Ui.dp(8f);
        setRippleColor(Ui.TEXT_PRIMARY);
        updateDescription();
    }

    public void setFolderName(String value) {
        String next = value == null ? "" : value.trim();
        if (next.isEmpty())
            next = "Game folder";
        if (next.equals(folderName)) {
            updateDescription();
            return;
        }
        folderName = next;
        updateDescription();
        requestLayout();
        invalidate();
    }

    public void setAction(String value) {
        String next = value == null || value.isEmpty() ? "Change" : value;
        if (next.equals(action))
            return;
        action = next;
        updateDescription();
        requestLayout();
        invalidate();
    }

    private void updateDescription() {
        setContentDescription("Game folder " + folderName + ", " + action);
    }

    private float textWidths() {
        float actionW = actionPaint.measureText(action);
        float dotW = Ui.dp(3f);
        float fixed = padH * 2f + iconSize + iconGap + dotGap * 2f + dotW + actionW;
        float maxFolder = Math.max(Ui.dp(40f), getWidth() - fixed);
        if (getWidth() <= 0)
            maxFolder = Ui.dp(160f);
        drawnFolder = Ui.ellipsize(folderName, folderPaint, maxFolder, TextUtils.TruncateAt.END);
        measuredTextWidth = folderPaint.measureText(drawnFolder) + dotGap * 2f + dotW + actionW;
        return measuredTextWidth;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        folderPaint.setTextSize(Ui.sp(15f));
        actionPaint.setTextSize(Ui.sp(15.5f));
        float desired = padH * 2f + iconSize + iconGap + folderPaint.measureText(folderName)
                + dotGap * 2f + Ui.dp(3f) + actionPaint.measureText(action);
        int width = resolveSize(Math.round(desired), widthMeasureSpec);
        int height = resolveSize(Ui.dpi(48f), heightMeasureSpec);
        setMeasuredDimension(width, height);
        textWidths();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        textWidths();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float radius = h * 0.5f;
        fillPaint.setColor(isPressed() ? 0xFF343434 : Ui.CHIP);
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fillPaint);

        float cy = h * 0.5f;
        float x = padH;
        Icons.draw(canvas, Icons.Icon.FOLDER, x + iconSize * 0.5f, cy, iconSize,
                Ui.TEXT_SECONDARY, 1.7f);
        x += iconSize + iconGap;
        folderPaint.setColor(Ui.TEXT_SECONDARY);
        float baseline = Ui.baselineForCenter(cy, folderPaint);
        canvas.drawText(drawnFolder, x, baseline, folderPaint);
        x += folderPaint.measureText(drawnFolder) + dotGap;
        canvas.drawCircle(x + Ui.dp(1.5f), cy, Ui.dp(1.6f), dotPaint);
        x += Ui.dp(3f) + dotGap;
        actionPaint.setColor(Ui.TEXT_PRIMARY);
        canvas.drawText(action, x, Ui.baselineForCenter(cy, actionPaint), actionPaint);
        drawState(canvas, 24f, 24f, true);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.Button.class.getName());
        info.setContentDescription("Game folder " + folderName + ", " + action);
    }
}
