package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;

/** Shared tokens, typefaces and small drawing helpers for the launcher UI. */
public final class Ui {
    public static final int BG_BASE = 0xFF080605;
    public static final int TAB_INACTIVE = 0xE01C1917;
    public static final int TAB_ACTIVE = 0xFFFAF6F0;
    public static final int TAB_PRESSED = 0xEB302A26;
    public static final int BADGE_SURFACE = 0xC7181513;
    public static final int INPUT_SURFACE = 0xA60E0B09;
    public static final int DIALOG_SURFACE = 0xFF161210;
    public static final int ACCENT = 0xFFF29152;
    public static final int ACCENT_PRESSED = 0xFFDC7D40;
    public static final int ACCENT_HEADER = 0xFFF09154;
    public static final int TEXT_PRIMARY = 0xFFF5F0EB;
    public static final int TEXT_TITLE = 0xFFFAF7F4;
    public static final int TEXT_ON_LIGHT = 0xFF120E0C;
    public static final int TEXT_SECONDARY = 0xFFD9D2CB;
    public static final int TEXT_MUTED = 0xFFA39A92;
    public static final int TEXT_MONO = 0xFFEAE4DE;
    public static final int TEXT_BADGE = 0xFFD1C9C2;
    public static final int TEXT_TAB_INACTIVE = 0xFFF2ECE6;
    public static final int TEXT_CHECK = 0xFFE8E2DC;
    public static final int TEXT_FOOTNOTE = 0xFFA59B93;
    public static final int ICON_PRIMARY = 0xFFEAE4DE;
    public static final int ICON_CHEVRON = 0xFFB8AEA6;
    public static final int BORDER_SUBTLE = 0x24FFFFFF;
    public static final int BORDER_BADGE = 0x29FFFFFF;
    public static final int DIVIDER = 0x1AFFFFFF;
    public static final int STATE_HOVER = 0x0FFFF0E1;
    public static final int STATE_PRESSED = 0x1CFFF0E1;
    public static final int DISABLED_SURFACE = 0xFF2B2521;
    public static final int DISABLED_BORDER = 0xFF3E3630;
    public static final int DISABLED_TEXT = 0xFF7A7068;
    public static final int SWITCH_OFF = 0xFF2E2925;
    public static final int SWITCH_THUMB_OFF = 0xFFA39A92;
    public static final int STATUS_SUCCESS = 0xFF69C982;
    public static final int STATUS_WARNING = 0xFFF2B84B;
    public static final int STATUS_ERROR = 0xFFE8645A;

    public static Typeface SANS_REGULAR;
    public static Typeface SANS_MEDIUM;
    public static Typeface SANS_SEMIBOLD;
    public static Typeface SANS_BOLD;
    public static Typeface SANS_EXTRABOLD;
    public static Typeface MONO_REGULAR;
    public static Typeface MONO_MEDIUM;

    private static float density = 1f;
    private static float scaledDensity = 1f;
    public static boolean compact;

    private Ui() {
    }

    public static void init(Context context) {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        density = metrics.density;
        scaledDensity = metrics.scaledDensity;
        compact = Math.round(metrics.heightPixels / metrics.density) < 420;
        if (SANS_REGULAR != null)
            return;
        AssetManager assets = context.getAssets();
        SANS_REGULAR = Typeface.createFromAsset(assets, "fonts/inter_regular.ttf");
        SANS_MEDIUM = Typeface.createFromAsset(assets, "fonts/inter_medium.ttf");
        SANS_SEMIBOLD = Typeface.createFromAsset(assets, "fonts/inter_semibold.ttf");
        SANS_BOLD = Typeface.createFromAsset(assets, "fonts/inter_bold.ttf");
        SANS_EXTRABOLD = Typeface.createFromAsset(assets, "fonts/inter_extrabold.ttf");
        MONO_REGULAR = Typeface.createFromAsset(assets, "fonts/jetbrains_mono_regular.ttf");
        MONO_MEDIUM = Typeface.createFromAsset(assets, "fonts/jetbrains_mono_medium.ttf");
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

    public static Paint textPaint(float sizeSp, int color, Typeface typeface) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        paint.setTypeface(typeface);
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
}
