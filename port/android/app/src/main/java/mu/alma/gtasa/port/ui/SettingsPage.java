package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared single-column template for launcher settings pages. */
public final class SettingsPage extends LinearLayout {
    private final float density;

    public SettingsPage(Context context, String title, String subtitle) {
        super(context);
        Ui.init(context);
        density = context.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        setClipChildren(false);
        setClipToPadding(false);

        TextView titleView = new TextView(context);
        titleView.setText(title == null ? "" : title);
        titleView.setTextColor(Ui.TEXT_PRIMARY);
        titleView.setTypeface(Ui.SANS_SEMIBOLD, Typeface.NORMAL);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(28f));
        titleView.setIncludeFontPadding(false);
        titleView.setLetterSpacing(-0.01f);
        addView(titleView, matchWrap());

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(context);
            sub.setText(subtitle);
            sub.setTextColor(Ui.TEXT_SECONDARY);
            sub.setTypeface(Ui.SANS_REGULAR, Typeface.NORMAL);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(14f));
            sub.setIncludeFontPadding(false);
            sub.setLineSpacing(Ui.dp(2f), 1.2f);
            LayoutParams lp = matchWrap();
            lp.topMargin = Ui.dpi(6f);
            addView(sub, lp);
        }
    }

    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** Adds a section heading and returns the rounded card to fill with rows. */
    public LinearLayout addCardSection(String sectionTitle, String sectionSubtitle) {
        boolean hasContent = getChildCount() > 0;
        TextView heading = new TextView(getContext());
        heading.setText(sectionTitle == null ? "" : sectionTitle);
        heading.setTextColor(Ui.TEXT_PRIMARY);
        heading.setTypeface(Ui.SANS_SEMIBOLD, Typeface.NORMAL);
        heading.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(15f));
        heading.setIncludeFontPadding(false);
        LayoutParams hp = matchWrap();
        hp.topMargin = Ui.dpi(hasContent ? 22f : 18f);
        addView(heading, hp);

        int nextTop = Ui.dpi(10f);
        if (sectionSubtitle != null && !sectionSubtitle.isEmpty()) {
            TextView sub = new TextView(getContext());
            sub.setText(sectionSubtitle);
            sub.setTextColor(Ui.TEXT_SECONDARY);
            sub.setTypeface(Ui.SANS_REGULAR, Typeface.NORMAL);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(13f));
            sub.setIncludeFontPadding(false);
            sub.setLineSpacing(Ui.dp(2f), 1.2f);
            LayoutParams sp = matchWrap();
            sp.topMargin = Ui.dpi(4f);
            sp.bottomMargin = Ui.dpi(10f);
            addView(sub, sp);
            nextTop = 0;
        }

        LinearLayout card = new LinearLayout(getContext());
        card.setOrientation(VERTICAL);
        card.setBackground(Ui.rounded(Ui.CARD, 0, 18f, 0f));
        card.setClipToOutline(true);
        LayoutParams cp = matchWrap();
        cp.topMargin = nextTop;
        addView(card, cp);
        return card;
    }

    public void addNote(String text) {
        TextView note = new TextView(getContext());
        note.setText(text == null ? "" : text);
        note.setTextColor(Ui.TEXT_SECONDARY);
        note.setTypeface(Ui.SANS_REGULAR, Typeface.NORMAL);
        note.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(13f));
        note.setIncludeFontPadding(false);
        note.setLineSpacing(Ui.dp(3f), 1.22f);
        LayoutParams lp = matchWrap();
        lp.topMargin = Ui.dpi(14f);
        addView(note, lp);
    }
}
