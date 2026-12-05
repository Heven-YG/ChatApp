package com.example.chatapp.activities;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.chatapp.R;
import com.example.chatapp.adapters.ChatAdapter;
import com.example.chatapp.databinding.ActivityChatBinding;
import com.example.chatapp.firebase.ChatRepository;
import com.example.chatapp.firebase.FirebaseErrorMessages;
import com.example.chatapp.firebase.UserDirectory;
import com.example.chatapp.models.ChatMessage;
import com.example.chatapp.utilities.ChatUtils;
import com.example.chatapp.utilities.Constants;
import com.example.chatapp.utilities.ImageUtils;
import com.example.chatapp.utilities.InsetsUtils;
import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.List;

/**
 * Private, real-time chat between the signed-in user and one partner.
 *
 * <p>The partner's stable UID arrives in {@link Constants#EXTRA_PARTNER_ID}. Both users open
 * the same Firestore conversation document, whose ID is built from the two UIDs. Messages are
 * delivered by a Firestore snapshot listener that is attached in {@link #onStart()} and
 * removed in {@link #onStop()}, so reopening or rotating the screen never adds a second
 * listener, and each update replaces the whole list so no message is shown twice.</p>
 */
public class ChatActivity extends AppCompatActivity {

    private ActivityChatBinding binding;
    private ChatAdapter adapter;
    private LinearLayoutManager layoutManager;
    private ListenerRegistration messagesRegistration;

    private String currentUserId;
    private String partnerId;
    private String partnerName = "";
    private String conversationId;
    private int lastMessageCount = -1;

