package com.superbia.storage.core;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageRulesTest {
    private static final UUID OWNER = new UUID(0x1000L, 1L);
    private static final UUID MEMBER = new UUID(0x1000L, 2L);
    private static final UUID STRANGER = new UUID(0x1000L, 3L);

    private static String repeatCodePoint(int codePoint, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            sb.appendCodePoint(codePoint);
        }
        return sb.toString();
    }

    private static void assertNoControlCharacters(String value) {
        for (int i = 0; i < value.length(); ) {
            int cp = value.codePointAt(i);
            assertFalse(Character.isISOControl(cp), "output still contains a control character");
            i += Character.charCount(cp);
        }
    }

    @Test
    void ownerCanAlwaysAccessAndManage() {
        for (AccessMode mode : AccessMode.values()) {
            assertTrue(StorageRules.canAccess(mode, OWNER, null, OWNER));
            assertTrue(StorageRules.canAccess(mode, OWNER, Set.of(), OWNER));
            assertTrue(StorageRules.canAccess(mode, OWNER, Set.of(STRANGER), OWNER));
            assertTrue(StorageRules.canAccess(mode, OWNER, Set.of(OWNER), OWNER));
            assertTrue(StorageRules.canManage(OWNER, OWNER));
        }
    }

    @Test
    void privateWhitelistMembersCanAccessButCannotManage() {
        Set<UUID> whitelist = Set.of(MEMBER, STRANGER);
        assertTrue(StorageRules.canAccess(AccessMode.PRIVATE, OWNER, whitelist, MEMBER));
        assertTrue(StorageRules.canAccess(AccessMode.PRIVATE, OWNER, whitelist, STRANGER));
        assertFalse(StorageRules.canManage(OWNER, MEMBER));
        assertFalse(StorageRules.canManage(OWNER, STRANGER));
        assertFalse(StorageRules.canManage(MEMBER, OWNER));
        assertTrue(StorageRules.canManage(OWNER, OWNER));
    }

    @Test
    void privateStrangersAreDenied() {
        assertFalse(StorageRules.canAccess(AccessMode.PRIVATE, OWNER, Set.of(MEMBER), STRANGER));
        assertFalse(StorageRules.canAccess(AccessMode.PRIVATE, OWNER, Set.of(), STRANGER));
        assertFalse(StorageRules.canAccess(AccessMode.PRIVATE, OWNER, null, STRANGER));
        assertFalse(StorageRules.canManage(OWNER, STRANGER));
        assertFalse(StorageRules.canAccess(AccessMode.PRIVATE, OWNER, Set.of(MEMBER), null));
        assertFalse(StorageRules.canAccess(AccessMode.PRIVATE, OWNER, null, null));
        assertFalse(StorageRules.canAccess(AccessMode.PRIVATE, null, Set.of(MEMBER), STRANGER));
        assertFalse(StorageRules.canAccess(AccessMode.PRIVATE, null, null, STRANGER));
    }

    @Test
    void publicAllowsAnyoneToAccessButOnlyOwnerToManage() {
        for (UUID actor : new UUID[] {OWNER, MEMBER, STRANGER}) {
            assertTrue(StorageRules.canAccess(AccessMode.PUBLIC, OWNER, Set.of(MEMBER), actor));
            assertTrue(StorageRules.canAccess(AccessMode.PUBLIC, OWNER, Set.of(), actor));
            assertTrue(StorageRules.canAccess(AccessMode.PUBLIC, OWNER, null, actor));
            assertEquals(actor.equals(OWNER), StorageRules.canManage(OWNER, actor));
        }
        assertFalse(StorageRules.canManage(OWNER, MEMBER));
        assertFalse(StorageRules.canManage(OWNER, STRANGER));
        assertFalse(StorageRules.canAccess(AccessMode.PUBLIC, OWNER, Set.of(MEMBER), null));
        assertFalse(StorageRules.canManage(OWNER, null));
    }

    @Test
    void whitelistIsKeptButInactiveWhilePublic() {
        Set<UUID> whitelist = new LinkedHashSet<>(Set.of(MEMBER));
        AccessMode mode = AccessMode.PRIVATE;
        assertTrue(StorageRules.canAccess(mode, OWNER, whitelist, MEMBER));
        assertFalse(StorageRules.canAccess(mode, OWNER, whitelist, STRANGER));

        mode = AccessMode.PUBLIC;
        assertTrue(StorageRules.canAccess(mode, OWNER, whitelist, MEMBER));
        assertTrue(StorageRules.canAccess(mode, OWNER, whitelist, STRANGER));
        assertFalse(StorageRules.canManage(OWNER, MEMBER));
        assertFalse(StorageRules.canManage(OWNER, STRANGER));
        assertEquals(1, whitelist.size());
        assertTrue(whitelist.contains(MEMBER));
        assertFalse(whitelist.contains(STRANGER));

        mode = AccessMode.PRIVATE;
        assertEquals(Set.of(MEMBER), whitelist);
        assertTrue(StorageRules.canAccess(mode, OWNER, whitelist, MEMBER));
        assertFalse(StorageRules.canAccess(mode, OWNER, whitelist, STRANGER));
    }

    @Test
    void managementRequiresTheExactOwnerUuid() {
        UUID nearOwner = new UUID(OWNER.getMostSignificantBits(), OWNER.getLeastSignificantBits() + 1L);
        assertTrue(StorageRules.canManage(OWNER, OWNER));
        assertEquals(OWNER, new UUID(OWNER.getMostSignificantBits(), OWNER.getLeastSignificantBits()));
        assertFalse(StorageRules.canManage(OWNER, nearOwner));
        assertFalse(StorageRules.canManage(OWNER, MEMBER));
        assertFalse(StorageRules.canManage(OWNER, null));
        assertFalse(StorageRules.canManage(null, OWNER));
        assertFalse(StorageRules.canManage(null, null));
    }

    @Test
    void channelNamesNullAndBlankAreRejected() {
        assertNull(StorageRules.sanitizeChannelName(null));
        for (String raw : new String[] {"", " ", "   ", "\t", "\n", "\r", " \t\n\r ", "\t \t"}) {
            assertNull(StorageRules.sanitizeChannelName(raw), "raw=[" + raw + "]");
        }
    }

    @Test
    void channelNamesAreTrimmedAndValidUnicodeIsAccepted() {
        assertEquals("Steve", StorageRules.sanitizeChannelName("  Steve  "));
        assertEquals("Steve", StorageRules.sanitizeChannelName("\tSteve\n"));
        assertEquals("a", StorageRules.sanitizeChannelName(" a "));
        assertEquals("a b", StorageRules.sanitizeChannelName("  a b  "));
        assertEquals("My  Channel", StorageRules.sanitizeChannelName("My  Channel"));
        assertEquals("x y z", StorageRules.sanitizeChannelName("x y z"));

        String ascii32 = "abcdefghijklmnopqrstuvwxyz012345";
        assertEquals(32, ascii32.length());
        assertEquals(ascii32, StorageRules.sanitizeChannelName(ascii32));
        assertEquals(ascii32, StorageRules.sanitizeChannelName("  " + ascii32 + "  "));
        assertEquals("a".repeat(31), StorageRules.sanitizeChannelName("a".repeat(31)));

        String chinese32 = "\u4e2d".repeat(32);
        assertEquals(32, chinese32.codePointCount(0, chinese32.length()));
        assertEquals(96, chinese32.getBytes(StandardCharsets.UTF_8).length);
        assertTrue(chinese32.getBytes(StandardCharsets.UTF_8).length <= StorageLimits.MAX_NAME_BYTES);
        assertEquals(chinese32, StorageRules.sanitizeChannelName(chinese32));
        assertEquals(chinese32, StorageRules.sanitizeChannelName(" \t" + chinese32 + " \n"));

        String emoji32 = repeatCodePoint(0x1F600, 32);
        assertEquals(64, emoji32.length());
        assertEquals(32, emoji32.codePointCount(0, emoji32.length()));
        assertEquals(128, emoji32.getBytes(StandardCharsets.UTF_8).length);
        assertEquals(StorageLimits.MAX_NAME_BYTES, emoji32.getBytes(StandardCharsets.UTF_8).length);
        String cleaned = StorageRules.sanitizeChannelName("  " + emoji32 + "  ");
        assertEquals(emoji32, cleaned);
        assertEquals(32, cleaned.codePointCount(0, cleaned.length()));
        assertNoControlCharacters(cleaned);
    }

    @Test
    void channelNamesLongerThan32CodePointsAreRejected() {
        String ascii33 = "a".repeat(33);
        assertNull(StorageRules.sanitizeChannelName(ascii33));
        assertNull(StorageRules.sanitizeChannelName("  " + ascii33 + "  "));
        assertNull(StorageRules.sanitizeChannelName("\u4e2d".repeat(33)));
        String emoji33 = repeatCodePoint(0x1F600, 33);
        assertEquals(66, emoji33.length());
        assertEquals(33, emoji33.codePointCount(0, emoji33.length()));
        assertNull(StorageRules.sanitizeChannelName(emoji33));
        assertNull(StorageRules.sanitizeChannelName("\u4e2d".repeat(1000)));
        assertEquals("\u4e2d".repeat(32), StorageRules.sanitizeChannelName("\u4e2d".repeat(32)));
    }

    @Test
    void channelNamesWithControlCharactersAreRejected() {
        String[] invalid = {
                "ab\u0000cd", "a\u0001b", "a\u0007b", "a\u0008b", "a\tb", "a\nb", "a\rb",
                "a\u001fb", "a\u007fb", "a\u0080b", "a\u0085b", "a\u009fb",
                "a\u007f", "\u007f", "\u0085", "\u009f"
        };
        for (String raw : invalid) {
            assertNull(StorageRules.sanitizeChannelName(raw), "raw length " + raw.length());
        }
        // Valid names come back without any control characters.
        for (String raw : new String[] {"  Steve  ", "\tSteve\n", "  A B  ", "\u4e2d\u6587\u540d"}) {
            assertNoControlCharacters(StorageRules.sanitizeChannelName(raw));
        }
    }

    @Test
    void playerNameInputAcceptsOneTo32TrimmedCodePoints() {
        assertTrue(StorageRules.isValidPlayerNameInput("a"));
        assertTrue(StorageRules.isValidPlayerNameInput("Steve"));
        assertTrue(StorageRules.isValidPlayerNameInput("  Steve  "));
        assertTrue(StorageRules.isValidPlayerNameInput("\tSteve\n"));
        assertTrue(StorageRules.isValidPlayerNameInput("Notch Player"));
        assertTrue(StorageRules.isValidPlayerNameInput("a".repeat(32)));
        assertTrue(StorageRules.isValidPlayerNameInput("  " + "a".repeat(32) + "  "));
        assertTrue(StorageRules.isValidPlayerNameInput("a".repeat(31)));
        assertTrue(StorageRules.isValidPlayerNameInput("\u4e2d".repeat(32)));
        String emoji32 = repeatCodePoint(0x1F600, 32);
        assertEquals(64, emoji32.length());
        assertTrue(StorageRules.isValidPlayerNameInput(emoji32));

        assertFalse(StorageRules.isValidPlayerNameInput(null));
        assertFalse(StorageRules.isValidPlayerNameInput(""));
        assertFalse(StorageRules.isValidPlayerNameInput(" "));
        assertFalse(StorageRules.isValidPlayerNameInput("   "));
        assertFalse(StorageRules.isValidPlayerNameInput("\t"));
        assertFalse(StorageRules.isValidPlayerNameInput("\n"));
        assertFalse(StorageRules.isValidPlayerNameInput(" \t\n "));
        assertFalse(StorageRules.isValidPlayerNameInput("a".repeat(33)));
        assertFalse(StorageRules.isValidPlayerNameInput("  " + "a".repeat(33) + "  "));
        assertFalse(StorageRules.isValidPlayerNameInput("\u4e2d".repeat(33)));
        String emoji33 = repeatCodePoint(0x1F600, 33);
        assertEquals(66, emoji33.length());
        assertFalse(StorageRules.isValidPlayerNameInput(emoji33));
        assertFalse(StorageRules.isValidPlayerNameInput("a".repeat(1000)));
    }

    @Test
    void playerNameInputRejectsControlCharacters() {
        String[] invalid = {
                "ab\u0000cd", "a\u0001b", "a\u0007b", "a\tb", "a\nb", "a\rb", "a\u001fb",
                "a\u007fb", "a\u0080b", "a\u0085b", "a\u009fb", "\u007f", "\u0085", "\u009f"
        };
        for (String raw : invalid) {
            assertFalse(StorageRules.isValidPlayerNameInput(raw), "raw length " + raw.length());
        }
        assertTrue(StorageRules.isValidPlayerNameInput("Steve"));
        assertTrue(StorageRules.isValidPlayerNameInput("  Steve  "));
    }
}
