package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

/** Shared tokens, typefaces and small drawing helpers for the launcher UI. */
public final class Ui {
    // Dark gray palette from the two concepts.
    public static final int BG_TOP = 0xFF1B1C2E;
    public static final int BG_BOTTOM = 0xFF1A0F15;
    public static final int PANEL = 0xFF232033;
    public static final int KEY = 0xFF2D262E;
    public static final int KEY_PRESSED = 0xFF3A3346;
    public static final int MODIFIER = 0xFF261F2C;
    public static final int MODIFIER_PRESSED = 0xFF332B3A;
    public static final int BORDER = 0xFF3D3A50;
    public static final int LINK = 0xFF4E9BF0;
    // Filled button tiers. Each tier has its own lightness step and text brightness.
    public static final int BTN_PRIMARY = 0xFF3A66D6;
    public static final int BTN_PRIMARY_PRESSED = 0xFF2C50AE;
    public static final int BTN_SECONDARY = 0xFF5C6284;
    public static final int BTN_SECONDARY_PRESSED = 0xFF696F94;
    public static final int BTN_LOW = 0xFF3F435C;
    public static final int BTN_LOW_PRESSED = 0xFF505574;
    public static final int BTN_DESTRUCTIVE = 0xFFB93C33;
    public static final int BTN_DESTRUCTIVE_PRESSED = 0xFF962C25;
    public static final int BTN_DISABLED = 0xFF818492;
    public static final int BTN_DISABLED_TEXT = 0xFF121319;
    public static final int BTN_TEXT = 0xFFFFFFFF;
    public static final int BTN_TEXT_LOW = 0xFFE8EAF4;
    public static final int ACCENT = BTN_PRIMARY;
    public static final int ACCENT_PRESSED = BTN_PRIMARY_PRESSED;
    public static final int ACCENT_HEADER = LINK;
    public static final int BG_BASE = BG_TOP;
    public static final int CONTROL_SURFACE = KEY;
    public static final int CONTROL_SURFACE_PRESSED = KEY_PRESSED;
    public static final int CONTROL_SURFACE_ACTIVE_PRESSED = ACCENT_PRESSED;
    public static final int TAB_INACTIVE = BTN_LOW;
    public static final int TAB_ACTIVE = ACCENT;
    public static final int TAB_PRESSED = BTN_LOW_PRESSED;
    public static final int TAB_HOVER = 0xFF464A66;
    public static final int INPUT_SURFACE = 0xCC232033;
    public static final int DIALOG_SURFACE = PANEL;
    public static final int TEXT_PRIMARY = 0xFFFFFFFF;
    public static final int TEXT_ON_LIGHT = 0xFFFFFFFF;
    public static final int TEXT_SECONDARY = 0xFFB8B5C4;
    public static final int TEXT_MUTED = 0xFF8F8CA2;
    public static final int TEXT_MONO = 0xFFE7E4F0;
    public static final int TEXT_TAB_INACTIVE = BTN_TEXT_LOW;
    public static final int TEXT_CHECK = 0xFFFFFFFF;
    public static final int TEXT_FOOTNOTE = 0xFF8F8CA2;
    public static final int ICON_PRIMARY = 0xFFFFFFFF;
    public static final int ICON_CHEVRON = 0xFFB8B5C4;
    public static final int BORDER_SUBTLE = 0x993D3A50;
    public static final int BORDER_CONTROL = BORDER;
    public static final int DIVIDER = 0x663D3A50;
    public static final int STATE_HOVER = 0x0F9BA3D0;
    public static final int STATE_PRESSED = 0x1F9BA3D0;
    public static final int STATE_FOCUS_WASH = 0x149BA3D0;
    public static final int DISABLED_SURFACE = 0xFF211D2B;
    public static final int DISABLED_BORDER = 0xFF322E42;
    public static final int DISABLED_TEXT = 0xFF9FA2B4;
    public static final int SWITCH_OFF = MODIFIER;
    public static final int SWITCH_OFF_BORDER = BORDER;
    public static final int SWITCH_THUMB_OFF = TEXT_SECONDARY;
    public static final int SLIDER_TRACK = 0x4D3D3A50;
    public static final int SLIDER_THUMB = 0xFFFFFFFF;
    public static final int STATUS_SUCCESS = 0xFF5FD08A;
    public static final int STATUS_WARNING = 0xFFF2B84B;
    public static final int STATUS_ERROR = 0xFFE8645A;
    public static final int DESTRUCTIVE_TEXT = 0xFFE8645A;
    public static final int DESTRUCTIVE_SURFACE = 0x1AE8645A;
    public static final int DESTRUCTIVE_BORDER = 0x59E8645A;

    public static Typeface SANS_REGULAR;
    public static Typeface SANS_MEDIUM;
    public static Typeface SANS_SEMIBOLD;
    public static Typeface SANS_BOLD;
    public static Typeface MONO_REGULAR;
    public static Typeface MONO_MEDIUM;

    private static float density = 1f;
    private static float scaledDensity = 1f;
    public static boolean compact;

    private Ui() {
    }

