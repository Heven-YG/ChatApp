package com.example.chatapp.activities;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;

import com.example.chatapp.R;
import com.example.chatapp.adapters.ConversationAdapter;
import com.example.chatapp.databinding.ActivityMainBinding;
import com.example.chatapp.firebase.ChatRepository;
import com.example.chatapp.firebase.FcmTokenManager;
import com.example.chatapp.firebase.FirebaseErrorMessages;
import com.example.chatapp.firebase.SessionManager;
import com.example.chatapp.firebase.UserDirectory;
import com.example.chatapp.firebase.UserProfile;
import com.example.chatapp.firebase.UserRepository;
import com.example.chatapp.models.Conversation;
import com.example.chatapp.utilities.Constants;
import com.example.chatapp.utilities.ImageUtils;
import com.example.chatapp.utilities.InsetsUtils;
import com.example.chatapp.utilities.NameUtils;
import com.example.chatapp.utilities.PreferenceManager;
import com.example.chatapp.utilities.ValidationUtils;
import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Signed-in home screen: the user's profile, a field to start a chat by a partner's email,
 * and a live list of existing conversations that can be reopened.
 *
 * <p>Access requires a signed-in Firebase user; otherwise the user is sent to
 * {@link SignInActivity}. A cached profile is shown immediately only if it belongs to the
 * current Firebase user, and the latest profile is then fetched from Firestore. After the
 * profile loads, the user's public card and email lookup entry are published so partners can
 * find them; this also migrates Lab 4 accounts the first time they sign in. This screen also
 * registers the FCM token for restored sessions and asks for notification permission on
 * Android 13 and later.</p>
 */
public class MainActivity extends AppCompatActivity {

    private static final String STATE_PERMISSION_ASKED = "notificationPermissionAsked";

    private ActivityMainBinding binding;
    private PreferenceManager preferenceManager;
    private FirebaseAuth auth;
    private ConversationAdapter conversationAdapter;
    private ListenerRegistration conversationsRegistration;
    private String userId;
    private boolean showingCachedProfile;
    private boolean signingOut;
    private boolean permissionAsked;
    private boolean directoryPublished;
    private boolean lookupInProgress;

