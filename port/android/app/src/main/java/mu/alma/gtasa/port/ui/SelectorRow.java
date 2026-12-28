package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Card row with a title, optional description and one inline segmented choice. */
public final class SelectorRow extends LinearLayout {
    private final Paint dividerPaint = Ui.fillPaint(Ui.DIVIDER);
    private final SegmentedSelector selector;

    public SelectorRow(Context context, String title, String subtitle, String[] labels,
                       int selectedIndex) {
        super(context);
        Ui.init(context);
        setOrientation(VERTICAL);
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);
        int padH = Ui.dpi(16f);
        setPadding(padH, Ui.dpi(14f), padH, Ui.dpi(13f));

        TextView titleView = new TextView(context);
        titleView.setText(title == null ? "" : title);
        titleView.setTextColor(Ui.TEXT_PRIMARY);
        titleView.setTypeface(Ui.SANS_SEMIBOLD, Typeface.NORMAL);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(16.5f));
        titleView.setIncludeFontPadding(false);
        addView(titleView, matchWrap());

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(context);
            sub.setText(subtitle);
            sub.setTextColor(Ui.TEXT_MUTED);
            sub.setTypeface(Ui.SANS_REGULAR, Typeface.NORMAL);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(13f));
            sub.setIncludeFontPadding(false);
            LayoutParams sp = matchWrap();
            sp.topMargin = Ui.dpi(3f);
            addView(sub, sp);
        }

        selector = new SegmentedSelector(context, labels, selectedIndex);
        LayoutParams slp = matchWrap();
        slp.topMargin = Ui.dpi(8f);
        addView(selector, slp);
    }

    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public void setOnSelectedListener(SegmentedSelector.OnSelectedListener listener) {
        selector.setOnSelectedListener(listener);
    }

    public int getSelectedIndex() {
        return selector.getSelectedIndex();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        canvas.drawRect(0f, h - Ui.dp(1f), w, h, dividerPaint);
    }
}