    public static void init(Context context) {
        if (context == null)
            return;
        Context app = context.getApplicationContext();
        if (app == null)
            app = context;
        DisplayMetrics metrics = app.getResources().getDisplayMetrics();
        boolean first = SANS_REGULAR == null;
        float newDensity = metrics.density;
        float newScaledDensity = metrics.scaledDensity;
        boolean newCompact = Math.round(metrics.heightPixels / newDensity) < 420;
        if (!first && newDensity == density && newScaledDensity == scaledDensity
                && newCompact == compact)
            return;
        density = newDensity;
        scaledDensity = newScaledDensity;
        compact = newCompact;
        if (!first)
            return;
        AssetManager assets = app.getAssets();
        SANS_REGULAR = load(assets, "fonts/inter_regular.ttf");
        SANS_MEDIUM = load(assets, "fonts/inter_medium.ttf");
        SANS_SEMIBOLD = load(assets, "fonts/inter_semibold.ttf");
        SANS_BOLD = load(assets, "fonts/inter_bold.ttf");
        MONO_REGULAR = load(assets, "fonts/jetbrains_mono_regular.ttf");
        MONO_MEDIUM = load(assets, "fonts/jetbrains_mono_medium.ttf");
    }

    public static void configureFullscreenWindow(Window window) {
        if (window == null)
            return;
        if (Build.VERSION.SDK_INT >= 30)
            window.setDecorFitsSystemWindows(false);
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(lp);
        }
    }

    public static void hideSystemBars(Window window) {
        if (window == null)
            return;
        int legacyFlags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = window.getInsetsController();
            if (controller == null)
                controller = window.getDecorView().getWindowInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
            }
        }
        window.getDecorView().setSystemUiVisibility(legacyFlags);
    }

    private static Typeface load(AssetManager assets, String path) {
        try {
            return Typeface.createFromAsset(assets, path);
        } catch (RuntimeException e) {
            return Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL);
        }
    }

    public static float dp(float value) {
        return value * density;
    }

    public static int dpi(float value) {
        return Math.round(value * density);
    }

    public static float sp(float value) {
        return value * scaledDensity;
    }

    public static float rowHeightDp() {
        return compact ? 62f : 72f;
    }

    public static float rowHeight() {
        return dp(rowHeightDp());
    }

    public static float playHeight() {
        return dp(compact ? 62f : 76f);
    }

    public static Paint textPaint(float sizeSp, int color, Typeface typeface) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        paint.setTypeface(typeface != null ? typeface : SANS_REGULAR);
        paint.setTextSize(sp(sizeSp));
        paint.setColor(color);
        return paint;
    }

    public static Paint fillPaint(int color) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        return paint;
    }

    public static Paint strokePaint(float widthDp, int color) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(widthDp));
        paint.setColor(color);
        return paint;
    }

    public static GradientDrawable rounded(int fill, int stroke, float radiusDp, float strokeDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0f)
            drawable.setStroke(dpi(strokeDp), stroke);
        return drawable;
    }

    public static int blend(int from, int to, float t) {
        if (t <= 0f)
            return from;
        if (t >= 1f)
            return to;
        int a = Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t);
        int r = Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.argb(a, r, g, b);
    }

    public static int withAlpha(int color, float alpha) {
        int a = Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return (color & 0x00FFFFFF) | (a << 24);
    }

    public static String ellipsize(String text, Paint paint, float maxWidth, TextUtils.TruncateAt where) {
        if (text == null || maxWidth <= 0f)
            return "";
        if (paint.measureText(text) <= maxWidth)
            return text;
        return TextUtils.ellipsize(text, new android.text.TextPaint(paint), maxWidth, where).toString();
    }

    /** Width of text including manual composition-based letter spacing (em units). */
    public static float measureSpaced(Paint paint, String text, float spacingEm) {
        if (text == null || text.isEmpty())
            return 0f;
        if (spacingEm == 0f)
            return paint.measureText(text);
        float spacing = spacingEm * paint.getTextSize();
        float total = 0f;
        for (int i = 0; i < text.length(); i++) {
            total += paint.measureText(text, i, i + 1);
            if (i < text.length() - 1)
                total += spacing;
        }
        return total;
    }

    public static void drawSpaced(Canvas canvas, String text, float x, float baseline, Paint paint,
                                  float spacingEm) {
        if (text == null || text.isEmpty())
            return;
        if (spacingEm == 0f) {
            canvas.drawText(text, x, baseline, paint);
            return;
        }
        float spacing = spacingEm * paint.getTextSize();
        float cursor = x;
        for (int i = 0; i < text.length(); i++) {
            float width = paint.measureText(text, i, i + 1);
            if (width > 0f)
                canvas.drawText(text, i, i + 1, cursor, baseline, paint);
            cursor += width + spacing;
        }
    }

    public static float baselineForCenter(float centerY, Paint paint) {
        Paint.FontMetrics metrics = paint.getFontMetrics();
        return centerY - (metrics.ascent + metrics.descent) * 0.5f;
    }

    public static void drawCentered(Canvas canvas, String text, float cx, float cy, Paint paint,
                                    float spacingEm) {
        float width = measureSpaced(paint, text, spacingEm);
        drawSpaced(canvas, text, cx - width * 0.5f, baselineForCenter(cy, paint), paint, spacingEm);
    }

    public static void drawRight(Canvas canvas, String text, float right, float cy, Paint paint,
                                 float spacingEm) {
        float width = measureSpaced(paint, text, spacingEm);
        drawSpaced(canvas, text, right - width, baselineForCenter(cy, paint), paint, spacingEm);
    }
}
