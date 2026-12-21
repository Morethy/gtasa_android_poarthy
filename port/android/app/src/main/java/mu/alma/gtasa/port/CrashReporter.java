package mu.alma.gtasa.port;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Writes Java crashes to the same port.log as native crashes. */
final class CrashReporter {
    private static final String TAG = "gtasa-crash";
    private static boolean installed;

    private CrashReporter() {
    }

    static synchronized void install(Context context) {
        if (installed)
            return;
        installed = true;
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                writeReport(app, thread, error);
            } catch (Throwable ignored) {
                // the original handler still runs below
            }
            if (previous != null)
                previous.uncaughtException(thread, error);
            else {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(10);
            }
        });
    }

    private static File logFile(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(LauncherSettings.PREFS, Context.MODE_PRIVATE);
        String dir = prefs.getString(LauncherSettings.KEY_DIR, LauncherSettings.DEFAULT_DIR);
        File first = new File(dir != null ? dir : LauncherSettings.DEFAULT_DIR, "port.log");
        if (first.getParentFile() != null && first.getParentFile().isDirectory() && first.getParentFile().canWrite())
            return first;
        File second = new File(LauncherSettings.DEFAULT_DIR, "port.log");
        if (second.getParentFile() != null && second.getParentFile().isDirectory() && second.getParentFile().canWrite())
            return second;
        return new File(context.getFilesDir(), "port.log");
    }

    private static String versionName(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName + " (" + info.versionCode + ")";
        } catch (Exception e) {
            return "unknown";
        }
    }

    private static void writeReport(Context context, Thread thread, Throwable error) {
        StringBuilder out = new StringBuilder();
        String stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        out.append("\n*** JAVA CRASH: ").append(stamp).append(" ***\n");
        out.append("build: GTA SA Port ").append(versionName(context)).append('\n');
        out.append("process: pid ").append(android.os.Process.myPid())
                .append(", thread \"").append(thread.getName()).append("\"\n");
        out.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" (device ").append(Build.DEVICE)
                .append(", board ").append(Build.BOARD)
                .append(", hardware ").append(Build.HARDWARE).append(")\n");
        if (Build.VERSION.SDK_INT >= 31) {
            out.append("soc: ").append(Build.SOC_MANUFACTURER).append(' ').append(Build.SOC_MODEL).append('\n');
        }
        out.append("android: ").append(Build.VERSION.RELEASE)
                .append(" (sdk ").append(Build.VERSION.SDK_INT).append(")")
                .append(", abi ").append(Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "?")
                .append(", fingerprint ").append(Build.FINGERPRINT).append('\n');
        try {
            DisplayMetrics metrics = context.getResources().getDisplayMetrics();
            out.append("display: ").append(metrics.widthPixels).append('x').append(metrics.heightPixels)
                    .append(", density ").append(metrics.density).append('\n');
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager != null) {
                ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
                manager.getMemoryInfo(memory);
                out.append("memory: total ").append(memory.totalMem / (1024 * 1024))
                        .append(" MiB, available ").append(memory.availMem / (1024 * 1024))
                        .append(" MiB, low ").append(memory.lowMemory).append('\n');
            }
        } catch (Throwable ignored) {
            // device details are optional
        }
        SharedPreferences prefs = context.getSharedPreferences(LauncherSettings.PREFS, Context.MODE_PRIVATE);
        out.append("settings: game_dir ").append(prefs.getString(LauncherSettings.KEY_DIR, LauncherSettings.DEFAULT_DIR))
                .append(", renderer ").append(prefs.getString(LauncherSettings.KEY_RENDERER, LauncherSettings.RENDERER))
                .append(", resolution ").append(prefs.getString(LauncherSettings.KEY_RESOLUTION, "native"))
                .append(", fullscreen ").append(prefs.getBoolean(LauncherSettings.KEY_FULLSCREEN, true))
                .append(", audio ").append(prefs.getBoolean(LauncherSettings.KEY_AUDIO, true))
                .append(", shadows ").append(prefs.getString(LauncherSettings.KEY_SHADOWS, LauncherSettings.DEFAULT_SHADOWS))
                .append(", touch_controls ").append(prefs.getBoolean(LauncherSettings.KEY_CONTROLS, true))
                .append(", gyro ").append(prefs.getBoolean(LauncherSettings.KEY_GYRO, false)).append('\n');
        out.append("exception: ").append(error.toString()).append('\n');
        out.append("stack trace:\n");
        StringWriter trace = new StringWriter();
        error.printStackTrace(new PrintWriter(trace));
        out.append(trace);
        out.append("*** JAVA CRASH END ***\n");

        File file = logFile(context);
        try (FileOutputStream stream = new FileOutputStream(file, true)) {
            stream.write(out.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            Log.e(TAG, "could not write crash report to " + file, e);
        }
        Log.e(TAG, out.toString());
    }
}
