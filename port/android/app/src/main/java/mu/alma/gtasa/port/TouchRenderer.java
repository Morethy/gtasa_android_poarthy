package mu.alma.gtasa.port;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.KeyEvent;

/** Draws the keyboard and mouse buttons in the flat grey style of the reference layouts. */
final class TouchRenderer {

    // Palette sampled from the reference images.
    static final int KEY_FILL = 0xFF5E5E62;
    static final int KEY_FILL_PRESSED = 0xFF737378;
    static final int KEY_DARK = 0xFF343438;
    static final int KEY_DARK_PRESSED = 0xFF48484D;
    static final int KEY_TEXT = 0xFFFFFFFF;
    static final int GREEN = 0xFF7ABD70;
    static final int PAGE_BG = 0xFF1B1B1E;
    static final int PANEL_BG = 0xFF1E1E21;
    static final int FIELD_BG = 0xFF2C2C30;
    static final int CHIP_BG = 0xFF2C2C30;
    static final int BUTTON_BG = 0xFF5E5E62;
    static final int BUTTON_ACTIVE = 0xFF8A8A90;
    static final int BUTTON_DISABLED = 0xFF3A3A3E;
    static final int TEXT_MUTED = 0xFFA8A8AE;
    static final int DELETE_BG = 0xFF953D3D;
    static final int GREEN_TEXT = 0xFF1B1B1E;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Paint.FontMetrics metrics = new Paint.FontMetrics();

    TouchRenderer() {
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        glyph.setStyle(Paint.Style.FILL);
    }

    static RectF rect(TouchLayout.Button b, int width, int height) {
        float unit = Math.max(1f, Math.min(width, height));
        float w = Math.max(1f, b.w * unit);
        float h = Math.max(1f, b.h * unit);
        float cx = b.x * width;
        float cy = b.y * height;
        return new RectF(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f);
    }

    static RectF joystickRect(TouchLayout.Joystick j, int width, int height) {
        float unit = Math.max(1f, Math.min(width, height));
        float size = Math.max(1f, j.size * unit);
        float cx = j.x * width;
        float cy = j.y * height;
        return new RectF(cx - size * 0.5f, cy - size * 0.5f, cx + size * 0.5f, cy + size * 0.5f);
    }

    void draw(Canvas canvas, TouchLayout.Button b, RectF bounds, boolean pressed, float alphaScale) {
        float opacity = Math.max(0f, Math.min(1f, b.opacity * alphaScale));
        boolean round = b.key == KeyEvent.KEYCODE_ESCAPE || b.key == KeyEvent.KEYCODE_TAB;
        boolean dark = b.key == KeyEvent.KEYCODE_DPAD_UP || b.key == KeyEvent.KEYCODE_DPAD_DOWN
                || b.key == KeyEvent.KEYCODE_DPAD_LEFT || b.key == KeyEvent.KEYCODE_DPAD_RIGHT;
        float min = Math.min(bounds.width(), bounds.height());
        float radius = round ? min * 0.5f : min * 0.18f;
        fill.setStyle(Paint.Style.FILL);
        int color = dark ? (pressed ? KEY_DARK_PRESSED : KEY_DARK)
                : (pressed ? KEY_FILL_PRESSED : KEY_FILL);
        fill.setColor(Color.argb((int) (255f * opacity), Color.red(color), Color.green(color),
                Color.blue(color)));
        canvas.drawRoundRect(bounds, radius, radius, fill);

        int icon = arrowIconFor(b);
        if (icon != KeyCatalog.ICON_NONE) {
            drawArrowIcon(canvas, icon, bounds, opacity);
        } else {
            drawLabel(canvas, b.label, bounds, opacity);
        }
    }

    private static int arrowIconFor(TouchLayout.Button b) {
        if ("↑".equals(b.label))
            return KeyCatalog.ICON_UP;
        if ("↓".equals(b.label))
            return KeyCatalog.ICON_DOWN;
        if ("←".equals(b.label))
            return KeyCatalog.ICON_LEFT;
        if ("→".equals(b.label))
            return KeyCatalog.ICON_RIGHT;
        return KeyCatalog.ICON_NONE;
    }

