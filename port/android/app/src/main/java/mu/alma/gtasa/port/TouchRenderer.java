package mu.alma.gtasa.port;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

/** Draws the touch controls. Shared by the game overlay and the layout editor. */
final class TouchRenderer {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF innerBounds = new RectF();
    private final RectF glyphBounds = new RectF();
    private final Path glyphPath = new Path();

    TouchRenderer() {
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        text.setShadowLayer(2f, 0f, 1f, 0x99000000);
        glyph.setStyle(Paint.Style.STROKE);
        glyph.setStrokeCap(Paint.Cap.ROUND);
        glyph.setStrokeJoin(Paint.Join.ROUND);
    }

    static RectF rect(TouchLayout.Item item, int width, int height) {
        float unit = Math.min(width, height);
        float w = Math.max(1f, item.w * unit);
        float h = Math.max(1f, item.h * unit);
        float cx = item.x * width;
        float cy = item.y * height;
        return new RectF(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f);
    }

    void draw(Canvas canvas, TouchLayout.Item item, RectF bounds, boolean pressed, float alphaScale) {
        float opacity = Math.max(0f, Math.min(1f, item.opacity * alphaScale));
        if (item.isStick()) {
            drawStick(canvas, bounds, opacity, bounds.centerX(), bounds.centerY(), pressed);
        } else {
            drawButton(canvas, item, bounds, pressed, opacity);
        }
    }

    private void drawButton(Canvas canvas, TouchLayout.Item item, RectF bounds,
                            boolean pressed, float opacity) {
        float min = Math.min(bounds.width(), bounds.height());
        float radius = Math.max(2f, min * 0.18f);
        float edge = Math.max(1.5f, Math.min(min * 0.026f, 3.5f));

        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(Math.max(2f, Math.min(min * 0.060f, 10f)));
        border.setColor(Color.argb((int) (255f * opacity * 0.48f), 0, 0, 0));
        canvas.drawRoundRect(bounds, radius, radius, border);

        border.setStrokeWidth(Math.max(2f, Math.min(min * 0.050f, 8f)));
        border.setColor(Color.argb((int) (255f * opacity * 0.12f), 226, 231, 234));
        canvas.drawRoundRect(bounds, radius, radius, border);

        fill.setStyle(Paint.Style.FILL);
        fill.setColor(Color.argb((int) (255f * opacity * (pressed ? 0.82f : 0.64f)),
                22, 25, 28));
        canvas.drawRoundRect(bounds, radius, radius, fill);

        border.setStrokeWidth(edge);
        border.setColor(Color.argb((int) (255f * opacity * (pressed ? 1.00f : 0.96f)),
                208, 212, 216));
        canvas.drawRoundRect(bounds, radius, radius, border);

        innerBounds.set(bounds);
        innerBounds.inset(edge * 1.7f, edge * 1.7f);
        border.setStrokeWidth(Math.max(1f, edge * 0.48f));
        border.setColor(Color.argb((int) (255f * opacity * (pressed ? 0.24f : 0.17f)),
                255, 255, 255));
        canvas.drawRoundRect(innerBounds, Math.max(1f, radius - edge * 1.7f),
                Math.max(1f, radius - edge * 1.7f), border);

        if (hasGlyph(item.id)) {
            drawGlyph(canvas, item.id, bounds, pressed, opacity);
        } else {
            drawLabel(canvas, item.label, bounds, pressed, opacity);
        }
    }

    private static boolean hasGlyph(String id) {
        switch (id) {
            case "triangle":
            case "circle":
            case "square":
            case "cross":
            case "dpad_up":
            case "dpad_down":
            case "dpad_left":
            case "dpad_right":
                return true;
            default:
                return false;
        }
    }

    private void drawLabel(Canvas canvas, String label, RectF bounds,
                           boolean pressed, float opacity) {
        float maxTextWidth = bounds.width() * 0.82f;
        float textSize = Math.min(bounds.height() * 0.34f,
                maxTextWidth / (0.60f * Math.max(1, label.length())));
        text.setTextSize(Math.max(8f, textSize));
        text.setColor(Color.argb((int) (255f * opacity * (pressed ? 1.0f : 0.95f)),
                242, 245, 247));
        Paint.FontMetrics metrics = text.getFontMetrics();
        canvas.drawText(label, bounds.centerX(),
                bounds.centerY() - (metrics.ascent + metrics.descent) * 0.5f, text);
    }

