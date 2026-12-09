package com.ankush.lingostudio.engine;

import com.google.mlkit.nl.translate.TranslateLanguage;

import java.util.LinkedHashMap;
import java.util.Map;

public class LanguageRegistry {

    public static class LangSpec {
        public final String code;
        public final String name;
        public final String scriptTag;

        public LangSpec(String code, String name, String scriptTag) {
            this.code = code;
            this.name = name;
            this.scriptTag = scriptTag;
        }
    }

    private static final Map<String, LangSpec> LANGS = new LinkedHashMap<>();

    static {
        LANGS.put(TranslateLanguage.ENGLISH, new LangSpec(TranslateLanguage.ENGLISH, "English", "Latin"));
        LANGS.put(TranslateLanguage.HINDI, new LangSpec(TranslateLanguage.HINDI, "Hindi", "Devanagari"));
        LANGS.put(TranslateLanguage.KOREAN, new LangSpec(TranslateLanguage.KOREAN, "Korean", "Hangul"));
        LANGS.put(TranslateLanguage.CHINESE, new LangSpec(TranslateLanguage.CHINESE, "Chinese", "Hanzi"));
        LANGS.put(TranslateLanguage.JAPANESE, new LangSpec(TranslateLanguage.JAPANESE, "Japanese", "Kana/Kanji"));
        LANGS.put(TranslateLanguage.SPANISH, new LangSpec(TranslateLanguage.SPANISH, "Spanish", "Latin"));
        LANGS.put(TranslateLanguage.FRENCH, new LangSpec(TranslateLanguage.FRENCH, "French", "Latin"));
        LANGS.put(TranslateLanguage.GERMAN, new LangSpec(TranslateLanguage.GERMAN, "German", "Latin"));
        LANGS.put(TranslateLanguage.RUSSIAN, new LangSpec(TranslateLanguage.RUSSIAN, "Russian", "Cyrillic"));
        LANGS.put(TranslateLanguage.ARABIC, new LangSpec(TranslateLanguage.ARABIC, "Arabic", "Arabic"));
        LANGS.put(TranslateLanguage.BENGALI, new LangSpec(TranslateLanguage.BENGALI, "Bengali", "Indic"));
        LANGS.put(TranslateLanguage.TAMIL, new LangSpec(TranslateLanguage.TAMIL, "Tamil", "Indic"));
    }

    public static LangSpec get(String code) {
        LangSpec s = LANGS.get(code);
        return s != null ? s : LANGS.get(TranslateLanguage.ENGLISH);
    }

    public static String[] getAllCodes() {
        return LANGS.keySet().toArray(new String[0]);
    }

    public static String[] getAllDisplayNames() {
        String[] codes = getAllCodes();
        String[] out = new String[codes.length];
        for (int i = 0; i < codes.length; i++) {
            LangSpec s = LANGS.get(codes[i]);
            out[i] = s.name + " (" + s.scriptTag + ")";
        }
        return out;
    }
}
