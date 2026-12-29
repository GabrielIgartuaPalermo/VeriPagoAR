package com.palermo.veripago;

import android.Manifest;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import androidx.core.content.FileProvider;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;

@CapacitorPlugin(name = "ApkUpdater")
public class ApkUpdaterPlugin extends Plugin {
    private static final int MAX_APK_SIZE = 150 * 1024 * 1024;

    @PluginMethod
    public void getVersionInfo(PluginCall call) {
        try {
            PackageInfo info = getContext().getPackageManager().getPackageInfo(getContext().getPackageName(), 0);
            JSObject ret = new JSObject();
            ret.put("versionCode", Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode);
            ret.put("versionName", info.versionName);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("No se pudo leer la versión instalada.");
        }
    }

    @PluginMethod
    public void canInstall(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("allowed", canRequestPackageInstalls());
        call.resolve(ret);
    }

    @PluginMethod
    public void openUnknownSourcesSettings(PluginCall call) {
        try {
            openUnknownSourcesSettingsInternal();
            call.resolve();
        } catch (Exception e) {
            call.reject("No se pudo abrir la configuración de instalación.");
        }
    }

    @PluginMethod
    public void downloadAndInstall(PluginCall call) {
        String url = call.getString("url");
        String expectedSha = call.getString("sha256");
        if (url == null || url.isEmpty()) {
            call.reject("URL requerida.");
            return;
        }
        if (!canRequestPackageInstalls()) {
            try {
                openUnknownSourcesSettingsInternal();
            } catch (Exception ignored) {
                call.reject("unknown_sources_required");
                return;
            }
            call.reject("unknown_sources_required");
            return;
        }
        new Thread(() -> {
            try {
                File apk = download(url, expectedSha);
                getActivity().runOnUiThread(() -> launchInstaller(apk, call));
            } catch (Exception e) {
                call.reject("No se pudo descargar o verificar el APK.");
            }
        }).start();
    }

    private boolean canRequestPackageInstalls() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || getContext().getPackageManager().canRequestPackageInstalls();
    }

    private void openUnknownSourcesSettingsInternal() {
        Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:" + getContext().getPackageName()));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getActivity().startActivity(intent);
    }

    private File download(String urlString, String expectedSha) throws Exception {
        URL current = new URL(urlString);
        HttpURLConnection conn = null;
        for (int redirects = 0; redirects < 6; redirects++) {
            validarHostConfiable(current);
            conn = (HttpURLConnection) current.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "VeriPagoAR-Updater");
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null) throw new Exception("Redirect sin destino");
                current = new URL(current, location);
                continue;
            }
            if (code != HttpURLConnection.HTTP_OK) throw new Exception("HTTP " + code);
            validarHostConfiable(conn.getURL());
            break;
        }
        if (conn == null) throw new Exception("Descarga inválida");
        File dir = new File(getContext().getCacheDir(), "updates");
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("No se pudo crear caché");
        File apk = new File(dir, "VeriPagoAR-update.apk");
        if (apk.exists() && !apk.delete()) throw new Exception("No se pudo reemplazar APK");
        MessageDigest digest = expectedSha == null || expectedSha.isEmpty() ? null : MessageDigest.getInstance("SHA-256");
        long total = 0;
        try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(apk)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > MAX_APK_SIZE) throw new Exception("APK demasiado grande");
                out.write(buffer, 0, read);
                if (digest != null) digest.update(buffer, 0, read);
            }
        } finally {
            conn.disconnect();
        }
        if (digest != null) {
            String actual = bytesHex(digest.digest());
            if (!actual.equals(expectedSha.toLowerCase(Locale.ROOT))) throw new Exception("SHA-256 inválido");
        }
        return apk;
    }

    private void validarHostConfiable(URL url) throws Exception {
        if (!"https".equalsIgnoreCase(url.getProtocol())) throw new Exception("Solo HTTPS");
        String host = url.getHost().toLowerCase(Locale.ROOT);
        if (!host.equals("github.com") && !host.equals("objects.githubusercontent.com")) {
            throw new Exception("Dominio no confiable");
        }
    }

    private String bytesHex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte value : bytes) out.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return out.toString();
    }

    private void launchInstaller(File apk, PluginCall call) {
        try {
            Uri uri = FileProvider.getUriForFile(getContext(),
                getContext().getPackageName() + ".fileprovider", apk);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri("VeriPagoAR APK", uri));
            getActivity().startActivity(intent);
            call.resolve();
        } catch (Exception e) {
            call.reject("No se pudo abrir el instalador.");
        }
    }
}
