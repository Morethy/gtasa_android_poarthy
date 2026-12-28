package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;

/** Menu row with a leading icon, title, subtitle and trailing chevron. */
public final class MenuRow extends PressView {
    private final Paint titlePaint = Ui.textPaint(17f, Ui.TEXT_PRIMARY, Ui.SANS_SEMIBOLD);
    private final Paint subtitlePaint = Ui.textPaint(13.5f, Ui.TEXT_SECONDARY, Ui.SANS_REGULAR);
    private final Icons.Icon icon;
    private final String title;
    private final String subtitle;
    private String drawnTitle;
    private String drawnSubtitle;

    public MenuRow(Context context, Icons.Icon icon, String title, String subtitle) {
        super(context);
        this.icon = icon;
        this.title = title == null ? "" : title;
        this.subtitle = subtitle == null ? "" : subtitle;
        setContentDescription(this.subtitle.isEmpty() ? this.title : this.title + ", " + this.subtitle);
        setRippleColor(Ui.TEXT_PRIMARY);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredWidth = Ui.dpi(280f);
        setMeasuredDimension(resolveSize(desiredWidth, widthMeasureSpec),
                resolveSize(Ui.dpi(64f), heightMeasureSpec));
        recompute();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        recompute();
    }

    private void recompute() {
        float padH = Ui.dp(12f);
        float iconSize = Ui.dp(24f);
        float chevronSize = Ui.dp(16f);
        float textX = padH + iconSize + Ui.dp(16f);
        float maxWidth = getWidth() - textX - padH - chevronSize - Ui.dp(10f);
        if (maxWidth <= 0f) {
            drawnTitle = title;
            drawnSubtitle = subtitle;
            return;
        }
        drawnTitle = Ui.ellipsize(title, titlePaint, maxWidth, TextUtils.TruncateAt.END);
        drawnSubtitle = Ui.ellipsize(subtitle, subtitlePaint, maxWidth, TextUtils.TruncateAt.END);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float cy = h * 0.5f;
        float padH = Ui.dp(12f);
        float iconSize = Ui.dp(24f);
        float chevronSize = Ui.dp(16f);

        Icons.draw(canvas, icon, padH + iconSize * 0.5f, cy, iconSize, Ui.ICON_PRIMARY, 1.75f);

        float textX = padH + iconSize + Ui.dp(16f);
        float titleH = titlePaint.descent() - titlePaint.ascent();
        float subtitleH = subtitlePaint.descent() - subtitlePaint.ascent();
        float gap = Ui.dp(2f);
        float total = titleH + gap + subtitleH;
        float top = (h - total) * 0.5f;
        titlePaint.setColor(Ui.TEXT_PRIMARY);
        subtitlePaint.setColor(Ui.TEXT_SECONDARY);
        canvas.drawText(drawnTitle, textX, top - titlePaint.ascent(), titlePaint);
        canvas.drawText(drawnSubtitle, textX, top + titleH + gap - subtitlePaint.ascent(),
                subtitlePaint);

        float chevronCx = w - padH - chevronSize * 0.5f;
        Icons.draw(canvas, Icons.Icon.CHEVRON, chevronCx, cy, chevronSize, Ui.ICON_CHEVRON, 1.8f);
        drawState(canvas, 14f, 14f);
    }
}
