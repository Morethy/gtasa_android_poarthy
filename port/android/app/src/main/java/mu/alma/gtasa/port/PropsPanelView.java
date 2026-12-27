package mu.alma.gtasa.port;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;

import mu.alma.gtasa.port.ui.Ui;

/**
 * The Button properties panel: name, key label, size, opacity, hold or toggle
 * mode, the situations to show in, plus Duplicate and Delete.
 */
final class PropsPanelView extends FrameLayout {

    interface Listener {
        void onBeginEdit();

        void onEndEdit();

        void onLabelChanged(String label);

        void onSizeChanged(float heightFraction);

        void onOpacityChanged(float opacity);

        void onToggleChanged(boolean toggle);

        void onSituationChanged(int bit, boolean on);

        void onDuplicate();

        void onDelete();
    }

    private static final int[] COL0_BITS = {
            TouchLayout.SIT_ON_FOOT, TouchLayout.SIT_HYDRAULICS, TouchLayout.SIT_MAP,
            TouchLayout.SIT_CONVERSATION
    };
    private static final String[] COL0_NAMES = {"On foot", "Car with hydraulics", "Map", "Conversation"};
    private static final int[] COL1_BITS = {
            TouchLayout.SIT_DRIVING, TouchLayout.SIT_MENU, TouchLayout.SIT_CUTSCENE
    };
    private static final String[] COL1_NAMES = {"Driving", "Menu", "Cutscene"};

    private final float density;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final EditText nameField;
    private final RectF fieldRect = new RectF();
    private final RectF sizeRow = new RectF();
    private final RectF opacityRow = new RectF();
    private final RectF holdRect = new RectF();
    private final RectF toggleRect = new RectF();
    private final RectF duplicateRect = new RectF();
    private final RectF deleteRect = new RectF();
    private final RectF[] checkRects = new RectF[7];
    private final int[] checkBits = new int[7];
    private final String[] checkNames = new String[7];

    private Listener listener;
    private boolean joystick;
    private TouchLayout.Button button;
    private boolean ignoreText;
    private int activeSlider = -1;
    private int sliderPointer = -1;
    private boolean nameEditing;

    PropsPanelView(Context context) {
        super(context);
        Ui.init(context);
        density = context.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClickable(true);
        text.setTypeface(Ui.SANS_SEMIBOLD);
        small.setTypeface(Ui.SANS_REGULAR);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < checkRects.length; i++)
            checkRects[i] = new RectF();

