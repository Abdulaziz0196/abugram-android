package org.telegram.messenger;

import android.app.Activity;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;

/** Xabarchi Pro: ready texts the subscriber saves once and puts into any chat with two taps (kept on this phone). */
public class AbugramTemplates {

    public static final int MAX = 30;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("abugram_templates", Activity.MODE_PRIVATE);
    }

    public static ArrayList<String> list() {
        ArrayList<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs().getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                String t = a.optString(i, "");
                if (!t.isEmpty()) out.add(t);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return out;
    }

    private static void save(ArrayList<String> list) {
        JSONArray a = new JSONArray();
        for (String t : list) a.put(t);
        prefs().edit().putString("list", a.toString()).apply();
    }

    public static boolean add(String text) {
        if (text == null) return false;
        text = text.trim();
        if (text.isEmpty()) return false;
        ArrayList<String> l = list();
        if (l.size() >= MAX) return false;
        l.add(text);
        save(l);
        return true;
    }

    public static void remove(int index) {
        ArrayList<String> l = list();
        if (index >= 0 && index < l.size()) {
            l.remove(index);
            save(l);
        }
    }
}
