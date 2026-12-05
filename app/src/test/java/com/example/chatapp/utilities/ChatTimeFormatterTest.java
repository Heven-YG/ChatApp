package com.example.chatapp.utilities;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Unit tests for {@link ChatTimeFormatter}.
 */
public class ChatTimeFormatterTest {

    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    /** Messages from today show only the time of day. */
    @Test
    public void format_today_showsTimeOnly() {
        Date now = utc(2026, Calendar.DECEMBER, 3, 18, 0);
        assertEquals("9:05 AM", ChatTimeFormatter.format(
                utc(2026, Calendar.DECEMBER, 3, 9, 5), now, Locale.US, UTC));
    }

    /** Older messages from this year include the date. */
    @Test
    public void format_earlierThisYear_showsDateAndTime() {
        Date now = utc(2026, Calendar.DECEMBER, 3, 18, 0);
        assertEquals("Nov 30, 1:15 PM", ChatTimeFormatter.format(
                utc(2026, Calendar.NOVEMBER, 30, 13, 15), now, Locale.US, UTC));
    }

    /** Messages from another year include the year. */
    @Test
    public void format_otherYear_showsYear() {
        Date now = utc(2026, Calendar.JANUARY, 2, 8, 0);
        assertEquals("Dec 31, 2025, 11:59 PM", ChatTimeFormatter.format(
                utc(2025, Calendar.DECEMBER, 31, 23, 59), now, Locale.US, UTC));
    }

    /** A pending message with no time yet shows nothing. */
    @Test
    public void format_null_returnsEmpty() {
        assertEquals("", ChatTimeFormatter.format(null, new Date(), Locale.US, UTC));
    }

    /**
     * Builds a UTC date.
     *
     * @param year   year
     * @param month  zero-based month
     * @param day    day of month
     * @param hour   hour of day
     * @param minute minute
     * @return the date
     */
    private static Date utc(int year, int month, int day, int hour, int minute) {
        Calendar calendar = Calendar.getInstance(UTC, Locale.US);
        calendar.clear();
        calendar.set(year, month, day, hour, minute);
        return calendar.getTime();
    }
}
