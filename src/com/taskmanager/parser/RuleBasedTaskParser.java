package com.taskmanager.parser;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Locale;

/**
 * Offline TaskParser built only with String methods. It understands:
 *   - "today", "tonight", "tomorrow"
 *   - ordinal days such as "1st", "2nd", "23rd", "15th" (next occurrence of that day of the month)
 *   - "every day/daily", "every week/weekly", "every month/monthly", "every year/yearly"
 *
 * Example: "Remind me to pay rent on the 1st of every month"
 *   -> title "Pay rent", dueDate = next 1st, recurrence MONTHLY
 */
public class RuleBasedTaskParser implements TaskParser {

    private static final String[] PREFIXES = {
            "remind me to ", "remind me ", "remember to ", "i need to ", "i have to ", "please "
    };

    /** The title ends where the first date/recurrence phrase starts. */
    private static final String[] TITLE_STOP_WORDS = {
            " on the ", " on ", " by ", " every ", " each ", " tomorrow", " today", " tonight",
            " daily", " weekly", " monthly", " yearly", " next "
    };

    @Override
    public ParsedTask parse(String text, String today) {
        LocalDate base = LocalDate.parse(today);
        String original = text.trim();
        String lower = original.toLowerCase(Locale.ROOT);

        String recurrence = findRecurrence(lower);

        LocalDate due = null;
        if (lower.contains("tomorrow")) {
            due = base.plusDays(1);
        } else if (lower.contains("today") || lower.contains("tonight")) {
            due = base;
        } else {
            Integer day = findOrdinalDay(lower);
            if (day != null) {
                due = nextDayOfMonth(base, day);
            }
        }

        return new ParsedTask(buildTitle(original), original,
                due == null ? null : due.toString(), recurrence);
    }

    private static String findRecurrence(String lower) {
        if (lower.contains("every day") || lower.contains("daily")) return "DAILY";
        if (lower.contains("every week") || lower.contains("weekly")) return "WEEKLY";
        if (lower.contains("every month") || lower.contains("monthly")) return "MONTHLY";
        if (lower.contains("every year") || lower.contains("yearly") || lower.contains("annually")) return "YEARLY";
        return null;
    }

    /** Finds a word like "1st" or "23rd" and returns the number, if it is between 1 and 31. */
    private static Integer findOrdinalDay(String lower) {
        String[] words = lower.split("[^a-z0-9]+");
        for (String word : words) {
            if (word.length() < 3) {
                continue;
            }
            String suffix = word.substring(word.length() - 2);
            String number = word.substring(0, word.length() - 2);
            boolean ordinalSuffix = suffix.equals("st") || suffix.equals("nd")
                    || suffix.equals("rd") || suffix.equals("th");
            if (ordinalSuffix && !number.isEmpty() && number.length() <= 2 && isDigits(number)) {
                int day = Integer.parseInt(number);
                if (day >= 1 && day <= 31) {
                    return day;
                }
            }
        }
        return null;
    }

    /** The next date on or after base whose day-of-month is 'day' (skips months that are too short). */
    private static LocalDate nextDayOfMonth(LocalDate base, int day) {
        YearMonth month = YearMonth.from(base);
        for (int i = 0; i < 13; i++) {
            YearMonth candidateMonth = month.plusMonths(i);
            if (day <= candidateMonth.lengthOfMonth()) {
                LocalDate candidate = candidateMonth.atDay(day);
                if (!candidate.isBefore(base)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private static String buildTitle(String original) {
        String title = original;
        String lower = title.toLowerCase(Locale.ROOT);

        for (String prefix : PREFIXES) {
            if (lower.startsWith(prefix)) {
                title = title.substring(prefix.length());
                lower = lower.substring(prefix.length());
                break;
            }
        }

        int cut = title.length();
        String padded = " " + lower;
        for (String stop : TITLE_STOP_WORDS) {
            int index = padded.indexOf(stop);
            if (index >= 0 && index < cut) {
                cut = index;
            }
        }
        title = title.substring(0, Math.max(0, Math.min(cut, title.length()))).trim();

        while (!title.isEmpty() && ".,!?;:".indexOf(title.charAt(title.length() - 1)) >= 0) {
            title = title.substring(0, title.length() - 1).trim();
        }
        if (title.isEmpty()) {
            return "";
        }
        return Character.toUpperCase(title.charAt(0)) + title.substring(1);
    }

    private static boolean isDigits(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
