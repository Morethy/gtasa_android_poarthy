package mu.alma.gtasa.port;

import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.app.AlertDialog;
import android.view.Choreographer;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.RelativeLayout;
import android.widget.TextView;

import org.libsdl.app.SDLActivity;

/**
 * SDL's activity with the on-screen gamepad on top. The launcher (GateActivity)
 * writes the player's settings to SharedPreferences and to launcher.conf, which
 * the native entry point reads before starting the game.
 */
public class GameActivity extends SDLActivity implements SensorEventListener {

    private static final float GYRO_MOUSE_PER_RADIAN = 180f;
    private static final float GYRO_DEADZONE = 0.008f;
    private static final int GYRO_SENSOR_PERIOD_US = 10000;
    private static final long GYRO_ROTATION_CHECK_NS = 100000000L;

    private TouchControlsView controls;
    private TextView fpsView;
    private AlertDialog missionDialog;
    private boolean missionDialogAnswered;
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashReporter.install(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        SharedPreferences prefs = getSharedPreferences(LauncherSettings.PREFS, MODE_PRIVATE);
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
                    prefs.getBoolean(LauncherSettings.KEY_JOYSTICK, false),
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
            fpsView.setTextColor(0xFFF3D27A);
            fpsView.setTextSize(12);
            fpsView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            fpsView.setShadowLayer(2f, 0f, 0f, Color.BLACK);
            fpsView.setPadding((int) (7 * density), (int) (2 * density),
                    (int) (7 * density), (int) (2 * density));
            GradientDrawable fpsBackground = new GradientDrawable();
            fpsBackground.setColor(0x99101418);
            fpsBackground.setCornerRadius(5 * density);
            fpsBackground.setStroke((int) Math.max(1, density), 0x66F3D27A);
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
        stopGyro();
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
    }

    @Override
    protected void onDestroy() {
        stopGyro();
        fpsHandler.removeCallbacks(fpsTick);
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
        return super.onUnhandledMessage(command, param);
    }

    private void showMissionDialog(int failures, boolean canSkip) {
        dismissMissionDialog();
        if (isFinishing() || isDestroyed())
            return;

        missionDialogAnswered = false;
        String message = failures <= 1
                ? "Retry the mission from its start?"
                : "Failed " + failures + " times. Retry the mission from its start?";

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("Mission failed")
                .setMessage(message)
                .setCancelable(true)
                .setPositiveButton("Retry", (dialog, which) -> {
                    missionDialogAnswered = true;
                    nativeMissionRetry();
                })
                .setNegativeButton("Not now", (dialog, which) -> {
                    missionDialogAnswered = true;
                    nativeMissionDismiss();
                });
        if (canSkip)
            builder.setNeutralButton("Skip mission", (dialog, which) -> {
                missionDialogAnswered = true;
                nativeMissionSkip();
            });

        missionDialog = builder.create();
        missionDialog.setOnDismissListener(dialog -> {
            if (!missionDialogAnswered)
                nativeMissionDismiss();
            missionDialog = null;
        });
        missionDialog.show();
    }

    private void dismissMissionDialog() {
        if (missionDialog != null) {
            missionDialogAnswered = true;
            missionDialog.dismiss();
            missionDialog = null;
        }
    }

    private static native void nativeSetPaused(boolean paused);

    private static native int nativeFrameRate();

    private static native void nativeMissionRetry();

    private static native void nativeMissionSkip();

    private static native void nativeMissionDismiss();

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
        SDLActivity.onNativeKeyDown(KeyEvent.KEYCODE_ESCAPE);
        SDLActivity.onNativeKeyUp(KeyEvent.KEYCODE_ESCAPE);
    }
}
