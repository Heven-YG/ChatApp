package com.example.chatapp.models;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Comparator;
import java.util.Date;
import java.util.Objects;

/**
 * Summary of a one-to-one conversation stored at {@code conversations/{conversationId}},
 * seen from the signed-in user's side, plus the partner's public name and avatar once loaded.
 */
public final class Conversation {

    /** Orders conversations with the most recent activity first. */
    public static final Comparator<Conversation> MOST_RECENT_FIRST = (first, second) -> {
        Date a = first.getUpdatedAt();
        Date b = second.getUpdatedAt();
        if (a == null && b == null) {
            return first.getId().compareTo(second.getId());
        }
        if (a == null) {
            return -1;
        }
        if (b == null) {
            return 1;
        }
        int byTime = b.compareTo(a);
        return byTime != 0 ? byTime : first.getId().compareTo(second.getId());
    };

    private final String id;
    private final String partnerId;
    private final String partnerName;
    private final String partnerImage;
    private final String lastMessage;
    private final boolean lastSentByMe;
    private final Date updatedAt;

    /**
     * Creates a conversation summary.
     *
     * @param id           conversation document ID
     * @param partnerId    UID of the other participant
     * @param partnerName  partner's display name, or an empty string until loaded
     * @param partnerImage partner's Base64 avatar, or an empty string
     * @param lastMessage  text of the most recent message
     * @param lastSentByMe {@code true} if the signed-in user sent the most recent message
     * @param updatedAt    time of the most recent message, or {@code null} while pending
     */
    public Conversation(@NonNull String id, @NonNull String partnerId,
                        @NonNull String partnerName, @NonNull String partnerImage,
                        @NonNull String lastMessage, boolean lastSentByMe,
                        @Nullable Date updatedAt) {
        this.id = id;
        this.partnerId = partnerId;
        this.partnerName = partnerName;
        this.partnerImage = partnerImage;
        this.lastMessage = lastMessage;
        this.lastSentByMe = lastSentByMe;
        this.updatedAt = updatedAt == null ? null : new Date(updatedAt.getTime());
    }

    /**
     * Returns a copy with the partner's public profile details filled in.
     *
     * @param name  partner's display name
     * @param image partner's Base64 avatar, or an empty string
     * @return a new conversation summary
     */
    @NonNull
    public Conversation withPartner(@NonNull String name, @NonNull String image) {
        return new Conversation(id, partnerId, name, image, lastMessage, lastSentByMe, updatedAt);
    }

    /**
     * Returns the conversation document ID.
     *
     * @return the ID
     */
    @NonNull
    public String getId() {
        return id;
    }

    /**
     * Returns the other participant's UID.
     *
     * @return the partner ID
     */
    @NonNull
    public String getPartnerId() {
        return partnerId;
    }

    /**
     * Returns the partner's display name.
     *
     * @return the name, or an empty string until loaded
     */
    @NonNull
    public String getPartnerName() {
        return partnerName;
    }

    /**
     * Returns the partner's avatar.
     *
     * @return the Base64 image, or an empty string for the default avatar
     */
    @NonNull
    public String getPartnerImage() {
        return partnerImage;
    }

    /**
     * Returns the text of the most recent message.
     *
     * @return the last message
     */
    @NonNull
    public String getLastMessage() {
        return lastMessage;
    }

    /**
     * Reports whether the signed-in user sent the most recent message.
     *
     * @return {@code true} if the last message is the user's own
     */
    public boolean isLastSentByMe() {
        return lastSentByMe;
    }

    /**
     * Returns the time of the most recent message.
     *
     * @return a copy of the time, or {@code null} while pending
     */
    @Nullable
    public Date getUpdatedAt() {
        return updatedAt == null ? null : new Date(updatedAt.getTime());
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
        if (!(other instanceof Conversation)) {
            return false;
        }
        Conversation that = (Conversation) other;
        return lastSentByMe == that.lastSentByMe
                && id.equals(that.id)
                && partnerId.equals(that.partnerId)
                && partnerName.equals(that.partnerName)
                && partnerImage.equals(that.partnerImage)
                && lastMessage.equals(that.lastMessage)
                && Objects.equals(updatedAt, that.updatedAt);
    }

    /**
     * Returns a hash code consistent with {@link #equals(Object)}.
     *
     * @return the hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(id, partnerId, partnerName, partnerImage, lastMessage,
                lastSentByMe, updatedAt);
    }
}
