package com.superbia.client.storage;

import com.superbia.storage.net.InterfaceInfoPayload;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Staging forward point for {@link StorageClient#onInterfaceInfo(InterfaceInfoPayload)} on the
 * target line.
 *
 * <p>The legacy {@code BlackholeInterfaceScreen} (and the black-hole interface server side: block,
 * block entity, menu and payload handlers) has not been migrated yet, so there is no screen to
 * deliver {@code InterfaceInfoPayload} to. Until then this hook is a no-op by default. Only after
 * that screen is migrated should a sink be installed, e.g.
 * {@code StorageInterfaceScreenHook.setSink(BlackholeInterfaceScreen::onInfo)}; the sink then
 * becomes responsible for the same "update the open screen or cache for later" behaviour the old
 * screen's static {@code onInfo} had.</p>
 *
 * <p>Deliberately not a fake screen: nothing is cached or rendered while no sink is installed.</p>
 */
public final class StorageInterfaceScreenHook {
    /** Null until the interface screen is migrated and installed. */
    @Nullable
    private static volatile Consumer<InterfaceInfoPayload> sink;

    private StorageInterfaceScreenHook() {}

    /**
     * Installs the receiver for interface-info updates. Called on the client main thread once the
     * interface screen exists; {@code null} clears it again.
     */
    public static void setSink(@Nullable Consumer<InterfaceInfoPayload> infoSink) {
        sink = infoSink;
    }

    /**
     * Forwards {@code payload} to the installed sink. No-op while no sink is installed (black-hole
     * interface block, network and screen are not registered on the target line yet).
     */
    public static void onInfo(InterfaceInfoPayload payload) {
        Consumer<InterfaceInfoPayload> current = sink;
        if (current != null) {
            current.accept(payload);
        }
    }
}
