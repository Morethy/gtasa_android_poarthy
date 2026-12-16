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
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Custom warm-dark dialog with an edge-to-edge scrim, scrollable body and weighted actions. */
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

    private Dialog dialog;
    private MaxHeightScrollView scroll;
    private boolean hasActions;
    private int insetTop;
    private int insetBottom;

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
        Window window = d.getWindow();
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
            if (Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false);
            } else {
                window.getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
            window.setSoftInputMode(showKeyboard
                    ? WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    : WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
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

        final PanelHost host = new PanelHost(context);
        root.addView(host, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dpi(24f);
        panel.setPadding(pad, pad, pad, pad);
        panel.setBackground(Ui.rounded(Ui.DIALOG_SURFACE, Ui.BORDER_SUBTLE, 12f, 1f));
        panel.setElevation(0f);
        panel.setClipToPadding(false);
        panel.setClipChildren(false);

        boolean hasTitle = title != null && !title.isEmpty();
        if (hasTitle) {
            TextView titleView = new TextView(context);
            titleView.setText(title);
            titleView.setTextColor(Ui.TEXT_PRIMARY);
            titleView.setTypeface(Ui.SANS_SEMIBOLD);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(18f));
            titleView.setIncludeFontPadding(false);
            titleView.setLetterSpacing(0.005f);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.bottomMargin = Ui.dpi(12f);
            panel.addView(titleView, tp);
        }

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
            }
            scroll = new MaxHeightScrollView(context);
            scroll.setFocusable(false);
            scroll.addView(body, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            panel.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        hasActions = !actions.isEmpty();
        if (hasActions) {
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
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dpi(48f));
            rp.topMargin = Ui.dpi(20f);
            panel.addView(row, rp);
        }

        host.addView(panel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final float base = Ui.dp(16f);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int left, top, right, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()
                                | WindowInsets.Type.ime());
                left = bars.left;
                top = bars.top;
                right = bars.right;
                bottom = bars.bottom;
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
            insetTop = top;
            insetBottom = bottom;
            host.setPadding(left + Math.round(base), top + Math.round(base),
                    right + Math.round(base), bottom + Math.round(base));
            updateScrollMax(v.getHeight(), top, bottom);
            return insets;
        });
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot)
                updateScrollMax(b - t, insetTop, insetBottom);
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
        d.show();
        root.requestApplyInsets();

        if (window != null && Build.VERSION.SDK_INT >= 30)
            window.setDecorFitsSystemWindows(false);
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

    private void updateScrollMax(int rootHeight, int top, int bottom) {
        if (scroll == null)
            return;
        int height = rootHeight;
        if (height <= 0)
            height = context.getResources().getDisplayMetrics().heightPixels;
        int base = Ui.dpi(16f) * 2;
        int available = height - top - bottom - base;
        int fixed = Ui.dpi(24f) * 2;
        if (title != null && !title.isEmpty())
            fixed += Ui.dpi(42f);
        if (hasActions)
            fixed += Ui.dpi(70f);
        int max = Math.max(Ui.dpi(84f), available - fixed);
        scroll.setMaxHeight(max);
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
