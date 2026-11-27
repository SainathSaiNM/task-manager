package com.taskmanager.service;

import java.time.LocalDate;

/**
 * Strict YYYY-MM-DD parsing that checks month and day ourselves, including leap years,
 * so "2026-02-30" and "2025-02-29" are rejected while "2028-02-29" is accepted.
 */
public final class DateValidator {

    private DateValidator() {
    }

    /** Returns the date, or null if the text is not a real calendar date in YYYY-MM-DD form. */
    public static LocalDate parseStrict(String text) {
        if (text == null) {
            return null;
        }
        String s = text.trim();
        if (s.length() != 10 || s.charAt(4) != '-' || s.charAt(7) != '-') {
            return null;
        }
        String yearPart = s.substring(0, 4);
        String monthPart = s.substring(5, 7);
        String dayPart = s.substring(8, 10);
        if (!isDigits(yearPart) || !isDigits(monthPart) || !isDigits(dayPart)) {
            return null;
        }

        int year = Integer.parseInt(yearPart);
        int month = Integer.parseInt(monthPart);
        int day = Integer.parseInt(dayPart);

        if (year < 1 || month < 1 || month > 12) {
            return null;
        }
        if (day < 1 || day > daysInMonth(year, month)) {
            return null;
        }
        return LocalDate.of(year, month, day);
    }

    /** Leap year: divisible by 4, except centuries, unless divisible by 400. */
    public static boolean isLeapYear(int year) {
        return (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
    }

    public static int daysInMonth(int year, int month) {
        switch (month) {
            case 2:
                return isLeapYear(year) ? 29 : 28;
            case 4:
            case 6:
            case 9:
            case 11:
                return 30;
            default:
                return 31;
        }
    }

    private static boolean isDigits(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) {
                return false;
            }
        }
        return !s.isEmpty();
    }
}
