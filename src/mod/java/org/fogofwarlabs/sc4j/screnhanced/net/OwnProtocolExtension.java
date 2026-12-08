package org.fogofwarlabs.sc4j.screnhanced.net;

import org.fogofwarlabs.sc4j.engine.lockstep.WaitingTimes;
import org.fogofwarlabs.sc4j.engine.session.InputMode;
import org.fogofwarlabs.sc4j.engine.session.SessionRules;
import org.fogofwarlabs.sc4j.scr.net.extension.ScrNetworkExtension;
import org.fogofwarlabs.sc4j.scr.net.lan.NetworkProvider;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * Plays the games of a Beacon.Link network on the SC4J engine's network protocol: the rooms run on the engine lobby, which also transfers the
 * map, and the games on the engine's network game with tick-stamped inputs in delay mode ({@link #RULES}), which waits for a silent player
 * by the engine's standard waiting times ({@link WaitingTimes#STANDARD}). Every member of such a room runs SC:R Enhanced, as the room refuses
 * a joiner of another session identity. A network without a Beacon.Link session keeps the native lobby and session.
 */
public final class OwnProtocolExtension implements ScrNetworkExtension {
    /**
     * The rules of the games on a Beacon.Link network: tick-stamped inputs in delay mode, with the engine's default longest delay, depth and
     * hash interval.
     */
    public static final @NotNull SessionRules RULES = SessionRules.tickStamped(SessionRules.DEFAULT_MAXIMUM_DELAY, EnumSet.of(InputMode.DELAY),
                                                                               SessionRules.DEFAULT_MAXIMUM_ROLLBACK_TICKS,
                                                                               SessionRules.DEFAULT_HASH_INTERVAL);

    /**
     * Creates an {@link OwnProtocolExtension} instance.
     */
    public OwnProtocolExtension() {
    }

    /**
     * Creates the rules of the engine session the games of a network run on. A network with session rules hosts and joins its games in the
     * engine's room lobby and plays them on the engine's network game; a network without keeps the native lobby and the native Storm session.
     *
     * @param provider the network the client lists, hosts and joins its games on
     * @return {@link #RULES} for a network with a Beacon.Link session, {@code null} otherwise
     */
    @Override
    public @Nullable SessionRules createSessionRules(@NotNull NetworkProvider provider) {
        return provider.getBeaconLinkSession() == null ? null : RULES;
    }

    /**
     * Creates the waiting times of the engine games of a network: a connected but silent player may be dropped by a person after
     * {@link WaitingTimes#STANDARD_CONNECTED_DROP_REQUEST_MILLIS} ms and is never dropped by itself; a reconnecting player may be dropped at
     * once and is dropped by itself after {@link WaitingTimes#STANDARD_CONNECTING_DROP_MILLIS} ms; a disconnected player may be dropped at once
     * and is dropped by itself after {@link WaitingTimes#STANDARD_DISCONNECTED_DROP_MILLIS} ms.
     *
     * @param provider the network the client lists, hosts and joins its games on
     * @return {@link WaitingTimes#STANDARD} for a network with a Beacon.Link session, {@code null} otherwise
     */
    @Override
    public @Nullable WaitingTimes createWaitingTimes(@NotNull NetworkProvider provider) {
        return provider.getBeaconLinkSession() == null ? null : WaitingTimes.STANDARD;
    }
}
