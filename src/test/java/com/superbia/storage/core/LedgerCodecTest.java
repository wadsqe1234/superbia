package com.superbia.storage.core;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LedgerCodecTest {
    private static final UUID DRIVE_ID = new UUID(0x5342445200000000L, 1L);
    private static final int HEADER = 12;
    private static final int ENTRY = 12;
    private static final int CRC = 4;
    private static final int[] NO_TYPES = {};
    private static final long[] NO_AMOUNTS = {};

    private static byte[] raw(int magic, int version, int count, int[] types, long[] amounts) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(magic);
        out.writeInt(version);
        out.writeInt(count);
        for (int i = 0; i < types.length; i++) {
            out.writeInt(types[i]);
            out.writeLong(amounts[i]);
        }
        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] withCrc(byte[] payload) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(payload.length + CRC);
        bytes.write(payload, 0, payload.length);
        CRC32 crc = new CRC32();
        crc.update(payload, 0, payload.length);
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt((int) crc.getValue());
        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] blob(int magic, int version, int count, int[] types, long[] amounts) throws IOException {
        return withCrc(raw(magic, version, count, types, amounts));
    }

    private static byte[] validBlob(int[] types, long[] amounts) throws IOException {
        return blob(LedgerCodec.MAGIC, LedgerCodec.VERSION, types.length, types, amounts);
    }

    private static void assertRejected(int[] types, long[] amounts) throws IOException {
        byte[] data = validBlob(types, amounts);
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, data),
                "expected rejection for types " + Arrays.toString(types) + " amounts " + Arrays.toString(amounts));
    }

    private static int readInt(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 24) | ((data[offset + 1] & 0xFF) << 16)
                | ((data[offset + 2] & 0xFF) << 8) | (data[offset + 3] & 0xFF);
    }

    private static long readLong(byte[] data, int offset) {
        return ((long) readInt(data, offset) << 32) | (readInt(data, offset + 4) & 0xFFFFFFFFL);
    }

    @Test
    void emptyLedgerRoundTripUsesExactWireFormat() throws Exception {
        DriveLedger empty = new DriveLedger(DRIVE_ID);
        byte[] data = LedgerCodec.encode(empty);
        assertEquals(HEADER + CRC, data.length);
        assertEquals(0x53, data[0] & 0xFF);
        assertEquals(0x42, data[1] & 0xFF);
        assertEquals(0x44, data[2] & 0xFF);
        assertEquals(0x52, data[3] & 0xFF);
        assertEquals(0x53424452, LedgerCodec.MAGIC);
        assertEquals(1, LedgerCodec.VERSION);
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        assertEquals(LedgerCodec.MAGIC, in.readInt());
        assertEquals(LedgerCodec.VERSION, in.readInt());
        assertEquals(0, in.readInt());
        CRC32 crc = new CRC32();
        crc.update(data, 0, HEADER);
        assertEquals((int) crc.getValue(), in.readInt());
        assertArrayEquals(data, LedgerCodec.encode(new DriveLedger(DRIVE_ID)));

        DriveLedger decoded = LedgerCodec.decode(DRIVE_ID, data);
        assertNotSame(empty, decoded);
        assertEquals(DRIVE_ID, decoded.id());
        assertEquals(0, decoded.typeCount());
        assertEquals(0L, decoded.totalCount());
        assertEquals(0L, decoded.revision());
        assertTrue(decoded.hasFreeTypeSlot());
        assertEquals(2048, decoded.freeTypeSlots());
        assertEquals(0L, decoded.get(0));
        decoded.forEach((typeId, count) -> {
            throw new AssertionError("decoded empty ledger must not contain entries");
        });
        assertEquals(1L, decoded.add(0, 1L));
        assertEquals(0, empty.typeCount());
    }

    @Test
    void singleEntryRoundTripAndLayout() throws Exception {
        DriveLedger ledger = new DriveLedger(DRIVE_ID);
        assertEquals(1_000_000_000_000L, ledger.add(7, 1_000_000_000_000L));
        byte[] data = LedgerCodec.encode(ledger);
        assertEquals(HEADER + ENTRY + CRC, data.length);
        assertEquals(LedgerCodec.MAGIC, readInt(data, 0));
        assertEquals(LedgerCodec.VERSION, readInt(data, 4));
        assertEquals(1, readInt(data, 8));
        assertEquals(7, readInt(data, 12));
        assertEquals(1_000_000_000_000L, readLong(data, 16));
        CRC32 crc = new CRC32();
        crc.update(data, 0, data.length - CRC);
        assertEquals((int) crc.getValue(), readInt(data, data.length - CRC));
        assertEquals(crc.getValue(), readInt(data, data.length - CRC) & 0xFFFFFFFFL);

        DriveLedger decoded = LedgerCodec.decode(DRIVE_ID, data);
        assertEquals(DRIVE_ID, decoded.id());
        assertEquals(1, decoded.typeCount());
        assertEquals(1_000_000_000_000L, decoded.get(7));
        assertEquals(1_000_000_000_000L, decoded.totalCount());
        assertTrue(decoded.hasType(7));
        assertEquals(0L, decoded.get(6));
        assertEquals(0L, decoded.get(8));
        assertEquals(2047, decoded.freeTypeSlots());
        assertArrayEquals(data, LedgerCodec.encode(decoded));

        // The decoded ledger is independent from the original.
        assertEquals(5L, decoded.add(7, 5L));
        assertEquals(1_000_000_000_000L, ledger.get(7));
        assertEquals(1_000_000_000_005L, decoded.get(7));
    }

    @Test
    void canonicalEncodingIsSortedByTypeIdAndDeterministic() throws Exception {
        DriveLedger forward = new DriveLedger(DRIVE_ID);
        forward.add(0, 1L);
        forward.add(3, 7L);
        forward.add(50, 5L);
        forward.add(Integer.MAX_VALUE, 1_000_000L);
        DriveLedger shuffled = new DriveLedger(DRIVE_ID);
        shuffled.add(Integer.MAX_VALUE, 1_000_000L);
        shuffled.add(50, 5L);
        shuffled.add(3, 7L);
        shuffled.add(0, 1L);

        byte[] first = LedgerCodec.encode(forward);
        byte[] second = LedgerCodec.encode(shuffled);
        assertArrayEquals(first, second);
        assertArrayEquals(first, LedgerCodec.encode(forward));
        assertEquals(HEADER + 4 * ENTRY + CRC, first.length);
        assertEquals(4, readInt(first, 8));
        int[] expectedTypes = {0, 3, 50, Integer.MAX_VALUE};
        long[] expectedAmounts = {1L, 7L, 5L, 1_000_000L};
        for (int i = 0; i < expectedTypes.length; i++) {
            assertEquals(expectedTypes[i], readInt(first, HEADER + i * ENTRY));
            assertEquals(expectedAmounts[i], readLong(first, HEADER + i * ENTRY + 4));
        }
        CRC32 crc = new CRC32();
        crc.update(first, 0, first.length - CRC);
        assertEquals((int) crc.getValue(), readInt(first, first.length - CRC));

        DriveLedger decoded = LedgerCodec.decode(DRIVE_ID, first);
        assertEquals(4, decoded.typeCount());
        assertEquals(1L, decoded.get(0));
        assertEquals(7L, decoded.get(3));
        assertEquals(5L, decoded.get(50));
        assertEquals(1_000_000L, decoded.get(Integer.MAX_VALUE));
        assertEquals(1_000_013L, decoded.totalCount());
    }

    @Test
    void fullDriveWith2048TypesRoundTrips() {
        DriveLedger ledger = new DriveLedger(DRIVE_ID);
        int[] types = new int[StorageLimits.TYPES_PER_DRIVE];
        long[] amounts = new long[StorageLimits.TYPES_PER_DRIVE];
        long total = 0L;
        for (int i = 0; i < types.length; i++) {
            types[i] = i == types.length - 1 ? Integer.MAX_VALUE : i * 1000;
            amounts[i] = 1L + (i * 7919L) % 100_000L;
            assertEquals(amounts[i], ledger.add(types[i], amounts[i]));
            total += amounts[i];
        }
        assertEquals(2048, ledger.typeCount());
        byte[] data = LedgerCodec.encode(ledger);
        assertEquals(HEADER + 2048 * ENTRY + CRC, data.length);
        assertEquals(24592, data.length);
        assertEquals(2048, readInt(data, 8));
        CRC32 crc = new CRC32();
        crc.update(data, 0, data.length - CRC);
        assertEquals((int) crc.getValue(), readInt(data, data.length - CRC));

        DriveLedger decoded = LedgerCodec.decode(DRIVE_ID, data);
        assertEquals(DRIVE_ID, decoded.id());
        assertEquals(2048, decoded.typeCount());
        assertEquals(total, decoded.totalCount());
        assertEquals(total, ledger.totalCount());
        assertFalse(decoded.hasFreeTypeSlot());
        assertEquals(0, decoded.freeTypeSlots());
        for (int i = 0; i < types.length; i++) {
            assertEquals(amounts[i], decoded.get(types[i]));
        }
        assertEquals(decoded.totalCount(), ledger.totalCount());
        decoded.forEach((typeId, count) -> assertTrue(count > 0L));
        // A full decoded drive rejects new types and still accepts growth of existing ones.
        assertEquals(0L, decoded.add(123456789, 1L));
        assertEquals(9L, decoded.add(types[100], 9L));
        assertEquals(amounts[100] + 9L, decoded.get(types[100]));
    }

    @Test
    void longMaxValueCountsRoundTripWithoutOverflow() throws Exception {
        DriveLedger single = new DriveLedger(DRIVE_ID);
        assertEquals(Long.MAX_VALUE, single.add(42, Long.MAX_VALUE));
        DriveLedger decodedSingle = LedgerCodec.decode(DRIVE_ID, LedgerCodec.encode(single));
        assertEquals(1, decodedSingle.typeCount());
        assertEquals(Long.MAX_VALUE, decodedSingle.get(42));
        assertEquals(Long.MAX_VALUE, decodedSingle.totalCount());

        DriveLedger split = new DriveLedger(DRIVE_ID);
        assertEquals(Long.MAX_VALUE - 10L, split.add(1, Long.MAX_VALUE - 10L));
        assertEquals(10L, split.add(2, 10L));
        DriveLedger decodedSplit = LedgerCodec.decode(DRIVE_ID, LedgerCodec.encode(split));
        assertEquals(2, decodedSplit.typeCount());
        assertEquals(Long.MAX_VALUE - 10L, decodedSplit.get(1));
        assertEquals(10L, decodedSplit.get(2));
        assertEquals(Long.MAX_VALUE, decodedSplit.totalCount());
        assertEquals(0L, decodedSplit.add(3, 1L));

        byte[] boundary = validBlob(new int[] {0, Integer.MAX_VALUE},
                new long[] {Long.MAX_VALUE - 1L, 1L});
        DriveLedger decodedBoundary = LedgerCodec.decode(DRIVE_ID, boundary);
        assertEquals(Long.MAX_VALUE, decodedBoundary.totalCount());
        assertEquals(Long.MAX_VALUE - 1L, decodedBoundary.get(0));
        assertEquals(1L, decodedBoundary.get(Integer.MAX_VALUE));
    }

    @Test
    void rejectsNullArgumentsAndShortData() throws Exception {
        byte[] valid = blob(LedgerCodec.MAGIC, LedgerCodec.VERSION, 0, NO_TYPES, NO_AMOUNTS);
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(null, valid));
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, null));
        for (int length = 0; length < HEADER; length++) {
            byte[] cut = Arrays.copyOf(valid, length);
            assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, cut),
                    "length " + length);
        }
    }

    @Test
    void rejectsBadMagic() throws Exception {
        for (int magic : new int[] {0, 1, -1, LedgerCodec.MAGIC + 1, 0x53424453, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            byte[] data = blob(magic, LedgerCodec.VERSION, 0, NO_TYPES, NO_AMOUNTS);
            assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, data),
                    "magic 0x" + Integer.toHexString(magic));
        }
        byte[] tampered = LedgerCodec.encode(new DriveLedger(DRIVE_ID));
        tampered[0] ^= 0x01;
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, tampered));
    }

    @Test
    void rejectsBadVersion() throws Exception {
        for (int version : new int[] {-1, 0, 2, 3, LedgerCodec.VERSION + 1, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            byte[] data = blob(LedgerCodec.MAGIC, version, 0, NO_TYPES, NO_AMOUNTS);
            assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, data),
                    "version " + version);
        }
    }

    @Test
    void rejectsHeaderCountOutsideZeroTo2048() throws Exception {
        for (int count : new int[] {-1, -2, -2048, Integer.MIN_VALUE, 2049, 4096, Integer.MAX_VALUE}) {
            byte[] data = blob(LedgerCodec.MAGIC, LedgerCodec.VERSION, count, NO_TYPES, NO_AMOUNTS);
            assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, data),
                    "count " + count);
        }
        // A count above the limit is rejected even if that many entries were actually present.
        int tooMany = StorageLimits.TYPES_PER_DRIVE + 1;
        int[] types = new int[tooMany];
        long[] amounts = new long[tooMany];
        for (int i = 0; i < tooMany; i++) {
            types[i] = i;
            amounts[i] = 1L;
        }
        byte[] oversized = validBlob(types, amounts);
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, oversized));
        // The header count must match the number of encoded entries.
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID,
                blob(LedgerCodec.MAGIC, LedgerCodec.VERSION, 2, new int[] {1}, new long[] {5L})));
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID,
                blob(LedgerCodec.MAGIC, LedgerCodec.VERSION, 1, NO_TYPES, NO_AMOUNTS)));
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID,
                blob(LedgerCodec.MAGIC, LedgerCodec.VERSION, 0, new int[] {1}, new long[] {5L})));
    }

    @Test
    void rejectsNegativeDescendingAndDuplicateTypeIds() throws Exception {
        long[] ones = {1L, 1L, 1L, 1L};
        int[][] invalidTypes = {
                {-1},
                {-5},
                {Integer.MIN_VALUE},
                {5, 3},
                {4, 4},
                {0, 0},
                {0, 1, 1},
                {Integer.MAX_VALUE, 0},
                {Integer.MAX_VALUE, Integer.MAX_VALUE},
                {-5, -4},
                {0, -1},
                {0, 10, 9},
                {1, 2, 3, 2}
        };
        for (int[] types : invalidTypes) {
            long[] amounts = Arrays.copyOf(ones, types.length);
            assertRejected(types, amounts);
        }
        // Matching valid controls: zero is allowed and strict ascending is accepted.
        DriveLedger zero = LedgerCodec.decode(DRIVE_ID, validBlob(new int[] {0}, new long[] {1L}));
        assertEquals(1L, zero.get(0));
        DriveLedger asc = LedgerCodec.decode(DRIVE_ID, validBlob(new int[] {0, 1, Integer.MAX_VALUE},
                new long[] {1L, 2L, 3L}));
        assertEquals(3, asc.typeCount());
        assertEquals(6L, asc.totalCount());
    }

    @Test
    void rejectsNonPositiveEntryCounts() throws Exception {
        assertRejected(new int[] {1}, new long[] {0L});
        assertRejected(new int[] {1}, new long[] {-1L});
        assertRejected(new int[] {1}, new long[] {Long.MIN_VALUE});
        assertRejected(new int[] {0, 1}, new long[] {5L, 0L});
        assertRejected(new int[] {0, 1}, new long[] {5L, -7L});
        assertRejected(new int[] {0, 1, 2}, new long[] {5L, 7L, Long.MIN_VALUE});
        assertRejected(new int[] {0, 1}, new long[] {0L, 5L});
        // The same amounts are accepted when strictly positive.
        DriveLedger ok = LedgerCodec.decode(DRIVE_ID, validBlob(new int[] {0, 1}, new long[] {1L, Long.MAX_VALUE - 1L}));
        assertEquals(Long.MAX_VALUE, ok.totalCount());
    }

    @Test
    void rejectsAggregateOverflow() throws Exception {
        assertRejected(new int[] {0, 1}, new long[] {Long.MAX_VALUE, 1L});
        assertRejected(new int[] {0, 1}, new long[] {Long.MAX_VALUE - 1L, 2L});
        assertRejected(new int[] {0, 1}, new long[] {Long.MAX_VALUE / 2L + 1L, Long.MAX_VALUE / 2L + 1L});
        assertRejected(new int[] {0, 1, 2}, new long[] {Long.MAX_VALUE - 5L, 3L, 3L});
        assertRejected(new int[] {0, 1, 2}, new long[] {Long.MAX_VALUE / 3L + 1L, Long.MAX_VALUE / 3L + 1L, Long.MAX_VALUE / 3L + 1L});
        // Sums that land exactly on Long.MAX_VALUE are valid.
        DriveLedger exact = LedgerCodec.decode(DRIVE_ID, validBlob(new int[] {3, 4, 5},
                new long[] {Long.MAX_VALUE / 3L, Long.MAX_VALUE / 3L, Long.MAX_VALUE - 2L * (Long.MAX_VALUE / 3L)}));
        assertEquals(Long.MAX_VALUE, exact.totalCount());
        assertEquals(3, exact.typeCount());
    }

    @Test
    void rejectsEveryTruncatedPrefix() {
        DriveLedger ledger = new DriveLedger(DRIVE_ID);
        ledger.add(1, 5L);
        ledger.add(2, 7L);
        byte[] valid = LedgerCodec.encode(ledger);
        assertEquals(HEADER + 2 * ENTRY + CRC, valid.length);
        for (int length = 0; length < valid.length; length++) {
            byte[] cut = Arrays.copyOf(valid, length);
            assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, cut),
                    "prefix length " + length);
        }
        // Truncated mid-entry with a freshly computed CRC still fails on EOF.
        byte[] payload = new byte[HEADER + ENTRY + 2];
        int[] types = {1};
        long[] amounts = {5L};
        try {
            byte[] rawPayload = raw(LedgerCodec.MAGIC, LedgerCodec.VERSION, 2, types, amounts);
            System.arraycopy(rawPayload, 0, payload, 0, rawPayload.length);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        byte[] crcValidButShort = withCrcUnchecked(payload);
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, crcValidButShort));
    }

    private static byte[] withCrcUnchecked(byte[] payload) {
        try {
            return withCrc(payload);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void rejectsTrailingBytesEvenWithValidCrc() throws Exception {
        byte[] single = raw(LedgerCodec.MAGIC, LedgerCodec.VERSION, 1, new int[] {7}, new long[] {9L});
        byte[] withExtraByte = Arrays.copyOf(single, single.length + 1);
        withExtraByte[withExtraByte.length - 1] = 0x2A;
        byte[] data = withCrc(withExtraByte);
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, data));

        byte[] zeroEntries = raw(LedgerCodec.MAGIC, LedgerCodec.VERSION, 0, NO_TYPES, NO_AMOUNTS);
        byte[] padded = Arrays.copyOf(zeroEntries, zeroEntries.length + 4);
        byte[] paddedData = withCrc(padded);
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, paddedData));

        byte[] extraEntry = raw(LedgerCodec.MAGIC, LedgerCodec.VERSION, 1, new int[] {7, 8}, new long[] {9L, 10L});
        byte[] extraEntryData = withCrc(extraEntry);
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, extraEntryData));

        DriveLedger ledger = new DriveLedger(DRIVE_ID);
        ledger.add(7, 9L);
        byte[] valid = LedgerCodec.encode(ledger);
        byte[] appended = Arrays.copyOf(valid, valid.length + 4);
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, appended));
        byte[] appendedOnes = Arrays.copyOf(valid, valid.length + 1);
        appendedOnes[valid.length] = 1;
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, appendedOnes));
    }

    @Test
    void rejectsCorruptedBytesAndCrcMismatch() {
        DriveLedger ledger = new DriveLedger(DRIVE_ID);
        ledger.add(7, 9L);
        ledger.add(8, 10L);
        byte[] valid = LedgerCodec.encode(ledger);
        for (int i = 0; i < valid.length; i++) {
            byte[] tampered = valid.clone();
            tampered[i] ^= 0x01;
            assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, tampered),
                    "flipped byte index " + i);
        }
        byte[] wrongCrc = valid.clone();
        wrongCrc[wrongCrc.length - 1] ^= (byte) 0x80;
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, wrongCrc));
        byte[] truncatedCrc = Arrays.copyOf(valid, valid.length - 1);
        assertThrows(LedgerCodecException.class, () -> LedgerCodec.decode(DRIVE_ID, truncatedCrc));
    }
}