    private void drawGlyph(Canvas canvas, String id, RectF bounds,
                           boolean pressed, float opacity) {
        float min = Math.min(bounds.width(), bounds.height());
        float cx = bounds.centerX();
        float cy = bounds.centerY();
        float stroke = Math.max(2f, min * 0.046f);
        glyph.setStrokeWidth(stroke);
        glyph.setColor(Color.argb((int) (255f * opacity * (pressed ? 1.0f : 0.94f)),
                238, 241, 243));

        switch (id) {
            case "triangle": {
                float w = min * 0.50f;
                float h = min * 0.44f;
                glyphPath.reset();
                glyphPath.moveTo(cx, cy - h * 0.5f);
                glyphPath.lineTo(cx + w * 0.5f, cy + h * 0.5f);
                glyphPath.lineTo(cx - w * 0.5f, cy + h * 0.5f);
                glyphPath.close();
                canvas.drawPath(glyphPath, glyph);
                break;
            }
            case "circle": {
                canvas.drawCircle(cx, cy, min * 0.215f, glyph);
                break;
            }
            case "square": {
                float side = min * 0.34f;
                glyphBounds.set(cx - side * 0.5f, cy - side * 0.5f,
                        cx + side * 0.5f, cy + side * 0.5f);
                canvas.drawRoundRect(glyphBounds, side * 0.14f, side * 0.14f, glyph);
                break;
            }
            case "cross": {
                float arm = min * 0.22f;
                canvas.drawLine(cx - arm, cy - arm, cx + arm, cy + arm, glyph);
                canvas.drawLine(cx + arm, cy - arm, cx - arm, cy + arm, glyph);
                break;
            }
            case "dpad_left": {
                drawArrow(canvas, cx, cy, -1, 0, min);
                break;
            }
            case "dpad_right": {
                drawArrow(canvas, cx, cy, 1, 0, min);
                break;
            }
            case "dpad_up": {
                drawArrow(canvas, cx, cy, 0, -1, min);
                break;
            }
            case "dpad_down": {
                drawArrow(canvas, cx, cy, 0, 1, min);
                break;
            }
            default:
                break;
        }
    }

    private void drawArrow(Canvas canvas, float cx, float cy, int dx, int dy, float min) {
        float reach = min * 0.25f;
        float head = min * 0.16f;
        float tipX = cx + dx * reach;
        float tipY = cy + dy * reach;
        canvas.drawLine(cx - dx * reach, cy - dy * reach, tipX, tipY, glyph);
        if (dx != 0) {
            canvas.drawLine(tipX - dx * head, tipY - head, tipX, tipY, glyph);
            canvas.drawLine(tipX - dx * head, tipY + head, tipX, tipY, glyph);
        } else {
            canvas.drawLine(tipX - head, tipY - dy * head, tipX, tipY, glyph);
            canvas.drawLine(tipX + head, tipY - dy * head, tipX, tipY, glyph);
        }
    }

    void drawStick(Canvas canvas, RectF bounds, float opacity, float knobX, float knobY,
                   boolean pressed) {
        float cx = bounds.centerX();
        float cy = bounds.centerY();
        float radius = Math.min(bounds.width(), bounds.height()) * 0.5f;
        float edge = Math.max(1.5f, Math.min(radius * 0.020f, 3f));

        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(Math.max(2f, Math.min(radius * 0.050f, 12f)));
        border.setColor(Color.argb((int) (255f * opacity * 0.42f), 0, 0, 0));
        canvas.drawCircle(cx, cy, radius, border);

        border.setStrokeWidth(Math.max(2f, Math.min(radius * 0.040f, 10f)));
        border.setColor(Color.argb((int) (255f * opacity * 0.10f), 226, 231, 234));
        canvas.drawCircle(cx, cy, radius, border);

        border.setStrokeWidth(edge);
        border.setColor(Color.argb((int) (255f * opacity * (pressed ? 1.0f : 0.90f)),
                198, 202, 206));
        canvas.drawCircle(cx, cy, radius - edge * 0.5f, border);

        fill.setStyle(Paint.Style.FILL);
        fill.setColor(Color.argb((int) (255f * opacity * (pressed ? 0.72f : 0.54f)),
                138, 142, 146));
        canvas.drawCircle(knobX, knobY, radius * 0.20f, fill);
    }
}
