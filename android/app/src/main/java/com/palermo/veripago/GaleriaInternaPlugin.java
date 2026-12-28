package com.palermo.veripago;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Size;
import androidx.core.content.ContextCompat;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

@CapacitorPlugin(
    name = "GaleriaInterna",
    permissions = {
        @Permission(
            alias = "images",
            strings = {
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            }
        ),
        @Permission(
            alias = "storage",
            strings = { Manifest.permission.READ_EXTERNAL_STORAGE }
        )
    }
)
public class GaleriaInternaPlugin extends Plugin {

    private boolean tienePermisoReal() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) { // Android 14+
            boolean total = ContextCompat.checkSelfPermission(getContext(), Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED;
            boolean parcial = ContextCompat.checkSelfPermission(getContext(), Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED;
            return total || parcial;
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) { // Android 13
            return ContextCompat.checkSelfPermission(getContext(), Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED;
        } else { // Android 12 o menor
            return ContextCompat.checkSelfPermission(getContext(), Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        }
    }

    @PluginMethod
    public void pedirPermiso(PluginCall call) {
        if (tienePermisoReal()) {
            JSObject ret = new JSObject();
            ret.put("granted", true);
            call.resolve(ret);
        } else {
            String alias = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ? "images" : "storage";
            requestPermissionForAlias(alias, call, "permisoCallback");
        }
    }

    @PermissionCallback
    private void permisoCallback(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("granted", tienePermisoReal());
        call.resolve(ret);
    }

    @PluginMethod
    public void obtenerFotosRecientes(PluginCall call) {
        int cantidad = call.getInt("quantity", 12);

        if (!tienePermisoReal()) {
            String alias = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ? "images" : "storage";
            requestPermissionForAlias(alias, call, "permisoParaFotosCallback");
            return;
        }

        leerFotos(call, cantidad);
    }

    @PermissionCallback
    private void permisoParaFotosCallback(PluginCall call) {
        if (tienePermisoReal()) {
            int cantidad = call.getInt("quantity", 12);
            leerFotos(call, cantidad);
        } else {
            call.reject("Permiso de galería denegado.");
        }
    }

    private void leerFotos(PluginCall call, int cantidad) {
        JSArray lista = new JSArray();
        ContentResolver resolver = getContext().getContentResolver();
        Uri collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;

        String[] projection = new String[]{
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_ADDED
        };
        String sortOrder = MediaStore.Images.Media.DATE_ADDED + " DESC";

        try (Cursor cursor = resolver.query(collection, projection, null, null, sortOrder)) {
            if (cursor != null) {
                int idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID);
                int count = 0;

                while (cursor.moveToNext() && count < cantidad) {
                    long id = cursor.getLong(idCol);
                    Uri contentUri = ContentUris.withAppendedId(collection, id);
                    String thumbBase64 = generarMiniaturaBase64(resolver, contentUri);

                    if (thumbBase64 != null) {
                        JSObject item = new JSObject();
                        item.put("id", String.valueOf(id));
                        item.put("uri", contentUri.toString());
                        item.put("thumb", thumbBase64);
                        lista.put(item);
                        count++;
                    }
                }
            }

            JSObject ret = new JSObject();
            ret.put("fotos", lista);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Error leyendo galería: " + e.getMessage());
        }
    }

    @PluginMethod
    public void leerFotoCompleta(PluginCall call) {
        String uriStr = call.getString("uri");
        if (uriStr == null || uriStr.isEmpty()) {
            call.reject("URI vacía.");
            return;
        }

        try {
            Uri uri = Uri.parse(uriStr);
            ContentResolver resolver = getContext().getContentResolver();
            try (InputStream is = resolver.openInputStream(uri)) {
                if (is == null) {
                    call.reject("No se pudo abrir la imagen.");
                    return;
                }
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] data = new byte[8192];
                int nRead;
                while ((nRead = is.read(data, 0, data.length)) != -1) {
                    buffer.write(data, 0, nRead);
                }
                String base64 = Base64.encodeToString(buffer.toByteArray(), Base64.NO_WRAP);
                JSObject ret = new JSObject();
                ret.put("data", base64);
                call.resolve(ret);
            }
        } catch (Exception e) {
            call.reject("Error leyendo imagen completa: " + e.getMessage());
        }
    }

    private String generarMiniaturaBase64(ContentResolver resolver, Uri uri) {
        try {
            Bitmap bitmap;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                bitmap = resolver.loadThumbnail(uri, new Size(240, 240), null);
            } else {
                try (InputStream is = resolver.openInputStream(uri)) {
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = 4;
                    bitmap = BitmapFactory.decodeStream(is, null, opts);
                }
            }
            if (bitmap == null) return null;

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out);
            bitmap.recycle();
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return null;
        }
    }
}