    private void drawArrowIcon(Canvas canvas, int icon, RectF bounds, float opacity) {
        float min = Math.min(bounds.width(), bounds.height());
        float cx = bounds.centerX();
        float cy = bounds.centerY();
        float reach = min * 0.25f;
        float head = min * 0.16f;
        float half = min * 0.065f;
        float dx = icon == KeyCatalog.ICON_LEFT ? -1f : (icon == KeyCatalog.ICON_RIGHT ? 1f : 0f);
        float dy = icon == KeyCatalog.ICON_UP ? -1f : (icon == KeyCatalog.ICON_DOWN ? 1f : 0f);
        glyph.setColor(Color.argb((int) (255f * opacity), 255, 255, 255));
        // shaft
        float sx = cx - dx * reach;
        float sy = cy - dy * reach;
        float tx = cx + dx * reach * 0.72f;
        float ty = cy + dy * reach * 0.72f;
        glyph.setStrokeCap(Paint.Cap.ROUND);
        glyph.setStrokeWidth(min * 0.11f);
        glyph.setStyle(Paint.Style.STROKE);
        canvas.drawLine(sx, sy, tx, ty, glyph);
        // head
        glyph.setStyle(Paint.Style.FILL);
        path.reset();
        float tipX = cx + dx * reach;
        float tipY = cy + dy * reach;
        if (dx != 0) {
            path.moveTo(tipX, tipY);
            path.lineTo(tipX - dx * head, tipY - head * 0.78f);
            path.lineTo(tipX - dx * head, tipY + head * 0.78f);
        } else {
            path.moveTo(tipX, tipY);
            path.lineTo(tipX - head * 0.78f, tipY - dy * head);
            path.lineTo(tipX + head * 0.78f, tipY - dy * head);
        }
        path.close();
        canvas.drawPath(path, glyph);
    }

    private void drawLabel(Canvas canvas, String label, RectF bounds, float opacity) {
        if (label == null)
            label = "";
        float maxWidth = bounds.width() * 0.84f;
        float maxHeight = bounds.height() * 0.82f;
        float size = Math.max(8f, Math.min(bounds.height() * 0.36f, bounds.width() * 0.55f));
        float chosen = 8f;
        String[] lines = null;
        for (int pass = 0; pass < 40; pass++) {
            text.setTextSize(size);
            String[] wrapped = wrap(label, text, maxWidth);
            text.getFontMetrics(metrics);
            float lineHeight = (metrics.descent - metrics.ascent) * 1.06f;
            float height = lineHeight * wrapped.length;
            float widest = 0f;
            for (String line : wrapped)
                widest = Math.max(widest, text.measureText(line));
            if (height <= maxHeight && widest <= maxWidth + 0.5f) {
                chosen = size;
                lines = wrapped;
                break;
            }
            size *= 0.92f;
            if (size < 8f) {
                chosen = 8f;
                lines = wrapped;
                break;
            }
        }
        if (lines == null) {
            chosen = 8f;
            text.setTextSize(chosen);
            lines = wrap(label, text, maxWidth);
        }
        text.setTextSize(chosen);
        text.setColor(Color.argb((int) (255f * opacity), 255, 255, 255));
        text.getFontMetrics(metrics);
        float lineHeight = (metrics.descent - metrics.ascent) * 1.06f;
        float total = lineHeight * lines.length;
        float baseline = bounds.centerY() - total * 0.5f - metrics.ascent
                + (lineHeight - (metrics.descent - metrics.ascent)) * 0.5f;
        for (String line : lines) {
            canvas.drawText(line, bounds.centerX(), baseline, text);
            baseline += lineHeight;
        }
    }

    private static String[] wrap(String label, Paint paint, float maxWidth) {
        String[] raw = label.split("\n", -1);
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        for (String part : raw) {
            if (part.isEmpty()) {
                out.add("");
                continue;
            }
            if (paint.measureText(part) <= maxWidth) {
                out.add(part);
                continue;
            }
            String[] words = part.split(" ");
            StringBuilder line = new StringBuilder();
            for (String word : words) {
                if (line.length() == 0) {
                    line.append(word);
                } else if (paint.measureText(line + " " + word) <= maxWidth) {
                    line.append(' ').append(word);
                } else {
                    out.add(line.toString());
                    line.setLength(0);
                    line.append(word);
                }
            }
            if (line.length() > 0)
                out.add(line.toString());
        }
        return out.toArray(new String[out.size()]);
    }

    void drawJoystick(Canvas canvas, RectF bounds, float opacity, float knobX, float knobY,
                      boolean pressed) {
        float cx = bounds.centerX();
        float cy = bounds.centerY();
        float radius = Math.min(bounds.width(), bounds.height()) * 0.5f;
        int alpha = (int) (255f * Math.max(0f, Math.min(1f, opacity)));
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(Color.argb((int) (alpha * 0.30f), 0x5E, 0x5E, 0x62));
        canvas.drawCircle(cx, cy, radius, fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(2f, radius * 0.075f));
        stroke.setColor(Color.argb(alpha, pressed ? 0x8A : 0x5E, pressed ? 0x8A : 0x5E,
                pressed ? 0x90 : 0x62));
        canvas.drawCircle(cx, cy, radius - stroke.getStrokeWidth() * 0.5f, stroke);
        fill.setColor(Color.argb(alpha, 0x8A, 0x8A, 0x90));
        canvas.drawCircle(knobX, knobY, radius * 0.26f, fill);
    }
}
