package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.RectF;
import android.view.View;

/**
 * Vector night scene for the launcher. Each state is recorded once into a
 * Picture and then replayed without rebuilding paths.
 */
public final class LauncherSceneView extends View {
    public static final int STATE_READY = 0;
    public static final int STATE_SEARCHING = 1;
    public static final int STATE_NOT_FOUND = 2;

    private static final String[] TITLES = {
            "Ready to play", "Searching this phone", "Game files not found"
    };
    private static final float GROUND_TOP = 0.786f;
    private static final float GROUND_BOTTOM = 0.832f;
    // Trunk bases sit inside the snow bank, so the snow covers the cut end.
    private static final float PALM_BASE_Y = 0.808f;
    // crown x, crown y, base x, scale
    private static final float[][] PALMS = {
            {0.0933f, 0.676f, 0.0883f, 1.00f},
            {0.1150f, 0.728f, 0.1171f, 0.62f},
            {0.8746f, 0.676f, 0.8796f, 1.00f},
            {0.9175f, 0.715f, 0.9163f, 0.72f}
    };
    // angle in degrees, length multiplier, width multiplier
    private static final float[][] FRONDS = {
            {-94f, 0.64f, 0.55f},
            {-160f, 0.88f, 1.00f},
            {-28f, 0.90f, 1.00f},
            {158f, 1.12f, 1.05f},
            {18f, 1.15f, 1.05f},
            {125f, 0.82f, 0.85f},
            {52f, 0.88f, 0.85f}
    };

    private static final Building[] BUILDINGS;

    static {
        BUILDINGS = new Building[]{
                b(0.036f, 0.064f, 0.704f, 0x262626, 2, 3),
                b(0.060f, 0.098f, 0.652f, 0x2A2A2A, 2, 4),
                b(0.096f, 0.122f, 0.666f, 0x252525, 2, 4),
                b(0.120f, 0.150f, 0.602f, 0x2D2D2D, 3, 5),
                b(0.148f, 0.176f, 0.642f, 0x282828, 2, 4),
                b(0.174f, 0.198f, 0.692f, 0x242424, 2, 3),
                b(0.196f, 0.224f, 0.668f, 0x292929, 3, 4),
                b(0.222f, 0.252f, 0.720f, 0x232323, 2, 3),
                b(0.706f, 0.738f, 0.704f, 0x242424, 2, 3),
                b(0.734f, 0.764f, 0.654f, 0x282828, 2, 4),
                b(0.760f, 0.792f, 0.630f, 0x2D2D2D, 2, 5),
                b(0.788f, 0.816f, 0.674f, 0x262626, 2, 4),
                b(0.812f, 0.846f, 0.612f, 0x2E2E2E, 3, 5),
                b(0.842f, 0.876f, 0.702f, 0x252525, 2, 3),
                b(0.874f, 0.902f, 0.736f, 0x232323, 2, 3),
                b(0.920f, 0.950f, 0.690f, 0x2A2A2A, 2, 4),
                b(0.948f, 0.976f, 0.728f, 0x242424, 2, 3)
        };
    }

    private static Building b(float x1, float x2, float top, int color, int cols, int rows) {
        return new Building(x1, x2, top, color, cols, rows);
    }

    private static final class Building {
        final float x1;
        final float x2;
        final float top;
        final int color;
        final int cols;
        final int rows;

        Building(float x1, float x2, float top, int color, int cols, int rows) {
            this.x1 = x1;
            this.x2 = x2;
            this.top = top;
            this.color = color;
            this.cols = cols;
            this.rows = rows;
        }
    }

    private final Paint fillPaint = Ui.fillPaint(Ui.BG);
    private final Paint linePaint = Ui.strokePaint(1f, Ui.PANEL_TOP_LINE);
    private final Paint titlePaint = Ui.textPaint(44f, Ui.TEXT_PRIMARY, Ui.SANS_REGULAR);
    private final Paint snowPaint = Ui.fillPaint(Ui.SNOW_GROUND);
    private final Paint dimWindowPaint = Ui.fillPaint(0xFF4B4B4B);
    private final Paint litWindowPaint = Ui.fillPaint(0xFFDEDEDE);
    private final Paint hillPaint = Ui.fillPaint(0xFF202020);
    private final Paint buildingPaint = Ui.fillPaint(0xFF2A2A2A);
    private final Paint palmPaint = Ui.fillPaint(0xFFDEDEDE);
    private final Paint antennaPaint = Ui.strokePaint(1.4f, 0xFF555555);
    private final Paint moonPaint = Ui.fillPaint(Ui.SCENE_STAR);
    private final Paint moonCutPaint = Ui.fillPaint(Ui.PANEL);
    private final Paint panelPaint = Ui.fillPaint(Ui.PANEL);

