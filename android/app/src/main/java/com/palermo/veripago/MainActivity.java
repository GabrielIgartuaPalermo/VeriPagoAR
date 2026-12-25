package com.palermo.veripago;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(NotificacionPlugin.class);
        registerPlugin(GaleriaInternaPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
