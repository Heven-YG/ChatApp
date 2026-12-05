package com.example.chatapp.utilities;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Formats message times for chat bubbles and the conversation list. Uses only Java types so
 * the rules can be unit tested.
 */
public final class ChatTimeFormatter {

    /** Prevents instantiation of this utility class. */
    private ChatTimeFormatter() {
    }

    /**
     * Formats a message time: only the time of day for today, otherwise the date and time,
     * and the year as well when it differs from the current year.
     *
     * @param time     message time, or {@code null} while a server timestamp is pending
     * @param now      the current time used to decide what "today" means
     * @param locale   locale for month names and the 12/24-hour pattern
     * @param timeZone time zone in which to show the time
     * @return the formatted text, or an empty string when {@code time} is {@code null}
     */
    @NonNull
    public static String format(@Nullable Date time, @NonNull Date now, @NonNull Locale locale,
                                @NonNull TimeZone timeZone) {
        if (time == null) {
            return "";
        }
        Calendar messageDay = Calendar.getInstance(timeZone, locale);
        messageDay.setTime(time);
        Calendar today = Calendar.getInstance(timeZone, locale);
        today.setTime(now);

        String pattern;
        if (isSameDay(messageDay, today)) {
            pattern = "h:mm a";
        } else if (messageDay.get(Calendar.YEAR) == today.get(Calendar.YEAR)) {
            pattern = "MMM d, h:mm a";
        } else {
            pattern = "MMM d, yyyy, h:mm a";
        }
        DateFormat format = new SimpleDateFormat(pattern, locale);
        format.setTimeZone(timeZone);
        return format.format(time);
    }

    /**
     * Checks whether two calendars fall on the same calendar day.
     *
     * @param first  first calendar
     * @param second second calendar
     * @return {@code true} if year and day of year match
     */
    private static boolean isSameDay(@NonNull Calendar first, @NonNull Calendar second) {
        return first.get(Calendar.YEAR) == second.get(Calendar.YEAR)
                && first.get(Calendar.DAY_OF_YEAR) == second.get(Calendar.DAY_OF_YEAR);
    }
}
