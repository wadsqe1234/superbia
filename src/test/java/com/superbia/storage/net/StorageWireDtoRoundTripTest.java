package com.superbia.storage.net;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** In-memory wire codec tests for scalar staged storage payloads; no client, server or payload registration. */
class StorageWireDtoRoundTripTest {
    private static final UUID ID = UUID.fromString("01234567-89ab-cdef-0123-456789abcdef");

    private static <T> T roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            codec.encode(buffer, value);
            T decoded = codec.decode(buffer);
            assertEquals(0, buffer.readableBytes(), "codec must consume its entire encoded frame");
            return decoded;
        } finally {
            buffer.release();
        }
    }

    @Test
    void primitiveAndUuidFramesRoundTripExactly() {
        assertEquals(new StorageFeedbackPayload(Integer.MIN_VALUE), roundTrip(StorageFeedbackPayload.CODEC, new StorageFeedbackPayload(Integer.MIN_VALUE)));
        assertEquals(new StorageFeedbackPayload(Integer.MAX_VALUE), roundTrip(StorageFeedbackPayload.CODEC, new StorageFeedbackPayload(Integer.MAX_VALUE)));
        assertEquals(new StorageClosedPayload(ID, 7), roundTrip(StorageClosedPayload.CODEC, new StorageClosedPayload(ID, 7)));
        assertEquals(new StorageDeleteChannelPayload(ID), roundTrip(StorageDeleteChannelPayload.CODEC, new StorageDeleteChannelPayload(ID)));
        assertEquals(new StorageManageInfoRequestPayload(ID), roundTrip(StorageManageInfoRequestPayload.CODEC, new StorageManageInfoRequestPayload(ID)));
        assertEquals(new StorageSubscribePayload(ID), roundTrip(StorageSubscribePayload.CODEC, new StorageSubscribePayload(ID)));
        assertEquals(new StorageUnsubscribePayload(ID), roundTrip(StorageUnsubscribePayload.CODEC, new StorageUnsubscribePayload(ID)));
        assertEquals(new StorageChannelListRequestPayload(42), roundTrip(StorageChannelListRequestPayload.CODEC, new StorageChannelListRequestPayload(42)));
        assertEquals(new BayUnbindChannelPayload(Long.MIN_VALUE + 3), roundTrip(BayUnbindChannelPayload.CODEC, new BayUnbindChannelPayload(Long.MIN_VALUE + 3)));
        assertEquals(new InterfaceUnbindPayload(Long.MAX_VALUE - 3), roundTrip(InterfaceUnbindPayload.CODEC, new InterfaceUnbindPayload(Long.MAX_VALUE - 3)));
    }

    @Test
    void unitPayloadsEncodeAsEmptyFramesAndRoundTrip() {
        assertEquals(new StorageOpenRequestPayload(), roundTrip(StorageOpenRequestPayload.CODEC, StorageOpenRequestPayload.INSTANCE));
        assertEquals(new StorageReaderUnbindPayload(), roundTrip(StorageReaderUnbindPayload.CODEC, new StorageReaderUnbindPayload()));
    }
}
