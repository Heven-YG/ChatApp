package com.example.chatapp.utilities;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Pure helpers for user names and email addresses, kept free of Android types so they can be
 * unit tested.
 *
 * <p>New profiles store {@code firstName} and {@code lastName} separately. Profiles created
 * by the Lab 4 app only have a combined {@code name}, so every screen derives the name it
 * shows through {@link #displayName(String, String, String, String)}, which handles both.</p>
 */
public final class NameUtils {

    /** Prevents instantiation of this utility class. */
    private NameUtils() {
    }

    /**
     * Builds the name shown in chat. Separate first and last names win; otherwise the legacy
     * combined name is used; otherwise the part of the email before the "@".
     *
     * @param firstName  stored first name, possibly {@code null} or blank
     * @param lastName   stored last name, possibly {@code null} or blank
     * @param legacyName combined name from a Lab 4 profile, possibly {@code null} or blank
     * @param email      email address used as the last fallback, possibly {@code null}
     * @return a trimmed display name, or an empty string if nothing is available
     */
    @NonNull
    public static String displayName(@Nullable String firstName, @Nullable String lastName,
                                     @Nullable String legacyName, @Nullable String email) {
        String combined = joinNames(firstName, lastName);
        if (!combined.isEmpty()) {
            return combined;
        }
        String legacy = trimToEmpty(legacyName);
        if (!legacy.isEmpty()) {
            return legacy;
        }
        String address = trimToEmpty(email);
        int at = address.indexOf('@');
        return at > 0 ? address.substring(0, at) : address;
    }

    /**
     * Joins a first and last name with a single space, skipping a blank part.
     *
     * @param firstName first name, possibly {@code null}
     * @param lastName  last name, possibly {@code null}
     * @return the trimmed full name, or an empty string if both parts are blank
     */
    @NonNull
    public static String joinNames(@Nullable String firstName, @Nullable String lastName) {
        String first = trimToEmpty(firstName);
        String last = trimToEmpty(lastName);
        if (first.isEmpty()) {
            return last;
        }
        if (last.isEmpty()) {
            return first;
        }
        return first + " " + last;
    }

    /**
     * Normalizes an email address for exact, case-insensitive lookup by trimming it and
     * lower-casing it with a locale-independent rule.
     *
     * @param email address as typed or stored, possibly {@code null}
     * @return the normalized address, or an empty string for {@code null}
     */
    @NonNull
    public static String normalizeEmail(@Nullable String email) {
        return trimToEmpty(email).toLowerCase(Locale.ROOT);
    }

    /**
     * Returns the first character of a name for a text avatar.
     *
     * @param name display name, possibly {@code null}
     * @return an upper-case initial, or "?" when the name is blank
     */
    @NonNull
    public static String initialOf(@Nullable String name) {
        String trimmed = trimToEmpty(name);
        if (trimmed.isEmpty()) {
            return "?";
        }
        int codePoint = trimmed.codePointAt(0);
        return new String(Character.toChars(codePoint)).toUpperCase(Locale.getDefault());
    }

    /**
     * Trims text, treating {@code null} as empty.
     *
     * @param value text, possibly {@code null}
     * @return the trimmed text, never {@code null}
     */
    @NonNull
    public static String trimToEmpty(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
