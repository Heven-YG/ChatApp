package com.example.chatapp.firebase;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.chatapp.utilities.Constants;
import com.example.chatapp.utilities.NameUtils;
import com.google.firebase.firestore.DocumentSnapshot;

/**
 * Immutable view of a user's profile document stored at {@code users/{uid}}.
 *
 * <p>New profiles store {@code firstName} and {@code lastName} separately, plus a derived
 * {@code name} so older readers keep working. Lab 4 profiles only have {@code name}; for
 * them the first and last name are empty and {@link #getDisplayName()} falls back to
 * {@code name}.</p>
 */
public final class UserProfile {

    private final String userId;
    private final String firstName;
    private final String lastName;
    private final String legacyName;
    private final String email;
    private final String image;

    /**
     * Creates a profile value.
     *
     * @param userId     Firebase Auth UID
     * @param firstName  first name, or an empty string for a Lab 4 profile
     * @param lastName   last name, or an empty string for a Lab 4 profile
     * @param legacyName stored combined {@code name}, possibly empty
     * @param email      email address, never {@code null}
     * @param image      Base64 avatar, or an empty string for the default avatar
     */
    public UserProfile(@NonNull String userId, @NonNull String firstName,
                       @NonNull String lastName, @NonNull String legacyName,
                       @NonNull String email, @NonNull String image) {
        this.userId = userId;
        this.firstName = firstName;
        this.lastName = lastName;
        this.legacyName = legacyName;
        this.email = email;
        this.image = image;
    }

    /**
     * Builds a profile from a Firestore document, replacing missing fields with empty strings.
     *
     * @param snapshot document read from {@code users/{uid}}
     * @return the profile, or {@code null} if the document does not exist
     */
    @Nullable
    public static UserProfile fromSnapshot(@NonNull DocumentSnapshot snapshot) {
        if (!snapshot.exists()) {
            return null;
        }
        return new UserProfile(
                snapshot.getId(),
                valueOrEmpty(snapshot.getString(Constants.KEY_FIRST_NAME)),
                valueOrEmpty(snapshot.getString(Constants.KEY_LAST_NAME)),
                valueOrEmpty(snapshot.getString(Constants.KEY_NAME)),
                valueOrEmpty(snapshot.getString(Constants.KEY_EMAIL)),
                valueOrEmpty(snapshot.getString(Constants.KEY_IMAGE)));
    }

    /**
     * Replaces {@code null} with an empty string and trims the value.
     *
     * @param value possibly-null text
     * @return the trimmed text, or an empty string
     */
    @NonNull
    private static String valueOrEmpty(@Nullable String value) {
        return NameUtils.trimToEmpty(value);
    }

    /**
     * Returns the Firebase Auth UID this profile belongs to.
     *
     * @return the user ID
     */
    @NonNull
    public String getUserId() {
        return userId;
    }

    /**
     * Returns the first name.
     *
     * @return the first name, or an empty string for a Lab 4 profile
     */
    @NonNull
    public String getFirstName() {
        return firstName;
    }

    /**
     * Returns the last name.
     *
     * @return the last name, or an empty string for a Lab 4 profile
     */
    @NonNull
    public String getLastName() {
        return lastName;
    }

    /**
     * Returns the name shown in the app: first and last name when stored separately,
     * otherwise the Lab 4 combined name, otherwise the email's local part.
     *
     * @return the display name, possibly empty
     */
    @NonNull
    public String getDisplayName() {
        return NameUtils.displayName(firstName, lastName, legacyName, email);
    }

    /**
     * Returns the email address saved in the profile.
     *
     * @return the email, possibly empty
     */
    @NonNull
    public String getEmail() {
        return email;
    }

    /**
     * Returns the Base64 avatar.
     *
     * @return the encoded image, or an empty string when the default avatar is used
     */
    @NonNull
    public String getImage() {
        return image;
    }
}
