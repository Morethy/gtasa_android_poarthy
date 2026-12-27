package mu.alma.gtasa.port.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

/** Full-bleed vertical gradient used by every launcher screen. */
public final class LauncherBackgroundView extends View {
    private final Paint gradientPaint = new Paint();
    private Shader gradient;

    public LauncherBackgroundView(Context context) {
        super(context);
        setWillNotDraw(false);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        gradientPaint.setStyle(Paint.Style.FILL);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0)
            return;
        gradient = new LinearGradient(0f, 0f, 0f, h, Ui.BG_TOP, Ui.BG_BOTTOM,
                Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0)
            return;
        if (gradient != null) {
            gradientPaint.setShader(gradient);
            canvas.drawRect(0f, 0f, w, h, gradientPaint);
        } else {
            canvas.drawColor(Ui.BG_TOP);
        }
    }
}
