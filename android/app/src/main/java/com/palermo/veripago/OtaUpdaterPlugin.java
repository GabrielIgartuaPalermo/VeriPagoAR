package com.palermo.veripago;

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
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@CapacitorPlugin(name = "OtaUpdater")
public class OtaUpdaterPlugin extends Plugin {
    private static final int MAX_BUNDLE_SIZE = 100 * 1024 * 1024;
    private static final int MAX_ENTRIES = 10000;

    @PluginMethod
    public void apply(PluginCall call) {
        String url = call.getString("url");
        String sha = call.getString("sha256");
        String version = call.getString("version");
        if (url == null || version == null || !version.matches("[A-Za-z0-9._-]+")) {
            call.reject("Datos OTA inválidos.");
            return;
        }
        new Thread(() -> {
            try {
                File zip = download(url, sha, version);
                File root = extract(zip, version);
                if (!new File(root, "index.html").isFile()) throw new Exception("Bundle sin index.html");
                getBridge().setServerBasePath(root.getAbsolutePath());
                call.resolve();
            } catch (Exception e) {
                call.reject("No se pudo aplicar la actualización web.");
            }
        }).start();
    }

    private File download(String urlString, String expectedSha, String version) throws Exception {
        URL current = new URL(urlString);
        HttpURLConnection conn = null;
        for (int redirects = 0; redirects < 6; redirects++) {
            validarHost(current);
            conn = (HttpURLConnection) current.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(30000);
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null) throw new Exception("Redirect sin destino");
                current = new URL(current, location);
                continue;
            }
            if (code != HttpURLConnection.HTTP_OK) throw new Exception("HTTP " + code);
            validarHost(conn.getURL());
            break;
        }
        if (conn == null) throw new Exception("Descarga inválida");
        File dir = new File(getContext().getCacheDir(), "ota");
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("No se pudo crear caché");
        File zip = new File(dir, "bundle-" + version + ".zip");
        if (zip.exists() && !zip.delete()) throw new Exception("No se pudo reemplazar ZIP");
        MessageDigest digest = expectedSha == null || expectedSha.isEmpty() ? null : MessageDigest.getInstance("SHA-256");
        long total = 0;
        try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(zip)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > MAX_BUNDLE_SIZE) throw new Exception("Bundle demasiado grande");
                out.write(buffer, 0, read);
                if (digest != null) digest.update(buffer, 0, read);
            }
        } finally {
            conn.disconnect();
        }
        if (digest != null && !bytesHex(digest.digest()).equals(expectedSha.toLowerCase(Locale.ROOT))) {
            throw new Exception("SHA-256 inválido");
        }
        return zip;
    }

    private File extract(File zip, String version) throws Exception {
        File root = new File(getContext().getFilesDir(), "ota/" + version);
        deleteRecursively(root);
        if (!root.mkdirs()) throw new Exception("No se pudo crear directorio OTA");
        long total = 0;
        int entries = 0;
        try (ZipInputStream zin = new ZipInputStream(new java.io.FileInputStream(zip))) {
            ZipEntry entry;
            while ((entry = zin.getNextEntry()) != null) {
                entries++;
                if (entries > MAX_ENTRIES) throw new Exception("Demasiadas entradas");
                String name = entry.getName().replace('\\', '/');
                if (name.startsWith("/") || name.contains("..") || name.contains(":")) throw new Exception("Ruta ZIP insegura");
                File destination = new File(root, name);
                String canonicalRoot = root.getCanonicalPath();
                if (!destination.getCanonicalPath().startsWith(canonicalRoot + File.separator)) throw new Exception("Ruta ZIP fuera de destino");
                if (entry.isDirectory()) {
                    if (!destination.exists() && !destination.mkdirs()) throw new Exception("No se pudo crear carpeta");
                } else {
                    File parent = destination.getParentFile();
                    if (parent != null && !parent.exists() && !parent.mkdirs()) throw new Exception("No se pudo crear carpeta");
                    try (FileOutputStream out = new FileOutputStream(destination)) {
                        byte[] buffer = new byte[8192];
                        int read;
                        while ((read = zin.read(buffer)) != -1) {
                            total += read;
                            if (total > MAX_BUNDLE_SIZE) throw new Exception("Bundle demasiado grande");
                            out.write(buffer, 0, read);
                        }
                    }
                }
                zin.closeEntry();
            }
        }
        return root;
    }

    private void validarHost(URL url) throws Exception {
        if (!"https".equalsIgnoreCase(url.getProtocol())) throw new Exception("Solo HTTPS");
        String host = url.getHost().toLowerCase(Locale.ROOT);
        if (!host.equals("github.com") && !host.equals("objects.githubusercontent.com")) throw new Exception("Dominio no confiable");
    }

    private String bytesHex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte value : bytes) out.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return out.toString();
    }

    private void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        file.delete();
    }
}