        nameField = new EditText(context);
        nameField.setSingleLine(true);
        nameField.setInputType(InputType.TYPE_CLASS_TEXT);
        nameField.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        nameField.setHint("Name");
        nameField.setHintTextColor(Ui.TEXT_MUTED);
        nameField.setTextColor(Ui.TEXT_PRIMARY);
        nameField.setTypeface(Ui.SANS_REGULAR);
        nameField.setTextSize(12.5f);
        nameField.setHighlightColor(Ui.withAlpha(Ui.ACCENT, 0.35f));
        nameField.setPadding(Math.round(dp(8f)), 0, Math.round(dp(8f)), 0);
        nameField.setBackground(Ui.rounded(Ui.INPUT_SURFACE, Ui.BORDER_SUBTLE, 8f, 1f));
        nameField.setSelectAllOnFocus(false);
        addView(nameField);
        nameField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!ignoreText && listener != null)
                    listener.onLabelChanged(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        nameField.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                if (listener != null && !nameEditing) {
                    nameEditing = true;
                    listener.onBeginEdit();
                }
            } else {
                finishNameEdit();
            }
        });
    }

    private float dp(float v) {
        return v * density;
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    boolean isNameEditing() {
        return nameEditing;
    }

    void finishNameEdit() {
        if (nameEditing) {
            nameEditing = false;
            if (listener != null)
                listener.onEndEdit();
        }
    }

    void bind(TouchLayout.Button b, boolean joystickSelected) {
        if (nameEditing) {
            nameField.clearFocus();
            finishNameEdit();
        }
        joystick = joystickSelected;
        button = b;
        ignoreText = true;
        if (b != null) {
            nameField.setVisibility(VISIBLE);
            nameField.setText(b.label.replace("\n", " "));
            nameField.setSelection(nameField.getText().length());
        } else {
            nameField.setVisibility(GONE);
        }
        ignoreText = false;
        activeSlider = -1;
        sliderPointer = -1;
        invalidate();
        layoutField();
    }

    void hideKeyboard() {
        nameField.clearFocus();
        finishNameEdit();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        int w = getMeasuredWidth();
        int h = getMeasuredHeight();
        computeRects(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        computeRects(right - left, bottom - top);
        layoutField();
    }

    private void layoutField() {
        if (button == null || joystick)
            return;
        int l = Math.round(fieldRect.left);
        int t = Math.round(fieldRect.top);
        int r = Math.round(fieldRect.right);
        int b = Math.round(fieldRect.bottom);
        nameField.measure(MeasureSpec.makeMeasureSpec(Math.max(1, r - l), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(1, b - t), MeasureSpec.EXACTLY));
        nameField.layout(l, t, r, b);
    }

    private void computeRects(int w, int h) {
        float pad = dp(14f);
        float left = pad;
        float right = w - pad;
        float labelRight = left + (right - left) * 0.22f;
        if (joystick) {
            float sizeY = h * 0.20f;
            float opY = h * 0.42f;
            sizeRow.set(left, sizeY, right, sizeY + h * 0.14f);
            opacityRow.set(left, opY, right, opY + h * 0.14f);
            fieldRect.setEmpty();
            return;
        }
        float nameTop = h * 0.10f;
        float nameH = h * 0.10f;
        fieldRect.set(labelRight, nameTop, right - (right - left) * 0.34f, nameTop + nameH);
        float sizeTop = h * 0.235f;
        float sliderH = h * 0.09f;
        sizeRow.set(left, sizeTop, right, sizeTop + sliderH);
        float opTop = h * 0.335f;
        opacityRow.set(left, opTop, right, opTop + sliderH);
        float modeTop = h * 0.435f;
        float modeH = h * 0.085f;
        float segLeft = labelRight;
        float segRight = right;
        float gap = dp(5f);
        holdRect.set(segLeft, modeTop, segLeft + (segRight - segLeft - gap) * 0.5f, modeTop + modeH);
        toggleRect.set(segRight - (segRight - segLeft - gap) * 0.5f, modeTop, segRight,
                modeTop + modeH);
        float checksTop = h * 0.585f;
        float checkStep = h * 0.065f;
        float col0 = segLeft;
        float col1 = segLeft + (segRight - segLeft) * 0.52f;
        for (int i = 0; i < 4; i++) {
            checkRects[i].set(col0, checksTop + i * checkStep, col0 + (col1 - col0),
                    checksTop + (i + 1) * checkStep);
            checkBits[i] = COL0_BITS[i];
            checkNames[i] = COL0_NAMES[i];
        }
        for (int i = 0; i < 3; i++) {
            int idx = 4 + i;
            checkRects[idx].set(col1, checksTop + i * checkStep, segRight,
                    checksTop + (i + 1) * checkStep);
            checkBits[idx] = COL1_BITS[i];
            checkNames[idx] = COL1_NAMES[i];
        }
        float btnTop = h * 0.885f;
        float btnH = h * 0.09f;
        float mid = (left + right) * 0.5f;
        duplicateRect.set(left, btnTop, mid - gap, btnTop + Math.max(dp(24f), btnH));
        deleteRect.set(mid + gap, btnTop, right, btnTop + Math.max(dp(24f), btnH));
    }

    // ---- drawing -------------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(Ui.DIALOG_SURFACE);
        canvas.drawRoundRect(0f, 0f, w, h, dp(12f), dp(12f), fill);
        stroke.setColor(Ui.BORDER_SUBTLE);
        stroke.setStrokeWidth(dp(1f));
        canvas.drawRoundRect(0.5f, 0.5f, w - 0.5f, h - 0.5f, dp(12f), dp(12f), stroke);
        float pad = dp(14f);
        float left = pad;
        float right = w - pad;
        float labelRight = left + (right - left) * 0.22f;

        text.setTextSize(dp(15f));
        text.setColor(Ui.TEXT_PRIMARY);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(joystick ? "Joystick" : "Button properties", left, h * 0.065f, text);

        if (joystick) {
            drawSliderRow(canvas, "Size", sizeRow, labelRight, right,
                    layoutSizeValue(), 0.04f, 0.60f);
            drawSliderRow(canvas, "Opacity", opacityRow, labelRight, right,
                    joystickOpacity(), 0.10f, 1f);
            return;
        }
        if (button == null)
            return;

        // Name row label and key name
        small.setTextSize(dp(12f));
        small.setColor(Ui.TEXT_MUTED);
        small.setTextAlign(Paint.Align.LEFT);
        float nameCenter = (fieldRect.top + fieldRect.bottom) * 0.5f;
        drawBaselineLeft(canvas, "Name", left, nameCenter, small);
        text.setTextSize(dp(12f));
        text.setColor(Ui.ACCENT_HEADER);
        text.setTextAlign(Paint.Align.RIGHT);
        drawBaselineRight(canvas, "Key: " + KeyCatalog.keyName(button), right, nameCenter, text);
        text.setTextAlign(Paint.Align.LEFT);

        drawSliderRow(canvas, "Size", sizeRow, labelRight, right, buttonSizeValue(), 0.04f, 0.60f);
        drawSliderRow(canvas, "Opacity", opacityRow, labelRight, right, button.opacity, 0.10f, 1f);

        // Mode
        small.setColor(Ui.TEXT_MUTED);
        small.setTextAlign(Paint.Align.LEFT);
        drawBaselineLeft(canvas, "Mode", left, (holdRect.top + holdRect.bottom) * 0.5f, small);
        drawSegment(canvas, holdRect, "Hold", !button.toggle);
        drawSegment(canvas, toggleRect, "Toggle", button.toggle);

        // Show in
        text.setTextSize(dp(12f));
        text.setColor(Ui.TEXT_PRIMARY);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("Show in", left, h * 0.525f, text);
        for (int i = 0; i < checkRects.length; i++) {
            RectF r = checkRects[i];
            float cy = (r.top + r.bottom) * 0.5f;
            float box = Math.min(dp(15f), r.height() * 0.68f);
            float bx = r.left + dp(2f);
            boolean on = (button.situations & checkBits[i]) != 0;
            if (on) {
                fill.setColor(Ui.ACCENT);
                canvas.drawRoundRect(bx, cy - box * 0.5f, bx + box, cy + box * 0.5f,
                        dp(3f), dp(3f), fill);
                stroke.setColor(Ui.TEXT_ON_LIGHT);
                stroke.setStrokeWidth(dp(1.8f));
                path.reset();
                path.moveTo(bx + box * 0.22f, cy + box * 0.02f);
                path.lineTo(bx + box * 0.43f, cy + box * 0.24f);
                path.lineTo(bx + box * 0.78f, cy - box * 0.22f);
                canvas.drawPath(path, stroke);
            } else {
                fill.setColor(Ui.INPUT_SURFACE);
                canvas.drawRoundRect(bx, cy - box * 0.5f, bx + box, cy + box * 0.5f,
                        dp(3f), dp(3f), fill);
                stroke.setColor(Ui.BORDER_CONTROL);
                stroke.setStrokeWidth(dp(1.2f));
                canvas.drawRoundRect(bx, cy - box * 0.5f, bx + box, cy + box * 0.5f,
                        dp(3f), dp(3f), stroke);
            }
            small.setTextSize(dp(11.5f));
            small.setColor(Ui.TEXT_PRIMARY);
            small.setTextAlign(Paint.Align.LEFT);
            drawBaselineLeft(canvas, checkNames[i], bx + box + dp(6f), cy, small);
        }

        drawActionButton(canvas, duplicateRect, "Duplicate", Ui.CONTROL_SURFACE, Ui.BORDER_CONTROL,
                Ui.TEXT_PRIMARY);
        drawActionButton(canvas, deleteRect, "Delete", Ui.DESTRUCTIVE_SURFACE, Ui.DESTRUCTIVE_BORDER,
                Ui.DESTRUCTIVE_TEXT);
    }

    private float buttonSizeValue() {
        return button == null ? 0.13f : Math.max(0.04f, Math.min(0.60f, Math.max(button.w, button.h)));
    }

    private float layoutSizeValue() {
        // the editor supplies the joystick size through bind; keep this value in step
        return joystick ? joystickSize : 0.30f;
    }

    private float joystickSize = 0.30f;

    void setJoystickSize(float size) {
        joystickSize = size;
        invalidate();
    }

    private float joystickOpacity() {
        return joystickOpacityValue;
    }

    private float joystickOpacityValue = 0.65f;

    void setJoystickOpacity(float opacity) {
        joystickOpacityValue = opacity;
        invalidate();
    }

    private void drawBaselineLeft(Canvas canvas, String s, float x, float centerY, Paint p) {
        Paint.FontMetrics fm = p.getFontMetrics();
        canvas.drawText(s, x, centerY - (fm.ascent + fm.descent) * 0.5f, p);
    }

    private void drawBaselineRight(Canvas canvas, String s, float x, float centerY, Paint p) {
        Paint.FontMetrics fm = p.getFontMetrics();
        canvas.drawText(s, x, centerY - (fm.ascent + fm.descent) * 0.5f, p);
    }

    private void drawSliderRow(Canvas canvas, String label, RectF row, float labelRight,
                               float right, float value, float min, float max) {
        small.setTextSize(dp(12f));
        small.setColor(Ui.TEXT_MUTED);
        small.setTextAlign(Paint.Align.LEFT);
        drawBaselineLeft(canvas, label, row.left, (row.top + row.bottom) * 0.5f, small);
        float trackLeft = labelRight;
        float trackRight = right - dp(6f);
        float cy = (row.top + row.bottom) * 0.5f;
        float t = Math.max(0f, Math.min(1f, (value - min) / (max - min)));
        float thumbX = trackLeft + (trackRight - trackLeft) * t;
        stroke.setColor(Ui.SLIDER_TRACK);
        stroke.setStrokeWidth(dp(4f));
        canvas.drawLine(trackLeft, cy, trackRight, cy, stroke);
        stroke.setColor(Ui.ACCENT);
        canvas.drawLine(trackLeft, cy, thumbX, cy, stroke);
        fill.setColor(Ui.SLIDER_THUMB);
        canvas.drawCircle(thumbX, cy, dp(8f), fill);
    }

    private void drawSegment(Canvas canvas, RectF rect, String label, boolean selected) {
        fill.setColor(selected ? Ui.TAB_ACTIVE : Ui.INPUT_SURFACE);
        canvas.drawRoundRect(rect, dp(8f), dp(8f), fill);
        if (!selected) {
            stroke.setColor(Ui.BORDER_CONTROL);
            stroke.setStrokeWidth(dp(1f));
            float inset = dp(0.5f);
            canvas.drawRoundRect(rect.left + inset, rect.top + inset, rect.right - inset,
                    rect.bottom - inset, dp(8f), dp(8f), stroke);
        }
        small.setTextSize(dp(12f));
        small.setColor(selected ? Ui.TEXT_ON_LIGHT : Ui.TEXT_PRIMARY);
        small.setTextAlign(Paint.Align.CENTER);
        drawBaselineLeft(canvas, label, rect.centerX(), (rect.top + rect.bottom) * 0.5f, small);
        small.setTextAlign(Paint.Align.LEFT);
    }

    private void drawActionButton(Canvas canvas, RectF rect, String label, int bg, int borderColor,
                                  int fg) {
        fill.setColor(bg);
        canvas.drawRoundRect(rect, dp(8f), dp(8f), fill);
        stroke.setColor(borderColor);
        stroke.setStrokeWidth(dp(1f));
        float inset = dp(0.5f);
        canvas.drawRoundRect(rect.left + inset, rect.top + inset, rect.right - inset,
                rect.bottom - inset, dp(8f), dp(8f), stroke);
        text.setTextSize(dp(12.5f));
        text.setColor(fg);
        text.setTextAlign(Paint.Align.CENTER);
        drawBaselineLeft(canvas, label, rect.centerX(), (rect.top + rect.bottom) * 0.5f, text);
        text.setTextAlign(Paint.Align.LEFT);
    }

    // ---- touch ---------------------------------------------------------

    private boolean inSlider(RectF row, float x, float y) {
        return x >= row.left && x <= row.right && y >= row.top - dp(4f) && y <= row.bottom + dp(4f);
    }

    private void setSliderFromX(RectF row, float x, boolean size) {
        float w = getWidth();
        float pad = dp(14f);
        float labelX = pad + (w - pad * 2f) * 0.22f;
        float trackRight = w - pad - dp(6f);
        float t = Math.max(0f, Math.min(1f, (x - labelX) / Math.max(1f, trackRight - labelX)));
        if (size) {
            float v = 0.04f + t * (0.60f - 0.04f);
            if (joystick) {
                setJoystickSize(v);
                if (listener != null)
                    listener.onSizeChanged(v);
            } else {
                if (listener != null)
                    listener.onSizeChanged(v);
            }
        } else {
            float v = 0.10f + t * (1f - 0.10f);
            if (joystick) {
                setJoystickOpacity(v);
                if (listener != null)
                    listener.onOpacityChanged(v);
            } else {
                if (listener != null)
                    listener.onOpacityChanged(v);
            }
        }
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (button == null && !joystick)
            return super.onTouchEvent(event);
        float x = event.getX();
        float y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (inSlider(sizeRow, x, y)) {
                    activeSlider = 0;
                    sliderPointer = event.getPointerId(0);
                    if (listener != null)
                        listener.onBeginEdit();
                    setSliderFromX(sizeRow, x, true);
                    return true;
                }
                if (inSlider(opacityRow, x, y)) {
                    activeSlider = 1;
                    sliderPointer = event.getPointerId(0);
                    if (listener != null)
                        listener.onBeginEdit();
                    setSliderFromX(opacityRow, x, false);
                    return true;
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (activeSlider >= 0) {
                    setSliderFromX(activeSlider == 0 ? sizeRow : opacityRow, x, activeSlider == 0);
                    return true;
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (activeSlider >= 0) {
                    setSliderFromX(activeSlider == 0 ? sizeRow : opacityRow, x, activeSlider == 0);
                    activeSlider = -1;
                    if (listener != null)
                        listener.onEndEdit();
                    return true;
                }
                handleTap(x, y);
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (activeSlider >= 0) {
                    activeSlider = -1;
                    if (listener != null)
                        listener.onEndEdit();
                }
                return true;
            default:
                return true;
        }
    }

    private void handleTap(float x, float y) {
        if (joystick) {
            if (listener != null)
                listener.onEndEdit();
            return;
        }
        if (button == null)
            return;
        if (holdRect.contains(x, y)) {
            if (button.toggle && listener != null) {
                listener.onBeginEdit();
                listener.onToggleChanged(false);
                listener.onEndEdit();
            }
            return;
        }
        if (toggleRect.contains(x, y)) {
            if (!button.toggle && listener != null) {
                listener.onBeginEdit();
                listener.onToggleChanged(true);
                listener.onEndEdit();
            }
            return;
        }
        for (int i = 0; i < checkRects.length; i++) {
            if (checkRects[i].contains(x, y)) {
                if (listener != null) {
                    listener.onBeginEdit();
                    listener.onSituationChanged(checkBits[i],
                            (button.situations & checkBits[i]) == 0);
                    listener.onEndEdit();
                }
                return;
            }
        }
        if (duplicateRect.contains(x, y)) {
            if (listener != null)
                listener.onDuplicate();
            return;
        }
        if (deleteRect.contains(x, y)) {
            if (listener != null)
                listener.onDelete();
        }
    }
}
