package com.ankush.lingostudio.theme;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

public class ThemeEngine {

    public static final int THEME_AMOLED = 0;
    public static final int THEME_MIDNIGHT = 1;
    public static final int THEME_OCEAN = 2;
    public static final int THEME_LIGHT = 3;
    public static final int THEME_HANOK = 4;

    public static class Palette {
        public final String name;
        public final int bgCanvas;
        public final int bgCard;
        public final int bgPill;
        public final int accent;
        public final int textPrimary;
        public final int textSecondary;
        public final boolean isLight;

        public Palette(String name, String bgCanvas, String bgCard, String bgPill,
                       String accent, String textPrimary, String textSecondary, boolean isLight) {
            this.name = name;
            this.bgCanvas = Color.parseColor(bgCanvas);
            this.bgCard = Color.parseColor(bgCard);
            this.bgPill = Color.parseColor(bgPill);
            this.accent = Color.parseColor(accent);
            this.textPrimary = Color.parseColor(textPrimary);
            this.textSecondary = Color.parseColor(textSecondary);
            this.isLight = isLight;
        }
    }

    private static final Palette[] PALETTES = new Palette[]{
            new Palette("1. Pure AMOLED Black", "#000000", "#0B0D12", "#141821", "#38BDF8", "#F8FAFC", "#94A3B8", false),
            new Palette("2. Midnight Obsidian", "#090C10", "#131720", "#1C2230", "#818CF8", "#F1F5F9", "#94A3B8", false),
            new Palette("3. Ocean Slate", "#071318", "#0E2029", "#16303D", "#2DD4BF", "#ECFEFF", "#99F6E4", false),
            new Palette("4. Daylight Crisp", "#F8FAFC", "#FFFFFF", "#E2E8F0", "#2563EB", "#0F172A", "#475569", true),
            new Palette("5. Hanok Rose", "#110C10", "#1C141A", "#291D26", "#F472B6", "#FDF2F8", "#FBCFE8", false)
    };

    private final SharedPreferences prefs;

    public ThemeEngine(Context context) {
        prefs = context.getSharedPreferences("lingostudio_prefs", Context.MODE_PRIVATE);
    }

    public int getThemeId() {
        return prefs.getInt("theme_id", THEME_AMOLED);
    }

    public void setThemeId(int id) {
        prefs.edit().putInt("theme_id", id).apply();
    }

    public Palette current() {
        int id = getThemeId();
        if (id < 0 || id >= PALETTES.length) id = 0;
        return PALETTES[id];
    }

    public String[] getAllNames() {
        String[] names = new String[PALETTES.length];
        for (int i = 0; i < PALETTES.length; i++) names[i] = PALETTES[i].name;
        return names;
    }

    public String getSrcLang() {
        return prefs.getString("src_lang", "en");
    }

    public String getDstLang() {
        return prefs.getString("dst_lang", "hi");
    }

    public void setLanguages(String src, String dst) {
        prefs.edit().putString("src_lang", src).putString("dst_lang", dst).apply();
    }
}
