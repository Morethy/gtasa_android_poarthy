package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.RectF;
import android.graphics.Shader;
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
    private static final float BUILDING_BOTTOM = 0.860f;
    // Scene art fades into the panel behind the snow line.
    private static final float FADE_START = 0.749f;
    private static final float FADE_END = 0.824f;
    private static final float WINDOW_WIDTH = 0.0029f;
    private static final float WINDOW_HEIGHT = 0.0083f;
    private static final float ANTENNA_X = 0.1308f;
    private static final float ANTENNA_TOP = 0.5985f;
    private static final float ANTENNA_BASE = 0.6470f;
    // One continuous hill silhouette from the left edge to the right edge.
    // Each pair is a point as a fraction of the view width and height.
    private static final float[][] HILL_POINTS = {
            {0.000f, 0.7280f}, {0.021f, 0.7120f}, {0.042f, 0.6930f}, {0.063f, 0.6730f},
            {0.104f, 0.6460f}, {0.125f, 0.6435f}, {0.167f, 0.6630f}, {0.208f, 0.7070f},
            {0.250f, 0.7390f}, {0.292f, 0.7510f}, {0.333f, 0.7570f}, {0.375f, 0.7600f},
            {0.417f, 0.7630f}, {0.458f, 0.7660f}, {0.500f, 0.7720f}, {0.542f, 0.7760f},
            {0.604f, 0.7660f}, {0.646f, 0.7500f}, {0.688f, 0.7280f}, {0.729f, 0.7030f},
            {0.792f, 0.6520f}, {0.833f, 0.6400f}, {0.854f, 0.6390f}, {0.875f, 0.6470f},
            {0.917f, 0.6690f}, {0.938f, 0.6800f}, {0.958f, 0.6850f}, {0.979f, 0.6870f},
            {1.000f, 0.6890f}
    };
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
                b(0.0425f, 0.0696f, 0.7389f, 0x313131,
                        0.0490f, 0.7569f, 0.0565f, 0.7569f, 0.0640f, 0.7569f,
                        0.0567f, 0.7796f),
                b(0.0721f, 0.0917f, 0.6843f, 0x2B2B2B,
                        0.0790f, 0.6958f, 0.0865f, 0.7403f, 0.0790f, 0.7625f,
                        0.0790f, 0.7852f),
                b(0.0988f, 0.1308f, 0.7102f, 0x313131,
                        0.1127f, 0.7514f, 0.1202f, 0.7514f, 0.1054f, 0.7741f),
                b(0.1350f, 0.1533f, 0.6333f, 0x2B2B2B,
                        0.1415f, 0.6514f, 0.1490f, 0.6958f, 0.1415f, 0.7852f),
                b(0.1575f, 0.1896f, 0.6944f, 0x313131,
                        0.1715f, 0.7125f, 0.1790f, 0.7125f, 0.1640f, 0.7347f,
                        0.1715f, 0.7347f, 0.1640f, 0.7569f, 0.1717f, 0.7796f),
                b(0.1913f, 0.2158f, 0.7389f, 0x2B2B2B,
                        0.2052f, 0.7569f, 0.1979f, 0.7796f, 0.2054f, 0.7792f),
                b(0.2200f, 0.2396f, 0.7611f, 0x292929),
                b(0.6946f, 0.7221f, 0.7667f, 0x2B2B2B,
                        0.7092f, 0.7852f),
                b(0.7262f, 0.7483f, 0.7278f, 0x2B2B2B,
                        0.7404f, 0.7670f),
                b(0.7525f, 0.7821f, 0.6611f, 0x313131,
                        0.7590f, 0.6792f, 0.7665f, 0.6792f, 0.7665f, 0.7014f,
                        0.7590f, 0.7236f, 0.7590f, 0.7458f, 0.7665f, 0.7458f,
                        0.7740f, 0.7458f, 0.7592f, 0.7688f),
                b(0.7863f, 0.8058f, 0.7000f, 0x2B2B2B,
                        0.8002f, 0.7403f),
                b(0.8100f, 0.8371f, 0.6111f, 0x313131,
                        0.8240f, 0.6292f, 0.8315f, 0.6292f, 0.8165f, 0.6514f,
                        0.8165f, 0.6958f, 0.8240f, 0.6958f, 0.8165f, 0.7403f,
                        0.8240f, 0.7625f),
                b(0.8413f, 0.8762f, 0.6870f, 0x2B2B2B,
                        0.8627f, 0.7069f, 0.8552f, 0.7292f, 0.8552f, 0.7514f),
                b(0.8796f, 0.8996f, 0.6491f, 0x313131,
                        0.8865f, 0.7569f, 0.8940f, 0.7569f),
                b(0.9038f, 0.9358f, 0.7222f, 0x2B2B2B,
                        0.9102f, 0.7625f, 0.9196f, 0.7607f),
                b(0.9400f, 0.9646f, 0.7500f, 0x313131)
        };
    }

    private static Building b(float x1, float x2, float top, int color, float... windows) {
        return new Building(x1, x2, top, color, windows);
    }

    private static final class Building {
        final float x1;
        final float x2;
        final float top;
        final int color;
        // Window centers as cx, cy pairs, as fractions of width and height.
        final float[] windows;

        Building(float x1, float x2, float top, int color, float[] windows) {
            this.x1 = x1;
            this.x2 = x2;
            this.top = top;
            this.color = color;
            this.windows = windows;
        }
    }

    private final Paint fillPaint = Ui.fillPaint(Ui.BG);
    private final Paint linePaint = Ui.strokePaint(1f, Ui.PANEL_TOP_LINE);
    private final Paint titlePaint = Ui.textPaint(44f, Ui.TEXT_PRIMARY, Ui.DISPLAY);
    private final Paint snowPaint = Ui.fillPaint(Ui.SNOW_GROUND);
    private final Paint dimWindowPaint = Ui.fillPaint(0xFF4B4B4B);
    private final Paint litWindowPaint = Ui.fillPaint(0xFFE5E5E5);
    private final Paint hillPaint = Ui.fillPaint(0xFF222222);
    private final Paint buildingPaint = Ui.fillPaint(0xFF2A2A2A);
    private final Paint palmPaint = Ui.fillPaint(0xFFDEDEDE);
    private final Paint antennaPaint = Ui.strokePaint(1.4f, 0xFF3A3A3A);
    private final Paint fadePaint = new Paint();
    private final Paint moonPaint = Ui.fillPaint(Ui.SCENE_STAR);
    private final Paint moonCutPaint = Ui.fillPaint(Ui.PANEL);
    private final Paint panelPaint = Ui.fillPaint(Ui.PANEL);

    private final Path panelPath = new Path();
    private final Path panelLine = new Path();
    private final Path snowGround = new Path();
    private final Path hillPath = new Path();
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
        drawFade(c, w, h);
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
        int last = HILL_POINTS.length - 1;
        hillPath.reset();
        hillPath.moveTo(HILL_POINTS[0][0] * wf, HILL_POINTS[0][1] * hf);
        for (int i = 0; i < last; i++) {
            float[] p0 = HILL_POINTS[Math.max(i - 1, 0)];
            float[] p1 = HILL_POINTS[i];
            float[] p2 = HILL_POINTS[i + 1];
            float[] p3 = HILL_POINTS[Math.min(i + 2, last)];
            hillPath.cubicTo(
                    (p1[0] + (p2[0] - p0[0]) / 6f) * wf,
                    (p1[1] + (p2[1] - p0[1]) / 6f) * hf,
                    (p2[0] - (p3[0] - p1[0]) / 6f) * wf,
                    (p2[1] - (p3[1] - p1[1]) / 6f) * hf,
                    p2[0] * wf, p2[1] * hf);
        }
        hillPath.lineTo(wf, hf * BUILDING_BOTTOM);
        hillPath.lineTo(0f, hf * BUILDING_BOTTOM);
        hillPath.close();
        c.drawPath(hillPath, hillPaint);
    }

    private void drawFade(Canvas c, int w, int h) {
        float wf = w;
        float hf = h;
        float start = hf * FADE_START;
        float end = hf * FADE_END;
        fadePaint.setShader(new LinearGradient(0f, start, 0f, end,
                Ui.PANEL & 0x00FFFFFF, Ui.PANEL, Shader.TileMode.CLAMP));
        c.drawRect(0f, start, wf, hf, fadePaint);
    }

    private static int windowHash(int building, int window) {
        int x = building * 73856093 ^ window * 19349663;
        x ^= (x >>> 13);
        x *= 0x5bd1e995;
        x ^= (x >>> 15);
        return Math.floorMod(x, 100);
    }

    private boolean isLit(int sceneState, int hash) {
        if (sceneState == STATE_READY)
            return true;
        if (sceneState == STATE_SEARCHING)
            return hash < 55;
        return hash < 15;
    }

    private void drawBuildings(Canvas c, int w, int h, int sceneState) {
        float wf = w;
        float hf = h;
        float bottom = hf * BUILDING_BOTTOM;
        float corner = Ui.dp(3f);

        // Short, faint antenna beside the tall left tower.
        float antennaX = ANTENNA_X * wf;
        c.drawLine(antennaX, ANTENNA_BASE * hf, antennaX, ANTENNA_TOP * hf, antennaPaint);
        c.drawLine(antennaX - wf * 0.0049f, 0.6173f * hf,
                antennaX + wf * 0.0049f, 0.6173f * hf, antennaPaint);
        c.drawLine(antennaX - wf * 0.0038f, 0.6312f * hf,
                antennaX + wf * 0.0038f, 0.6312f * hf, antennaPaint);

        float winW = wf * WINDOW_WIDTH;
        float winH = hf * WINDOW_HEIGHT;
        float winCorner = Math.min(Ui.dp(1f), winH * 0.35f);
        for (int bi = 0; bi < BUILDINGS.length; bi++) {
            Building b = BUILDINGS[bi];
            float left = b.x1 * wf;
            float right = b.x2 * wf;
            float top = b.top * hf;
            scratch.set(left, top, right, bottom);
            buildingPaint.setColor(0xFF000000 | b.color);
            c.drawRoundRect(scratch, corner, corner, buildingPaint);

            for (int wi = 0; wi < b.windows.length / 2; wi++) {
                float cx = b.windows[wi * 2] * wf;
                float cy = b.windows[wi * 2 + 1] * hf;
                scratch.set(cx - winW * 0.5f, cy - winH * 0.5f,
                        cx + winW * 0.5f, cy + winH * 0.5f);
                boolean lit = isLit(sceneState, windowHash(bi, wi));
                c.drawRoundRect(scratch, winCorner, winCorner,
                        lit ? litWindowPaint : dimWindowPaint);
            }
        }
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
        titlePaint.setTypeface(Ui.DISPLAY);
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
