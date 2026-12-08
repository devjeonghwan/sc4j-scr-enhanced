package org.fogofwarlabs.sc4j.screnhanced.net;

import org.fogofwarlabs.sc4j.engine.lockstep.ConnectionState;
import org.fogofwarlabs.sc4j.engine.lockstep.LockstepPeer;
import org.fogofwarlabs.sc4j.engine.lockstep.WaitPolicy;
import org.fogofwarlabs.sc4j.engine.lockstep.WaitingState;
import org.jetbrains.annotations.NotNull;

/**
 * The policy of SC:R Enhanced's waiting-for-players dialog: the countdown holds while the connection to an awaited player is not there
 * ({@link ConnectionState#CONNECTING} or {@link ConnectionState#DISCONNECTED}; a network that reopens a connection switches between the two),
 * so a player whose connection comes back plays on, up to 90 seconds of waiting in all; after that the countdown counts down as native.
 */
public final class ReconnectWaitPolicy implements WaitPolicy {
    /**
     * The waiting time up to which the countdown holds, in milliseconds.
     */
    private static final long HOLD_LIMIT_MILLISECONDS = 90_000L;

    /**
     * Creates a {@link ReconnectWaitPolicy} instance.
     */
    public ReconnectWaitPolicy() {
    }

    /**
     * Tells whether the countdown holds at its count, asked at every update of the waiting state while a player is overdue. A held count does
     * not reach zero, so the dialog does not offer the drop of the awaited players.
     *
     * @param waiting      the waiting state, with the awaited players and observers and their connection states
     * @param waitedMillis the time since the wait started, in milliseconds
     * @return {@code true} if an awaited player has no connection and the wait is below the hold limit, {@code false} otherwise
     */
    @Override
    public boolean holdsCountdown(@NotNull WaitingState waiting, long waitedMillis) {
        if (waitedMillis >= HOLD_LIMIT_MILLISECONDS) {
            return false;
        }

        for (LockstepPeer peer : waiting.getAwaitedPeers()) {
            if (waiting.getConnectionState(peer) != ConnectionState.CONNECTED) {
                return true;
            }
        }

        return false;
    }
}
