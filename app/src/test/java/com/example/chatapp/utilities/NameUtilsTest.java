package com.example.chatapp.utilities;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Unit tests for {@link NameUtils}.
 */
public class NameUtilsTest {

    /** Separate first and last names are trimmed and joined with one space. */
    @Test
    public void displayName_prefersSeparateNames() {
        assertEquals("Alex Rivera",
                NameUtils.displayName("  Alex ", " Rivera  ", "Old Name", "a@example.com"));
    }

    /** A Lab 4 profile with only a combined name still shows that name. */
    @Test
    public void displayName_fallsBackToLegacyName() {
        assertEquals("Legacy Person",
                NameUtils.displayName(null, null, " Legacy Person ", "l@example.com"));
        assertEquals("Legacy Person",
                NameUtils.displayName("", "  ", "Legacy Person", null));
    }

    /** A profile with no names at all shows the email's local part. */
    @Test
    public void displayName_fallsBackToEmailLocalPart() {
        assertEquals("someone", NameUtils.displayName(null, null, null, " someone@example.com"));
        assertEquals("", NameUtils.displayName(null, null, null, null));
    }

    /** A single available name part is used on its own. */
    @Test
    public void joinNames_skipsBlankPart() {
        assertEquals("Alex", NameUtils.joinNames("Alex", " "));
        assertEquals("Rivera", NameUtils.joinNames(null, "Rivera"));
        assertEquals("", NameUtils.joinNames(null, null));
    }

    /** Email lookup keys are trimmed and lower-cased so lookups are case-insensitive. */
    @Test
    public void normalizeEmail_trimsAndLowerCases() {
        assertEquals("cs460@example.com", NameUtils.normalizeEmail("  CS460@Example.COM "));
        assertEquals("", NameUtils.normalizeEmail(null));
    }

    /** Text avatars use an upper-case initial, or "?" for a blank name. */
    @Test
    public void initialOf_returnsInitialOrPlaceholder() {
        assertEquals("A", NameUtils.initialOf(" alex"));
        assertEquals("?", NameUtils.initialOf("  "));
        assertEquals("?", NameUtils.initialOf(null));
    }
}
