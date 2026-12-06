package com.simpleandroid.streambrowser.utils;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.InputMethodManager;

import com.google.android.gms.cast.MediaError;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class AppUtils {

    //log

    private static final String LOG_TAG = "StreamBrowser";

    /**
     * Messages (they contain the addresses of pages, streams and blocked requests) are only written to the log
     * of the phone in a debug build. Errors are always logged.
     */
    private static volatile boolean debugLogging = false;

    public static void setDebugLogging(boolean enabled) {
        debugLogging = enabled;
    }

    public static void log(String message) {
        if (debugLogging) Log.d(LOG_TAG, message);
    }

    public static void log(String message, Throwable error) {
        Log.e(LOG_TAG, "error " + message + ": \n" + Log.getStackTraceString(error));
    }

    //keyboard

    public static void closeKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) view.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

    //cast errors

    public static String getMediaErrorName(int error) {
        for (Field field : MediaError.DetailedErrorCode.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != int.class) {
                continue;
            }
            try {
                if (field.getInt(null) == error) {
                    return field.getName();
                }
            } catch (IllegalAccessException e) {
                AppUtils.log("getMediaErrorName(" + error + ")", e);
            }
        }
        return null;
    }

    //intents

    public static void openShareDialog(Context context, String url) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, url);
        context.startActivity(Intent.createChooser(intent, null));
    }

    //lists & maps

    public static JSONArray listToJson(List<String> list) {
        return new JSONArray(list);
    }

    public static List<String> jsonToList(JSONArray json) {
        List<String> list = new ArrayList<>();
        if (json == null) return list;
        for (int i = 0; i < json.length(); i++) {
            String value = json.optString(i, null);
            if (value != null) list.add(value);
        }
        return list;
    }

    public static JSONObject mapToJson(Map<String, String> map) {
        JSONObject json = new JSONObject();
        if (map == null) return json;
        for (Map.Entry<String, String> entry : map.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) continue;
            try {
                json.put(entry.getKey(), entry.getValue());
            } catch (JSONException e) {
                AppUtils.log("mapToJson()", e);
            }
        }
        return json;
    }

    public static Map<String, String> jsonToMap(JSONObject json) {
        Map<String, String> map = new HashMap<>();
        if (json == null) return map;
        Iterator<String> keys = json.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            String value = json.optString(key, null);
            if (value != null) map.put(key, value);
        }
        return map;
    }

    //streams

    private final static int BUFFER_SIZE = 8192;

    public static void copyTo(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        int read;
        while ((read = in.read(buffer, 0, BUFFER_SIZE)) >= 0) {
            out.write(buffer, 0, read);
        }
    }

    //files

    /** Display name of a document, or null if the provider does not tell. */
    public static String getFileNameFromUri(Context context, Uri uri) {
        try (Cursor cursor = context.getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int columnIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (columnIndex >= 0) {
                    return cursor.getString(columnIndex);
                }
            }
        } catch (Exception e) {
            AppUtils.log("getFileNameFromUri()", e);
        }
        return null;
    }

}
