package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

/** Top navigation bar: one round button on the left and three grouped buttons on the right. */
public final class TopNavBar extends ViewGroup {
    public interface OnTabSelectedListener {
        void onTabSelected(int tab);
    }

    private final List<Integer> tabs = new ArrayList<Integer>();
    private OnTabSelectedListener listener;
    private int selectedTab = -1;

    public TopNavBar(Context context) {
        super(context);
        Ui.init(context);
        setClipChildren(false);
        setClipToPadding(false);
    }

    public void addItem(String label, Icons.Icon icon, int tab, String tag, boolean circle) {
        final int index = tabs.size();
        NavButton button = new NavButton(getContext(), icon, label, tag, true);
        if (circle)
            button.setCornerRadiusDp(26f);
        button.setOnClickListener(v -> {
            if (listener != null)
                listener.onTabSelected(tabs.get(index));
        });
        tabs.add(tab);
        addView(button);
    }

    public void setOnTabSelectedListener(OnTabSelectedListener listener) {
        this.listener = listener;
    }

    public void setSelectedTab(int tab) {
        selectedTab = tab;
        for (int i = 0; i < getChildCount(); i++) {
            NavButton button = (NavButton) getChildAt(i);
            button.setSelectedState(tabs.get(i) == tab);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        if (height <= 0)
            height = Ui.dpi(52f);
        if (getChildCount() == 0) {
            setMeasuredDimension(width, height);
            return;
        }
        int gap = Math.round(height * 0.065f);
        int leftW = height;
        int rightW = Math.round(height * 1.10f);
        int rightCount = Math.max(0, getChildCount() - 1);
        int rightsW = rightCount * rightW + Math.max(0, rightCount - 1) * gap;
        if (leftW + gap + rightsW > width && rightCount > 0) {
            int avail = Math.max(0, width - leftW - gap);
            rightW = Math.max(1, (avail - (rightCount - 1) * gap) / rightCount);
        }
        int heightSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY);
        getChildAt(0).measure(MeasureSpec.makeMeasureSpec(leftW, MeasureSpec.EXACTLY), heightSpec);
        for (int i = 1; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(rightW, MeasureSpec.EXACTLY),
                    heightSpec);
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        if (getChildCount() == 0)
            return;
        int width = r - l;
        int height = b - t;
        int gap = Math.round(height * 0.065f);
        int leftChildW = getChildAt(0).getMeasuredWidth();
        getChildAt(0).layout(0, 0, leftChildW, height);
        int rightCount = getChildCount() - 1;
        if (rightCount <= 0)
            return;
        int rightW = getChildAt(1).getMeasuredWidth();
        int x = width - (rightCount * rightW + (rightCount - 1) * gap);
        for (int i = 1; i < getChildCount(); i++) {
            getChildAt(i).layout(x, 0, x + rightW, height);
            x += rightW + gap;
        }
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }
}
