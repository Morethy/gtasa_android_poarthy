package mu.alma.gtasa.port.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/** Brand lockup, baseline-aligned subtitle and clickable build badge. */
public final class HeaderBar extends View {
    private static final String TITLE = "GTA: SAN ANDREAS";
    private static final String SUBTITLE = "ANDROID PORT \u00b7 PC ENGINE";

    private final Paint titlePaint;
    private final Paint subtitlePaint;
    private final Paint badgeTextPaint;
    private final Paint badgeFillPaint = Ui.fillPaint(Ui.BADGE_SURFACE);
    private final Paint badgeStrokePaint = Ui.strokePaint(1f, Ui.BORDER_BADGE);
    private final Paint washPaint = Ui.fillPaint(Ui.STATE_HOVER);
    private final Paint focusPaint = Ui.strokePaint(2f, Ui.ACCENT);
    private final RectF badgeRect = new RectF();
    private final Runnable resetCopied = new Runnable() {
        @Override
        public void run() {
            copied = false;
            invalidate();
        }
    };

    private String buildFull = "";
    private String badgeShort = "";
    private String badgeDrawn = "";
    private float titleWidth;
    private float subtitleWidth;
    private boolean showSubtitle;
    private boolean copied;
    private boolean badgePressed;
    private boolean badgeHovered;
    private Runnable copyListener;

    public HeaderBar(Context context) {
        super(context);
        Ui.init(context);
        setFocusable(true);
        setClickable(true);
        setSoundEffectsEnabled(false);
        titlePaint = Ui.textPaint(24f, Ui.TEXT_TITLE, Ui.SANS_EXTRABOLD);
        subtitlePaint = Ui.textPaint(11.5f, Ui.TEXT_SECONDARY, Ui.SANS_SEMIBOLD);
        badgeTextPaint = Ui.textPaint(12.5f, Ui.TEXT_BADGE, Ui.SANS_MEDIUM);
        badgeTextPaint.setFontFeatureSettings("'tnum'");
        badgeFillPaint.setStyle(Paint.Style.FILL);
        badgeStrokePaint.setStyle(Paint.Style.STROKE);
        washPaint.setStyle(Paint.Style.FILL);
        focusPaint.setStyle(Paint.Style.STROKE);
    }

    public void setBuildInfo(String version, String channel) {
        String versionText = version == null ? "unknown" : version;
        buildFull = "Build " + versionText + " \u00b7 " + channel;
        badgeShort = "Build " + versionText;
        setContentDescription("Copy build info: " + buildFull);
        updateLayout(getWidth());
        invalidate();
    }

    public void setOnCopyListener(Runnable listener) {
        copyListener = listener;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredWidth = Ui.dpi(420f);
        int height = Ui.dpi(40f);
        setMeasuredDimension(resolveSize(desiredWidth, widthMeasureSpec),
                resolveSize(height, heightMeasureSpec));
        updateLayout(getMeasuredWidth());
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateLayout(w);
    }

    private void updateLayout(int width) {
        if (width <= 0)
            return;
        titleWidth = Ui.measureSpaced(titlePaint, TITLE, 0.02f);
        subtitleWidth = Ui.measureSpaced(subtitlePaint, SUBTITLE, 0.08f);
        float gapLockup = Ui.dp(14f);
        float gapBadge = Ui.dp(16f);
        float lockupFull = titleWidth + gapLockup + subtitleWidth;
        float lockupTitle = titleWidth;
        float availableForBadge = width - gapBadge;

        showSubtitle = true;
        boolean useFull = lockupFull + widthOfBadge(buildFull) <= availableForBadge;
        if (!useFull && lockupFull + widthOfBadge(badgeShort) <= availableForBadge) {
            badgeDrawn = badgeShort;
        } else if (useFull) {
            badgeDrawn = buildFull;
        } else if (lockupTitle + widthOfBadge(buildFull) <= availableForBadge) {
            showSubtitle = false;
            badgeDrawn = buildFull;
        } else if (lockupTitle + widthOfBadge(badgeShort) <= availableForBadge) {
            showSubtitle = false;
            badgeDrawn = badgeShort;
        } else {
            showSubtitle = false;
            float maxBadgeWidth = Math.max(Ui.dp(120f), width - gapBadge - titleWidth);
            badgeDrawn = fitBadgeText(maxBadgeWidth);
        }
        float badgeHeight = Ui.dp(36f);
        float badgeWidth = Math.min(widthOfBadge(badgeDrawn),
                Math.max(Ui.dp(120f), width - gapBadge - (showSubtitle ? lockupFull : lockupTitle)));
        float left = width - badgeWidth;
        float top = (getHeight() - badgeHeight) * 0.5f;
        if (top < 0f)
            top = (getHeight() - badgeHeight) * 0.5f;
        badgeRect.set(left, top, width, top + badgeHeight);
    }

    private float widthOfBadge(String text) {
        if (text == null)
            text = "";
        return Ui.dp(14f) + badgeTextPaint.measureText(text) + Ui.dp(10f) + Ui.dp(15f) + Ui.dp(14f);
    }

