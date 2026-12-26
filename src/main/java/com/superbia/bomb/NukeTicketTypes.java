package com.superbia.bomb;

import com.superbia.Superbia;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.TicketType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registered target-26 ticket types for annihilation-bomb chunk work.
 * The main ticket keeps the blast center loaded, simulated and dimension active without timeout.
 * Streaming chunk tickets only load individual chunks; they deliberately do not simulate entities.
 */
public final class NukeTicketTypes {
    private NukeTicketTypes() {}

    public static final DeferredRegister<TicketType> TICKET_TYPES =
            DeferredRegister.create(Registries.TICKET_TYPE, Superbia.MODID);

    public static final DeferredHolder<TicketType, TicketType> NUKE = TICKET_TYPES.register("nuke",
            () -> new TicketType(TicketType.NO_TIMEOUT,
                    TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE));

    public static final DeferredHolder<TicketType, TicketType> NUKE_CHUNK = TICKET_TYPES.register("nuke_chunk",
            () -> new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING));

    public static TicketType nuke() {
        return NUKE.get();
    }

    public static TicketType nukeChunk() {
        return NUKE_CHUNK.get();
    }
}
