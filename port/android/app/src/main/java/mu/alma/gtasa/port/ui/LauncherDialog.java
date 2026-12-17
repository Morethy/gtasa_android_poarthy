package mu.alma.gtasa.port.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import mu.alma.gtasa.port.PerfHarness;

/** Custom warm-dark dialog with an edge-to-edge scrim, bounded scroll body and fixed actions. */
public final class LauncherDialog {
    private static final int SCRIM = 0xB8050403;

    private final Context context;
    private final List<Action> actions = new ArrayList<Action>();
    private String title;
    private String message;
    private View content;
    private Runnable onDismiss;
    private View focusView;
    private boolean showKeyboard;
    private boolean cacheContent;

    private Dialog dialog;
    private ScrollView scroll;

    private static final class Action {
        final String label;
        final int style;
        final Runnable callback;

        Action(String label, int style, Runnable callback) {
            this.label = label;
            this.style = style;
            this.callback = callback;
        }
    }

    public LauncherDialog(Context context) {
        this.context = context;
        Ui.init(context);
    }

    public LauncherDialog setTitle(String title) {
        this.title = title;
        return this;
    }

    public LauncherDialog setMessage(String message) {
        this.message = message;
        return this;
    }

    public LauncherDialog setContentView(View content) {
        this.content = content;
        return this;
    }

    public LauncherDialog setCacheContent(boolean cacheContent) {
        this.cacheContent = cacheContent;
        return this;
    }

    public LauncherDialog addAction(String label, int style, Runnable callback) {
        actions.add(new Action(label, style, callback));
        return this;
    }

    public LauncherDialog setOnDismissListener(Runnable onDismiss) {
        this.onDismiss = onDismiss;
        return this;
    }

    public LauncherDialog setInitialFocus(View view, boolean showKeyboard) {
        this.focusView = view;
        this.showKeyboard = showKeyboard;
        return this;
    }

    public boolean isShowing() {
        return dialog != null && dialog.isShowing();
    }

    public Dialog perfDialog() {
        return dialog;
    }

    public String perfTitle() {
        return title;
    }

    public void show() {
        if (isShowing())
            return;
        build();
    }

    public void dismiss() {
        if (dialog != null)
            dialog.dismiss();
    }

    public void scrollToTop() {
        if (scroll != null)
            scroll.scrollTo(0, 0);
    }

