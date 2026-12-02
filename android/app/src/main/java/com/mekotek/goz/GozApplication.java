package com.mekotek.goz;

import android.app.Application;

/** Application-level initialization. All recognition data stays on this device. */
public class GozApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Db.getInstance(this);
        ImageTools.init(this);
    }
}