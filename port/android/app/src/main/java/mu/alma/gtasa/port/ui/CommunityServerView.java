package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/** Clickable Discord server card with a round server picture drawn as a colored badge. */
public final class CommunityServerView extends PressView {
    private static final int MAX_SUBTITLE_LINES = 2;

    private final boolean compact;
    private final int accent;
    private final Bitmap avatar;
    private final String eyebrow;
    private final String title;
    private final String subtitle;
    private final String action;
    private final Paint eyebrowPaint;
    private final Paint titlePaint;
    private final Paint subtitlePaint;
    private final Paint actionPaint;
    private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG
            | Paint.FILTER_BITMAP_FLAG);
    private final Paint fallbackPaint = Ui.fillPaint(Ui.CARD_BORDER);
    private final Paint haloPaint;
    private final Paint ringPaint;
    private final List<String> subtitleLines = new ArrayList<String>();
    private final float padH;
    private final float topPad;
    private final float bottomPad;
    private final float avatarRadius;
    private final float haloRadius;
    private final float ringRadius;
    private final float cornerRadiusDp;
    private final float eyebrowGap;
    private final float titleGap;
    private final float actionGap;
    private final float subtitleLineGap;
    private final float chevronSize;
    private final float chevronGap;
    private String drawnEyebrow;
    private String drawnTitle;
    private String drawnAction;
    private float textHeight;
    private float desiredHeight;

    public CommunityServerView(Context context, int avatarRes, String eyebrow, String title,
                               String subtitle, String action, int accent, boolean compact) {
        super(context);
        Ui.init(context);
        this.compact = compact;
        this.accent = accent;
        this.eyebrow = eyebrow == null ? "" : eyebrow;
        this.title = title == null ? "" : title;
        this.subtitle = subtitle == null ? "" : subtitle;
        this.action = action == null ? "" : action;

        cornerRadiusDp = compact ? 13f : 16f;
        padH = Ui.dp(compact ? 14f : 16f);
        topPad = Ui.dp(compact ? 12f : 14f);
        bottomPad = Ui.dp(compact ? 12f : 14f);
        avatarRadius = Ui.dp(compact ? 24f : 34f);
        haloRadius = avatarRadius + Ui.dp(compact ? 6f : 10f);
        ringRadius = avatarRadius + Ui.dp(compact ? 3.2f : 4.5f);
        eyebrowGap = Ui.dp(compact ? 2f : 3f);
        titleGap = Ui.dp(compact ? 2f : 3f);
        actionGap = Ui.dp(compact ? 5f : 8f);
        subtitleLineGap = Ui.dp(2f);
        chevronSize = Ui.dp(11f);
        chevronGap = Ui.dp(8f);

        eyebrowPaint = Ui.textPaint(compact ? 9.5f : 10f, accent, Ui.SANS_SEMIBOLD);
        titlePaint = Ui.textPaint(compact ? 16f : 20f, Ui.TEXT_PRIMARY, Ui.SANS_SEMIBOLD);
        subtitlePaint = Ui.textPaint(compact ? 11.5f : 12.5f, Ui.TEXT_MUTED, Ui.SANS_REGULAR);
        actionPaint = Ui.textPaint(compact ? 11f : 11.5f, accent, Ui.SANS_SEMIBOLD);
        haloPaint = Ui.fillPaint(Ui.withAlpha(accent, compact ? 0.07f : 0.10f));
        ringPaint = Ui.strokePaint(compact ? 1.5f : 1.8f, accent);
        setBackground(Ui.rounded(compact ? Ui.BG : Ui.PANEL,
                compact ? Ui.DIVIDER : Ui.CARD_BORDER, cornerRadiusDp, 1f));

        avatar = BitmapFactory.decodeResource(getResources(), avatarRes);
        if (avatar != null) {
            BitmapShader shader = new BitmapShader(avatar, Shader.TileMode.CLAMP,
                    Shader.TileMode.CLAMP);
            float side = Math.min(avatar.getWidth(), avatar.getHeight());
            float scale = avatarRadius * 2f / side;
            Matrix matrix = new Matrix();
            matrix.setScale(scale, scale);
            matrix.postTranslate(
                    -(avatar.getWidth() * scale - avatarRadius * 2f) * 0.5f,
                    -(avatar.getHeight() * scale - avatarRadius * 2f) * 0.5f);
            shader.setLocalMatrix(matrix);
            imagePaint.setShader(shader);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = resolveSize(Ui.dpi(260f), widthMeasureSpec);
        recompute(width);
        setMeasuredDimension(width,
                resolveSize(Math.round(desiredHeight), heightMeasureSpec));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        recompute(w);
    }

    private static float lineHeight(Paint paint) {
        return paint.descent() - paint.ascent();
    }

    private float textWidth(int width) {
        if (!compact)
            return Math.max(0f, width - padH * 2f);
        float textX = padH + haloRadius * 2f + Ui.dp(9f);
        return Math.max(0f, width - padH - chevronSize - chevronGap - textX);
    }

    private void recompute(int width) {
        float maxWidth = textWidth(width);
        if (maxWidth <= 0f) {
            drawnEyebrow = eyebrow;
            drawnTitle = title;
            drawnAction = action;
            subtitleLines.clear();
            if (!subtitle.trim().isEmpty())
                subtitleLines.add(subtitle);
        } else {
            drawnEyebrow = Ui.ellipsize(eyebrow, eyebrowPaint, maxWidth,
                    TextUtils.TruncateAt.END);
            drawnTitle = Ui.ellipsize(title, titlePaint, maxWidth, TextUtils.TruncateAt.END);
            drawnAction = Ui.ellipsize(action, actionPaint, maxWidth, TextUtils.TruncateAt.END);
            wrapSubtitle(maxWidth);
        }

        float subtitleBlock = subtitleLines.isEmpty() ? 0f
                : subtitleLines.size() * lineHeight(subtitlePaint)
                + (subtitleLines.size() - 1) * subtitleLineGap;
        textHeight = lineHeight(eyebrowPaint) + eyebrowGap
                + lineHeight(titlePaint) + titleGap
                + subtitleBlock + actionGap + lineHeight(actionPaint);
        if (compact) {
            desiredHeight = topPad + bottomPad + Math.max(haloRadius * 2f, textHeight);
        } else {
            desiredHeight = topPad + haloRadius * 2f + Ui.dp(10f) + textHeight + bottomPad;
        }
    }

    private void wrapSubtitle(float maxWidth) {
        subtitleLines.clear();
        if (subtitle.trim().isEmpty())
            return;
        String[] words = subtitle.trim().split("\\s+");
        StringBuilder line = new StringBuilder();
        int index = 0;
        while (index < words.length) {
            if (subtitleLines.size() == MAX_SUBTITLE_LINES - 1) {
                StringBuilder rest = new StringBuilder(line);
                while (index < words.length) {
                    if (rest.length() > 0)
                        rest.append(' ');
                    rest.append(words[index++]);
                }
                subtitleLines.add(Ui.ellipsize(rest.toString(), subtitlePaint, maxWidth,
                        TextUtils.TruncateAt.END));
                line.setLength(0);
                break;
            }
            String word = words[index];
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (subtitlePaint.measureText(candidate) <= maxWidth) {
                line.append(line.length() == 0 ? word : " " + word);
                index++;
            } else if (line.length() > 0) {
                subtitleLines.add(line.toString());
                line.setLength(0);
            } else {
                subtitleLines.add(Ui.ellipsize(word, subtitlePaint, maxWidth,
                        TextUtils.TruncateAt.END));
                index++;
            }
        }
        if (line.length() > 0 && subtitleLines.size() < MAX_SUBTITLE_LINES)
            subtitleLines.add(line.toString());
    }

    private void drawAvatar(Canvas canvas, float cx, float cy) {
        canvas.drawCircle(cx, cy, haloRadius, haloPaint);
        canvas.drawCircle(cx, cy, ringRadius, ringPaint);
        if (avatar == null) {
            canvas.drawCircle(cx, cy, avatarRadius, fallbackPaint);
            return;
        }
        canvas.save();
        canvas.translate(cx, cy);
        canvas.drawCircle(0f, 0f, avatarRadius, imagePaint);
        canvas.restore();
    }

    private void drawCenteredText(Canvas canvas, String text, float cx, float top,
                                  Paint paint, float spacingEm) {
        float width = Ui.measureSpaced(paint, text, spacingEm);
        Ui.drawSpaced(canvas, text, cx - width * 0.5f, top - paint.ascent(), paint, spacingEm);
    }

    private void drawSubtitleLines(Canvas canvas, float x, float top, boolean centered,
                                   float centerX) {
        float y = top;
        for (String line : subtitleLines) {
            if (centered) {
                drawCenteredText(canvas, line, centerX, y, subtitlePaint, 0f);
            } else {
                Ui.drawSpaced(canvas, line, x, y - subtitlePaint.ascent(), subtitlePaint, 0f);
            }
            y += lineHeight(subtitlePaint) + subtitleLineGap;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        if (compact)
            drawCompact(canvas, w);
        else
            drawHero(canvas, w);
        drawState(canvas, cornerRadiusDp, cornerRadiusDp - 1f);
    }

    private void drawHero(Canvas canvas, float width) {
        float cx = width * 0.5f;
        float avatarCy = topPad + haloRadius;
        drawAvatar(canvas, cx, avatarCy);

        float top = avatarCy + haloRadius + Ui.dp(10f);
        drawCenteredText(canvas, drawnEyebrow, cx, top, eyebrowPaint, 0.12f);
        top += lineHeight(eyebrowPaint) + eyebrowGap;
        drawCenteredText(canvas, drawnTitle, cx, top, titlePaint, 0f);
        top += lineHeight(titlePaint) + titleGap;
        drawSubtitleLines(canvas, 0f, top, true, cx);
        top += subtitleLines.size() * lineHeight(subtitlePaint)
                + Math.max(0, subtitleLines.size() - 1) * subtitleLineGap;
        top += actionGap;

        float actionWidth = Ui.measureSpaced(actionPaint, drawnAction, 0.02f);
        float total = actionWidth + chevronGap + chevronSize;
        float x = cx - total * 0.5f;
        Ui.drawSpaced(canvas, drawnAction, x, top - actionPaint.ascent(), actionPaint, 0.02f);
        Icons.draw(canvas, Icons.Icon.CHEVRON, x + actionWidth + chevronGap + chevronSize * 0.5f,
                top + lineHeight(actionPaint) * 0.5f, chevronSize, accent, 1.8f);
    }

    private void drawCompact(Canvas canvas, float width) {
        float contentHeight = getHeight() - topPad - bottomPad;
        float centerY = topPad + contentHeight * 0.5f;
        float avatarCx = padH + haloRadius;
        drawAvatar(canvas, avatarCx, centerY);

        float x = padH + haloRadius * 2f + Ui.dp(9f);
        float top = centerY - textHeight * 0.5f;
        Ui.drawSpaced(canvas, drawnEyebrow, x, top - eyebrowPaint.ascent(), eyebrowPaint, 0.10f);
        top += lineHeight(eyebrowPaint) + eyebrowGap;
        Ui.drawSpaced(canvas, drawnTitle, x, top - titlePaint.ascent(), titlePaint, 0f);
        top += lineHeight(titlePaint) + titleGap;
        drawSubtitleLines(canvas, x, top, false, 0f);
        top += subtitleLines.size() * lineHeight(subtitlePaint)
                + Math.max(0, subtitleLines.size() - 1) * subtitleLineGap;
        top += actionGap;
        Ui.drawSpaced(canvas, drawnAction, x, top - actionPaint.ascent(), actionPaint, 0.02f);
        Icons.draw(canvas, Icons.Icon.CHEVRON, width - padH - chevronSize * 0.5f, centerY,
                chevronSize, accent, 1.8f);
    }
}
