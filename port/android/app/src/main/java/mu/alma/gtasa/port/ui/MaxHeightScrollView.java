package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.widget.ScrollView;

/** Vertical scroller that never grows taller than a cap, used inside dialogs. */
public final class MaxHeightScrollView extends ScrollView {
    private int maxHeight = Integer.MAX_VALUE;

    public MaxHeightScrollView(Context context) {
        super(context);
        Ui.init(context);
        setFillViewport(false);
        setVerticalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setClipToPadding(false);
    }

    public void setMaxHeight(int maxHeightPx) {
        int clamped = Math.max(0, maxHeightPx);
        if (maxHeight != clamped) {
            maxHeight = clamped;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        int measuredHeight = getMeasuredHeight();
        if (measuredHeight > maxHeight)
            setMeasuredDimension(getMeasuredWidth(), maxHeight);
    }
}
