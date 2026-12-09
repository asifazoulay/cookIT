package com.example.cookit_p;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Local settings (SharedPreferences): diet limits, view mode, saved filters and reminder time. */
public class PrefsManager {
    private static final String NAME = "cookit_prefs";

    private final SharedPreferences sp;

    public PrefsManager(Context ctx) {
        sp = ctx.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    // Diet limits
    public boolean isVegetarian() { return sp.getBoolean("vegetarian", false); }
    public void setVegetarian(boolean v) { sp.edit().putBoolean("vegetarian", v).apply(); }

    public boolean isVegan() { return sp.getBoolean("vegan", false); }
    public void setVegan(boolean v) { sp.edit().putBoolean("vegan", v).apply(); }

    public boolean isGlutenFree() { return sp.getBoolean("gluten_free", false); }
    public void setGlutenFree(boolean v) { sp.edit().putBoolean("gluten_free", v).apply(); }

    /** Human-readable (Hebrew) diet restrictions, used inside the Gemini prompt. */
    public List<String> dietRestrictions() {
        List<String> l = new ArrayList<>();
        if (isVegan()) l.add("טבעוני");
        else if (isVegetarian()) l.add("צמחוני");
        if (isGlutenFree()) l.add("ללא גלוטן");
        return l;
    }

    // Display mode: false = list, true = grid
    public boolean isGridMode() { return sp.getBoolean("grid_mode", false); }
    public void setGridMode(boolean v) { sp.edit().putBoolean("grid_mode", v).apply(); }

    // Saved search filters
    public String getFilterCategory() { return sp.getString("filter_category", ""); }
    public void setFilterCategory(String c) { sp.edit().putString("filter_category", c == null ? "" : c).apply(); }

    public int getFilterMaxMinutes() { return sp.getInt("filter_max_minutes", 0); }
    public void setFilterMaxMinutes(int m) { sp.edit().putInt("filter_max_minutes", m).apply(); }

    // Daily evening reminder
    public boolean isReminderEnabled() { return sp.getBoolean("reminder_enabled", true); }
    public void setReminderEnabled(boolean v) { sp.edit().putBoolean("reminder_enabled", v).apply(); }

    public int getReminderHour() { return sp.getInt("reminder_hour", 21); }
    public int getReminderMinute() { return sp.getInt("reminder_minute", 0); }
    public void setReminderTime(int h, int m) {
        sp.edit().putInt("reminder_hour", h).putInt("reminder_minute", m).apply();
    }

    // Cached display name (saves a network read)
    public String getDisplayName() { return sp.getString("display_name", ""); }
    public void setDisplayName(String n) { sp.edit().putString("display_name", n).apply(); }
}