    private String fitBadgeText(float maxBadgeWidth) {
        float textWidth = maxBadgeWidth - Ui.dp(14f) - Ui.dp(10f) - Ui.dp(15f) - Ui.dp(14f);
        if (textWidth <= 0f)
            return "";
        String source = buildFull;
        if (badgeTextPaint.measureText(source) <= textWidth)
            return source;
        CharSequence out = TextUtils.ellipsize(source, new TextPaint(badgeTextPaint), textWidth,
                TextUtils.TruncateAt.END);
        return out == null ? "" : out.toString();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cy = getHeight() * 0.5f;
        float baseline = Ui.baselineForCenter(cy, titlePaint);
        Ui.drawSpaced(canvas, TITLE, 0f, baseline, titlePaint, 0.02f);
        if (showSubtitle) {
            float x = titleWidth + Ui.dp(14f);
            Ui.drawSpaced(canvas, SUBTITLE, x, baseline, subtitlePaint, 0.08f);
        }
        if (buildFull == null || buildFull.isEmpty())
            return;

        float radius = Ui.dp(8f);
        canvas.drawRoundRect(badgeRect, radius, radius, badgeFillPaint);
        canvas.drawRoundRect(badgeRect, radius, radius, badgeStrokePaint);

        if (badgePressed)
            washPaint.setColor(Ui.STATE_PRESSED);
        else if (badgeHovered)
            washPaint.setColor(Ui.STATE_HOVER);
        else if (isFocused())
            washPaint.setColor(Ui.STATE_FOCUS_WASH);
        else
            washPaint.setColor(0);
        if (washPaint.getColor() != 0) {
            canvas.drawRoundRect(badgeRect, radius, radius, washPaint);
        }
        if (isFocused()) {
            float inset = Ui.dp(1f);
            canvas.drawRoundRect(badgeRect.left + inset, badgeRect.top + inset,
                    badgeRect.right - inset, badgeRect.bottom - inset,
                    Math.max(0f, radius - inset), Math.max(0f, radius - inset), focusPaint);
        }

        float textLeft = badgeRect.left + Ui.dp(14f);
        float iconCx = badgeRect.right - Ui.dp(14f) - Ui.dp(15f) * 0.5f;
        float iconCy = badgeRect.centerY();
        float textMax = iconCx - Ui.dp(15f) * 0.5f - Ui.dp(10f) - textLeft;
        String drawn = badgeDrawn;
        if (badgeTextPaint.measureText(drawn) > textMax) {
            CharSequence ellipsized = TextUtils.ellipsize(drawn, new TextPaint(badgeTextPaint),
                    Math.max(0f, textMax), TextUtils.TruncateAt.END);
            drawn = ellipsized == null ? "" : ellipsized.toString();
        }
        Ui.drawSpaced(canvas, drawn, textLeft, Ui.baselineForCenter(badgeRect.centerY(), badgeTextPaint),
                badgeTextPaint, 0f);
        Icons.draw(canvas, copied ? Icons.Icon.CHECK : Icons.Icon.COPY, iconCx, iconCy,
                Ui.dp(15f), copied ? Ui.STATUS_SUCCESS : 0xFFCFC8C2, 1.6f);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        boolean inside = badgeRect.contains(x, y);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (inside) {
                    badgePressed = true;
                    setPressed(true);
                    invalidate();
                    return true;
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                if (badgePressed && !inside) {
                    badgePressed = false;
                    setPressed(false);
                    invalidate();
                }
                return badgePressed;
            case MotionEvent.ACTION_UP:
                if (badgePressed) {
                    badgePressed = false;
                    setPressed(false);
                    if (inside)
                        performClick();
                    invalidate();
                    return true;
                }
                return false;
            case MotionEvent.ACTION_CANCEL:
                badgePressed = false;
                setPressed(false);
                invalidate();
                return false;
            default:
                return false;
        }
    }

    @Override
    public boolean onHoverEvent(MotionEvent event) {
        boolean inside = badgeRect.contains(event.getX(), event.getY());
        if (event.getActionMasked() == MotionEvent.ACTION_HOVER_EXIT)
            inside = false;
        if (badgeHovered != inside) {
            badgeHovered = inside;
            invalidate();
        }
        return inside || super.onHoverEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_SPACE) {
            if (!isPressed())
                setPressed(true);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_SPACE) {
            if (isPressed()) {
                setPressed(false);
                performClick();
            }
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean performClick() {
        boolean handled = super.performClick();
        if (buildFull == null || buildFull.isEmpty())
            return handled;
        ClipboardManager clipboard =
                (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null)
            clipboard.setPrimaryClip(ClipData.newPlainText("GTA SA Port build", buildFull));
        copied = true;
        removeCallbacks(resetCopied);
        postDelayed(resetCopied, 1500L);
        invalidate();
        if (copyListener != null)
            copyListener.run();
        return true;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.Button.class.getName());
        info.setClickable(true);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(resetCopied);
    }
}
