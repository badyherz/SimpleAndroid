package com.simpleandroid.streambrowser.database;

import androidx.room.TypeConverter;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.simpleandroid.streambrowser.utils.AppUtils;

public class Converters {

    //lists

    @TypeConverter
    public static String listToString(List<String> list) {
        return AppUtils.listToJson(list != null ? list : new ArrayList<>()).toString();
    }

    @TypeConverter
    public static List<String> stringToList(String json) {
        try {
            return AppUtils.jsonToList(new JSONArray(json));
        } catch (JSONException | NullPointerException e) {
            AppUtils.log("stringToList()", e);
            return new ArrayList<>();
        }
    }

    //maps

    @TypeConverter
    public static String mapToString(Map<String, String> map) {
        return AppUtils.mapToJson(map != null ? map : new HashMap<>()).toString();
    }

    @TypeConverter
    public static Map<String, String> stringToMap(String json) {
        try {
            return AppUtils.jsonToMap(new JSONObject(json));
        } catch (JSONException | NullPointerException e) {
            AppUtils.log("stringToMap()", e);
            return new HashMap<>();
        }
    }
}