    /**
     * Checks the session and partner, then builds the chat screen.
     *
     * @param savedInstanceState previously saved state, or {@code null}
     */
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            openSignIn();
            return;
        }
        currentUserId = user.getUid();
        partnerId = getIntent().getStringExtra(Constants.EXTRA_PARTNER_ID);
        if (!ChatUtils.isUsableUserId(partnerId) || partnerId.equals(currentUserId)
                || !ChatUtils.isUsableUserId(currentUserId)) {
            Toast.makeText(this, R.string.error_chat_unavailable, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        conversationId = ChatUtils.conversationId(currentUserId, partnerId);
        String nameExtra = getIntent().getStringExtra(Constants.EXTRA_PARTNER_NAME);
        partnerName = nameExtra == null ? "" : nameExtra;

        WindowCompat.enableEdgeToEdge(getWindow());
        binding = ActivityChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsUtils.applySystemBarAndImePadding(binding.getRoot());

        setUpMessageList();
        setListeners();
        showPartner(partnerName, null);
        loadPartner();
    }

    /**
     * Starts listening for messages while the screen is visible.
     */
    @Override
    protected void onStart() {
        super.onStart();
        if (binding == null) {
            return;
        }
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            openSignIn();
            return;
        }
        attachMessagesListener();
    }

    /**
     * Stops listening for messages when the screen is no longer visible.
     */
    @Override
    protected void onStop() {
        super.onStop();
        detachMessagesListener();
    }

    /**
     * Configures the message list to start at the bottom and stay pinned there when the
     * keyboard opens.
     */
    private void setUpMessageList() {
        adapter = new ChatAdapter(currentUserId);
        layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true);
        binding.chatRecyclerView.setLayoutManager(layoutManager);
        binding.chatRecyclerView.setAdapter(adapter);
        binding.chatRecyclerView.addOnLayoutChangeListener(
                (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                    // The list got shorter (keyboard opened): keep the newest message visible.
                    if (bottom < oldBottom) {
                        scrollToLatest();
                    }
                });
    }

    /**
     * Connects the back button, send button, keyboard send action, and the text watcher that
     * enables sending only when there is something to send.
     */
    private void setListeners() {
        binding.buttonBack.setOnClickListener(v -> finish());
        binding.buttonSend.setOnClickListener(v -> sendMessage());
        binding.inputMessage.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendMessage();
                return true;
            }
            return false;
        });
        binding.inputMessage.addTextChangedListener(new TextWatcher() {

            /**
             * Not used.
             *
             * @param s     text before the change
             * @param start start of the changed range
             * @param count number of characters being replaced
             * @param after number of replacement characters
             */
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            /**
             * Not used.
             *
             * @param s      text after the change
             * @param start  start of the changed range
             * @param before number of characters replaced
             * @param count  number of new characters
             */
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            /**
             * Enables the send button only for a non-blank message.
             *
             * @param s the edited text
             */
            @Override
            public void afterTextChanged(Editable s) {
                updateSendButton();
            }
        });
        updateSendButton();
    }

    /**
     * Enables or dims the send button depending on whether the typed text can be sent.
     */
    private void updateSendButton() {
        boolean sendable = ChatUtils.isSendable(
                ChatUtils.normalizeMessage(textOf(binding.inputMessage.getText())));
        binding.buttonSend.setEnabled(sendable);
        binding.buttonSend.setAlpha(sendable ? 1f : 0.4f);
    }

    /**
     * Loads the partner's public name and avatar for the header and received rows. A failure
     * keeps the name passed in the intent and the default avatar.
     */
    private void loadPartner() {
        UserDirectory.loadPublicProfile(partnerId).addOnCompleteListener(task -> {
            if (isFinishing() || isDestroyed() || !task.isSuccessful()) {
                return;
            }
            UserDirectory.PublicProfile profile = task.getResult();
            String name = profile.getDisplayName().isEmpty()
                    ? partnerName : profile.getDisplayName();
            showPartner(name, ImageUtils.decodeBase64(profile.getImage()));
        });
    }

    /**
     * Shows the partner in the header and passes the avatar to the message rows.
     *
     * @param name   partner's display name, possibly empty
     * @param avatar decoded avatar, or {@code null} for the default avatar
     */
    private void showPartner(@NonNull String name, @Nullable Bitmap avatar) {
        partnerName = name;
        String shownName = name.isEmpty() ? getString(R.string.unknown_partner) : name;
        binding.textPartnerName.setText(shownName);
        binding.imagePartner.setContentDescription(
                getString(R.string.cd_partner_avatar, shownName));
        if (avatar != null) {
            binding.imagePartner.setImageBitmap(avatar);
        } else {
            binding.imagePartner.setImageResource(R.drawable.ic_default_avatar);
        }
        adapter.setPartner(shownName, avatar);
    }

    /**
     * Attaches the real-time message listener unless one is already attached.
     */
    private void attachMessagesListener() {
        if (messagesRegistration != null) {
            return;
        }
        binding.progressBar.setVisibility(adapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
        messagesRegistration = ChatRepository.listenForMessages(conversationId,
                new ChatRepository.Listener<ChatMessage>() {

                    /**
                     * Shows the latest message list.
                     *
                     * @param items every message in the conversation, oldest first
                     */
                    @Override
                    public void onChanged(@NonNull List<ChatMessage> items) {
                        showMessages(items);
                    }

                    /**
                     * Reports a listener failure, such as denied access.
                     *
                     * @param error the Firestore error
                     */
                    @Override
                    public void onError(@NonNull FirebaseFirestoreException error) {
                        messagesRegistration = null;
                        binding.progressBar.setVisibility(View.GONE);
                        showMessagesError(FirebaseErrorMessages.from(ChatActivity.this, error));
                    }
                });
    }

    /**
     * Shows a message-loading failure in the middle of the chat, where it stays visible, and
     * lets the user tap it to try again.
     *
     * @param reason user-readable cause of the failure
     */
    private void showMessagesError(@NonNull String reason) {
        binding.textEmpty.setText(getString(R.string.error_messages_load, reason) + "\n"
                + getString(R.string.action_tap_to_retry));
        binding.textEmpty.setVisibility(View.VISIBLE);
        binding.textEmpty.setOnClickListener(v -> {
            binding.textEmpty.setOnClickListener(null);
            binding.textEmpty.setClickable(false);
            binding.textEmpty.setText(R.string.chat_empty);
            binding.textEmpty.setVisibility(View.GONE);
            attachMessagesListener();
        });
    }

    /**
     * Removes the message listener if one is attached.
     */
    private void detachMessagesListener() {
        if (messagesRegistration != null) {
            messagesRegistration.remove();
            messagesRegistration = null;
        }
    }

    /**
     * Replaces the displayed messages and scrolls to the newest one when a message arrives.
     *
     * @param messages every message in the conversation, oldest first
     */
    private void showMessages(@NonNull List<ChatMessage> messages) {
        binding.progressBar.setVisibility(View.GONE);
        // Replace any earlier error text with the normal empty-state message.
        binding.textEmpty.setOnClickListener(null);
        binding.textEmpty.setClickable(false);
        binding.textEmpty.setText(R.string.chat_empty);
        binding.textEmpty.setVisibility(messages.isEmpty() ? View.VISIBLE : View.GONE);
        final boolean grew = messages.size() > lastMessageCount;
        lastMessageCount = messages.size();
        adapter.submitList(messages, () -> {
            if (grew) {
                scrollToLatest();
            }
        });
    }

    /**
     * Scrolls the list to the newest message.
     */
    private void scrollToLatest() {
        int count = adapter.getItemCount();
        if (count > 0) {
            binding.chatRecyclerView.post(() -> binding.chatRecyclerView.scrollToPosition(
                    adapter.getItemCount() - 1));
        }
    }

    /**
     * Sends the typed message. The field is cleared right away, so a second tap finds nothing
     * to send and the same text cannot be sent twice by accident. If the server rejects the
     * write, the text is offered back with a retry action.
     */
    private void sendMessage() {
        String text = ChatUtils.normalizeMessage(textOf(binding.inputMessage.getText()));
        if (text.isEmpty()) {
            return;
        }
        if (!ChatUtils.isSendable(text)) {
            binding.inputMessage.setError(getResources().getQuantityString(
                    R.plurals.error_message_too_long, Constants.MAX_MESSAGE_LENGTH,
                    Constants.MAX_MESSAGE_LENGTH));
            return;
        }
        binding.inputMessage.setText(null);
        sendText(text);
    }

    /**
     * Writes one message to Firestore for the signed-in user.
     *
     * @param text normalized message text that passed {@link ChatUtils#isSendable(String)}
     */
    private void sendText(@NonNull String text) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || !user.getUid().equals(currentUserId)) {
            openSignIn();
            return;
        }
        ChatRepository.sendMessage(currentUserId, partnerId, text)
                .addOnFailureListener(this, error -> onSendFailed(text, error));
    }

    /**
     * Tells the user a message was not sent and offers to send the same text again.
     *
     * @param text  the message that failed
     * @param error the reason it failed
     */
    private void onSendFailed(@NonNull String text, @NonNull Exception error) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Snackbar.make(binding.getRoot(), getString(R.string.error_message_send,
                        FirebaseErrorMessages.from(this, error)), Snackbar.LENGTH_INDEFINITE)
                .setAnchorView(binding.layoutCompose)
                .setAction(R.string.action_retry, v -> sendText(text))
                .show();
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

    /**
     * Converts editable text to a non-null string.
     *
     * @param text field contents, possibly {@code null}
     * @return the text, or an empty string
     */
    @NonNull
    private static String textOf(@Nullable CharSequence text) {
        return text == null ? "" : text.toString();
    }
}
