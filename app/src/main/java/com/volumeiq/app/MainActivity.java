package com.volumeiq.app;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;
import com.volumeiq.app.bridge.VolumeIQPlugin;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(VolumeIQPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
