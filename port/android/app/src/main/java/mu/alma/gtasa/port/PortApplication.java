package mu.alma.gtasa.port;

import android.app.Application;

public class PortApplication extends Application {
    @Override
    public void onCreate() {
        CrashLog.install(this);
        super.onCreate();
        CrashLog.i("App", "Application.onCreate");
    }
}
