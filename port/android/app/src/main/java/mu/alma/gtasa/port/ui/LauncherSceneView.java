package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.RectF;
import android.view.View;

import java.util.Random;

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

    private static final float[] STAR_X;
    private static final float[] STAR_Y;
    private static final float[] STAR_D;
    private static final float[] STAR_A;
    private static final Building[] BUILDINGS;

    static {
        float[] fixed = {
                0.3073f, 0.0435f, 8f, 0.36f, 0.5024f, 0.0553f, 6f, 0.30f,
                0.1649f, 0.0664f, 6f, 0.30f, 0.6622f, 0.0718f, 8f, 0.36f,
                0.3875f, 0.0880f, 5f, 0.25f, 0.2349f, 0.1022f, 14f, 0.42f,
                0.5954f, 0.1000f, 9f, 0.38f, 0.3971f, 0.0991f, 4f, 0.22f,
                0.3541f, 0.1084f, 9f, 0.36f, 0.7371f, 0.1157f, 4f, 0.22f,
                0.6729f, 0.1176f, 4f, 0.22f, 0.2879f, 0.1509f, 4f, 0.22f,
                0.6021f, 0.1556f, 5f, 0.25f, 0.4487f, 0.1598f, 8f, 0.34f,
                0.6112f, 0.1765f, 8f, 0.34f, 0.5367f, 0.1939f, 6f, 0.28f,
                0.1938f, 0.2102f, 4f, 0.22f, 0.0262f, 0.2185f, 5f, 0.25f,
                0.6915f, 0.2201f, 6f, 0.28f, 0.4612f, 0.2315f, 5f, 0.25f,
                0.0746f, 0.2380f, 4f, 0.22f, 0.9272f, 0.2773f, 8f, 0.36f,
                0.1267f, 0.2917f, 13f, 0.42f, 0.1473f, 0.3000f, 7f, 0.32f,
                0.1663f, 0.3148f, 5f, 0.25f, 0.0163f, 0.3269f, 12f, 0.40f,
                0.2117f, 0.3343f, 9f, 0.36f, 0.0942f, 0.3398f, 5f, 0.25f,
                0.8267f, 0.3694f, 5f, 0.25f, 0.7614f, 0.4102f, 8f, 0.34f,
                0.3271f, 0.4157f, 4f, 0.22f, 0.7772f, 0.4372f, 13f, 0.42f,
                0.1106f, 0.4484f, 10f, 0.38f, 0.9062f, 0.4481f, 9f, 0.36f,
                0.7469f, 0.4843f, 8f, 0.34f, 0.6554f, 0.5056f, 9f, 0.36f,
                0.9879f, 0.5102f, 4f, 0.22f, 0.6726f, 0.5293f, 6f, 0.28f,
                0.8017f, 0.5583f, 5f, 0.25f, 0.2882f, 0.5627f, 6f, 0.28f,
                0.9377f, 0.5630f, 6f, 0.28f, 0.0430f, 0.3880f, 9f, 0.36f,
                0.9530f, 0.3420f, 11f, 0.40f, 0.7000f, 0.3480f, 7f, 0.32f,
                0.2380f, 0.3850f, 10f, 0.38f, 0.8380f, 0.5120f, 7f, 0.32f,
                0.1840f, 0.4780f, 8f, 0.34f, 0.4020f, 0.2800f, 7f, 0.32f,
                0.5850f, 0.2650f, 10f, 0.38f, 0.4980f, 0.3210f, 5f, 0.25f,
                0.0800f, 0.1350f, 10f, 0.38f, 0.9050f, 0.0900f, 7f, 0.32f,
                0.7050f, 0.0600f, 5f, 0.25f, 0.2600f, 0.1900f, 8f, 0.34f,
                0.8100f, 0.2200f, 5f, 0.25f, 0.3600f, 0.2380f, 4f, 0.22f,
                0.4500f, 0.0700f, 10f, 0.38f, 0.5450f, 0.1250f, 4f, 0.22f,
                0.0300f, 0.5580f, 6f, 0.28f, 0.9820f, 0.4300f, 8f, 0.34f
        };
        int fixedCount = fixed.length / 4;
        int extraCount = 42;
        STAR_X = new float[fixedCount + extraCount];
        STAR_Y = new float[fixedCount + extraCount];
        STAR_D = new float[fixedCount + extraCount];
        STAR_A = new float[fixedCount + extraCount];
        for (int i = 0; i < fixedCount; i++) {
            STAR_X[i] = fixed[i * 4];
            STAR_Y[i] = fixed[i * 4 + 1];
            STAR_D[i] = fixed[i * 4 + 2];
            STAR_A[i] = fixed[i * 4 + 3];
        }
        Random random = new Random(0x5A17C0DEL);
        for (int i = fixedCount; i < STAR_X.length; i++) {
            STAR_X[i] = random.nextFloat();
            STAR_Y[i] = 0.012f + random.nextFloat() * 0.60f;
            STAR_D[i] = 3.5f + random.nextFloat() * 6.5f;
            STAR_A[i] = 0.20f + random.nextFloat() * 0.28f;
        }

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
    private final Paint starPaint = Ui.fillPaint(Ui.SCENE_STAR);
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

        drawStars(c, w, h);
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

    private void drawStars(Canvas c, int w, int h) {
        float wf = w;
        float hf = h;
        float unit = Math.min(wf, hf) / 1080f;
        for (int i = 0; i < STAR_X.length; i++) {
            float x = STAR_X[i] * wf;
            float y = STAR_Y[i] * hf;
            float r = Math.max(0.8f, STAR_D[i] * unit * 0.5f);
            if (x < r || x > wf - r)
                continue;
            // The upper area above the panel and the panel body both show stars.
            starPaint.setColor(Ui.withAlpha(Ui.SCENE_STAR, STAR_A[i]));
            c.drawCircle(x, y, r, starPaint);
        }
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
        float ground = hf * 0.817f;
        drawPalm(c, wf * 0.085f, ground, hf * 0.170f, wf * 0.010f);
        drawPalm(c, wf * 0.118f, ground, hf * 0.100f, -wf * 0.004f);
        drawPalm(c, wf * 0.858f, ground, hf * 0.160f, -wf * 0.010f);
        drawPalm(c, wf * 0.922f, ground, hf * 0.092f, wf * 0.003f);
    }

    private void drawPalm(Canvas c, float cx, float baseY, float height, float lean) {
        float bw = height * 0.034f;
        float tw = height * 0.016f;
        float crownX = cx + lean;
        float crownY = baseY - height * 0.91f;
        Path trunk = trunkPath;
        // Trunk is built in a separate path so the leaf path can be reused per frond.
        trunkPath.reset();
        trunkPath.moveTo(cx - bw, baseY);
        trunkPath.quadTo(cx + lean * 0.20f - bw * 0.65f, baseY - height * 0.55f,
                crownX - tw, crownY);
        trunkPath.lineTo(crownX + tw, crownY);
        trunkPath.quadTo(cx + lean * 0.20f + bw * 0.65f, baseY - height * 0.55f,
                cx + bw, baseY);
        trunkPath.close();
        c.drawPath(trunkPath, palmPaint);

        float len = height * 0.34f;
        float[] angles = {-158f, -126f, -94f, -62f, -28f, 4f};
        for (int i = 0; i < angles.length; i++) {
            trunk.reset();
            trunk.moveTo(crownX, crownY);
            trunk.quadTo(crownX + len * 0.36f, crownY - len * 0.30f,
                    crownX + len, crownY + len * 0.10f);
            trunk.quadTo(crownX + len * 0.50f, crownY + len * 0.02f,
                    crownX, crownY);
            trunk.close();
            c.save();
            c.rotate(angles[i], crownX, crownY);
            c.drawPath(trunk, palmPaint);
            c.restore();
        }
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
