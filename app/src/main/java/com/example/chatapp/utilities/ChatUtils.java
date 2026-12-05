package com.example.chatapp.utilities;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Pure rules for one-to-one conversations, kept free of Android and Firebase types so they
 * can be unit tested. The Firestore security rules in {@code firestore.rules} apply the same
 * conversation ID format, so the two must stay in step.
 */
public final class ChatUtils {

    /** Separator placed between the two UIDs in a conversation ID. */
    public static final String ID_SEPARATOR = "_";

    /** Prevents instantiation of this utility class. */
    private ChatUtils() {
    }

    /**
     * Builds the stable conversation ID for two users. The UIDs are sorted, so both accounts
     * resolve to the same Firestore document no matter who starts the chat.
     *
     * @param firstUserId  one participant's Firebase Auth UID
     * @param secondUserId the other participant's Firebase Auth UID
     * @return {@code smallerUid + "_" + largerUid}
     * @throws IllegalArgumentException if either UID is blank, contains the separator, or
     *                                  both UIDs are the same
     */
    @NonNull
    public static String conversationId(@Nullable String firstUserId,
                                        @Nullable String secondUserId) {
        requireUsableUserId(firstUserId);
        requireUsableUserId(secondUserId);
        if (firstUserId.equals(secondUserId)) {
            throw new IllegalArgumentException("A conversation needs two different users");
        }
        return firstUserId.compareTo(secondUserId) < 0
                ? firstUserId + ID_SEPARATOR + secondUserId
                : secondUserId + ID_SEPARATOR + firstUserId;
    }

    /**
     * Returns the participant of a conversation who is not {@code currentUserId}.
     *
     * @param conversationId ID built by {@link #conversationId(String, String)}
     * @param currentUserId  the signed-in user's UID
     * @return the partner's UID, or {@code null} if the ID is malformed or the current user is
     *         not a participant
     */
    @Nullable
    public static String partnerId(@Nullable String conversationId,
                                   @Nullable String currentUserId) {
        if (conversationId == null || currentUserId == null) {
            return null;
        }
        String[] parts = conversationId.split(ID_SEPARATOR, -1);
        if (parts.length != 2 || parts[0].isEmpty() || parts[1].isEmpty()) {
            return null;
        }
        if (parts[0].equals(currentUserId)) {
            return parts[1];
        }
        if (parts[1].equals(currentUserId)) {
            return parts[0];
        }
        return null;
    }

    /**
     * Checks whether a UID can be used in a conversation ID.
     *
     * @param userId Firebase Auth UID, possibly {@code null}
     * @return {@code true} if the UID is non-blank and does not contain the separator
     */
    public static boolean isUsableUserId(@Nullable String userId) {
        return userId != null && !userId.trim().isEmpty() && !userId.contains(ID_SEPARATOR);
    }

    /**
     * Prepares typed text for sending by trimming surrounding whitespace.
     *
     * @param text field contents, possibly {@code null}
     * @return the trimmed text, never {@code null}
     */
    @NonNull
    public static String normalizeMessage(@Nullable String text) {
        return text == null ? "" : text.trim();
    }

    /**
     * Checks whether a normalized message may be sent: it must not be blank and must fit
     * {@link Constants#MAX_MESSAGE_LENGTH}.
     *
     * @param normalizedText text returned by {@link #normalizeMessage(String)}
     * @return {@code true} if the message can be sent
     */
    public static boolean isSendable(@Nullable String normalizedText) {
        return normalizedText != null
                && !normalizedText.isEmpty()
                && normalizedText.length() <= Constants.MAX_MESSAGE_LENGTH;
    }

    /**
     * Throws if a UID cannot be used in a conversation ID.
     *
     * @param userId Firebase Auth UID to check
     * @throws IllegalArgumentException if the UID is not usable
     */
    private static void requireUsableUserId(@Nullable String userId) {
        if (!isUsableUserId(userId)) {
            throw new IllegalArgumentException("Invalid user ID for a conversation");
        }
    }
}
