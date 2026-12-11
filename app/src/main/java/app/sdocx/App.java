package app.sdocx;

import android.app.Application;

/** Starts the debug log as early as possible and records crashes in it. */
public final class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        DebugLog.init(this);
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            DebugLog.crash(thread, error);
            if (previous != null) previous.uncaughtException(thread, error);
        });
        DebugLog.i("App", "Process started");
    }
}
