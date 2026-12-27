package mu.alma.gtasa.port;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

import mu.alma.gtasa.port.ui.Ui;

/**
 * The layout editor canvas: black game area, the buttons of the chosen preview
 * situation, and direct finger move and resize with no grid and no snapping.
 */
final class TouchLayoutEditorView extends View {

    interface Listener {
        void onEditorChanged();
    }

    private static final int MODE_NONE = 0, MODE_MOVE = 1, MODE_RESIZE = 2;

    private final Paint selectPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF scratch = new RectF();
    private final TouchRenderer renderer = new TouchRenderer();

    private final List<TouchLayout> undo = new ArrayList<TouchLayout>();
    private final List<TouchLayout> redo = new ArrayList<TouchLayout>();

    private TouchLayout layout;
    private String savedJson;
    private Listener listener;
    private boolean joystickEnabled;
    private int previewSituation = TouchLayout.SIT_ON_FOOT;

    private String selectedId;
    private boolean joystickSelected;

    private int mode = MODE_NONE;
    private int pointerId = -1;
    private float downX, downY;
    private float startX, startY, startW, startH;
    private TouchLayout.Button movingButton;
    private TouchLayout gestureBefore;
    private TouchLayout editBefore;
    private final float density;

    TouchLayoutEditorView(Context context, TouchLayout layout, boolean joystickEnabled) {
        super(context);
        this.layout = layout;
        this.joystickEnabled = joystickEnabled;
        this.density = context.getResources().getDisplayMetrics().density;
        savedJson = layout.toJson();
        setClickable(true);
        setFocusable(true);
        selectPaint.setStyle(Paint.Style.STROKE);
        selectPaint.setStrokeWidth(dp(3f));
        selectPaint.setColor(Ui.LINK);
        handlePaint.setStyle(Paint.Style.FILL);
        handlePaint.setColor(Ui.LINK);
        handleStroke.setStyle(Paint.Style.STROKE);
        handleStroke.setStrokeWidth(dp(1.5f));
        handleStroke.setColor(Ui.TEXT_ON_LIGHT);
    }

