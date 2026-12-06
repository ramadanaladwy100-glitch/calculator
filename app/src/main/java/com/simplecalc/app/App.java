package com.simplecalc.app;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

/** Locks the vault whenever every screen of the app goes to the background. */
public class App extends Application {
    private int started = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) { started++; }
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {
                started--;
                if (started <= 0) {
                    started = 0;
                    VaultStore.get(App.this).lock();
                }
            }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }
}