    /** Latest conversations from Firestore, before partner details are filled in. */
    private List<Conversation> latestConversations = new ArrayList<>();
    /** Partner public profiles already loaded, keyed by UID. */
    private final Map<String, UserDirectory.PublicProfile> partnerProfiles = new HashMap<>();
    /** Partner UIDs whose public profile is being loaded. */
    private final Set<String> partnerRequests = new HashSet<>();

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                    this::onNotificationPermissionResult);

    private final FirebaseAuth.AuthStateListener authStateListener = firebaseAuth -> {
        FirebaseUser user = firebaseAuth.getCurrentUser();
        if (!signingOut && (user == null || !user.getUid().equals(userId))) {
            preferenceManager.clear();
            openSignIn();
        }
    };

    /**
     * Verifies the Firebase session, shows any valid cached profile, and starts loading the
     * latest profile.
     *
     * @param savedInstanceState previously saved state, or {@code null}
     */
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        preferenceManager = new PreferenceManager(this);
        auth = FirebaseAuth.getInstance();

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            // Firebase Auth is the source of truth; a saved flag alone never grants access.
            preferenceManager.clear();
            openSignIn();
            return;
        }
        userId = user.getUid();
        if (savedInstanceState != null) {
            permissionAsked = savedInstanceState.getBoolean(STATE_PERMISSION_ASKED, false);
        }

        WindowCompat.enableEdgeToEdge(getWindow());
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsUtils.applySystemBarAndImePadding(binding.getRoot());

        conversationAdapter = new ConversationAdapter(this::openChat);
        binding.recyclerConversations.setAdapter(conversationAdapter);
        setListeners();

        if (preferenceManager.hasCachedProfileFor(userId)) {
            displayProfile(
                    preferenceManager.getString(Constants.KEY_NAME),
                    preferenceManager.getString(Constants.KEY_EMAIL),
                    preferenceManager.getString(Constants.KEY_IMAGE));
            showingCachedProfile = true;
        } else {
            // The cache is missing or belongs to another account; never show it.
            preferenceManager.clear();
            displayProfile(null, user.getEmail(), null);
        }

        loadProfile();
        FcmTokenManager.registerCurrentToken(this);
        requestNotificationPermissionIfNeeded();
    }

    /**
     * Starts watching the session and the conversation list while the screen is visible.
     */
    @Override
    protected void onStart() {
        super.onStart();
        if (binding != null) {
            auth.addAuthStateListener(authStateListener);
            attachConversationsListener();
        }
    }

    /**
     * Stops watching the session and the conversation list while the screen is not visible.
     */
    @Override
    protected void onStop() {
        super.onStop();
        if (auth != null) {
            auth.removeAuthStateListener(authStateListener);
        }
        detachConversationsListener();
    }

    /**
     * Remembers whether the notification permission was already requested on this screen.
     *
     * @param outState bundle to write into
     */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_PERMISSION_ASKED, permissionAsked);
    }

    /**
     * Connects the toolbar menu, retry button, and partner lookup actions.
     */
    private void setListeners() {
        binding.toolbar.setOnMenuItemClickListener(this::onMenuItemClick);
        binding.buttonRetry.setOnClickListener(v -> loadProfile());
        binding.buttonStartChat.setOnClickListener(v -> startChatWithEmail());
        binding.inputPartnerEmail.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO) {
                startChatWithEmail();
                return true;
            }
            return false;
        });
        binding.inputPartnerEmail.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                binding.partnerEmailLayout.setError(null);
            }
        });
    }

    /**
     * Handles toolbar menu items.
     *
     * @param item the tapped menu item
     * @return {@code true} if the item was handled
     */
    private boolean onMenuItemClick(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_sign_out) {
            signOut();
            return true;
        }
        return false;
    }

    /**
     * Fetches the profile from Firestore. A missing profile opens the profile-completion
     * flow. Errors show a retry option, either inline or, when a cached profile is already
     * shown, as a snackbar.
     */
    private void loadProfile() {
        final String requestedUserId = userId;
        binding.layoutError.setVisibility(View.GONE);
        binding.progressBar.setVisibility(View.VISIBLE);
        UserRepository.loadProfile(requestedUserId).addOnCompleteListener(task -> {
            if (isFinishing() || isDestroyed() || signingOut) {
                return;
            }
            FirebaseUser current = auth.getCurrentUser();
            if (current == null || !requestedUserId.equals(current.getUid())) {
                return;
            }
            binding.progressBar.setVisibility(View.GONE);
            if (!task.isSuccessful()) {
                String reason = FirebaseErrorMessages.from(this, task.getException());
                if (showingCachedProfile) {
                    Snackbar.make(binding.getRoot(), R.string.error_profile_refresh,
                                    Snackbar.LENGTH_LONG)
                            .setAction(R.string.action_retry, v -> loadProfile())
                            .show();
                } else {
                    binding.textError.setText(getString(R.string.error_profile_load, reason));
                    binding.layoutError.setVisibility(View.VISIBLE);
                }
                return;
            }
            UserProfile profile = task.getResult();
            if (profile == null) {
                openCompleteProfile();
                return;
            }
            preferenceManager.saveUserProfile(requestedUserId, profile.getDisplayName(),
                    profile.getEmail(), profile.getImage());
            displayProfile(profile.getDisplayName(), profile.getEmail(), profile.getImage());
            showingCachedProfile = true;
            publishDirectoryEntry(profile);
        });
    }

    /**
     * Publishes the user's public card and email lookup entry so partners can find them.
     * Runs once per screen instance; a failure is reported but does not block the screen.
     *
     * @param profile the user's loaded profile
     */
    private void publishDirectoryEntry(@NonNull UserProfile profile) {
        if (directoryPublished) {
            return;
        }
        directoryPublished = true;
        UserDirectory.publish(profile).addOnFailureListener(this, error -> {
            directoryPublished = false;
            if (!signingOut) {
                Snackbar.make(binding.getRoot(), getString(R.string.error_directory_publish,
                                FirebaseErrorMessages.from(this, error)), Snackbar.LENGTH_LONG)
                        .show();
            }
        });
    }

    /**
     * Shows profile values, falling back to the default avatar when there is no valid image.
     *
     * @param name  display name, or {@code null}
     * @param email email address, or {@code null}
     * @param image Base64 avatar, or {@code null}/empty for the default avatar
     */
    private void displayProfile(@Nullable String name, @Nullable String email,
                                @Nullable String image) {
        binding.textName.setText(name == null ? "" : name);
        binding.textEmail.setText(email == null ? "" : email);
        Bitmap bitmap = ImageUtils.decodeBase64(image);
        if (bitmap != null) {
            binding.imageProfile.setImageBitmap(bitmap);
        } else {
            binding.imageProfile.setImageResource(R.drawable.ic_default_avatar);
        }
    }

    /**
     * Looks up the partner by the typed email and opens the chat. The match is exact after
     * trimming and ignoring case. Unknown addresses, the user's own address, and lookup
     * failures are reported on the field. Ignored while a lookup is running.
     */
    private void startChatWithEmail() {
        if (lookupInProgress || signingOut) {
            return;
        }
        CharSequence typed = binding.inputPartnerEmail.getText();
        String email = typed == null ? "" : typed.toString().trim();
        binding.partnerEmailLayout.setError(null);
        if (email.isEmpty()) {
            showLookupError(getString(R.string.error_partner_email_required));
            return;
        }
        if (!ValidationUtils.isValidEmail(email)) {
            showLookupError(getString(R.string.error_email_invalid));
            return;
        }
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            openSignIn();
            return;
        }
        if (NameUtils.normalizeEmail(email).equals(NameUtils.normalizeEmail(user.getEmail()))) {
            showLookupError(getString(R.string.error_partner_self));
            return;
        }

        setLookupLoading(true);
        UserDirectory.findUserIdByEmail(email).addOnCompleteListener(this, task -> {
            setLookupLoading(false);
            if (signingOut) {
                return;
            }
            if (!task.isSuccessful()) {
                showLookupError(getString(R.string.error_partner_lookup,
                        FirebaseErrorMessages.from(this, task.getException())));
                return;
            }
            String partnerId = task.getResult();
            if (partnerId == null) {
                showLookupError(getString(R.string.error_partner_not_found));
                return;
            }
            if (partnerId.equals(userId)) {
                showLookupError(getString(R.string.error_partner_self));
                return;
            }
            binding.inputPartnerEmail.setText(null);
            hideKeyboard();
            UserDirectory.PublicProfile known = partnerProfiles.get(partnerId);
            openChat(partnerId, known == null ? "" : known.getDisplayName());
        });
    }

    /**
     * Shows a partner lookup problem on the email field.
     *
     * @param message text to display
     */
    private void showLookupError(@NonNull String message) {
        // Focus first: gaining focus clears old errors, so the new error must come after.
        binding.inputPartnerEmail.requestFocus();
        binding.partnerEmailLayout.setError(message);
    }

    /**
     * Switches the partner lookup between its loading state and its editable state.
     *
     * @param loading {@code true} while a lookup is running
     */
    private void setLookupLoading(boolean loading) {
        lookupInProgress = loading;
        binding.progressLookup.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.buttonStartChat.setEnabled(!loading);
        binding.buttonStartChat.setText(loading ? "" : getString(R.string.action_start_chat));
        binding.buttonStartChat.setIconResource(loading ? 0 : R.drawable.ic_chat_add);
        binding.inputPartnerEmail.setEnabled(!loading);
    }

    /**
     * Hides the on-screen keyboard.
     */
    private void hideKeyboard() {
        InputMethodManager manager = ContextCompat.getSystemService(this,
                InputMethodManager.class);
        if (manager != null) {
            manager.hideSoftInputFromWindow(binding.getRoot().getWindowToken(), 0);
        }
    }

    /**
     * Attaches the live conversation list listener unless one is already attached.
     */
    private void attachConversationsListener() {
        if (conversationsRegistration != null || signingOut) {
            return;
        }
        if (conversationAdapter.getItemCount() == 0) {
            binding.progressConversations.setVisibility(View.VISIBLE);
        }
        conversationsRegistration = ChatRepository.listenForConversations(userId,
                new ChatRepository.Listener<Conversation>() {

                    /**
                     * Shows the latest conversations and loads any unknown partners.
                     *
                     * @param items the user's conversations, most recent first
                     */
                    @Override
                    public void onChanged(@NonNull List<Conversation> items) {
                        binding.progressConversations.setVisibility(View.GONE);
                        latestConversations = items;
                        showConversations();
                        loadMissingPartners(items);
                    }

                    /**
                     * Reports a listener failure, such as denied access.
                     *
                     * @param error the Firestore error
                     */
                    @Override
                    public void onError(@NonNull FirebaseFirestoreException error) {
                        conversationsRegistration = null;
                        binding.progressConversations.setVisibility(View.GONE);
                        if (!signingOut) {
                            showConversationsError(
                                    FirebaseErrorMessages.from(MainActivity.this, error));
                        }
                    }
                });
    }

    /**
     * Shows a conversation list failure in place of the list, where it stays visible, and
     * lets the user tap the message to try again.
     *
     * @param reason user-readable cause of the failure
     */
    private void showConversationsError(@NonNull String reason) {
        binding.textConversationsEmpty.setText(getString(R.string.error_conversations_load,
                reason) + "\n" + getString(R.string.action_tap_to_retry));
        binding.textConversationsEmpty.setVisibility(View.VISIBLE);
        binding.textConversationsEmpty.setOnClickListener(v -> {
            binding.textConversationsEmpty.setOnClickListener(null);
            binding.textConversationsEmpty.setClickable(false);
            binding.textConversationsEmpty.setText(R.string.conversations_empty);
            binding.textConversationsEmpty.setVisibility(View.GONE);
            attachConversationsListener();
        });
    }

    /**
     * Removes the conversation list listener if one is attached.
     */
    private void detachConversationsListener() {
        if (conversationsRegistration != null) {
            conversationsRegistration.remove();
            conversationsRegistration = null;
        }
    }

    /**
     * Shows the latest conversations with any partner names and avatars already loaded.
     */
    private void showConversations() {
        List<Conversation> rows = new ArrayList<>(latestConversations.size());
        for (Conversation conversation : latestConversations) {
            UserDirectory.PublicProfile partner = partnerProfiles.get(conversation.getPartnerId());
            rows.add(partner == null ? conversation
                    : conversation.withPartner(partner.getDisplayName(), partner.getImage()));
        }
        conversationAdapter.submitList(rows);
        // Replace any earlier error text with the normal empty-state message.
        binding.textConversationsEmpty.setOnClickListener(null);
        binding.textConversationsEmpty.setClickable(false);
        binding.textConversationsEmpty.setText(R.string.conversations_empty);
        binding.textConversationsEmpty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /**
     * Loads the public profile of each partner not seen yet, then refreshes the list.
     *
     * @param conversations the user's conversations
     */
    private void loadMissingPartners(@NonNull List<Conversation> conversations) {
        for (Conversation conversation : conversations) {
            final String partnerId = conversation.getPartnerId();
            if (partnerProfiles.containsKey(partnerId) || !partnerRequests.add(partnerId)) {
                continue;
            }
            UserDirectory.loadPublicProfile(partnerId).addOnCompleteListener(this, task -> {
                partnerRequests.remove(partnerId);
                if (task.isSuccessful()) {
                    partnerProfiles.put(partnerId, task.getResult());
                    showConversations();
                }
            });
        }
    }

    /**
     * Reopens an existing conversation.
     *
     * @param conversation the tapped conversation
     */
    private void openChat(@NonNull Conversation conversation) {
        openChat(conversation.getPartnerId(), conversation.getPartnerName());
    }

    /**
     * Opens the chat screen with a partner.
     *
     * @param partnerId   partner's stable Firebase Auth UID
     * @param partnerName partner's display name if known, otherwise an empty string
     */
    private void openChat(@NonNull String partnerId, @NonNull String partnerName) {
        Intent intent = new Intent(this, ChatActivity.class)
                .putExtra(Constants.EXTRA_PARTNER_ID, partnerId)
                .putExtra(Constants.EXTRA_PARTNER_NAME, partnerName);
        startActivity(intent);
    }

    /**
     * Signs out: stops the conversation listener, removes the FCM device association, signs
     * out of Firebase, clears the cache, and opens sign-in in a fresh task so Back cannot
     * return here. Repeated taps are ignored.
     */
    private void signOut() {
        if (signingOut) {
            return;
        }
        signingOut = true;
        detachConversationsListener();
        MenuItem item = binding.toolbar.getMenu().findItem(R.id.action_sign_out);
        if (item != null) {
            item.setEnabled(false);
            item.setTitle(R.string.signing_out);
        }
        binding.buttonRetry.setEnabled(false);
        binding.buttonStartChat.setEnabled(false);
        SessionManager.signOut(this, this::openSignIn);
    }

    /**
     * Asks for the notification permission on Android 13 and later, once per screen
     * instance, if it has not been granted yet.
     */
    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || permissionAsked) {
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        permissionAsked = true;
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
    }

    /**
     * Tells the user how to turn notifications back on if they declined.
     *
     * @param granted whether the permission was granted
     */
    private void onNotificationPermissionResult(boolean granted) {
        if (!granted && binding != null) {
            Snackbar.make(binding.getRoot(), R.string.notification_permission_denied,
                    Snackbar.LENGTH_LONG).show();
        }
    }

    /**
     * Opens the profile-completion flow for an authenticated user who has no profile.
     */
    private void openCompleteProfile() {
        Intent intent = new Intent(this, SignUpActivity.class)
                .putExtra(Constants.EXTRA_COMPLETE_PROFILE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    /**
     * Opens the sign-in screen in a fresh task and closes this screen.
     */
    private void openSignIn() {
        Intent intent = new Intent(this, SignInActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
