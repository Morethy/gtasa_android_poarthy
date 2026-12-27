package mu.alma.gtasa.port;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A small confirm dialog in the editor's own palette. */
final class EditorDialogView extends FrameLayout {

    private Runnable onDismiss;

    EditorDialogView(Context context, String title, String message,
                     String[] labels, int[] styles, final Runnable[] actions) {
        super(context);
        float density = context.getResources().getDisplayMetrics().density;
        setBackgroundColor(0xB3050506);
        setClickable(true);
        setFocusable(true);
        int width = Math.min((int) (420 * density),
                (int) (context.getResources().getDisplayMetrics().widthPixels * 0.56f));
        int pad = (int) (20 * density);

        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(TouchRenderer.PANEL_BG);
        bg.setCornerRadius(14 * density);
        panel.setBackground(bg);

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextColor(Color.WHITE);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        titleView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        panel.addView(titleView);

        if (message != null && !message.isEmpty()) {
            TextView messageView = new TextView(context);
            messageView.setText(message);
            messageView.setTextColor(0xFFC8C8CE);
            messageView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            mlp.topMargin = (int) (10 * density);
            panel.addView(messageView, mlp);
        }

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (int) (44 * density));
        rlp.topMargin = (int) (18 * density);
        panel.addView(row, rlp);
        int gap = (int) (8 * density);
        if (labels != null) {
            for (int i = 0; i < labels.length; i++) {
                final int index = i;
                FlatButton button = new FlatButton(context);
                button.setStyle(styles != null && i < styles.length ? styles[i] : FlatButton.STYLE_GREY);
                button.setLabel(labels[i]);
                button.setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (actions != null && index < actions.length && actions[index] != null)
                            actions[index].run();
                    }
                });
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                if (i > 0)
                    blp.leftMargin = gap;
                row.addView(button, blp);
            }
        }

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(width,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        addView(panel, lp);
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                // modal: taps on the scrim do nothing
            }
        });
    }

    void setOnDismiss(Runnable onDismiss) {
        this.onDismiss = onDismiss;
    }

    void close() {
        if (getParent() != null)
            ((android.view.ViewGroup) getParent()).removeView(this);
        if (onDismiss != null)
            onDismiss.run();
    }
}
