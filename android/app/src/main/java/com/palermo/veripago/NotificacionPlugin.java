package com.palermo.veripago;

import android.content.ComponentName;
import android.content.Intent;
import android.provider.Settings;
import android.text.TextUtils;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "NotificacionCobro")
public class NotificacionPlugin extends Plugin {

    private static NotificacionPlugin instancia;

    @Override
    public void load() {
        instancia = this;
    }

    public static void emitirNotificacion(String paquete, String titulo, String texto) {
        if (instancia != null) {
            JSObject data = new JSObject();
            data.put("paquete", paquete);
            data.put("titulo", titulo);
            data.put("texto", texto);
            instancia.notifyListeners("cobroDetectado", data);
        }
    }

    @PluginMethod
    public void verificarPermiso(PluginCall call) {
        String pkgName = getContext().getPackageName();
        final String flat = Settings.Secure.getString(getContext().getContentResolver(), "enabled_notification_listeners");
        boolean habilitado = false;
        if (!TextUtils.isEmpty(flat)) {
            final String[] names = flat.split(":");
            for (String name : names) {
                final ComponentName cn = ComponentName.unflattenFromString(name);
                if (cn != null && TextUtils.equals(pkgName, cn.getPackageName())) {
                    habilitado = true;
                    break;
                }
            }
        }
        JSObject ret = new JSObject();
        ret.put("habilitado", habilitado);
        call.resolve(ret);
    }

    @PluginMethod
    public void abrirAjustesPermiso(PluginCall call) {
        Intent intent = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(intent);
        call.resolve();
    }
}
