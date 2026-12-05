package com.example.chatapp.firebase;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.chatapp.models.ChatMessage;
import com.example.chatapp.models.Conversation;
import com.example.chatapp.utilities.ChatUtils;
import com.example.chatapp.utilities.Constants;
import com.example.chatapp.utilities.NameUtils;
import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Stores one-to-one conversations in Cloud Firestore and streams their messages in real
 * time.
 *
 * <p>Data layout:</p>
 * <pre>
 * conversations/{uidA_uidB}                 participants, lastMessage, lastSenderId, updatedAt
 * conversations/{uidA_uidB}/messages/{id}   senderId, receiverId, message, timestamp
 * </pre>
 * <p>The conversation ID is the two UIDs in sorted order (see
 * {@link ChatUtils#conversationId(String, String)}), so both accounts open the same document.
 * Delivery uses Firestore snapshot listeners, so it works without push notifications.</p>
 */
public final class ChatRepository {

    /** Receives live updates for a list of items, or an error that stops the listener. */
    public interface Listener<T> {

        /**
         * Called with the complete, current list each time it changes.
         *
         * @param items the latest items
         */
        void onChanged(@NonNull List<T> items);

        /**
         * Called once if the listener fails, for example when the security rules deny access.
         *
         * @param error the Firestore error
         */
        void onError(@NonNull FirebaseFirestoreException error);
    }

    /** Prevents instantiation of this utility class. */
    private ChatRepository() {
    }

    /**
     * Starts listening to every message in a conversation, oldest first. Messages written on
     * this device appear immediately, marked pending, and update when the server confirms
     * them. The caller must remove the returned registration when the screen stops.
     *
     * @param conversationId conversation document ID
     * @param listener       receives the full, de-duplicated, sorted message list
     * @return the registration to remove when updates are no longer needed
     */
    @NonNull
    public static ListenerRegistration listenForMessages(@NonNull String conversationId,
                                                         @NonNull Listener<ChatMessage> listener) {
        return messagesCollection(conversationId)
                .orderBy(Constants.KEY_TIMESTAMP, Query.Direction.ASCENDING)
                .addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
                    if (error != null) {
                        listener.onError(error);
                        return;
                    }
                    if (snapshot != null) {
                        listener.onChanged(toMessages(snapshot));
                    }
                });
    }

    /**
     * Starts listening to the signed-in user's conversations, most recent first. Partner
     * names and avatars are not included; load them with
     * {@link UserDirectory#loadPublicProfile(String)}.
     *
     * @param currentUserId the signed-in user's UID
     * @param listener      receives the full conversation list
     * @return the registration to remove when updates are no longer needed
     */
    @NonNull
    public static ListenerRegistration listenForConversations(
            @NonNull String currentUserId, @NonNull Listener<Conversation> listener) {
        return FirebaseFirestore.getInstance()
                .collection(Constants.KEY_COLLECTION_CONVERSATIONS)
                .whereArrayContains(Constants.KEY_PARTICIPANTS, currentUserId)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        listener.onError(error);
                        return;
                    }
                    if (snapshot != null) {
                        listener.onChanged(toConversations(snapshot, currentUserId));
                    }
                });
    }

    /**
     * Sends a message: creates the message document and updates the conversation summary in
     * one atomic batch. The message shows up in open listeners right away; the returned task
     * completes when the server accepts or rejects the write.
     *
     * @param senderId   the signed-in user's UID
     * @param receiverId the partner's UID
     * @param text       message text that already passed {@link ChatUtils#isSendable(String)}
     * @return a task that fails if the server rejects the write
     */
    @NonNull
    public static Task<Void> sendMessage(@NonNull String senderId, @NonNull String receiverId,
                                         @NonNull String text) {
        String conversationId = ChatUtils.conversationId(senderId, receiverId);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference conversation = conversationDocument(conversationId);
        DocumentReference message = messagesCollection(conversationId).document();

        List<String> participants = new ArrayList<>(Arrays.asList(senderId, receiverId));
        Collections.sort(participants);
        Map<String, Object> summary = new HashMap<>();
        summary.put(Constants.KEY_PARTICIPANTS, participants);
        summary.put(Constants.KEY_LAST_MESSAGE, text);
        summary.put(Constants.KEY_LAST_SENDER_ID, senderId);
        summary.put(Constants.KEY_UPDATED_AT, FieldValue.serverTimestamp());

        Map<String, Object> record = new HashMap<>();
        record.put(Constants.KEY_SENDER_ID, senderId);
        record.put(Constants.KEY_RECEIVER_ID, receiverId);
        record.put(Constants.KEY_MESSAGE, text);
        record.put(Constants.KEY_TIMESTAMP, FieldValue.serverTimestamp());

        WriteBatch batch = db.batch();
        batch.set(conversation, summary, SetOptions.merge());
        batch.set(message, record);
        return batch.commit();
    }

    /**
     * Converts a message query snapshot into model objects.
     *
     * @param snapshot the latest query result
     * @return the de-duplicated messages, oldest first
     */
    @NonNull
    private static List<ChatMessage> toMessages(@NonNull QuerySnapshot snapshot) {
        List<ChatMessage> messages = new ArrayList<>();
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            String senderId = document.getString(Constants.KEY_SENDER_ID);
            String receiverId = document.getString(Constants.KEY_RECEIVER_ID);
            String text = document.getString(Constants.KEY_MESSAGE);
            if (senderId == null || receiverId == null || text == null) {
                continue;
            }
            messages.add(new ChatMessage(document.getId(), senderId, receiverId, text,
                    estimatedTime(document, Constants.KEY_TIMESTAMP),
                    document.getMetadata().hasPendingWrites()));
        }
        return ChatMessage.sortedUnique(messages);
    }

    /**
     * Converts a conversation query snapshot into summaries for the signed-in user.
     *
     * @param snapshot      the latest query result
     * @param currentUserId the signed-in user's UID
     * @return the conversations, most recent first
     */
    @NonNull
    private static List<Conversation> toConversations(@NonNull QuerySnapshot snapshot,
                                                      @NonNull String currentUserId) {
        List<Conversation> conversations = new ArrayList<>();
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            String partnerId = ChatUtils.partnerId(document.getId(), currentUserId);
            if (partnerId == null) {
                continue;
            }
            conversations.add(new Conversation(
                    document.getId(),
                    partnerId,
                    "",
                    "",
                    NameUtils.trimToEmpty(document.getString(Constants.KEY_LAST_MESSAGE)),
                    currentUserId.equals(document.getString(Constants.KEY_LAST_SENDER_ID)),
                    estimatedTime(document, Constants.KEY_UPDATED_AT)));
        }
        Collections.sort(conversations, Conversation.MOST_RECENT_FIRST);
        return conversations;
    }

    /**
     * Reads a timestamp field, using the local estimate while a server timestamp is pending.
     *
     * @param document document to read
     * @param field    timestamp field name
     * @return the time, or {@code null} if the field is missing
     */
    @Nullable
    private static Date estimatedTime(@NonNull DocumentSnapshot document, @NonNull String field) {
        Timestamp timestamp = document.getTimestamp(field,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
        return timestamp == null ? null : timestamp.toDate();
    }

    /**
     * Returns a conversation document.
     *
     * @param conversationId conversation ID
     * @return reference to {@code conversations/{conversationId}}
     */
    @NonNull
    private static DocumentReference conversationDocument(@NonNull String conversationId) {
        return FirebaseFirestore.getInstance()
                .collection(Constants.KEY_COLLECTION_CONVERSATIONS)
                .document(conversationId);
    }

    /**
     * Returns the messages subcollection of a conversation.
     *
     * @param conversationId conversation ID
     * @return reference to {@code conversations/{conversationId}/messages}
     */
    @NonNull
    private static CollectionReference messagesCollection(@NonNull String conversationId) {
        return conversationDocument(conversationId).collection(Constants.KEY_COLLECTION_MESSAGES);
    }
}
