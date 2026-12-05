package com.example.chatapp.adapters;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.chatapp.R;
import com.example.chatapp.databinding.ItemContainerReceivedMessageBinding;
import com.example.chatapp.databinding.ItemContainerSentMessageBinding;
import com.example.chatapp.models.ChatMessage;
import com.example.chatapp.utilities.ChatTimeFormatter;

import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Shows chat messages with two row layouts: messages the signed-in user sent are drawn on
 * the right ({@code item_container_sent_message.xml}) and messages from the partner on the
 * left with the partner's avatar ({@code item_container_received_message.xml}).
 *
 * <p>Rows are matched by Firestore document ID, so a list update never duplicates a message;
 * a pending message is redrawn in place when the server confirms it.</p>
 */
public class ChatAdapter extends ListAdapter<ChatMessage, RecyclerView.ViewHolder> {

    /** View type for messages sent by the signed-in user. */
    public static final int VIEW_TYPE_SENT = 1;

    /** View type for messages received from the partner. */
    public static final int VIEW_TYPE_RECEIVED = 2;

    private static final DiffUtil.ItemCallback<ChatMessage> DIFF =
            new DiffUtil.ItemCallback<ChatMessage>() {

                /**
                 * Treats two rows as the same message when their document IDs match.
                 *
                 * @param oldItem message in the old list
                 * @param newItem message in the new list
                 * @return {@code true} if both are the same Firestore document
                 */
                @Override
                public boolean areItemsTheSame(@NonNull ChatMessage oldItem,
                                               @NonNull ChatMessage newItem) {
                    return oldItem.getId().equals(newItem.getId());
                }

                /**
                 * Redraws a row only when one of its fields changed.
                 *
                 * @param oldItem message in the old list
                 * @param newItem message in the new list
                 * @return {@code true} if nothing visible changed
                 */
                @Override
                public boolean areContentsTheSame(@NonNull ChatMessage oldItem,
                                                  @NonNull ChatMessage newItem) {
                    return oldItem.equals(newItem);
                }
            };

    private final String currentUserId;
    private String partnerName = "";
    private Bitmap partnerAvatar;

    /**
     * Creates an adapter for the signed-in user's side of a conversation.
     *
     * @param currentUserId UID of the signed-in user, used to decide which side a message is on
     */
    public ChatAdapter(@NonNull String currentUserId) {
        super(DIFF);
        this.currentUserId = currentUserId;
        setHasStableIds(true);
    }

    /**
     * Sets the partner's name and avatar used on received rows, and redraws those rows.
     *
     * @param name   partner's display name
     * @param avatar decoded avatar, or {@code null} to show the default avatar
     */
    public void setPartner(@NonNull String name, @Nullable Bitmap avatar) {
        partnerName = name;
        partnerAvatar = avatar;
        notifyItemRangeChanged(0, getItemCount());
    }

    /**
     * Returns a stable ID derived from the message's document ID.
     *
     * @param position adapter position
     * @return the stable row ID
     */
    @Override
    public long getItemId(int position) {
        return getItem(position).getId().hashCode();
    }

    /**
     * Chooses the sent or received layout for a row.
     *
     * @param position adapter position
     * @return {@link #VIEW_TYPE_SENT} or {@link #VIEW_TYPE_RECEIVED}
     */
    @Override
    public int getItemViewType(int position) {
        return getItem(position).isSentBy(currentUserId) ? VIEW_TYPE_SENT : VIEW_TYPE_RECEIVED;
    }

    /**
     * Inflates the row layout for the given view type.
     *
     * @param parent   the RecyclerView
     * @param viewType {@link #VIEW_TYPE_SENT} or {@link #VIEW_TYPE_RECEIVED}
     * @return a new view holder
     */
    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_SENT) {
            return new SentMessageViewHolder(
                    ItemContainerSentMessageBinding.inflate(inflater, parent, false));
        }
        return new ReceivedMessageViewHolder(
                ItemContainerReceivedMessageBinding.inflate(inflater, parent, false));
    }

    /**
     * Fills a row with its message.
     *
     * @param holder   the row's view holder
     * @param position adapter position
     */
    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ChatMessage message = getItem(position);
        if (holder instanceof SentMessageViewHolder) {
            ((SentMessageViewHolder) holder).bind(message);
        } else {
            ((ReceivedMessageViewHolder) holder).bind(message, partnerName, partnerAvatar);
        }
    }

    /**
     * Formats a message time for a row, or "Sending…" while the server has not confirmed it.
     *
     * @param context any context
     * @param message the message
     * @return text for the time label
     */
    @NonNull
    static String timeLabel(@NonNull Context context, @NonNull ChatMessage message) {
        if (message.isPending()) {
            return context.getString(R.string.message_sending);
        }
        return ChatTimeFormatter.format(message.getTimestamp(), new Date(),
                Locale.getDefault(), TimeZone.getDefault());
    }

    /** Holds the views of a sent-message row. */
    static final class SentMessageViewHolder extends RecyclerView.ViewHolder {

        private final ItemContainerSentMessageBinding binding;

        /**
         * Creates a holder for a sent-message row.
         *
         * @param binding inflated row binding
         */
        SentMessageViewHolder(@NonNull ItemContainerSentMessageBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        /**
         * Shows a message the signed-in user sent.
         *
         * @param message the message to show
         */
        void bind(@NonNull ChatMessage message) {
            Context context = binding.getRoot().getContext();
            String time = timeLabel(context, message);
            binding.textMessage.setText(message.getMessage());
            binding.textDateTime.setText(time);
            binding.getRoot().setContentDescription(
                    context.getString(R.string.cd_sent_message, message.getMessage(), time));
        }
    }

    /** Holds the views of a received-message row. */
    static final class ReceivedMessageViewHolder extends RecyclerView.ViewHolder {

        private final ItemContainerReceivedMessageBinding binding;

        /**
         * Creates a holder for a received-message row.
         *
         * @param binding inflated row binding
         */
        ReceivedMessageViewHolder(@NonNull ItemContainerReceivedMessageBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        /**
         * Shows a message from the partner with the partner's avatar.
         *
         * @param message     the message to show
         * @param partnerName partner's display name, for accessibility
         * @param avatar      partner's decoded avatar, or {@code null} for the default avatar
         */
        void bind(@NonNull ChatMessage message, @NonNull String partnerName,
                  @Nullable Bitmap avatar) {
            Context context = binding.getRoot().getContext();
            String time = timeLabel(context, message);
            binding.textMessage.setText(message.getMessage());
            binding.textDateTime.setText(time);
            if (avatar != null) {
                binding.imageProfile.setImageBitmap(avatar);
            } else {
                binding.imageProfile.setImageResource(R.drawable.ic_default_avatar);
            }
            binding.getRoot().setContentDescription(context.getString(
                    R.string.cd_received_message, partnerName, message.getMessage(), time));
        }
    }
}
