package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Positions the Play card, folder chip and status line in the main FILES panel. */
public final class MainFilesView extends ViewGroup {
    private final View play;
    private final View chip;
    private final View status;
    private int panelTop = -1;
    private int bottomLimit = -1;

    public MainFilesView(Context context, View play, View chip, View status) {
        super(context);
        Ui.init(context);
        this.play = play;
        this.chip = chip;
        this.status = status;
        addView(play);
        addView(chip);
        addView(status);
        setClipChildren(false);
    }

    public void setPanelTop(int px) {
        if (panelTop == px)
            return;
        panelTop = px;
        requestLayout();
        invalidate();
    }

    public void setBottomLimit(int px) {
        if (bottomLimit == px)
            return;
        bottomLimit = px;
        requestLayout();
        invalidate();
    }

    private int resolvedPanelTop() {
        if (panelTop > 0)
            return panelTop;
        return Math.round(getHeight() * 0.178f);
    }

    private int resolvedBottomLimit() {
        if (bottomLimit > 0)
            return bottomLimit;
        return getHeight() - Ui.dpi(62f);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        if (width <= 0 || height <= 0) {
            setMeasuredDimension(width, height);
            return;
        }
        int top = resolvedPanelTop();
        int bottom = resolvedBottomLimit();
        int contentH = Math.max(1, bottom - top);
        float prefCardH = Math.max(Ui.dp(64f), Math.min(Ui.dp(112f), height * 0.202f));
        float cardH = Math.min(prefCardH, contentH * 0.31f);
        float cardW = Math.min(width * 0.82f, Math.max(Ui.dp(200f), cardH * 2.94f));
        float topOffset = contentH * 0.29f;
        float gap = contentH * (contentH < Ui.dp(235f) ? 0.030f : 0.045f);
        float chipH = Ui.dp(48f);
        float statusTop = top + topOffset + cardH + gap + chipH + Ui.dp(2f);
        int statusMaxH = Math.max(0, bottom - Math.round(statusTop));

        int capPad = Math.round(Ui.dp(PlayButton.CAP_PAD_DP));
        play.measure(MeasureSpec.makeMeasureSpec(Math.round(cardW), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.round(cardH) + capPad, MeasureSpec.EXACTLY));
        int chipMax = Math.round(Math.min(width * 0.84f, Ui.dp(430f)));
        chip.measure(MeasureSpec.makeMeasureSpec(chipMax, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(Math.round(chipH), MeasureSpec.EXACTLY));
        int statusW = Math.round(Math.min(width * 0.88f, Ui.dp(560f)));
        status.measure(MeasureSpec.makeMeasureSpec(statusW, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(statusMaxH, MeasureSpec.AT_MOST));
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = r - l;
        int height = b - t;
        if (width <= 0 || height <= 0)
            return;
        int top = resolvedPanelTop();
        int bottom = resolvedBottomLimit();
        int contentH = Math.max(1, bottom - top);
        int capPad = Math.round(Ui.dp(PlayButton.CAP_PAD_DP));
        float cardH = Math.max(0, play.getMeasuredHeight() - capPad);
        float cardW = play.getMeasuredWidth();
        float topOffset = contentH * 0.29f;
        float gap = contentH * (contentH < Ui.dp(235f) ? 0.030f : 0.045f);
        float chipH = chip.getMeasuredHeight();

        int cardLeft = Math.round((width - cardW) * 0.5f);
        int cardTop = Math.round(top + topOffset);
        play.layout(cardLeft, cardTop - capPad, Math.round(cardLeft + cardW),
                cardTop + Math.round(cardH));

        int chipW = chip.getMeasuredWidth();
        int chipLeft = Math.round((width - chipW) * 0.5f);
        int chipTop = Math.round(cardTop + cardH + gap);
        chip.layout(chipLeft, chipTop, chipLeft + chipW, Math.round(chipTop + chipH));

        int statusW = status.getMeasuredWidth();
        int statusH = status.getMeasuredHeight();
        int statusLeft = Math.round((width - statusW) * 0.5f);
        int statusTop = Math.round(chipTop + chipH + Ui.dp(2f));
        status.layout(statusLeft, statusTop, statusLeft + statusW, statusTop + statusH);
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }
}