    private float dp(float v) {
        return v * density;
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setJoystickEnabled(boolean enabled) {
        if (joystickEnabled == enabled)
            return;
        joystickEnabled = enabled;
        if (!enabled)
            joystickSelected = false;
        changed();
    }

    TouchLayout layout() {
        return layout;
    }

    boolean canUndo() {
        return !undo.isEmpty();
    }

    boolean canRedo() {
        return !redo.isEmpty();
    }

    boolean hasUnsavedChanges() {
        return !layout.toJson().equals(savedJson);
    }

    void markSaved() {
        savedJson = layout.toJson();
    }

    int previewSituation() {
        return previewSituation;
    }

    void setPreviewSituation(int situation) {
        previewSituation = situation;
        if (selectedId != null) {
            TouchLayout.Button b = layout.find(selectedId);
            if (b == null || (b.situations & situation) == 0) {
                selectedId = null;
                joystickSelected = false;
            }
        }
        mode = MODE_NONE;
        pointerId = -1;
        changed();
    }

    boolean hasSelection() {
        return (selectedId != null && layout.find(selectedId) != null) || joystickSelected;
    }

    boolean isJoystickSelected() {
        return joystickSelected;
    }

    TouchLayout.Button selectedButton() {
        return selectedId == null ? null : layout.find(selectedId);
    }

    void clearSelection() {
        selectedId = null;
        joystickSelected = false;
        changed();
    }

    // ---- undo / redo ---------------------------------------------------

    private void pushUndo(TouchLayout before) {
        undo.add(before);
        while (undo.size() > 60)
            undo.remove(0);
        redo.clear();
    }

    void undo() {
        if (undo.isEmpty())
            return;
        redo.add(layout.copy());
        layout = undo.remove(undo.size() - 1);
        keepSelectionValid();
        mode = MODE_NONE;
        pointerId = -1;
        changed();
    }

    void redo() {
        if (redo.isEmpty())
            return;
        undo.add(layout.copy());
        layout = redo.remove(redo.size() - 1);
        keepSelectionValid();
        mode = MODE_NONE;
        pointerId = -1;
        changed();
    }

    private void keepSelectionValid() {
        if (selectedId != null && layout.find(selectedId) == null)
            selectedId = null;
    }

    // ---- edits ---------------------------------------------------------

    void beginEdit() {
        if (editBefore == null)
            editBefore = layout.copy();
    }

    void endEdit() {
        if (editBefore == null)
            return;
        if (!editBefore.toJson().equals(layout.toJson()))
            pushUndo(editBefore);
        editBefore = null;
        changed();
    }

    void setLabelLive(String label) {
        TouchLayout.Button b = selectedButton();
        if (b == null)
            return;
        b.label = label == null ? "" : label;
        invalidate();
    }

    void setSizeLive(float sizeFraction) {
        float size = Math.max(0.04f, Math.min(0.6f, sizeFraction));
        if (joystickSelected) {
            layout.joystick().size = size;
            keepJoystickInside();
        } else {
            TouchLayout.Button b = selectedButton();
            if (b == null)
                return;
            float current = Math.max(b.w, b.h);
            float scale = size / Math.max(0.001f, current);
            b.w = Math.max(0.02f, Math.min(0.9f, b.w * scale));
            b.h = Math.max(0.02f, Math.min(0.9f, b.h * scale));
            keepInside(b);
        }
        invalidate();
    }

    void setOpacityLive(float opacity) {
        float value = Math.max(0.1f, Math.min(1f, opacity));
        if (joystickSelected) {
            layout.joystick().opacity = value;
        } else {
            TouchLayout.Button b = selectedButton();
            if (b == null)
                return;
            b.opacity = value;
        }
        invalidate();
    }

    void setToggleLive(boolean toggle) {
        TouchLayout.Button b = selectedButton();
        if (b == null)
            return;
        b.toggle = toggle;
        invalidate();
    }

    void setSituationLive(int bit, boolean on) {
        TouchLayout.Button b = selectedButton();
        if (b == null)
            return;
        if (on)
            b.situations |= bit;
        else
            b.situations &= ~bit;
        if ((b.situations & previewSituation) == 0) {
            selectedId = null;
            mode = MODE_NONE;
        }
        invalidate();
    }

    void duplicateSelected() {
        TouchLayout.Button b = selectedButton();
        if (b == null)
            return;
        TouchLayout before = layout.copy();
        TouchLayout.Button copy = b.copy();
        copy.id = java.util.UUID.randomUUID().toString();
        copy.x = Math.min(0.92f, b.x + 0.04f);
        copy.y = Math.min(0.92f, b.y + 0.04f);
        layout.buttons().add(copy);
        selectedId = copy.id;
        joystickSelected = false;
        keepInside(copy);
        pushUndo(before);
        changed();
    }

    void deleteSelected() {
        TouchLayout.Button b = selectedButton();
        if (b == null)
            return;
        TouchLayout before = layout.copy();
        layout.buttons().remove(b);
        selectedId = null;
        joystickSelected = false;
        mode = MODE_NONE;
        pushUndo(before);
        changed();
    }

    void addButton(TouchLayout.Button b) {
        TouchLayout before = layout.copy();
        placeInFreeSpot(b);
        layout.buttons().add(b);
        selectedId = b.id;
        joystickSelected = false;
        pushUndo(before);
        changed();
    }

    void restoreDefault() {
        TouchLayout before = layout.copy();
        TouchLayout defaults = TouchLayout.defaultLayout();
        layout.buttons().clear();
        layout.buttons().addAll(defaults.buttons());
        layout.joystick().x = defaults.joystick().x;
        layout.joystick().y = defaults.joystick().y;
        layout.joystick().size = defaults.joystick().size;
        layout.joystick().opacity = defaults.joystick().opacity;
        selectedId = null;
        joystickSelected = false;
        mode = MODE_NONE;
        pushUndo(before);
        changed();
    }

    private void placeInFreeSpot(TouchLayout.Button b) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            b.x = 0.5f;
            b.y = 0.5f;
            return;
        }
        float unit = Math.min(w, h);
        float bw = b.w * unit;
        float bh = b.h * unit;
        // scan a grid near the middle, then the whole screen, for a clear spot
        float[] guesses = {0.5f, 0.4f, 0.6f, 0.3f, 0.7f, 0.2f, 0.8f};
        for (float gy : guesses) {
            for (float gx : guesses) {
                float cx = gx;
                float cy = gy;
                if (isFree(b, cx, cy, bw, bh)) {
                    b.x = cx;
                    b.y = cy;
                    return;
                }
            }
        }
        // fallback: cascade a little so new buttons do not hide each other
        b.x = 0.5f;
        b.y = 0.5f;
        int tries = layout.buttons().size();
        for (int i = 0; i < tries; i++) {
            b.x = 0.30f + ((i % 5) * 0.08f);
            b.y = 0.35f + ((i / 5) * 0.10f);
            if (isFree(b, b.x, b.y, bw, bh))
                return;
        }
    }

    private boolean isFree(TouchLayout.Button candidate, float cx, float cy, float bw, float bh) {
        int w = getWidth();
        int h = getHeight();
        float unit = Math.min(w, h);
        float left = cx * w - bw * 0.5f, right = cx * w + bw * 0.5f;
        float top = cy * h - bh * 0.5f, bottom = cy * h + bh * 0.5f;
        if (left < 0 || top < 0 || right > w || bottom > h)
            return false;
        for (TouchLayout.Button other : layout.buttons()) {
            if (other == candidate)
                continue;
            RectF r = TouchRenderer.rect(other, w, h);
            if (left < r.right && right > r.left && top < r.bottom && bottom > r.top)
                return false;
        }
        if (joystickEnabled) {
            RectF r = TouchRenderer.joystickRect(layout.joystick(), w, h);
            if (left < r.right && right > r.left && top < r.bottom && bottom > r.top)
                return false;
        }
        return true;
    }

    // ---- drawing -------------------------------------------------------

    private void changed() {
        invalidate();
        if (listener != null)
            listener.onEditorChanged();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(0xFF000000);
        int width = getWidth();
        int height = getHeight();

        if (joystickEnabled) {
            TouchLayout.Joystick j = layout.joystick();
            RectF r = TouchRenderer.joystickRect(j, width, height);
            renderer.drawJoystick(canvas, r, j.opacity, r.centerX(), r.centerY(), false);
        }
        for (TouchLayout.Button b : layout.buttons()) {
            if ((b.situations & previewSituation) == 0)
                continue;
            RectF r = TouchRenderer.rect(b, width, height);
            renderer.draw(canvas, b, r, false, 1f);
        }

        if (joystickSelected) {
            scratch.set(TouchRenderer.joystickRect(layout.joystick(), width, height));
            drawSelection(canvas, scratch);
        } else {
            TouchLayout.Button b = selectedButton();
            if (b != null) {
                scratch.set(TouchRenderer.rect(b, width, height));
                drawSelection(canvas, scratch);
            }
        }
    }

    private void drawSelection(Canvas canvas, RectF rect) {
        float inset = dp(3f);
        RectF outline = new RectF(rect.left - inset, rect.top - inset,
                rect.right + inset, rect.bottom + inset);
        float min = Math.min(outline.width(), outline.height());
        float radius = Math.max(dp(8f), min * 0.22f);
        canvas.drawRoundRect(outline, radius, radius, selectPaint);
        // corner resize handle
        float hs = dp(8f);
        canvas.drawRoundRect(rect.right - hs, rect.bottom - hs, rect.right + hs, rect.bottom + hs,
                hs * 0.4f, hs * 0.4f, handlePaint);
        canvas.drawRoundRect(rect.right - hs, rect.bottom - hs, rect.right + hs, rect.bottom + hs,
                hs * 0.4f, hs * 0.4f, handleStroke);
    }

    private boolean inResizeHandle(RectF rect, float x, float y) {
        float margin = dp(20f);
        return x >= rect.right - margin && x <= rect.right + margin
                && y >= rect.bottom - margin && y <= rect.bottom + margin;
    }

    // ---- touch ---------------------------------------------------------

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int actionIndex = event.getActionIndex();
        float x = event.getX(actionIndex);
        float y = event.getY(actionIndex);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                if (pointerId != -1)
                    return true;
                pointerId = event.getPointerId(actionIndex);
                downX = x;
                downY = y;
                RectF selectedRect = currentSelectionRect();
                if (selectedRect != null && inResizeHandle(selectedRect, x, y)) {
                    mode = MODE_RESIZE;
                    gestureBefore = layout.copy();
                    storeGestureStart(selectedRect);
                    return true;
                }
                if (selectAt(x, y)) {
                    selectedRect = currentSelectionRect();
                    mode = MODE_MOVE;
                    gestureBefore = layout.copy();
                    storeGestureStart(selectedRect);
                    if (listener != null)
                        listener.onEditorChanged();
                } else {
                    clearSelection();
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pointerId == -1 || event.findPointerIndex(pointerId) == -1)
                    return true;
                updateGesture(x, y);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(actionIndex) != pointerId)
                    return true;
                finishGesture();
                return true;
            case MotionEvent.ACTION_CANCEL:
                finishGesture();
                return true;
            default:
                return true;
        }
    }

    private RectF currentSelectionRect() {
        if (joystickSelected) {
            return TouchRenderer.joystickRect(layout.joystick(), getWidth(), getHeight());
        }
        TouchLayout.Button b = selectedButton();
        if (b != null)
            return TouchRenderer.rect(b, getWidth(), getHeight());
        return null;
    }

    private boolean selectAt(float x, float y) {
        int width = getWidth();
        int height = getHeight();
        for (int i = layout.buttons().size() - 1; i >= 0; i--) {
            TouchLayout.Button b = layout.buttons().get(i);
            if ((b.situations & previewSituation) == 0)
                continue;
            if (TouchRenderer.rect(b, width, height).contains(x, y)) {
                selectedId = b.id;
                joystickSelected = false;
                return true;
            }
        }
        if (joystickEnabled) {
            if (TouchRenderer.joystickRect(layout.joystick(), width, height).contains(x, y)) {
                selectedId = null;
                joystickSelected = true;
                return true;
            }
        }
        return false;
    }

    private void storeGestureStart(RectF rect) {
        movingButton = selectedButton();
        if (joystickSelected) {
            TouchLayout.Joystick j = layout.joystick();
            startX = j.x;
            startY = j.y;
            startW = j.size;
            startH = j.size;
        } else if (movingButton != null) {
            startX = movingButton.x;
            startY = movingButton.y;
            startW = movingButton.w;
            startH = movingButton.h;
        } else {
            startX = rect.centerX() / Math.max(1, getWidth());
            startY = rect.centerY() / Math.max(1, getHeight());
            startW = rect.width() / (float) Math.min(getWidth(), getHeight());
            startH = rect.height() / (float) Math.min(getWidth(), getHeight());
        }
    }

    private void updateGesture(float x, float y) {
        if (mode == MODE_NONE)
            return;
        int width = Math.max(1, getWidth());
        int height = Math.max(1, getHeight());
        float unit = Math.min(width, height);
        float dx = x - downX;
        float dy = y - downY;

        if (joystickSelected) {
            TouchLayout.Joystick j = layout.joystick();
            if (mode == MODE_MOVE) {
                j.x = startX + dx / width;
                j.y = startY + dy / height;
                keepJoystickInside();
            } else {
                float left = startX - startW * unit * 0.5f;
                float top = startY - startH * unit * 0.5f;
                float side = Math.max(0.08f, Math.min(0.6f,
                        Math.max(startW + dx / unit, startH + dy / unit)));
                j.size = side;
                j.x = (left + side * unit * 0.5f) / width;
                j.y = (top + side * unit * 0.5f) / height;
                keepJoystickInside();
            }
            invalidate();
            return;
        }
        TouchLayout.Button b = movingButton;
        if (b == null || layout.find(b.id) == null) {
            mode = MODE_NONE;
            return;
        }
        if (mode == MODE_MOVE) {
            b.x = startX + dx / width;
            b.y = startY + dy / height;
            keepInside(b);
        } else {
            float left = (startX - startW * unit * 0.5f / width) * width;
            float top = (startY - startH * unit * 0.5f / height) * height;
            float newW = Math.max(0.045f, Math.min(0.6f, startW + dx / unit));
            float newH = Math.max(0.045f, Math.min(0.6f, startH + dy / unit));
            b.w = newW;
            b.h = newH;
            float leftPx = Math.max(0f, Math.min(width - newW * unit, left));
            float topPx = Math.max(0f, Math.min(height - newH * unit, top));
            b.x = (leftPx + newW * unit * 0.5f) / width;
            b.y = (topPx + newH * unit * 0.5f) / height;
            keepInside(b);
        }
        invalidate();
    }

    private void finishGesture() {
        if (mode != MODE_NONE && gestureBefore != null
                && !gestureBefore.toJson().equals(layout.toJson())) {
            pushUndo(gestureBefore);
        }
        gestureBefore = null;
        movingButton = null;
        mode = MODE_NONE;
        pointerId = -1;
        if (listener != null)
            listener.onEditorChanged();
        invalidate();
    }

    private void keepInside(TouchLayout.Button b) {
        float unit = Math.min(getWidth(), getHeight());
        float halfW = b.w * unit * 0.5f / Math.max(1f, getWidth());
        float halfH = b.h * unit * 0.5f / Math.max(1f, getHeight());
        b.x = Math.max(halfW, Math.min(1f - halfW, b.x));
        b.y = Math.max(halfH, Math.min(1f - halfH, b.y));
    }

    private void keepJoystickInside() {
        TouchLayout.Joystick j = layout.joystick();
        float unit = Math.min(getWidth(), getHeight());
        float half = j.size * unit * 0.5f;
        float halfW = half / Math.max(1f, getWidth());
        float halfH = half / Math.max(1f, getHeight());
        j.x = Math.max(halfW, Math.min(1f - halfW, j.x));
        j.y = Math.max(halfH, Math.min(1f - halfH, j.y));
    }
}
