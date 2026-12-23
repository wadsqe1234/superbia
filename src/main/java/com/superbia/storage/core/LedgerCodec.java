package com.superbia.storage.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;
import java.util.zip.CRC32;

/**
 * Binary codec for a single {@link DriveLedger}'s content.
 *
 * <pre>
 * big-endian: int MAGIC (0x53424452 "SBDR"), int VERSION (1), int count (0..2048),
 *             count × (int typeId strictly ascending >= 0, long count > 0),
 *             int CRC32 over all preceding bytes
 * </pre>
 */
public final class LedgerCodec {
    public static final int MAGIC = 0x53424452;
    public static final int VERSION = 1;
    private static final int HEADER_BYTES = 4 + 4 + 4 + 4;

    private LedgerCodec() {}

    public static byte[] encode(DriveLedger ledger) {
        int[] ids = new int[ledger.typeCount()];
        int[] filled = {0};
        ledger.forEach((typeId, count) -> {
            if (filled[0] < ids.length) {
                ids[filled[0]++] = typeId;
            }
        });
        int n = filled[0];
        if (n > StorageLimits.TYPES_PER_DRIVE || n != ledger.typeCount()) {
            throw new LedgerCodecException("Invalid type count to encode: " + n);
        }
        Arrays.sort(ids, 0, n);
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(12 + n * 12 + 4);
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(n);
            for (int i = 0; i < n; i++) {
                out.writeInt(ids[i]);
                out.writeLong(ledger.get(ids[i]));
            }
            out.flush();
            CRC32 crc = new CRC32();
            crc.update(bytes.toByteArray());
            out.writeInt((int) crc.getValue());
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new LedgerCodecException("Failed to encode ledger " + ledger.id(), e);
        }
    }

    public static DriveLedger decode(UUID id, byte[] data) {
        if (id == null) {
            throw new LedgerCodecException("Drive id must not be null");
        }
        if (data == null || data.length < HEADER_BYTES) {
            throw new LedgerCodecException("Ledger blob truncated (length " + (data == null ? -1 : data.length) + ")");
        }
        int payloadLength = data.length - 4;
        int storedCrc = ((data[payloadLength] & 0xFF) << 24)
                | ((data[payloadLength + 1] & 0xFF) << 16)
                | ((data[payloadLength + 2] & 0xFF) << 8)
                | (data[payloadLength + 3] & 0xFF);
        CRC32 crc = new CRC32();
        crc.update(data, 0, payloadLength);
        if ((int) crc.getValue() != storedCrc) {
            throw new LedgerCodecException("Ledger CRC mismatch");
        }
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data, 0, payloadLength));
            int magic = in.readInt();
            if (magic != MAGIC) {
                throw new LedgerCodecException("Bad ledger magic: 0x" + Integer.toHexString(magic));
            }
            int version = in.readInt();
            if (version != VERSION) {
                throw new LedgerCodecException("Unsupported ledger version: " + version);
            }
            int count = in.readInt();
            if (count < 0 || count > StorageLimits.TYPES_PER_DRIVE) {
                throw new LedgerCodecException("Bad entry count: " + count);
            }
            DriveLedger ledger = new DriveLedger(id);
            int previousType = -1;
            long runningTotal = 0L;
            for (int i = 0; i < count; i++) {
                int typeId = in.readInt();
                long amount = in.readLong();
                if (typeId < 0 || typeId <= previousType) {
                    throw new LedgerCodecException("Type ids must be non-negative and strictly ascending (got "
                            + typeId + " after " + previousType + ")");
                }
                if (amount <= 0L) {
                    throw new LedgerCodecException("Entry count must be positive for type " + typeId);
                }
                try {
                    runningTotal = Math.addExact(runningTotal, amount);
                } catch (ArithmeticException overflow) {
                    throw new LedgerCodecException("Ledger total overflows long", overflow);
                }
                long added = ledger.add(typeId, amount);
                if (added != amount) {
                    throw new LedgerCodecException("Entry rejected by ledger for type " + typeId);
                }
                previousType = typeId;
            }
            if (in.available() != 0) {
                throw new LedgerCodecException("Trailing bytes after ledger payload: " + in.available());
            }
            return ledger;
        } catch (EOFException e) {
            throw new LedgerCodecException("Truncated ledger blob", e);
        } catch (IOException e) {
            throw new LedgerCodecException("Failed to decode ledger " + id, e);
        }
    }
}
