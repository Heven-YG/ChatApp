package com.example.chatapp.firebase;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.chatapp.utilities.Constants;
import com.example.chatapp.utilities.NameUtils;
import com.example.chatapp.utilities.TaskUtils;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.Map;

/**
 * The part of a profile other users may see, and the exact-email lookup used to find a chat
 * partner.
 *
 * <p>Private profiles at {@code users/{uid}} are readable only by their owner. Each user
 * publishes two small documents instead:</p>
 * <ul>
 *     <li>{@code publicProfiles/{uid}}: first name, last name, display name, and avatar.</li>
 *     <li>{@code emailLookup/{normalizedEmail}}: only the owner's UID. The security rules
 *     allow reading one address at a time but never listing, so addresses cannot be
 *     harvested.</li>
 * </ul>
 * <p>Both are written whenever a user registers or opens the home screen, which also backfills
 * accounts created by the Lab 4 app the first time they sign in.</p>
 */
public final class UserDirectory {

    /** Prevents instantiation of this utility class. */
    private UserDirectory() {
    }

    /**
     * A partner's public details.
     */
    public static final class PublicProfile {

        private final String userId;
        private final String displayName;
        private final String image;

        /**
         * Creates a public profile value.
         *
         * @param userId      Firebase Auth UID
         * @param displayName name to show in chat
         * @param image       Base64 avatar, or an empty string
         */
        public PublicProfile(@NonNull String userId, @NonNull String displayName,
                             @NonNull String image) {
            this.userId = userId;
            this.displayName = displayName;
            this.image = image;
        }

        /**
         * Returns the partner's UID.
         *
         * @return the user ID
         */
        @NonNull
        public String getUserId() {
            return userId;
        }

        /**
         * Returns the partner's display name.
         *
         * @return the name, possibly empty
         */
        @NonNull
        public String getDisplayName() {
            return displayName;
        }

        /**
         * Returns the partner's avatar.
         *
         * @return the Base64 image, or an empty string for the default avatar
         */
        @NonNull
        public String getImage() {
            return image;
        }
    }

    /**
     * Publishes the signed-in user's public profile card and email lookup entry in one
     * atomic batch. Safe to repeat; it overwrites the same two documents.
     *
     * @param profile the user's own private profile
     * @return a task that succeeds once the server confirms the write; it completes
     *         immediately when the profile has no usable email
     */
    @NonNull
    public static Task<Void> publish(@NonNull UserProfile profile) {
        String emailKey = NameUtils.normalizeEmail(profile.getEmail());
        if (emailKey.isEmpty() || emailKey.contains("/")) {
            return Tasks.forResult(null);
        }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        Map<String, Object> card = new HashMap<>();
        card.put(Constants.KEY_FIRST_NAME, profile.getFirstName());
        card.put(Constants.KEY_LAST_NAME, profile.getLastName());
        card.put(Constants.KEY_NAME, profile.getDisplayName());
        card.put(Constants.KEY_IMAGE, profile.getImage());
        card.put(Constants.KEY_UPDATED_AT, FieldValue.serverTimestamp());

        Map<String, Object> lookup = new HashMap<>();
        lookup.put(Constants.KEY_LOOKUP_USER_ID, profile.getUserId());
        lookup.put(Constants.KEY_UPDATED_AT, FieldValue.serverTimestamp());

        WriteBatch batch = db.batch();
        batch.set(publicProfileDocument(profile.getUserId()), card);
        batch.set(db.collection(Constants.KEY_COLLECTION_EMAIL_LOOKUP).document(emailKey), lookup);
        return TaskUtils.withTimeout(batch.commit(), Constants.FIRESTORE_TIMEOUT_MILLIS);
    }

    /**
     * Finds a user by exact email address. The address is trimmed and lower-cased first, so
     * the match ignores case.
     *
     * @param email address as typed by the user
     * @return a task with the user's UID, or {@code null} if no account uses that address
     */
    @NonNull
    public static Task<String> findUserIdByEmail(@NonNull String email) {
        String emailKey = NameUtils.normalizeEmail(email);
        if (emailKey.isEmpty() || emailKey.contains("/")) {
            return Tasks.forResult(null);
        }
        DocumentReference reference = FirebaseFirestore.getInstance()
                .collection(Constants.KEY_COLLECTION_EMAIL_LOOKUP)
                .document(emailKey);
        return TaskUtils.withTimeout(reference.get(), Constants.FIRESTORE_TIMEOUT_MILLIS)
                .continueWith(task -> {
                    DocumentSnapshot snapshot = task.getResult();
                    String userId = snapshot.exists()
                            ? snapshot.getString(Constants.KEY_LOOKUP_USER_ID) : null;
                    return userId == null || userId.isEmpty() ? null : userId;
                });
    }

    /**
     * Loads a user's public profile card.
     *
     * @param userId Firebase Auth UID
     * @return a task with the card; a user who has not published one yet gets an empty name
     *         and the default avatar instead of an error
     */
    @NonNull
    public static Task<PublicProfile> loadPublicProfile(@NonNull String userId) {
        return TaskUtils.withTimeout(publicProfileDocument(userId).get(),
                        Constants.FIRESTORE_TIMEOUT_MILLIS)
                .continueWith(task -> fromSnapshot(userId, task.getResult()));
    }

    /**
     * Converts a public profile document into a value.
     *
     * @param userId   UID the document belongs to
     * @param snapshot document read from {@code publicProfiles/{userId}}, possibly missing
     * @return the public profile, with empty fields when the document does not exist
     */
    @NonNull
    private static PublicProfile fromSnapshot(@NonNull String userId,
                                              @Nullable DocumentSnapshot snapshot) {
        if (snapshot == null || !snapshot.exists()) {
            return new PublicProfile(userId, "", "");
        }
        String name = NameUtils.displayName(
                snapshot.getString(Constants.KEY_FIRST_NAME),
                snapshot.getString(Constants.KEY_LAST_NAME),
                snapshot.getString(Constants.KEY_NAME),
                null);
        return new PublicProfile(userId, name,
                NameUtils.trimToEmpty(snapshot.getString(Constants.KEY_IMAGE)));
    }

    /**
     * Returns the public profile document for a user.
     *
     * @param userId Firebase Auth UID
     * @return reference to {@code publicProfiles/{userId}}
     */
    @NonNull
    private static DocumentReference publicProfileDocument(@NonNull String userId) {
        return FirebaseFirestore.getInstance()
                .collection(Constants.KEY_COLLECTION_PUBLIC_PROFILES)
                .document(userId);
    }
}
