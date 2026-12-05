package com.example.chatapp.models;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Date;
import java.util.List;

/**
 * Unit tests for {@link ChatMessage} ordering and de-duplication.
 */
public class ChatMessageTest {

    /** Messages are ordered oldest first, with pending (no time yet) messages last. */
    @Test
    public void sortedUnique_ordersChronologicallyWithPendingLast() {
        ChatMessage pending = message("p", null, true);
        ChatMessage newer = message("b", new Date(2_000), false);
        ChatMessage older = message("c", new Date(1_000), false);

        List<ChatMessage> sorted = ChatMessage.sortedUnique(Arrays.asList(pending, newer, older));

        assertEquals("c", sorted.get(0).getId());
        assertEquals("b", sorted.get(1).getId());
        assertEquals("p", sorted.get(2).getId());
    }

    /**
     * A repeated document ID appears once, and the latest copy wins, for example when a
     * pending message is confirmed by the server.
     */
    @Test
    public void sortedUnique_removesDuplicateIdsKeepingLatestCopy() {
        ChatMessage local = message("m1", new Date(1_000), true);
        ChatMessage confirmed = message("m1", new Date(1_500), false);
        ChatMessage other = message("m2", new Date(1_200), false);

        List<ChatMessage> sorted =
                ChatMessage.sortedUnique(Arrays.asList(local, other, confirmed));

        assertEquals(2, sorted.size());
        assertEquals("m2", sorted.get(0).getId());
        assertEquals("m1", sorted.get(1).getId());
        assertFalse(sorted.get(1).isPending());
    }

    /** Messages with the same time keep a stable order by document ID. */
    @Test
    public void chronological_breaksTiesById() {
        Date same = new Date(5_000);
        List<ChatMessage> sorted = ChatMessage.sortedUnique(
                Arrays.asList(message("z", same, false), message("a", same, false)));
        assertEquals("a", sorted.get(0).getId());
    }

    /** The sender check decides which side of the chat a message is drawn on. */
    @Test
    public void isSentBy_matchesSenderOnly() {
        ChatMessage message = message("m", new Date(), false);
        assertTrue(message.isSentBy("me"));
        assertFalse(message.isSentBy("you"));
        assertFalse(message.isSentBy(null));
    }

    /**
     * Builds a message from "me" to "you".
     *
     * @param id      document ID
     * @param time    timestamp, or {@code null}
     * @param pending whether the write is pending
     * @return the message
     */
    private static ChatMessage message(String id, Date time, boolean pending) {
        return new ChatMessage(id, "me", "you", "text " + id, time, pending);
    }
}
