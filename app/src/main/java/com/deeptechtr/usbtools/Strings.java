package com.deeptechtr.usbtools;

/**
 * Multi-language localization engine (Turkish & English) with live switching.
 */
public class Strings {
    public static boolean isTurkish = true;

    public static String t(String tr, String en) {
        return isTurkish ? tr : en;
    }

    public static String langBadge() {
        return isTurkish ? "TR" : "EN";
    }
}
