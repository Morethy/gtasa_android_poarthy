package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Choreographer;
import android.view.View;

import java.util.Random;

/**
 * Moving snow layer. The view owns no children and draws only the flakes on a
 * transparent canvas. All motion comes from three preallocated float arrays.
 */
public final class SnowfallView extends View {
    private static final int MAX_FLAKES = 220;

    private final float[] baseX = new float[MAX_FLAKES];
    private final float[] baseY = new float[MAX_FLAKES];
    private final float[] radiusNorm = new float[MAX_FLAKES];
    private final float[] speedNorm = new float[MAX_FLAKES];
    private final float[] driftAmp = new float[MAX_FLAKES];
    private final float[] omega = new float[MAX_FLAKES];
    private final float[] phase = new float[MAX_FLAKES];
    private final int[] alpha = new int[MAX_FLAKES];

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random(0x5A17C0DEL);
    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!running)
                return;
            if (lastFrameNanos != 0L) {
                double dt = (frameTimeNanos - lastFrameNanos) * 1e-9;
                if (dt > 0.1)
                    dt = 0.1;
                if (dt > 0.0)
                    elapsed += dt;
            }
            lastFrameNanos = frameTimeNanos;
            postInvalidateOnAnimation();
            choreographer.postFrameCallback(this);
        }
    };

    private Choreographer choreographer;
    private boolean attached;
    private boolean windowVisible = true;
    private boolean resumed = true;
    private boolean running;
    private int count;
    private double elapsed;
    private long lastFrameNanos;

    public SnowfallView(Context context) {
        super(context);
        Ui.init(context);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.SNOW);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);
        setClickable(false);
        setWillNotDraw(false);
    }

    public void pause() {
        resumed = false;
        updateRunning();
    }

    public void resume() {
        resumed = true;
        updateRunning();
    }

    private void configure(int width, int height) {
        if (width <= 0 || height <= 0) {
            count = 0;
            return;
        }
        float area = (float) width * (float) height;
        int desired = Math.round(area / 1000000f * 42f);
        count = Math.max(24, Math.min(MAX_FLAKES, desired));
        random.setSeed(0x5A17C0DEL ^ ((long) width << 32) ^ height);
        for (int i = 0; i < count; i++) {
            baseX[i] = random.nextFloat();
            baseY[i] = random.nextFloat();
            float pick = random.nextFloat();
            float diameter;
            float speed;
            int a;
            if (pick < 0.45f) {
                diameter = 0.0032f + random.nextFloat() * 0.0023f;
                speed = 0.018f + random.nextFloat() * 0.0045f;
                a = Math.round(255f * (0.22f + random.nextFloat() * 0.14f));
            } else if (pick < 0.78f) {
                diameter = 0.0055f + random.nextFloat() * 0.0030f;
                speed = 0.026f + random.nextFloat() * 0.007f;
                a = Math.round(255f * (0.35f + random.nextFloat() * 0.13f));
            } else {
                diameter = 0.0090f + random.nextFloat() * 0.0035f;
                speed = 0.037f + random.nextFloat() * 0.008f;
                a = Math.round(255f * (0.50f + random.nextFloat() * 0.19f));
            }
            radiusNorm[i] = diameter * 0.5f;
            speedNorm[i] = speed;
            alpha[i] = Math.max(0, Math.min(255, a));
            driftAmp[i] = 0.0007f + random.nextFloat() * 0.0021f;
            omega[i] = (float) (Math.PI * 2.0 / (3.0 + random.nextFloat() * 0.4));
            phase[i] = random.nextFloat() * (float) (Math.PI * 2.0);
        }
        elapsed = 0.0;
        lastFrameNanos = 0L;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w != oldw || h != oldh) {
            configure(w, h);
            updateRunning();
            invalidate();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        choreographer = Choreographer.getInstance();
        updateRunning();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        updateRunning();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        windowVisible = visibility == VISIBLE;
        updateRunning();
    }

    private void updateRunning() {
        boolean want = attached && windowVisible && resumed && Ui.animationsEnabled(getContext());
        if (want) {
            if (!running) {
                running = true;
                lastFrameNanos = 0L;
                if (choreographer == null)
                    choreographer = Choreographer.getInstance();
                choreographer.postFrameCallback(frameCallback);
            }
        } else {
            if (running) {
                running = false;
                if (choreographer != null)
                    choreographer.removeFrameCallback(frameCallback);
                lastFrameNanos = 0L;
            }
            if (getWidth() > 0 && getHeight() > 0)
                invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int n = count;
        int w = getWidth();
        int h = getHeight();
        if (n <= 0 || w <= 0 || h <= 0)
            return;
        float t = (float) elapsed;
        float margin = h * 0.015f;
        float span = h + margin * 2f;
        float wf = w;
        for (int i = 0; i < n; i++) {
            float yProgress = (baseY[i] + speedNorm[i] * t) % 1f;
            float cy = margin + yProgress * span;
            float cx = baseX[i] * wf
                    + driftAmp[i] * wf * (float) Math.sin(omega[i] * t + phase[i]);
            float r = radiusNorm[i] * h;
            paint.setAlpha(alpha[i]);
            canvas.drawCircle(cx, cy, r, paint);
        }
    }
}
