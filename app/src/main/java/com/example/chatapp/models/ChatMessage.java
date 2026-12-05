package com.example.chatapp.models;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One chat message stored at {@code conversations/{conversationId}/messages/{id}}.
 *
 * <p>The Firestore document holds {@code senderId}, {@code receiverId}, {@code message}, and
 * {@code timestamp}. The {@code id} is the document ID and is used to remove duplicates. A
 * message written on this device but not yet confirmed by the server is marked
 * {@code pending}; its timestamp is the local estimate until the server time arrives.</p>
 */
public final class ChatMessage {

    /**
     * Orders messages from oldest to newest. Messages without a time yet go last, and the
     * document ID breaks ties so the order never changes between refreshes.
     */
    public static final Comparator<ChatMessage> CHRONOLOGICAL = (first, second) -> {
        Date a = first.getTimestamp();
        Date b = second.getTimestamp();
        if (a == null && b != null) {
            return 1;
        }
        if (a != null && b == null) {
            return -1;
        }
        if (a != null) {
            int byTime = a.compareTo(b);
            if (byTime != 0) {
                return byTime;
            }
        }
        return first.getId().compareTo(second.getId());
    };

    private final String id;
    private final String senderId;
    private final String receiverId;
    private final String message;
    private final Date timestamp;
    private final boolean pending;

    /**
     * Creates a message value.
     *
     * @param id         Firestore document ID
     * @param senderId   UID of the sender
     * @param receiverId UID of the receiver
     * @param message    message text
     * @param timestamp  server time, a local estimate while pending, or {@code null}
     * @param pending    {@code true} while the write has not been confirmed by the server
     */
    public ChatMessage(@NonNull String id, @NonNull String senderId, @NonNull String receiverId,
                       @NonNull String message, @Nullable Date timestamp, boolean pending) {
        this.id = id;
        this.senderId = senderId;
        this.receiverId = receiverId;
        this.message = message;
        this.timestamp = timestamp == null ? null : new Date(timestamp.getTime());
        this.pending = pending;
    }

    /**
     * Removes messages with a repeated document ID, keeping the last copy seen, and sorts the
     * rest with {@link #CHRONOLOGICAL}.
     *
     * @param messages messages in any order, possibly with duplicates
     * @return a new sorted list with one entry per document ID
     */
    @NonNull
    public static List<ChatMessage> sortedUnique(@NonNull Collection<ChatMessage> messages) {
        Map<String, ChatMessage> byId = new LinkedHashMap<>();
        for (ChatMessage message : messages) {
            byId.put(message.getId(), message);
        }
        List<ChatMessage> result = new ArrayList<>(byId.values());
        Collections.sort(result, CHRONOLOGICAL);
        return result;
    }

    /**
     * Returns the Firestore document ID.
     *
     * @return the message ID
     */
    @NonNull
    public String getId() {
        return id;
    }

    /**
     * Returns the sender's UID.
     *
     * @return the sender ID
     */
    @NonNull
    public String getSenderId() {
        return senderId;
    }

    /**
     * Returns the receiver's UID.
     *
     * @return the receiver ID
     */
    @NonNull
    public String getReceiverId() {
        return receiverId;
    }

    /**
     * Returns the message text.
     *
     * @return the text
     */
    @NonNull
    public String getMessage() {
        return message;
    }

    /**
     * Returns the message time.
     *
     * @return a copy of the time, or {@code null} if none is known yet
     */
    @Nullable
    public Date getTimestamp() {
        return timestamp == null ? null : new Date(timestamp.getTime());
    }

    /**
     * Reports whether the server has not confirmed this message yet.
     *
     * @return {@code true} while the write is pending
     */
    public boolean isPending() {
        return pending;
    }

    /**
     * Reports whether the given user sent this message.
     *
     * @param userId UID to compare, possibly {@code null}
     * @return {@code true} if {@code userId} is the sender
     */
    public boolean isSentBy(@Nullable String userId) {
        return senderId.equals(userId);
    }

    /**
     * Compares every field, so the adapter can tell when a row needs to be redrawn.
     *
     * @param other object to compare
     * @return {@code true} if all fields are equal
     */
    @Override
    public boolean equals(@Nullable Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ChatMessage)) {
            return false;
        }
        ChatMessage that = (ChatMessage) other;
        return pending == that.pending
                && id.equals(that.id)
                && senderId.equals(that.senderId)
                && receiverId.equals(that.receiverId)
                && message.equals(that.message)
                && Objects.equals(timestamp, that.timestamp);
    }

    /**
     * Returns a hash code consistent with {@link #equals(Object)}.
     *
     * @return the hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(id, senderId, receiverId, message, timestamp, pending);
    }
}