    private final Path panelPath = new Path();
    private final Path panelLine = new Path();
    private final Path snowGround = new Path();
    private final Path hillLeft = new Path();
    private final Path hillRight = new Path();
    private final Path palmLeaf = new Path();
    private final Path trunkPath = new Path();
    private final RectF scratch = new RectF();

    private final Picture[] statePictures = new Picture[3];
    private Picture settingsPicture;
    private int state = STATE_READY;
    private boolean settingsMode;
    private int panelTop = -1;
    private int cachedWidth;
    private int cachedHeight;
    private int cachedPanelTop;

    public LauncherSceneView(Context context) {
        super(context);
        Ui.init(context);
        linePaint.setStrokeWidth(Math.max(Ui.dp(1.2f), 1f));
        setFocusable(false);
        setClickable(false);
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setState(int newState) {
        int clamped = Math.max(STATE_READY, Math.min(STATE_NOT_FOUND, newState));
        if (state == clamped)
            return;
        state = clamped;
        invalidate();
    }

    public void setSettingsMode(boolean value) {
        if (settingsMode == value)
            return;
        settingsMode = value;
        invalidate();
    }

    public void setPanelTop(int px) {
        if (panelTop == px)
            return;
        panelTop = px;
        invalidate();
    }

    public void releaseCache() {
        for (int i = 0; i < statePictures.length; i++)
            statePictures[i] = null;
        settingsPicture = null;
        cachedWidth = 0;
        cachedHeight = 0;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        releaseCache();
    }

    @Override
    protected void onDetachedFromWindow() {
        releaseCache();
        super.onDetachedFromWindow();
    }

    private int resolvedPanelTop(int h) {
        if (panelTop > 0)
            return panelTop;
        return Math.round(h * 0.178f);
    }

    private void ensurePictures(int w, int h) {
        int top = resolvedPanelTop(h);
        if (cachedWidth != w || cachedHeight != h || cachedPanelTop != top) {
            cachedWidth = w;
            cachedHeight = h;
            cachedPanelTop = top;
            for (int i = 0; i < statePictures.length; i++)
                statePictures[i] = null;
            settingsPicture = null;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0)
            return;
        ensurePictures(w, h);
        Picture picture;
        if (settingsMode) {
            if (settingsPicture == null)
                settingsPicture = recordSettings(w, h, cachedPanelTop);
            picture = settingsPicture;
        } else {
            if (statePictures[state] == null)
                statePictures[state] = recordState(w, h, cachedPanelTop, state);
            picture = statePictures[state];
        }
        if (picture != null)
            canvas.drawPicture(picture);
    }

    private void drawBase(Canvas c, int w, int h, int top) {
        float wf = w;
        float hf = h;
        float radius = Math.min(wf * 0.028f, Ui.dp(30f));
        c.drawColor(Ui.BG);
        panelPath.reset();
        panelPath.moveTo(0f, top + radius);
        panelPath.quadTo(0f, top, radius, top);
        panelPath.lineTo(wf - radius, top);
        panelPath.quadTo(wf, top, wf, top + radius);
        panelPath.lineTo(wf, hf);
        panelPath.lineTo(0f, hf);
        panelPath.close();
        panelPaint.setColor(Ui.PANEL);
        c.drawPath(panelPath, panelPaint);

        panelLine.reset();
        panelLine.moveTo(radius, top + linePaint.getStrokeWidth() * 0.5f);
        panelLine.lineTo(wf - radius, top + linePaint.getStrokeWidth() * 0.5f);
        c.drawPath(panelLine, linePaint);
    }

    private Picture capture(Picture picture) {
        picture.endRecording();
        return picture;
    }

    private Picture recordSettings(int w, int h, int top) {
        Picture picture = new Picture();
        Canvas c = picture.beginRecording(w, h);
        drawBase(c, w, h, top);
        return capture(picture);
    }

    private Picture recordState(int w, int h, int top, int sceneState) {
        Picture picture = new Picture();
        Canvas c = picture.beginRecording(w, h);
        drawBase(c, w, h, top);
        drawMoon(c, w, h);
        drawHills(c, w, h);
        drawBuildings(c, w, h, sceneState);
        drawPalms(c, w, h);
        drawSnowGround(c, w, h);
        drawTitle(c, w, h, top, TITLES[sceneState]);
        return capture(picture);
    }

    private void drawMoon(Canvas c, int w, int h) {
        float mx = w * 0.862f;
        float my = h * 0.256f;
        float r = h * 0.037f;
        c.drawCircle(mx, my, r, moonPaint);
        c.drawCircle(mx + r * 0.42f, my - r * 0.18f, r * 0.88f, moonCutPaint);
    }

    private void drawHills(Canvas c, int w, int h) {
        float wf = w;
        float hf = h;
        hillLeft.reset();
        hillLeft.moveTo(0f, hf * 0.790f);
        hillLeft.cubicTo(wf * 0.050f, hf * 0.700f, wf * 0.115f, hf * 0.640f,
                wf * 0.185f, hf * 0.654f);
        hillLeft.cubicTo(wf * 0.250f, hf * 0.667f, wf * 0.300f, hf * 0.730f,
                wf * 0.370f, hf * 0.790f);
        hillLeft.lineTo(wf * 0.370f, hf * 0.840f);
        hillLeft.lineTo(0f, hf * 0.840f);
        hillLeft.close();
        c.drawPath(hillLeft, hillPaint);

        hillRight.reset();
        hillRight.moveTo(wf * 0.640f, hf * 0.800f);
        hillRight.cubicTo(wf * 0.695f, hf * 0.730f, wf * 0.755f, hf * 0.665f,
                wf * 0.830f, hf * 0.638f);
        hillRight.cubicTo(wf * 0.895f, hf * 0.615f, wf * 0.955f, hf * 0.650f,
                wf, hf * 0.690f);
        hillRight.lineTo(wf, hf * 0.840f);
        hillRight.lineTo(wf * 0.640f, hf * 0.840f);
        hillRight.close();
        c.drawPath(hillRight, hillPaint);
    }

    private static int windowHash(int building, int col, int row) {
        int x = building * 73856093 ^ col * 19349663 ^ row * 83492791;
        x ^= (x >>> 13);
        x *= 0x5bd1e995;
        x ^= (x >>> 15);
        return Math.floorMod(x, 100);
    }

    private boolean isLit(int sceneState, int h) {
        if (sceneState == STATE_READY)
            return h < 25;
        if (sceneState == STATE_SEARCHING)
            return h < 14;
        return h < 3;
    }

    private void drawBuildings(Canvas c, int w, int h, int sceneState) {
        float wf = w;
        float hf = h;
        float ground = hf * GROUND_TOP + (GROUND_BOTTOM - GROUND_TOP) * hf * 0.62f;
        float corner = Ui.dp(3f);
        for (int bi = 0; bi < BUILDINGS.length; bi++) {
            Building b = BUILDINGS[bi];
            float left = b.x1 * wf;
            float right = b.x2 * wf;
            float top = b.top * hf;
            scratch.set(left, top, right, ground);
            buildingPaint.setColor(0xFF000000 | b.color);
            c.drawRoundRect(scratch, corner, corner, buildingPaint);

            float bw = right - left;
            float bh = ground - top;
            float winW = bw / (b.cols * 2f + 1f) * 0.78f;
            float winH = Math.min(hf * 0.014f, bh / (b.rows * 2.5f));
            float stepX = (bw - b.cols * winW) / (b.cols + 1f);
            float stepY = (bh - hf * 0.035f - b.rows * winH) / Math.max(1, b.rows);
            if (stepY < winH * 1.20f)
                stepY = winH * 1.20f;
            float startY = top + hf * 0.028f;
            for (int row = 0; row < b.rows; row++) {
                float wy = startY + row * stepY;
                if (wy + winH > ground - hf * 0.018f)
                    break;
                for (int col = 0; col < b.cols; col++) {
                    float wx = left + stepX + col * (winW + stepX);
                    int hash = windowHash(bi, col, row);
                    boolean lit = isLit(sceneState, hash);
                    c.drawRect(wx, wy, wx + winW, wy + winH,
                            lit ? litWindowPaint : dimWindowPaint);
                }
            }
        }
        // Antenna on the tall left tower and the tall right tower.
        float ax1 = (0.120f + 0.150f) * 0.5f * wf;
        float ay1 = 0.602f * hf;
        c.drawLine(ax1, ay1, ax1, ay1 - hf * 0.070f, antennaPaint);
        c.drawLine(ax1 - wf * 0.009f, ay1 - hf * 0.052f, ax1 + wf * 0.009f,
                ay1 - hf * 0.052f, antennaPaint);
        c.drawLine(ax1 - wf * 0.006f, ay1 - hf * 0.036f, ax1 + wf * 0.006f,
                ay1 - hf * 0.036f, antennaPaint);
    }

    private void drawPalms(Canvas c, int w, int h) {
        float wf = w;
        float hf = h;
        float baseY = hf * PALM_BASE_Y;
        for (int i = 0; i < PALMS.length; i++) {
            float[] palm = PALMS[i];
            drawPalm(c, hf, palm[0] * wf, palm[1] * hf, palm[2] * wf, baseY, palm[3]);
        }
    }

    private void drawPalm(Canvas c, float hf, float cx, float cy, float bx, float by,
                          float scale) {
        // Tapered trunk: quadratic spine with a small bow, wider at the snow.
        float dx = cx - bx;
        float dy = cy - by;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len <= 0f)
            return;
        float ax = dx / len;
        float ay = dy / len;
        float nx = -ay;
        float ny = ax;
        float bow = -hf * 0.0018f * scale;
        float qx = (bx + cx) * 0.5f + nx * bow;
        float qy = (by + cy) * 0.5f + ny * bow;
        float baseHalf = hf * 0.0052f * scale;
        float midHalf = hf * 0.0038f * scale;
        float topHalf = hf * 0.0029f * scale;
        trunkPath.reset();
        trunkPath.moveTo(bx + nx * baseHalf, by + ny * baseHalf);
        trunkPath.quadTo(qx + nx * midHalf, qy + ny * midHalf,
                cx + nx * topHalf, cy + ny * topHalf);
        trunkPath.lineTo(cx - nx * topHalf, cy - ny * topHalf);
        trunkPath.quadTo(qx - nx * midHalf, qy - ny * midHalf,
                bx - nx * baseHalf, by - ny * baseHalf);
        trunkPath.close();
        c.drawPath(trunkPath, palmPaint);

        float frondLen = hf * 0.050f * scale;
        float frondWidth = hf * 0.027f * scale;
        for (int i = 0; i < FRONDS.length; i++) {
            float[] frond = FRONDS[i];
            double radians = Math.toRadians(frond[0]);
            float ux = (float) Math.cos(radians);
            float uy = (float) Math.sin(radians);
            // Bulge side of each blade: the upper edge in the reference art.
            float side = ux >= 0f ? 1f : -1f;
            float px = uy * side;
            float py = -ux * side;
            float length = frondLen * frond[1];
            float width = frondWidth * frond[2];
            float tipX = cx + ux * length;
            float tipY = cy + uy * length;
            palmLeaf.reset();
            palmLeaf.moveTo(cx, cy);
            palmLeaf.cubicTo(
                    cx + ux * 0.20f * length + px * 0.55f * width,
                    cy + uy * 0.20f * length + py * 0.55f * width,
                    cx + ux * 0.65f * length + px * 0.95f * width,
                    cy + uy * 0.65f * length + py * 0.95f * width,
                    tipX, tipY);
            palmLeaf.cubicTo(
                    cx + ux * 0.72f * length + px * 0.25f * width,
                    cy + uy * 0.72f * length + py * 0.25f * width,
                    cx + ux * 0.35f * length + px * 0.05f * width,
                    cy + uy * 0.35f * length + py * 0.05f * width,
                    cx, cy);
            palmLeaf.close();
            c.drawPath(palmLeaf, palmPaint);
        }
        c.drawCircle(cx, cy, hf * 0.0045f * scale, palmPaint);
    }

