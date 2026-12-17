package mu.alma.gtasa.port;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Environment;
import android.os.Process;
import android.util.DisplayMetrics;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

public final class CrashLog {
    private static final String LOG_NAME = "poarthy_crash.log";
    private static final Object LOCK = new Object();

    private static Context appContext;
    private static File primaryFile;
    private static File fallbackFile;
    private static Thread.UncaughtExceptionHandler previousHandler;
    private static boolean installed;
    private static boolean crashLogged;

    private CrashLog() {
    }

    public static void install(Context context) {
        if (context == null)
            return;
        synchronized (LOCK) {
            if (installed)
                return;
            installed = true;
            Context app = context.getApplicationContext();
            appContext = app != null ? app : context;
            primaryFile = new File("/sdcard", LOG_NAME);
            File fallbackDir = null;
            try {
                fallbackDir = appContext.getExternalFilesDir(null);
            } catch (Throwable ignored) {
            }
            if (fallbackDir == null) {
                try {
                    fallbackDir = appContext.getFilesDir();
                } catch (Throwable ignored) {
                }
            }
            fallbackFile = fallbackDir != null ? new File(fallbackDir, LOG_NAME) : null;
            previousHandler = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new UncaughtHandler());
            writeText(buildHeader());
        }
    }

    public static void i(String tag, String message) {
        String line = stamp() + " I/" + tag + ": " + (message == null ? "null" : message) + "\n";
        writeText(line);
        try {
            Log.i("PoarthyLog", tag + ": " + message);
        } catch (Throwable ignored) {
        }
    }

    private static final class UncaughtHandler implements Thread.UncaughtExceptionHandler {
        @Override
        public void uncaughtException(Thread thread, Throwable error) {
            boolean first;
            synchronized (LOCK) {
                first = !crashLogged;
                crashLogged = true;
            }
            if (first) {
                try {
                    writeText(buildCrashReport(thread, error));
                } catch (Throwable ignored) {
                }
            }
            if (previousHandler != null) {
                try {
                    previousHandler.uncaughtException(thread, error);
                    return;
                } catch (Throwable ignored) {
                }
            }
            try {
                Process.killProcess(Process.myPid());
            } catch (Throwable ignored) {
            }
            try {
                System.exit(10);
            } catch (Throwable ignored) {
            }
        }
    }

    private static String buildHeader() {
        StringBuilder sb = new StringBuilder();
        sb.append("\n===== POARTHY DEBUG LOG ").append(stamp()).append(" =====\n");
        try {
            PackageInfo info = appContext.getPackageManager().getPackageInfo(
                    appContext.getPackageName(), 0);
            sb.append("app=").append(info.versionName).append(" (").append(info.versionCode)
                    .append(")\n");
        } catch (Throwable t) {
            sb.append("app=unknown (").append(t).append(")\n");
        }
        sb.append("device=").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
                .append(" device=").append(Build.DEVICE)
                .append(" hardware=").append(Build.HARDWARE).append("\n");
        sb.append("android=").append(Build.VERSION.RELEASE)
                .append(" sdk=").append(Build.VERSION.SDK_INT)
                .append(" abis=").append(Arrays.toString(Build.SUPPORTED_ABIS)).append("\n");
        sb.append("build=").append(Build.DISPLAY)
                .append(" fingerprint=").append(Build.FINGERPRINT).append("\n");
        try {
            DisplayMetrics metrics = appContext.getResources().getDisplayMetrics();
            Configuration config = appContext.getResources().getConfiguration();
            sb.append("display=").append(metrics.widthPixels).append("x")
                    .append(metrics.heightPixels)
                    .append(" density=").append(metrics.density)
                    .append(" dpi=").append(metrics.densityDpi)
                    .append(" orientation=").append(config.orientation)
                    .append(" uiMode=").append(config.uiMode).append("\n");
        } catch (Throwable ignored) {
        }
        boolean allFiles = false;
        try {
            if (Build.VERSION.SDK_INT >= 30)
                allFiles = Environment.isExternalStorageManager();
        } catch (Throwable ignored) {
        }
        String state = "unknown";
        try {
            state = Environment.getExternalStorageState();
        } catch (Throwable ignored) {
        }
        sb.append("storage=allFiles=").append(allFiles).append(" state=").append(state)
                .append(" target=/sdcard/").append(LOG_NAME)
                .append(" fallback=").append(fallbackFile != null ? fallbackFile.getAbsolutePath() : "none")
                .append("\n");
        sb.append("pid=").append(Process.myPid()).append("\n");
        return sb.toString();
    }

    private static String buildCrashReport(Thread thread, Throwable error) {
        StringBuilder sb = new StringBuilder();
        sb.append("\n==================== JAVA CRASH ").append(stamp())
                .append(" ====================\n");
        sb.append("pid=").append(Process.myPid()).append("\n");
        if (thread != null) {
            sb.append("thread=").append(thread.getName())
                    .append(" id=").append(thread.getId()).append("\n");
        }
        if (error != null) {
            sb.append("exception=").append(error.getClass().getName());
            if (error.getMessage() != null)
                sb.append(": ").append(error.getMessage());
            sb.append("\n");
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            error.printStackTrace(pw);
            pw.flush();
            sb.append(sw);
            sb.append("\n--- cause chain ---\n");
            Throwable cause = error.getCause();
            int depth = 1;
            while (cause != null && depth <= 16) {
                sb.append("cause[").append(depth).append("]=").append(cause.getClass().getName());
                if (cause.getMessage() != null)
                    sb.append(": ").append(cause.getMessage());
                sb.append("\n");
                StackTraceElement[] frames = cause.getStackTrace();
                if (frames != null) {
                    for (StackTraceElement frame : frames)
                        sb.append("  at ").append(frame).append("\n");
                }
                cause = cause.getCause();
                depth++;
            }
        } else {
            sb.append("exception=null\n");
        }
        try {
            Map<Thread, StackTraceElement[]> traces = Thread.getAllStackTraces();
            sb.append("--- all Java threads (").append(traces.size()).append(") ---\n");
            for (Map.Entry<Thread, StackTraceElement[]> entry : traces.entrySet()) {
                Thread t = entry.getKey();
                sb.append("\"").append(t.getName()).append("\" id=").append(t.getId())
                        .append(" state=").append(t.getState()).append("\n");
                StackTraceElement[] frames = entry.getValue();
                if (frames != null) {
                    for (StackTraceElement frame : frames)
                        sb.append("  at ").append(frame).append("\n");
                }
            }
        } catch (Throwable ignored) {
        }
        sb.append("==================== END JAVA CRASH ====================\n");
        return sb.toString();
    }

    private static void writeText(String text) {
        synchronized (LOCK) {
            writeFile(primaryFile, text);
            if (fallbackFile != null && !fallbackFile.equals(primaryFile))
                writeFile(fallbackFile, text);
        }
    }

    private static boolean writeFile(File file, String text) {
        if (file == null || text == null)
            return false;
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists())
                parent.mkdirs();
            try (FileOutputStream out = new FileOutputStream(file, true)) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
                out.flush();
                out.getFD().sync();
                return true;
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String stamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
    }
}
