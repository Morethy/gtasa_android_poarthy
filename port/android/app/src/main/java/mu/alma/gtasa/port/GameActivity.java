package mu.alma.gtasa.port;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import mu.alma.gtasa.port.ui.Ui;

import org.libsdl.app.SDLActivity;

/**
 * SDL's activity with the on-screen gamepad on top. The launcher (GateActivity)
 * writes the player's settings to SharedPreferences and to launcher.conf, which
 * the native entry point reads before starting the game.
 */
public class GameActivity extends SDLActivity implements SensorEventListener, ScreenRecorder.Listener {

    private static final float GYRO_MOUSE_PER_RADIAN = 180f;
    private static final float GYRO_DEADZONE = 0.008f;
    private static final int GYRO_SENSOR_PERIOD_US = 10000;
    private static final long GYRO_ROTATION_CHECK_NS = 100000000L;
    private static final long MISSION_AUTO_CLOSE_MS = 10000L;
    private static final long MISSION_TICK_MS = 50L;
    private static final int REQUEST_RECORD_STORAGE = 41;

    private TouchControlsView controls;
    private TextView fpsView;
    private CheatMenu cheatMenu;
    private boolean cheatsEnabled;
    private ScreenRecorder recorder;
    private TextView recorderView;
    private boolean recordPermissionRequested;
    private LinearLayout missionCard;
    private MissionProgressView missionProgress;
    private final Handler missionHandler = new Handler(Looper.getMainLooper());
    private long missionRemainingMs;
    private long missionDeadlineMs;
    private boolean gyroEnabled;
    private float gyroSensitivityX;
    private float gyroSensitivityY;
    private boolean gyroInvertX;
    private boolean gyroInvertY;
    private SensorManager gyroSensorManager;
    private Sensor gyroSensor;
    private boolean gyroRegistered;
    private boolean aiming;
    private boolean resumed;
    private boolean gyroFramePosted;
    private Choreographer gyroChoreographer;
    private Display gyroDisplay;
    private float gyroPitch, gyroYaw;
    private long gyroLastTimestamp;
    private long gyroRotationChecked;
    private int gyroRotation = Surface.ROTATION_0;
    private float gyroRemX, gyroRemY;
    private final Choreographer.FrameCallback gyroFrame = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            gyroFramePosted = false;
            sendGyroTurn();
        }
    };

    private final Handler fpsHandler = new Handler(Looper.getMainLooper());
    private final Runnable fpsTick = new Runnable() {
        @Override
        public void run() {
            if (fpsView != null) {
                int fps = nativeFrameRate();
                if (fps > 0) {
                    String text = fps + " FPS";
                    if (!text.contentEquals(fpsView.getText()))
                        fpsView.setText(text);
                }
            }
            fpsHandler.postDelayed(this, 1000);
        }
    };
    private final Runnable missionTick = new Runnable() {
        @Override
        public void run() {
            if (missionCard == null)
                return;
            long remaining = missionDeadlineMs - SystemClock.uptimeMillis();
            if (remaining <= 0L) {
                missionRemainingMs = 0L;
                if (missionProgress != null)
                    missionProgress.setProgress(0f);
                answerMission(0);
                return;
            }
            missionRemainingMs = remaining;
            if (missionProgress != null)
                missionProgress.setProgress(remaining / (float) MISSION_AUTO_CLOSE_MS);
            missionHandler.postDelayed(this, MISSION_TICK_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.init(this);
        CrashReporter.install(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        SharedPreferences prefs = getSharedPreferences(LauncherSettings.PREFS, MODE_PRIVATE);
        cheatsEnabled = prefs.getBoolean(LauncherSettings.KEY_CHEATS, false);
        nativeSetCheatsEnabled(cheatsEnabled);
        gyroEnabled = prefs.getBoolean(LauncherSettings.KEY_GYRO, false);
        gyroSensitivityX = clampSensitivity(
                prefs.getInt(LauncherSettings.KEY_GYRO_SENSITIVITY_X, 100)) / 100f;
        gyroSensitivityY = clampSensitivity(
                prefs.getInt(LauncherSettings.KEY_GYRO_SENSITIVITY_Y, 100)) / 100f;
        gyroInvertX = prefs.getBoolean(LauncherSettings.KEY_GYRO_INVERT_X, false);
        gyroInvertY = prefs.getBoolean(LauncherSettings.KEY_GYRO_INVERT_Y, false);
        gyroChoreographer = Choreographer.getInstance();
        gyroDisplay = getWindowManager().getDefaultDisplay();
        gyroSensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (gyroSensorManager != null)
            gyroSensor = gyroSensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        if (mLayout != null && prefs.getBoolean(LauncherSettings.KEY_CONTROLS, true)) {
            controls = new TouchControlsView(this, TouchLayout.load(prefs),
                    prefs.getBoolean(LauncherSettings.KEY_JOYSTICK, true),
                    prefs.getInt(LauncherSettings.KEY_LOOK_SENSITIVITY, 100) / 100f,
                    prefs.getBoolean(LauncherSettings.KEY_LOOK_INVERT_X, false),
                    prefs.getBoolean(LauncherSettings.KEY_LOOK_INVERT_Y, false));
            mLayout.addView(controls,
                    new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
        }

        // the frame rate, in the corner the game keeps free (the money is top right,
        // the radar bottom left)
        if (mLayout != null && prefs.getBoolean(LauncherSettings.KEY_FPS, true)) {
            float density = getResources().getDisplayMetrics().density;
            fpsView = new TextView(this);
            fpsView.setText("-- FPS");
            fpsView.setTextColor(Ui.TEXT_PRIMARY);
            fpsView.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(12f));
            fpsView.setTypeface(Ui.MONO_MEDIUM, Typeface.NORMAL);
            fpsView.setShadowLayer(2f, 0f, 0f, Color.BLACK);
            fpsView.setPadding((int) (8 * density), (int) (3 * density),
                    (int) (8 * density), (int) (3 * density));
            GradientDrawable fpsBackground = Ui.rounded(0xCC1A1A1A, 0x993B3B3B, 8f, 1f);
            fpsView.setBackground(fpsBackground);
            RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            params.addRule(RelativeLayout.ALIGN_PARENT_LEFT);
            params.leftMargin = (int) (8 * density);
            params.topMargin = (int) (6 * density);
            fpsView.setGravity(Gravity.START);
            mLayout.addView(fpsView, params);
        }

        recorder = new ScreenRecorder(this, this);
        if (mLayout != null) {
            float density = getResources().getDisplayMetrics().density;
            recorderView = new TextView(this);
            recorderView.setText("REC");
            recorderView.setTextColor(Color.WHITE);
            recorderView.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(12f));
            recorderView.setTypeface(Ui.SANS_SEMIBOLD, Typeface.NORMAL);
            recorderView.setIncludeFontPadding(false);
            recorderView.setPadding((int) (8 * density), (int) (3 * density),
                    (int) (8 * density), (int) (3 * density));
            recorderView.setBackground(Ui.rounded(0xCCD32F2F, 0x99FF6B6B, 8f, 1f));
            recorderView.setVisibility(View.GONE);
            RelativeLayout.LayoutParams recParams = new RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            recParams.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            recParams.addRule(RelativeLayout.CENTER_HORIZONTAL);
            recParams.topMargin = (int) (6 * density);
            mLayout.addView(recorderView, recParams);
        }
        if (mLayout != null && cheatsEnabled)
            cheatMenu = new CheatMenu(this, (RelativeLayout) mLayout, fpsView != null);
    }

    @Override
    public void onRecorderActiveChanged(boolean active) {
        if (recorderView != null)
            recorderView.setVisibility(active ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onRecorderPermissionRequired() {
        if (recordPermissionRequested || Build.VERSION.SDK_INT > 29)
            return;
        recordPermissionRequested = true;
        requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_RECORD_STORAGE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RECORD_STORAGE) {
            recordPermissionRequested = false;
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Toast.makeText(this, granted ? "Storage permission granted. Press F9 to record."
                    : "Screen recording is off: storage permission was denied.", Toast.LENGTH_LONG).show();
        }
    }

    private static int clampSensitivity(int value) {
        return Math.max(30, Math.min(250, value));
    }

    private void startGyro() {
        if (!resumed || !gyroEnabled || gyroSensorManager == null || gyroSensor == null || gyroRegistered)
            return;
        gyroPitch = gyroYaw = 0f;
        gyroLastTimestamp = 0;
        gyroRotationChecked = 0;
        gyroRotation = displayRotation();
        gyroRemX = gyroRemY = 0f;
        gyroRegistered = gyroSensorManager.registerListener(this, gyroSensor,
                GYRO_SENSOR_PERIOD_US, fpsHandler);
        if (gyroRegistered) {
            gyroFramePosted = false;
            gyroChoreographer.removeFrameCallback(gyroFrame);
        }
    }

    private void stopGyro() {
        if (gyroRegistered) {
            gyroSensorManager.unregisterListener(this);
            gyroRegistered = false;
        }
        gyroFramePosted = false;
        if (gyroChoreographer != null)
            gyroChoreographer.removeFrameCallback(gyroFrame);
        gyroPitch = gyroYaw = 0f;
        gyroRemX = gyroRemY = 0f;
    }

    private void setAiming(boolean value) {
        aiming = value;
        if (value)
            startGyro();
        else
            stopGyro();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        gyroRotation = displayRotation();
        gyroPitch = gyroYaw = 0f;
        gyroRemX = gyroRemY = 0f;
    }

    @SuppressWarnings("deprecation")
    private int displayRotation() {
        return gyroDisplay == null ? Surface.ROTATION_0 : gyroDisplay.getRotation();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!aiming || !gyroRegistered || event.sensor.getType() != Sensor.TYPE_GYROSCOPE)
            return;
        if (event.timestamp - gyroRotationChecked > GYRO_ROTATION_CHECK_NS) {
            gyroRotationChecked = event.timestamp;
            int rotation = displayRotation();
            if (rotation != gyroRotation) {
                gyroRotation = rotation;
                gyroPitch = gyroYaw = 0f;
                gyroRemX = gyroRemY = 0f;
            }
        }
        long last = gyroLastTimestamp;
        gyroLastTimestamp = event.timestamp;
        float seconds = (event.timestamp - last) * 1e-9f;
        if (last == 0 || seconds <= 0f || seconds > 0.1f)
            return;
        float turnScreenX, turnScreenY;
        switch (gyroRotation) {
            case Surface.ROTATION_90:
                turnScreenX = -event.values[1];
                turnScreenY = event.values[0];
                break;
            case Surface.ROTATION_270:
                turnScreenX = event.values[1];
                turnScreenY = -event.values[0];
                break;
            case Surface.ROTATION_180:
                turnScreenX = -event.values[0];
                turnScreenY = -event.values[1];
                break;
            case Surface.ROTATION_0:
            default:
                turnScreenX = event.values[0];
                turnScreenY = event.values[1];
                break;
        }
        if (Math.abs(turnScreenX) < GYRO_DEADZONE)
            turnScreenX = 0f;
        if (Math.abs(turnScreenY) < GYRO_DEADZONE)
            turnScreenY = 0f;
        if (turnScreenX == 0f && turnScreenY == 0f)
            return;
        gyroPitch += turnScreenX * seconds;
        gyroYaw += turnScreenY * seconds;
        if (!gyroFramePosted && gyroChoreographer != null) {
            gyroFramePosted = true;
            gyroChoreographer.postFrameCallback(gyroFrame);
        }
    }

    private void sendGyroTurn() {
        float pitch = gyroPitch;
        float yaw = gyroYaw;
        gyroPitch = gyroYaw = 0f;
        float dx = yaw * GYRO_MOUSE_PER_RADIAN * gyroSensitivityX;
        float dy = pitch * GYRO_MOUSE_PER_RADIAN * gyroSensitivityY;
        if (gyroInvertX)
            dx = -dx;
        if (gyroInvertY)
            dy = -dy;
        dx += gyroRemX;
        dy += gyroRemY;
        int ix = (int) dx;
        int iy = (int) dy;
        gyroRemX = dx - ix;
        gyroRemY = dy - iy;
        if (ix != 0 || iy != 0)
            SDLActivity.onNativeMouse(0, 2, ix, iy, true);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    @Override
    protected void onPause() {
        resumed = false;
        if (controls != null)
            controls.releaseAll();
        if (cheatMenu != null)
            cheatMenu.onPause();
        stopGyro();
        pauseMissionCountdown();
        if (recorder != null)
            recorder.stopForPause();
        if (recorderView != null)
            recorderView.setVisibility(View.GONE);
        // Before Android destroys the window's surface: the render thread lets go of
        // the GL context here, and takes the new surface back in onResume. A context
        // still bound to the destroyed surface is what made the game come back black.
        nativeSetPaused(true);
        fpsHandler.removeCallbacks(fpsTick);
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        nativeSetPaused(false);
        if (aiming)
            startGyro();
        if (fpsView != null) {
            fpsHandler.removeCallbacks(fpsTick);
            fpsHandler.postDelayed(fpsTick, 1000);
        }
        resumeMissionCountdown();
    }

    @Override
    protected void onDestroy() {
        stopGyro();
        if (recorder != null)
            recorder.stopForPause();
        if (cheatMenu != null)
            cheatMenu.destroy();
        nativeSetCheatsEnabled(false);
        fpsHandler.removeCallbacks(fpsTick);
        missionHandler.removeCallbacks(missionTick);
        super.onDestroy();
    }

    /**
     * The game reports where the player is (on foot, driving, in a menu) through
     * SDL_AndroidSendMessage from the port's frame loop, so the on-screen pad can
     * change with it. The constant is SDLActivity's COMMAND_USER + 1.
     */
    @Override
    protected boolean onUnhandledMessage(int command, Object param) {
        if (command == COMMAND_USER + 1 && param instanceof Integer) {
            int state = (Integer) param;
            if (controls != null)
                controls.setGameState((state & 1) != 0, (state & 256) != 0, (state & 2) != 0,
                        (state & 4) != 0, (state & 8) != 0, (state & 16) != 0, (state & 32) != 0);
            setAiming((state & 128) != 0);
            return true;
        }
        // The game reports a failed mission: (failures << 1) | skipAvailable, or
        // 0 when the prompt must go away. See platform/mission_tools.cpp.
        if (command == COMMAND_USER + 2 && param instanceof Integer) {
            int value = (Integer) param;
            if (value == 0)
                dismissMissionDialog();
            else
                showMissionDialog(value >> 1, (value & 1) != 0);
            return true;
        }
        // The game reports the cheat menu state. See platform/cheat_tools.cpp.
        if (command == COMMAND_USER + 3 && param instanceof Integer) {
            if (cheatMenu != null)
                cheatMenu.onState((Integer) param);
            return true;
        }
        if (command == COMMAND_USER + 4 && param instanceof Integer) {
            if (cheatMenu != null)
                cheatMenu.onState2((Integer) param);
            return true;
        }
        // F9 toggles the screen recorder. See platform/screen_recorder.cpp.
        if (command == COMMAND_USER + 5) {
            if (recorder != null)
                recorder.toggle();
            return true;
        }
        return super.onUnhandledMessage(command, param);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showMissionDialog(int failures, boolean canSkip) {
        dismissMissionDialog();
        if (mLayout == null || isFinishing() || isDestroyed())
            return;
        String message = failures <= 1
                ? "Retry the mission from its start?"
                : "Failed " + failures + " times. Retry the mission from its start?";
        missionCard = buildMissionCard(message, canSkip);

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int cardWidth = Math.min(Math.max(Math.round(screenWidth * 0.27f), dp(220f)), dp(300f));
        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        lp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
        final int baseTop = dp(18f);
        final int baseRight = Math.round(screenWidth * 0.23f);
        lp.topMargin = baseTop;
        lp.rightMargin = baseRight;
        missionCard.setOnApplyWindowInsetsListener((view, insets) -> {
            lp.topMargin = baseTop + insets.getSystemWindowInsetTop();
            lp.rightMargin = baseRight + insets.getSystemWindowInsetRight();
            view.setLayoutParams(lp);
            return insets;
        });
        mLayout.addView(missionCard, lp);

        missionRemainingMs = MISSION_AUTO_CLOSE_MS;
        missionDeadlineMs = SystemClock.uptimeMillis() + MISSION_AUTO_CLOSE_MS;
        if (missionProgress != null)
            missionProgress.setProgress(1f);
        missionHandler.removeCallbacks(missionTick);
        missionHandler.postDelayed(missionTick, MISSION_TICK_MS);

        if (Ui.animationsEnabled(this)) {
            missionCard.setAlpha(0f);
            missionCard.setTranslationX(dp(24f));
            missionCard.animate().alpha(1f).translationX(0f).setDuration(200L).start();
        }
    }

    private LinearLayout buildMissionCard(String message, boolean canSkip) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setBackground(Ui.rounded(Ui.MENU_PANEL, Ui.BORDER, 18f, 1f));
        card.setElevation(dp(8f));
        card.setPadding(dp(14f), dp(12f), dp(14f), dp(14f));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.TOP);
        header.addView(new MissionIconView(this),
                new LinearLayout.LayoutParams(dp(26f), dp(26f)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textsLp.leftMargin = dp(10f);
        header.addView(texts, textsLp);

        TextView title = new TextView(this);
        title.setText("Mission failed");
        title.setTextColor(Ui.TEXT_PRIMARY);
        title.setTypeface(Ui.SANS_SEMIBOLD, Typeface.NORMAL);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(16f));
        title.setIncludeFontPadding(false);
        texts.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView body = new TextView(this);
        body.setText(message);
        body.setTextColor(Ui.TEXT_SECONDARY);
        body.setTypeface(Ui.SANS_REGULAR, Typeface.NORMAL);
        body.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(12.5f));
        body.setIncludeFontPadding(false);
        body.setLineSpacing(Ui.dp(2f), 1.2f);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(3f);
        texts.addView(body, bodyLp);

        card.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(12f);
        card.addView(buttons, rowLp);

        TextView retry = missionButton("Retry", 1);
        retry.setOnClickListener(v -> answerMission(1));
        LinearLayout.LayoutParams retryLp = new LinearLayout.LayoutParams(
                0, dp(34f), canSkip ? 0.86f : 1.05f);
        buttons.addView(retry, retryLp);

        if (canSkip) {
            TextView skip = missionButton("Skip mission", 2);
            skip.setOnClickListener(v -> answerMission(2));
            LinearLayout.LayoutParams skipLp = new LinearLayout.LayoutParams(
                    0, dp(34f), 1.36f);
            skipLp.leftMargin = dp(6f);
            buttons.addView(skip, skipLp);
        }

        TextView notNow = missionButton("Not now", 3);
        notNow.setOnClickListener(v -> answerMission(0));
        LinearLayout.LayoutParams notNowLp = new LinearLayout.LayoutParams(
                0, dp(34f), canSkip ? 0.78f : 0.95f);
        notNowLp.leftMargin = dp(6f);
        buttons.addView(notNow, notNowLp);

        missionProgress = new MissionProgressView(this);
        LinearLayout.LayoutParams progressLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3f));
        progressLp.topMargin = dp(12f);
        card.addView(missionProgress, progressLp);
        return card;
    }

    private TextView missionButton(String label, int style) {
        TextView button = new TextView(this);
        button.setText(label);
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setIncludeFontPadding(false);
        button.setTypeface(Ui.SANS_SEMIBOLD, Typeface.NORMAL);
        button.setTextSize(TypedValue.COMPLEX_UNIT_PX, Ui.sp(12f));
        if (style == 1) {
            button.setTextColor(Ui.TEXT_ON_LIGHT);
            button.setBackground(Ui.rounded(Ui.BTN_PRIMARY, 0, 17f, 0f));
        } else if (style == 2) {
            button.setTextColor(Ui.TEXT_PRIMARY);
            button.setBackground(Ui.rounded(Ui.BTN_SECONDARY, 0, 17f, 0f));
        } else {
            button.setTextColor(Ui.TEXT_SECONDARY);
            button.setBackground(null);
        }
        return button;
    }

    private void answerMission(int action) {
        if (missionCard == null)
            return;
        removeMissionCard();
        if (action == 1)
            nativeMissionRetry();
        else if (action == 2)
            nativeMissionSkip();
        else
            nativeMissionDismiss();
    }

    private void dismissMissionDialog() {
        removeMissionCard();
    }

    private void removeMissionCard() {
        missionHandler.removeCallbacks(missionTick);
        missionRemainingMs = 0L;
        if (missionCard != null) {
            missionCard.animate().cancel();
            ViewGroup parent = (ViewGroup) missionCard.getParent();
            if (parent != null)
                parent.removeView(missionCard);
            missionCard = null;
        }
        missionProgress = null;
    }

    private void pauseMissionCountdown() {
        missionHandler.removeCallbacks(missionTick);
        if (missionCard != null)
            missionRemainingMs = Math.max(0L, missionDeadlineMs - SystemClock.uptimeMillis());
    }

    private void resumeMissionCountdown() {
        if (missionCard == null)
            return;
        missionDeadlineMs = SystemClock.uptimeMillis() + missionRemainingMs;
        missionHandler.removeCallbacks(missionTick);
        missionHandler.post(missionTick);
    }

    private static final class MissionIconView extends View {
        private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        MissionIconView(Context context) {
            super(context);
            circlePaint.setColor(0xFFB23A32);
            crossPaint.setColor(0xFFEFEFEF);
            crossPaint.setStyle(Paint.Style.STROKE);
            crossPaint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float radius = Math.min(w, h) * 0.5f;
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            canvas.drawCircle(cx, cy, radius, circlePaint);
            float arm = radius * 0.34f;
            crossPaint.setStrokeWidth(radius * 0.20f);
            canvas.drawLine(cx - arm, cy - arm, cx + arm, cy + arm, crossPaint);
            canvas.drawLine(cx + arm, cy - arm, cx - arm, cy + arm, crossPaint);
        }
    }

    private static final class MissionProgressView extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float progress = 1f;

        MissionProgressView(Context context) {
            super(context);
            trackPaint.setColor(0xFF444444);
            fillPaint.setColor(0xFFEFEFEF);
        }

        void setProgress(float value) {
            float clamped = Math.max(0f, Math.min(1f, value));
            if (clamped == progress)
                return;
            progress = clamped;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f)
                return;
            float radius = h * 0.5f;
            rect.set(0f, 0f, w, h);
            canvas.drawRoundRect(rect, radius, radius, trackPaint);
            float filled = w * progress;
            if (filled > 0f) {
                rect.set(0f, 0f, filled, h);
                canvas.drawRoundRect(rect, radius, radius, fillPaint);
            }
        }
    }

    private static native void nativeSetPaused(boolean paused);

    private static native int nativeFrameRate();

    private static native void nativeMissionRetry();

    private static native void nativeMissionSkip();

    private static native void nativeMissionDismiss();

    static native void nativeSetCheatsEnabled(boolean enabled);

    static native void nativeCheatCommand(int command, int arg);

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus && controls != null)
            controls.releaseAll();
    }

    /**
     * Back pauses the game (Escape, as on the PC) instead of killing it on a
     * stray press; the game's own menu quits it.
     */
    @Override
    public void onBackPressed() {
        if (cheatMenu != null && cheatMenu.isOpen()) {
            cheatMenu.close();
            return;
        }
        SDLActivity.onNativeKeyDown(KeyEvent.KEYCODE_ESCAPE);
        SDLActivity.onNativeKeyUp(KeyEvent.KEYCODE_ESCAPE);
    }
}