    private void drawSnowGround(Canvas c, int w, int h) {
        float wf = w;
        float hf = h;
        snowGround.reset();
        // Wavy snow bank: rounded ends curl down, the top edge rises and dips.
        snowGround.moveTo(wf * 0.0435f, hf * 0.835f);
        snowGround.cubicTo(wf * 0.046f, hf * 0.818f,
                wf * 0.068f, hf * 0.796f,
                wf * 0.105f, hf * 0.791f);
        snowGround.cubicTo(wf * 0.160f, hf * 0.790f,
                wf * 0.210f, hf * 0.795f,
                wf * 0.2625f, hf * 0.799f);
        snowGround.cubicTo(wf * 0.310f, hf * 0.798f,
                wf * 0.350f, hf * 0.789f,
                wf * 0.390f, hf * 0.789f);
        snowGround.cubicTo(wf * 0.450f, hf * 0.792f,
                wf * 0.500f, hf * 0.797f,
                wf * 0.560f, hf * 0.796f);
        snowGround.cubicTo(wf * 0.620f, hf * 0.792f,
                wf * 0.660f, hf * 0.791f,
                wf * 0.710f, hf * 0.792f);
        snowGround.cubicTo(wf * 0.770f, hf * 0.794f,
                wf * 0.800f, hf * 0.788f,
                wf * 0.840f, hf * 0.788f);
        snowGround.cubicTo(wf * 0.880f, hf * 0.790f,
                wf * 0.905f, hf * 0.794f,
                wf * 0.925f, hf * 0.800f);
        snowGround.cubicTo(wf * 0.942f, hf * 0.810f,
                wf * 0.952f, hf * 0.824f,
                wf * 0.953f, hf * 0.837f);
        snowGround.cubicTo(wf * 0.951f, hf * 0.827f,
                wf * 0.945f, hf * 0.819f,
                wf * 0.925f, hf * 0.817f);
        snowGround.cubicTo(wf * 0.890f, hf * 0.817f,
                wf * 0.860f, hf * 0.815f,
                wf * 0.8375f, hf * 0.8148f);
        snowGround.cubicTo(wf * 0.790f, hf * 0.815f,
                wf * 0.750f, hf * 0.813f,
                wf * 0.710f, hf * 0.813f);
        snowGround.cubicTo(wf * 0.660f, hf * 0.816f,
                wf * 0.630f, hf * 0.817f,
                wf * 0.6125f, hf * 0.8175f);
        snowGround.cubicTo(wf * 0.550f, hf * 0.816f,
                wf * 0.500f, hf * 0.815f,
                wf * 0.4625f, hf * 0.814f);
        snowGround.cubicTo(wf * 0.430f, hf * 0.816f,
                wf * 0.410f, hf * 0.817f,
                wf * 0.3875f, hf * 0.817f);
        snowGround.cubicTo(wf * 0.350f, hf * 0.816f,
                wf * 0.300f, hf * 0.8145f,
                wf * 0.2625f, hf * 0.815f);
        snowGround.cubicTo(wf * 0.210f, hf * 0.816f,
                wf * 0.150f, hf * 0.816f,
                wf * 0.100f, hf * 0.816f);
        snowGround.cubicTo(wf * 0.075f, hf * 0.818f,
                wf * 0.058f, hf * 0.825f,
                wf * 0.050f, hf * 0.837f);
        snowGround.cubicTo(wf * 0.046f, hf * 0.840f,
                wf * 0.045f, hf * 0.838f,
                wf * 0.0435f, hf * 0.835f);
        snowGround.close();
        c.drawPath(snowGround, snowPaint);
    }

    private void drawTitle(Canvas c, int w, int h, int top, String title) {
        float size = h * 0.118f;
        float maxWidth = w * 0.82f;
        titlePaint.setTypeface(Ui.SANS_REGULAR);
        titlePaint.setColor(Ui.TEXT_PRIMARY);
        titlePaint.setTextAlign(Paint.Align.CENTER);
        titlePaint.setTextSize(size);
        while (titlePaint.measureText(title) > maxWidth && size > h * 0.06f) {
            size *= 0.96f;
            titlePaint.setTextSize(size);
        }
        float centerY = top + h * 0.115f;
        float baseline = Ui.baselineForCenter(centerY, titlePaint);
        c.drawText(title, w * 0.5f, baseline, titlePaint);
    }
}
