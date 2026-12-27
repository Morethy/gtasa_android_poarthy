package mu.alma.gtasa.port;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

import mu.alma.gtasa.port.ui.Ui;

/**
 * The Add screen: a PC keyboard and mouse drawn inside the app, on two tabs.
 * A tap on a key adds it to the layout. No list and no phone keyboard.
 */
final class KeyAddView extends View {

    interface Listener {
        void onPick(KeyCatalog.KeyCap cap);
        void onClose();
    }

    private static final class Entry {
        final RectF rect = new RectF();
        final KeyCatalog.KeyCap cap;
        final int kind; // 0 key, 1 tab, 2 close

        Entry(KeyCatalog.KeyCap cap, int kind) {
            this.cap = cap;
            this.kind = kind;
        }
    }

    private final float density;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint smallText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final List<Entry> entries = new ArrayList<Entry>();
    private final RectF tabKeyboard = new RectF();
    private final RectF tabNav = new RectF();
    private final RectF closeRect = new RectF();

    private Listener listener;
    private int tab;
    private int insetLeft, insetTop, insetRight, insetBottom;
    private boolean layoutDirty = true;
    private Entry hot;
    private Entry pressed;
    private int pressedTab = -1;
    private boolean pressedClose;
    private float contentHeight;

    KeyAddView(Context context) {
        super(context);
        Ui.init(context);
        density = context.getResources().getDisplayMetrics().density;
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Ui.SANS_SEMIBOLD);
        smallText.setTextAlign(Paint.Align.CENTER);
        smallText.setTypeface(Ui.SANS_REGULAR);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        setClickable(true);
        setFocusable(true);
        setContentDescription("Add button");
    }

    private float dp(float v) {
        return v * density;
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setSafeInsets(int left, int top, int right, int bottom) {
        if (insetLeft == left && insetTop == top && insetRight == right && insetBottom == bottom)
            return;
        insetLeft = left;
        insetTop = top;
        insetRight = right;
        insetBottom = bottom;
        layoutDirty = true;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutDirty = true;
    }

    private void relayout() {
        layoutDirty = false;
        entries.clear();
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0)
            return;
        float left = insetLeft + dp(16f);
        float right = width - insetRight - dp(16f);
        float top = insetTop + dp(10f);
        float bottom = height - insetBottom - dp(10f);
        float headerH = dp(48f);
        contentHeight = Math.max(dp(120f), bottom - top - headerH - dp(10f));

        // tabs: centred in the header
        float tabW = dp(170f);
        float tabH = dp(38f);
        float tabGap = dp(10f);
        float totalTabs = tabW * 2 + tabGap;
        float tabLeft = left + (right - left - totalTabs) * 0.5f;
        float tabTop = top + (headerH - tabH) * 0.5f;
        tabKeyboard.set(tabLeft, tabTop, tabLeft + tabW, tabTop + tabH);
        tabNav.set(tabLeft + tabW + tabGap, tabTop, tabLeft + totalTabs, tabTop + tabH);
        // close button on the right
        float closeSize = dp(40f);
        closeRect.set(right - closeSize, top + (headerH - closeSize) * 0.5f, right,
                top + (headerH - closeSize) * 0.5f + closeSize);

        float areaTop = top + headerH + dp(10f);
        if (tab == 0)
            layoutKeyboard(left, areaTop, right, bottom);
        else
            layoutNavigation(left, areaTop, right, bottom);
    }

    private Entry addEntry(RectF rect, KeyCatalog.KeyCap cap, int kind) {
        Entry e = new Entry(cap, kind);
        e.rect.set(rect);
        entries.add(e);
        return e;
    }

    private void layoutKeyboard(float left, float top, float right, float bottom) {
        float available = right - left;
        float mouseW = Math.min(dp(210f), available * 0.26f);
        float gap = dp(12f);
        float kbLeft = left;
        float kbRight = right - mouseW - gap;
        float kbW = kbRight - kbLeft;
        List<KeyCatalog.Row> rows = KeyCatalog.keyboardRows();
        float maxWeight = 0f;
        for (KeyCatalog.Row row : rows) {
            float sum = 0f;
            for (KeyCatalog.KeyCap cap : row.caps)
                sum += cap.weight;
            maxWeight = Math.max(maxWeight, sum);
        }
        float rowGap = dp(5f);
        float keyH = (contentHeight - rowGap * (rows.size() - 1)) / rows.size();
        float unit = kbW / Math.max(1f, maxWeight);
        float y = top;
        for (KeyCatalog.Row row : rows) {
            float x = kbLeft;
            for (KeyCatalog.KeyCap cap : row.caps) {
                float w = cap.weight * unit - rowGap;
                RectF r = new RectF(x, y, x + Math.max(dp(18f), w), y + keyH);
                addEntry(r, cap, 0);
                x += cap.weight * unit;
            }
            y += keyH + rowGap;
        }
        // mouse column
        RectF panel = new RectF(right - mouseW, top, right, top + contentHeight);
        fill.setColor(Color.BLACK);
        // panel background is drawn from its rect; record it as a layout rect on a dummy
        mousePanel.set(panel);
        float pad = dp(10f);
        float labelH = dp(22f);
        float btnTop = panel.top + pad + labelH + dp(4f);
        float btnH = Math.max(dp(64f), Math.min(panel.height() * 0.36f, dp(120f)));
        float innerW = panel.width() - pad * 2f;
        float sideW = innerW * 0.30f;
        float midW = innerW - sideW * 2f - dp(8f) * 2f;
        float midLeft = panel.left + pad + sideW + dp(8f);
        KeyCatalog.KeyCap lmb = KeyCatalog.mouseButton("LMB", TouchLayout.MOUSE_LEFT);
        KeyCatalog.KeyCap rmb = KeyCatalog.mouseButton("RMB", TouchLayout.MOUSE_RIGHT);
        KeyCatalog.KeyCap mmb = KeyCatalog.mouseButton("MMB", TouchLayout.MOUSE_MIDDLE);
        KeyCatalog.KeyCap up = KeyCatalog.mouseWheel("▲", 1);
        KeyCatalog.KeyCap down = KeyCatalog.mouseWheel("▼", -1);
        addEntry(new RectF(panel.left + pad, btnTop, panel.left + pad + sideW, btnTop + btnH),
                lmb, 0);
        addEntry(new RectF(panel.right - pad - sideW, btnTop, panel.right - pad, btnTop + btnH),
                rmb, 0);
        float third = (btnH - dp(4f) * 2f) / 3f;
        float cx0 = midLeft;
        float cx1 = midLeft + midW;
        addEntry(new RectF(cx0, btnTop, cx1, btnTop + third), up, 0);
        addEntry(new RectF(cx0, btnTop + third + dp(4f), cx1, btnTop + third * 2f + dp(4f)),
                mmb, 0);
        addEntry(new RectF(cx0, btnTop + (third + dp(4f)) * 2f, cx1,
                btnTop + btnH), down, 0);
    }

    private final RectF mousePanel = new RectF();
    private final RectF navCluster = new RectF();
    private final RectF numpadArea = new RectF();

    private void layoutNavigation(float left, float top, float right, float bottom) {
        float gap = dp(14f);
        float navW = (right - left) * 0.30f;
        navCluster.set(left + dp(8f), top + contentHeight * 0.12f, left + navW,
                top + contentHeight * 0.12f + Math.min(contentHeight * 0.55f, navW * 0.72f));
        KeyCatalog.KeyCap[] navCaps = {
                KeyCatalog.nav("Insert", KeyEvent.KEYCODE_INSERT),
                KeyCatalog.nav("Home", KeyEvent.KEYCODE_MOVE_HOME),
                KeyCatalog.nav("PgUp", KeyEvent.KEYCODE_PAGE_UP),
                KeyCatalog.nav("Delete", KeyEvent.KEYCODE_FORWARD_DEL),
                KeyCatalog.nav("End", KeyEvent.KEYCODE_MOVE_END),
                KeyCatalog.nav("PgDn", KeyEvent.KEYCODE_PAGE_DOWN),
        };
        float cellW = navCluster.width() / 3f;
        float cellH = navCluster.height() / 2f;
        for (int i = 0; i < navCaps.length; i++) {
            int col = i % 3;
            int row = i / 3;
            float x = navCluster.left + col * cellW;
            float y = navCluster.top + row * cellH;
            addEntry(new RectF(x + dp(4f), y + dp(4f), x + cellW - dp(4f), y + cellH - dp(4f)),
                    navCaps[i], 0);
        }

        float numLeft = left + (right - left) * 0.48f;
        float numW = right - numLeft;
        float cell = Math.min(numW / 4f, contentHeight / 5f);
        float gridW = cell * 4f;
        float gridLeft = numLeft + (numW - gridW) * 0.5f;
        float gridTop = top + (contentHeight - cell * 5f) * 0.5f;
        numpadArea.set(gridLeft, gridTop, gridLeft + gridW, gridTop + cell * 5f);
        String[] labels = {"Num /", "Num *", "Num -", "", "Num 7", "Num 8", "Num 9", "Num +",
                "Num 4", "Num 5", "Num 6", "", "Num 1", "Num 2", "Num 3", "Num Enter",
                "Num 0", "", "Num .", ""};
        int[] keys = {
                KeyEvent.KEYCODE_NUMPAD_DIVIDE, KeyEvent.KEYCODE_NUMPAD_MULTIPLY,
                KeyEvent.KEYCODE_NUMPAD_SUBTRACT, 0,
                KeyEvent.KEYCODE_NUMPAD_7, KeyEvent.KEYCODE_NUMPAD_8,
                KeyEvent.KEYCODE_NUMPAD_9, KeyEvent.KEYCODE_NUMPAD_ADD,
                KeyEvent.KEYCODE_NUMPAD_4, KeyEvent.KEYCODE_NUMPAD_5,
                KeyEvent.KEYCODE_NUMPAD_6, 0,
                KeyEvent.KEYCODE_NUMPAD_1, KeyEvent.KEYCODE_NUMPAD_2,
                KeyEvent.KEYCODE_NUMPAD_3, KeyEvent.KEYCODE_NUMPAD_ENTER,
                0, 0, KeyEvent.KEYCODE_NUMPAD_DOT, 0,
        };
        for (int i = 0; i < keys.length; i++) {
            if (keys[i] == 0)
                continue;
            // "Num 0" takes two cells on the last row
            if (i == 16) {
                float x = gridLeft;
                float y = gridTop + 4 * cell;
                addEntry(new RectF(x + dp(4f), y + dp(4f), x + 2 * cell - dp(4f),
                        y + cell - dp(4f)), KeyCatalog.numpad("Num 0", keys[i]), 0);
                continue;
            }
            // "+" and "Enter" are taller, matching the numpad drawing
            int col = i % 4;
            int row = i / 4;
            float x = gridLeft + col * cell;
            float y = gridTop + row * cell;
            float h = cell;
            if (i == 7)
                h = cell * 2f;
            if (i == 15)
                h = cell * 2f;
            addEntry(new RectF(x + dp(4f), y + dp(4f), x + cell - dp(4f), y + h - dp(4f)),
                    KeyCatalog.numpad(labels[i], keys[i]), 0);
        }
        // keep the labels row index aligned: the loop's "+" at i=7 spans rows 1-2, so the
        // grid's next row starts where the plain grid would
    }

    // ---- drawing -------------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (layoutDirty)
            relayout();
        canvas.drawColor(Ui.BG_BASE);
        float left = insetLeft + dp(16f);
        float top = insetTop + dp(10f);
        float headerH = dp(48f);
        float baseline = top + headerH * 0.5f - (text.getFontMetrics().ascent
                + text.getFontMetrics().descent) * 0.5f;
        text.setColor(Ui.TEXT_PRIMARY);
        text.setTextSize(dp(19f));
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("Add button", left, baseline, text);
        text.setTextAlign(Paint.Align.CENTER);

        // tabs
        drawTab(canvas, tabKeyboard, "Keyboard", tab == 0);
        drawTab(canvas, tabNav, "Navigation & Numpad", tab == 1);

        // close button
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(pressedClose ? Ui.CONTROL_SURFACE_PRESSED : Ui.CONTROL_SURFACE);
        canvas.drawRoundRect(closeRect, dp(8f), dp(8f), fill);
        stroke.setColor(Ui.BORDER_CONTROL);
        stroke.setStrokeWidth(dp(1f));
        canvas.drawRoundRect(closeRect.left + dp(0.5f), closeRect.top + dp(0.5f),
                closeRect.right - dp(0.5f), closeRect.bottom - dp(0.5f), dp(8f), dp(8f), stroke);
        text.setColor(Ui.TEXT_PRIMARY);
        text.setTextSize(dp(20f));
        float cx = closeRect.centerX();
        float cy = closeRect.centerY();
        canvas.drawText("×", cx, cy - (text.getFontMetrics().ascent
                + text.getFontMetrics().descent) * 0.5f, text);

        if (tab == 0) {
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(Ui.DIALOG_SURFACE);
            canvas.drawRoundRect(mousePanel, dp(12f), dp(12f), fill);
            stroke.setColor(Ui.BORDER_SUBTLE);
            stroke.setStrokeWidth(dp(1f));
            canvas.drawRoundRect(mousePanel.left + dp(0.5f), mousePanel.top + dp(0.5f),
                    mousePanel.right - dp(0.5f), mousePanel.bottom - dp(0.5f),
                    dp(12f), dp(12f), stroke);
            text.setColor(Ui.TEXT_PRIMARY);
            text.setTextSize(dp(14f));
            canvas.drawText("Mouse", mousePanel.centerX(),
                    mousePanel.top + dp(18f), text);
        } else {
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(Ui.DIALOG_SURFACE);
            canvas.drawRoundRect(numpadArea, dp(12f), dp(12f), fill);
            stroke.setColor(Ui.BORDER_SUBTLE);
            stroke.setStrokeWidth(dp(1f));
            canvas.drawRoundRect(numpadArea.left + dp(0.5f), numpadArea.top + dp(0.5f),
                    numpadArea.right - dp(0.5f), numpadArea.bottom - dp(0.5f),
                    dp(12f), dp(12f), stroke);
        }

        for (Entry e : entries) {
            if (e.kind != 0)
                continue;
            drawKey(canvas, e.rect, e.cap, e == pressed);
        }
    }

    private void drawTab(Canvas canvas, RectF rect, String label, boolean selected) {
        boolean pressedNow = selected ? false : (pressedTab == (selected ? 0 : 1));
        fill.setStyle(Paint.Style.FILL);
        if (selected) {
            fill.setColor(Ui.TAB_ACTIVE);
        } else {
            fill.setColor(pressedNow ? Ui.TAB_PRESSED : Ui.TAB_INACTIVE);
        }
        canvas.drawRoundRect(rect, dp(9f), dp(9f), fill);
        if (!selected) {
            stroke.setColor(Ui.BORDER_CONTROL);
            stroke.setStrokeWidth(dp(1f));
            canvas.drawRoundRect(rect.left + dp(0.5f), rect.top + dp(0.5f),
                    rect.right - dp(0.5f), rect.bottom - dp(0.5f), dp(9f), dp(9f), stroke);
        }
        text.setTextSize(dp(14f));
        text.setColor(selected ? Ui.TEXT_ON_LIGHT : Ui.TEXT_TAB_INACTIVE);
        Paint.FontMetrics fm = text.getFontMetrics();
        canvas.drawText(label, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) * 0.5f,
                text);
    }

    private void drawKey(Canvas canvas, RectF rect, KeyCatalog.KeyCap cap, boolean pressed) {
        float min = Math.min(rect.width(), rect.height());
        float radius = Math.min(min * 0.20f, dp(12f));
        fill.setStyle(Paint.Style.FILL);
        if (cap.dark)
            fill.setColor(pressed ? Ui.DIALOG_SURFACE : Ui.BG_BASE);
        else
            fill.setColor(pressed ? Ui.CONTROL_SURFACE_PRESSED : Ui.CONTROL_SURFACE);
        canvas.drawRoundRect(rect, radius, radius, fill);
        stroke.setColor(Ui.BORDER_SUBTLE);
        stroke.setStrokeWidth(dp(1f));
        canvas.drawRoundRect(rect.left + dp(0.5f), rect.top + dp(0.5f),
                rect.right - dp(0.5f), rect.bottom - dp(0.5f), radius, radius, stroke);

        if (cap.icon != KeyCatalog.ICON_NONE) {
            drawIcon(canvas, rect, cap.icon, Ui.TEXT_PRIMARY);
            return;
        }
        text.setColor(Ui.TEXT_PRIMARY);
        if (cap.shift != null && cap.shift.length() > 0) {
            smallText.setColor(Ui.TEXT_MUTED);
            smallText.setTextSize(Math.min(dp(10f), min * 0.20f));
            Paint.FontMetrics sm = smallText.getFontMetrics();
            canvas.drawText(cap.shift, rect.centerX(), rect.top + rect.height() * 0.28f
                    - (sm.ascent + sm.descent) * 0.5f, smallText);
            text.setTextSize(Math.min(dp(15f), min * 0.34f));
            Paint.FontMetrics fm = text.getFontMetrics();
            canvas.drawText(cap.label, rect.centerX(), rect.top + rect.height() * 0.66f
                    - (fm.ascent + fm.descent) * 0.5f, text);
            return;
        }
        String label = cap.label;
        float size = Math.min(dp(15f), min * 0.34f);
        text.setTextSize(size);
        while (text.measureText(label) > rect.width() - dp(8f) && size > dp(8f)) {
            size -= dp(0.5f);
            text.setTextSize(size);
        }
        Paint.FontMetrics fm = text.getFontMetrics();
        canvas.drawText(label, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) * 0.5f,
                text);
    }

    private void drawIcon(Canvas canvas, RectF rect, int icon, int color) {
        float min = Math.min(rect.width(), rect.height());
        float cx = rect.centerX();
        float cy = rect.centerY();
        stroke.setColor(color);
        stroke.setStrokeWidth(Math.max(dp(1.8f), min * 0.09f));
        if (icon == KeyCatalog.ICON_BACKSPACE) {
            float w = min * 0.28f;
            float h = min * 0.20f;
            path.reset();
            path.moveTo(cx + w, cy - h);
            path.lineTo(cx - w * 0.45f, cy - h);
            path.lineTo(cx - w, cy);
            path.lineTo(cx - w * 0.45f, cy + h);
            path.lineTo(cx + w, cy + h);
            path.close();
            stroke.setStyle(Paint.Style.STROKE);
            canvas.drawPath(path, stroke);
            float arm = min * 0.09f;
            canvas.drawLine(cx - arm, cy - arm, cx + arm, cy + arm, stroke);
            canvas.drawLine(cx + arm, cy - arm, cx - arm, cy + arm, stroke);
            return;
        }
        float dx = icon == KeyCatalog.ICON_LEFT ? -1f : (icon == KeyCatalog.ICON_RIGHT ? 1f : 0f);
        float dy = icon == KeyCatalog.ICON_UP ? -1f : (icon == KeyCatalog.ICON_DOWN ? 1f : 0f);
        float reach = min * 0.25f;
        float head = min * 0.16f;
        stroke.setStyle(Paint.Style.STROKE);
        canvas.drawLine(cx - dx * reach, cy - dy * reach, cx + dx * reach * 0.7f,
                cy + dy * reach * 0.7f, stroke);
        canvas.drawLine(cx + dx * reach, cy + dy * reach, cx + dx * reach - dx * head - dy * head,
                cy + dy * reach - dy * head - dx * head, stroke);
        canvas.drawLine(cx + dx * reach, cy + dy * reach, cx + dx * reach - dx * head + dy * head,
                cy + dy * reach - dy * head + dx * head, stroke);
    }

    // ---- touch ---------------------------------------------------------

    private Entry entryAt(float x, float y) {
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry e = entries.get(i);
            if (e.rect.contains(x, y))
                return e;
        }
        return null;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (layoutDirty)
            relayout();
        float x = event.getX();
        float y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                hot = entryAt(x, y);
                pressed = hot;
                pressedTab = tabKeyboard.contains(x, y) ? 0
                        : (tabNav.contains(x, y) ? 1 : -1);
                pressedClose = closeRect.contains(x, y);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                Entry now = entryAt(x, y);
                int nowTab = tabKeyboard.contains(x, y) ? 0
                        : (tabNav.contains(x, y) ? 1 : -1);
                boolean nowClose = closeRect.contains(x, y);
                if (now != hot || nowTab != pressedTab || nowClose != pressedClose) {
                    hot = now;
                    pressed = now;
                    pressedTab = nowTab;
                    pressedClose = nowClose;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                Entry up = entryAt(x, y);
                boolean clickKey = hot != null && up == hot;
                int upTab = tabKeyboard.contains(x, y) ? 0
                        : (tabNav.contains(x, y) ? 1 : -1);
                boolean upClose = closeRect.contains(x, y);
                Entry chosen = clickKey ? hot : null;
                boolean close = pressedClose && upClose;
                int chosenTab = pressedTab != -1 && pressedTab == upTab ? upTab : -1;
                resetTouch();
                if (close) {
                    if (listener != null)
                        listener.onClose();
                } else if (chosenTab != -1) {
                    if (tab != chosenTab) {
                        tab = chosenTab;
                        layoutDirty = true;
                    }
                    invalidate();
                } else if (chosen != null && chosen.kind == 0) {
                    if (listener != null)
                        listener.onPick(chosen.cap);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                resetTouch();
                return true;
            default:
                return true;
        }
    }

    private void resetTouch() {
        hot = null;
        pressed = null;
        pressedTab = -1;
        pressedClose = false;
        invalidate();
    }
}
