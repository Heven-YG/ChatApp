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
import com.example.chatapp.databinding.ItemConversationBinding;
import com.example.chatapp.models.Conversation;
import com.example.chatapp.utilities.ChatTimeFormatter;
import com.example.chatapp.utilities.ImageUtils;

import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Shows the signed-in user's conversations on the home screen, each with the partner's
 * avatar, name, last message, and time. Tapping a row reopens that conversation.
 */
public class ConversationAdapter extends ListAdapter<Conversation, ConversationAdapter.ViewHolder> {

    /** Receives taps on a conversation row. */
    public interface OnConversationClickListener {

        /**
         * Called when the user taps a conversation.
         *
         * @param conversation the tapped conversation
         */
        void onConversationClick(@NonNull Conversation conversation);
    }

    private static final DiffUtil.ItemCallback<Conversation> DIFF =
            new DiffUtil.ItemCallback<Conversation>() {

                /**
                 * Treats two rows as the same conversation when their IDs match.
                 *
                 * @param oldItem conversation in the old list
                 * @param newItem conversation in the new list
                 * @return {@code true} if both are the same Firestore document
                 */
                @Override
                public boolean areItemsTheSame(@NonNull Conversation oldItem,
                                               @NonNull Conversation newItem) {
                    return oldItem.getId().equals(newItem.getId());
                }

                /**
                 * Redraws a row only when one of its fields changed.
                 *
                 * @param oldItem conversation in the old list
                 * @param newItem conversation in the new list
                 * @return {@code true} if nothing visible changed
                 */
                @Override
                public boolean areContentsTheSame(@NonNull Conversation oldItem,
                                                  @NonNull Conversation newItem) {
                    return oldItem.equals(newItem);
                }
            };

    private final OnConversationClickListener listener;
    /** Decoded avatars keyed by the Base64 string, so rows do not decode on every bind. */
    private final Map<String, Bitmap> avatarCache = new HashMap<>();

    /**
     * Creates the adapter.
     *
     * @param listener receives taps on rows
     */
    public ConversationAdapter(@NonNull OnConversationClickListener listener) {
        super(DIFF);
        this.listener = listener;
    }

    /**
     * Inflates a conversation row.
     *
     * @param parent   the RecyclerView
     * @param viewType unused; there is one row type
     * @return a new view holder
     */
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemConversationBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    /**
     * Fills a row with its conversation.
     *
     * @param holder   the row's view holder
     * @param position adapter position
     */
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Conversation conversation = getItem(position);
        holder.bind(conversation, avatarFor(conversation.getPartnerImage()));
        holder.itemView.setOnClickListener(v -> listener.onConversationClick(conversation));
    }

    /**
     * Returns the decoded avatar for a Base64 image, decoding it once.
     *
     * @param image Base64 image, possibly empty
     * @return the bitmap, or {@code null} for the default avatar
     */
    @Nullable
    private Bitmap avatarFor(@NonNull String image) {
        if (image.isEmpty()) {
            return null;
        }
        if (!avatarCache.containsKey(image)) {
            avatarCache.put(image, ImageUtils.decodeBase64(image));
        }
        return avatarCache.get(image);
    }

    /** Holds the views of a conversation row. */
    static final class ViewHolder extends RecyclerView.ViewHolder {

        private final ItemConversationBinding binding;

        /**
         * Creates a holder for a conversation row.
         *
         * @param binding inflated row binding
         */
        ViewHolder(@NonNull ItemConversationBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        /**
         * Shows a conversation's partner, last message, and time.
         *
         * @param conversation the conversation to show
         * @param avatar       partner's decoded avatar, or {@code null} for the default
         */
        void bind(@NonNull Conversation conversation, @Nullable Bitmap avatar) {
            Context context = binding.getRoot().getContext();
            String name = conversation.getPartnerName().isEmpty()
                    ? context.getString(R.string.unknown_partner) : conversation.getPartnerName();
            binding.textPartnerName.setText(name);
            binding.textLastMessage.setText(conversation.isLastSentByMe()
                    ? context.getString(R.string.last_message_you, conversation.getLastMessage())
                    : conversation.getLastMessage());
            binding.textTime.setText(ChatTimeFormatter.format(conversation.getUpdatedAt(),
                    new Date(), Locale.getDefault(), TimeZone.getDefault()));
            if (avatar != null) {
                binding.imagePartner.setImageBitmap(avatar);
            } else {
                binding.imagePartner.setImageResource(R.drawable.ic_default_avatar);
            }
            binding.imagePartner.setContentDescription(
                    context.getString(R.string.cd_partner_avatar, name));
        }
    }
}
