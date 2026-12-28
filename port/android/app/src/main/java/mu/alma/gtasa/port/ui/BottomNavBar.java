package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

/** Bottom navigation: three icon buttons, with a pill behind the selected one. */
public final class BottomNavBar extends ViewGroup {
    public interface OnTabSelectedListener {
        void onTabSelected(int tab);
    }

    private final List<Integer> tabs = new ArrayList<Integer>();
    private OnTabSelectedListener listener;
    private int selectedTab = -1;

    public BottomNavBar(Context context) {
        super(context);
        Ui.init(context);
        setClipChildren(false);
        setClipToPadding(false);
    }

    public void addItem(String label, Icons.Icon icon, int tab, String tag) {
        final int index = tabs.size();
        NavButton button = new NavButton(getContext(), icon, label, tag, false);
        button.setCornerRadiusDp(25f);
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

    private float spacing(int width) {
        return Math.min(Ui.dp(128f), width * 0.145f);
    }

    private int pillWidth(int width) {
        return Math.min(Ui.dpi(80f), Math.round(width * 0.100f));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        if (height <= 0)
            height = Ui.dpi(50f);
        int pillW = Math.max(1, pillWidth(width));
        int heightSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(pillW, MeasureSpec.EXACTLY),
                    heightSpec);
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = r - l;
        int height = b - t;
        int count = getChildCount();
        if (count == 0)
            return;
        float spacing = spacing(width);
        int pillW = getChildAt(0).getMeasuredWidth();
        for (int i = 0; i < count; i++) {
            float cx = width * 0.5f + (i - (count - 1) * 0.5f) * spacing;
            int left = Math.round(cx - pillW * 0.5f);
            getChildAt(i).layout(left, 0, left + pillW, height);
        }
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }
}
