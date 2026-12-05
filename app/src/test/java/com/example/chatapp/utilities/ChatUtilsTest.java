package com.example.chatapp.utilities;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for {@link ChatUtils}.
 */
public class ChatUtilsTest {

    /** Both accounts resolve to the same conversation ID regardless of argument order. */
    @Test
    public void conversationId_isStableForEitherAccount() {
        String fromA = ChatUtils.conversationId("uidAlice", "uidBob");
        String fromB = ChatUtils.conversationId("uidBob", "uidAlice");
        assertEquals("uidAlice_uidBob", fromA);
        assertEquals(fromA, fromB);
    }

    /** A user cannot start a conversation with themselves. */
    @Test(expected = IllegalArgumentException.class)
    public void conversationId_rejectsSameUser() {
        ChatUtils.conversationId("uidAlice", "uidAlice");
    }

    /** Blank IDs and IDs containing the separator are rejected. */
    @Test
    public void conversationId_rejectsUnusableIds() {
        assertThrows(() -> ChatUtils.conversationId(null, "uidBob"));
        assertThrows(() -> ChatUtils.conversationId(" ", "uidBob"));
        assertThrows(() -> ChatUtils.conversationId("uid_Alice", "uidBob"));
    }

    /** The partner is the participant who is not the current user. */
    @Test
    public void partnerId_returnsOtherParticipant() {
        assertEquals("uidBob", ChatUtils.partnerId("uidAlice_uidBob", "uidAlice"));
        assertEquals("uidAlice", ChatUtils.partnerId("uidAlice_uidBob", "uidBob"));
    }

    /** Non-participants and malformed IDs have no partner. */
    @Test
    public void partnerId_returnsNullForOutsidersOrBadIds() {
        assertNull(ChatUtils.partnerId("uidAlice_uidBob", "uidCarol"));
        assertNull(ChatUtils.partnerId("uidAlice", "uidAlice"));
        assertNull(ChatUtils.partnerId("a_b_c", "a"));
        assertNull(ChatUtils.partnerId(null, "a"));
    }

    /** Blank and whitespace-only messages cannot be sent; others are trimmed. */
    @Test
    public void isSendable_rejectsBlankMessages() {
        assertFalse(ChatUtils.isSendable(ChatUtils.normalizeMessage(null)));
        assertFalse(ChatUtils.isSendable(ChatUtils.normalizeMessage("   \n\t ")));
        assertEquals("Hello", ChatUtils.normalizeMessage("  Hello \n"));
        assertTrue(ChatUtils.isSendable(ChatUtils.normalizeMessage("  Hello \n")));
    }

    /** Messages longer than the limit cannot be sent; the limit itself is allowed. */
    @Test
    public void isSendable_enforcesMaximumLength() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < Constants.MAX_MESSAGE_LENGTH; i++) {
            text.append('x');
        }
        assertTrue(ChatUtils.isSendable(text.toString()));
        assertFalse(ChatUtils.isSendable(text.append('x').toString()));
    }

    /**
     * Asserts that running the action throws {@link IllegalArgumentException}.
     *
     * @param action code expected to throw
     */
    private static void assertThrows(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Expected IllegalArgumentException");
    }
}