    private void build() {
        final Dialog d = new Dialog(context, android.R.style.Theme_Translucent_NoTitleBar);
        final Window window = d.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.gravity = Gravity.CENTER;
            lp.dimAmount = 0f;
            window.setAttributes(lp);
            window.setWindowAnimations(0);
            window.setSoftInputMode(showKeyboard
                    ? WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    : WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            Ui.configureFullscreenWindow(window);
        }

        final FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(Color.TRANSPARENT);

        View scrim = new View(context);
        scrim.setBackgroundColor(SCRIM);
        scrim.setClickable(true);
        scrim.setFocusable(false);
        scrim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        scrim.setOnClickListener(v -> dismiss());
        root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final float base = Ui.dp(20f);
        final PanelHost host = new PanelHost(context);
        host.setPadding(Math.round(base), Math.round(base), Math.round(base), Math.round(base));
        root.addView(host, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final PanelLayout panel = new PanelLayout(context);
        int pad = Ui.dpi(24f);
        panel.setPadding(pad, pad, pad, pad);
        panel.setBackground(Ui.rounded(Ui.DIALOG_SURFACE, Ui.BORDER_SUBTLE, 12f, 1f));
        panel.setElevation(0f);
        panel.setClipToPadding(true);
        panel.setClipChildren(true);

        View header = null;
        if (title != null && !title.isEmpty()) {
            TextView titleView = new TextView(context);
            titleView.setText(title);
            titleView.setTextColor(Ui.TEXT_PRIMARY);
            titleView.setTypeface(Ui.SANS_SEMIBOLD);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(18f));
            titleView.setIncludeFontPadding(false);
            titleView.setLetterSpacing(0.005f);
            header = titleView;
            panel.addView(titleView, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        scroll = null;
        boolean hasMessage = message != null && !message.isEmpty();
        if (hasMessage || content != null) {
            LinearLayout body = new LinearLayout(context);
            body.setOrientation(LinearLayout.VERTICAL);
            if (hasMessage) {
                TextView messageView = new TextView(context);
                messageView.setText(message);
                messageView.setTextColor(Ui.TEXT_SECONDARY);
                messageView.setTypeface(Ui.SANS_REGULAR);
                messageView.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(14f));
                messageView.setIncludeFontPadding(false);
                messageView.setLineSpacing(Ui.dp(3f), 1.2f);
                body.addView(messageView, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            if (content != null) {
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (hasMessage)
                    cp.topMargin = Ui.dpi(12f);
                body.addView(content, cp);
                if (cacheContent)
                    content.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            }
            ScrollView scroller = new ScrollView(context);
            scroller.setFocusable(false);
            scroller.setFillViewport(false);
            scroller.setVerticalScrollBarEnabled(false);
            scroller.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroller.setClipToPadding(true);
            scroller.setClipChildren(true);
            scroller.addView(body, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            scroll = scroller;
            panel.addView(scroller, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        View footer = null;
        if (!actions.isEmpty()) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < actions.size(); i++) {
                final Action action = actions.get(i);
                LauncherButton button = new LauncherButton(context);
                button.setStyle(action.style);
                button.setLabel(action.label);
                button.setOnClickListener(v -> {
                    dismiss();
                    if (action.callback != null)
                        action.callback.run();
                });
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (i > 0)
                    bp.setMarginStart(Ui.dpi(8f));
                row.addView(button, bp);
            }
            footer = row;
            panel.addView(row, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dpi(48f)));
        }
        panel.setParts(header, scroll, footer, Ui.dpi(12f), Ui.dpi(20f));

        host.addView(panel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int left;
            int top;
            int right;
            int bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets cutout = insets.getInsets(
                        WindowInsets.Type.displayCutout());
                android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
                left = Math.max(cutout.left, ime.left);
                top = cutout.top;
                right = Math.max(cutout.right, ime.right);
                bottom = Math.max(cutout.bottom, ime.bottom);
            } else {
                left = insets.getSystemWindowInsetLeft();
                top = insets.getSystemWindowInsetTop();
                right = insets.getSystemWindowInsetRight();
                bottom = insets.getSystemWindowInsetBottom();
                if (Build.VERSION.SDK_INT >= 28) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        left = Math.max(left, cutout.getSafeInsetLeft());
                        top = Math.max(top, cutout.getSafeInsetTop());
                        right = Math.max(right, cutout.getSafeInsetRight());
                        bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                    }
                }
            }
            int margin = Math.round(base);
            host.setPadding(left + margin, top + margin, right + margin, bottom + margin);
            return insets;
        });

        d.setOnDismissListener(dismissed -> {
            if (dialog == d)
                dialog = null;
            if (onDismiss != null)
                onDismiss.run();
        });
        d.setCancelable(true);
        d.setCanceledOnTouchOutside(true);
        d.setContentView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        dialog = d;
        if (window != null) {
            Ui.hideSystemBars(window);
            d.setOnShowListener(shown -> {
                Ui.hideSystemBars(window);
                root.requestApplyInsets();
            });
        }
        root.requestApplyInsets();
        PerfHarness.event("dialog.window.show.start");
        d.show();
        PerfHarness.event("dialog.window.show.end");
        root.requestApplyInsets();

