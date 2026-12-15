package com.deeptechtr.usbtools;

/**
 * 6-Language Localization Engine: TR, EN, ES (Spanish), PT (Portuguese), RU (Russian), ID (Indonesian).
 */
public class Strings {
    public static int langIndex = 0; // 0=TR, 1=EN, 2=ES, 3=PT, 4=RU, 5=ID
    private static final String[] CODES = {"TR", "EN", "ES", "PT", "RU", "ID"};

    public static void nextLanguage() {
        langIndex = (langIndex + 1) % CODES.length;
    }

    public static String langBadge() {
        return CODES[langIndex];
    }

    public static String t(String tr, String en) {
        return langIndex == 0 ? tr : en;
    }

    public static String t6(String tr, String en, String es, String pt, String ru, String id) {
        switch (langIndex) {
            case 0: return tr;
            case 2: return es;
            case 3: return pt;
            case 4: return ru;
            case 5: return id;
            default: return en;
        }
    }
}