        if (focusView != null) {
            focusView.requestFocus();
            if (showKeyboard) {
                final View target = focusView;
                target.postDelayed(() -> {
                    if (dialog != null && target.isAttachedToWindow()) {
                        if (target instanceof EditText) {
                            EditText edit = (EditText) target;
                            edit.setSelection(edit.getText().length());
                        }
                        InputMethodManager imm = (InputMethodManager) context.getSystemService(
                                Context.INPUT_METHOD_SERVICE);
                        if (imm != null)
                            imm.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT);
                    }
                }, 140L);
            }
        }
    }

    private static final class PanelLayout extends ViewGroup {
        private View header;
        private View scroller;
        private View footer;
        private int headerGap;
        private int footerGap;

        PanelLayout(Context context) {
            super(context);
        }

        void setParts(View header, View scroller, View footer, int headerGap, int footerGap) {
            this.header = header;
            this.scroller = scroller;
            this.footer = footer;
            this.headerGap = headerGap;
            this.footerGap = footerGap;
        }

        @Override
        protected LayoutParams generateDefaultLayoutParams() {
            return new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int widthMode = MeasureSpec.getMode(widthMeasureSpec);
            int widthSize = MeasureSpec.getSize(widthMeasureSpec);
            int heightMode = MeasureSpec.getMode(heightMeasureSpec);
            int heightSize = MeasureSpec.getSize(heightMeasureSpec);
            int innerWidth = Math.max(0,
                    widthSize - getPaddingLeft() - getPaddingRight());
            int widthSpec = MeasureSpec.makeMeasureSpec(innerWidth, MeasureSpec.EXACTLY);
            int heightLimit = heightMode == MeasureSpec.UNSPECIFIED
                    ? Integer.MAX_VALUE : heightSize;
            int innerHeightLimit = Math.max(0,
                    heightLimit - getPaddingTop() - getPaddingBottom());

            int footerHeight = 0;
            if (footer != null) {
                footer.measure(widthSpec,
                        MeasureSpec.makeMeasureSpec(Ui.dpi(48f), MeasureSpec.EXACTLY));
                footerHeight = footer.getMeasuredHeight();
            }
            int gaps = 0;
            if (header != null && (scroller != null || footer != null))
                gaps += headerGap;
            if (scroller != null && footer != null)
                gaps += footerGap;

            int headerHeight = 0;
            if (header != null) {
                int limit = Math.max(0, innerHeightLimit - footerHeight - gaps);
                header.measure(widthSpec,
                        MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
                headerHeight = header.getMeasuredHeight();
            }

            int maxScroll = Math.max(0, innerHeightLimit - headerHeight - footerHeight - gaps);
            int scrollHeight = 0;
            if (scroller != null) {
                scroller.measure(widthSpec,
                        MeasureSpec.makeMeasureSpec(maxScroll, MeasureSpec.AT_MOST));
                scrollHeight = Math.min(scroller.getMeasuredHeight(), maxScroll);
            }

            int desiredHeight = getPaddingTop() + getPaddingBottom() + headerHeight
                    + footerHeight + gaps + scrollHeight;
            int measuredHeight;
            if (heightMode == MeasureSpec.EXACTLY)
                measuredHeight = heightSize;
            else if (heightMode == MeasureSpec.AT_MOST)
                measuredHeight = Math.min(desiredHeight, heightSize);
            else
                measuredHeight = desiredHeight;
            int measuredWidth = widthMode == MeasureSpec.UNSPECIFIED
                    ? innerWidth + getPaddingLeft() + getPaddingRight()
                    : widthSize;
            setMeasuredDimension(measuredWidth, measuredHeight);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int left = getPaddingLeft();
            int right = (r - l) - getPaddingRight();
            int top = getPaddingTop();
            int bottom = (b - t) - getPaddingBottom();

            if (header != null) {
                int h = header.getMeasuredHeight();
                header.layout(left, top, right, top + h);
                top += h;
                if (scroller != null || footer != null)
                    top += headerGap;
            }

            int footerTop = bottom;
            int footerHeight = 0;
            if (footer != null) {
                footerHeight = footer.getMeasuredHeight();
                footerTop = Math.max(top, bottom - footerHeight);
            }

            if (scroller != null) {
                int scrollBottom = footer != null ? footerTop - footerGap : bottom;
                int maxHeight = Math.max(0, scrollBottom - top);
                int h = Math.min(scroller.getMeasuredHeight(), maxHeight);
                scroller.layout(left, top, right, top + h);
            }

            if (footer != null)
                footer.layout(left, footerTop, right, footerTop + footerHeight);
        }
    }

    private static final class PanelHost extends FrameLayout {
        PanelHost(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int widthSize = MeasureSpec.getSize(widthMeasureSpec);
            int heightSize = MeasureSpec.getSize(heightMeasureSpec);
            int availW = Math.max(0, widthSize - getPaddingLeft() - getPaddingRight());
            int availH = Math.max(0, heightSize - getPaddingTop() - getPaddingBottom());
            int panelWidth = Math.min(availW, Ui.dpi(560f));
            if (getChildCount() > 0) {
                View child = getChildAt(0);
                child.measure(MeasureSpec.makeMeasureSpec(panelWidth, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(availH, MeasureSpec.AT_MOST));
            }
            setMeasuredDimension(widthSize, heightSize);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            if (getChildCount() > 0) {
                View child = getChildAt(0);
                int availW = r - l - getPaddingLeft() - getPaddingRight();
                int availH = b - t - getPaddingTop() - getPaddingBottom();
                int w = child.getMeasuredWidth();
                int h = child.getMeasuredHeight();
                int left = getPaddingLeft() + (availW - w) / 2;
                int top = getPaddingTop() + Math.max(0, (availH - h) / 2);
                child.layout(left, top, left + w, top + h);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (getChildCount() > 0) {
                View child = getChildAt(0);
                float x = event.getX();
                float y = event.getY();
                Rect rect = new Rect();
                rect.set(child.getLeft(), child.getTop(), child.getRight(), child.getBottom());
                if (rect.contains((int) x, (int) y))
                    return true;
            }
            return false;
        }
    }
}
