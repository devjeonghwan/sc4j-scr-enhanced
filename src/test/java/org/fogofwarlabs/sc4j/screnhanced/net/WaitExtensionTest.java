package org.fogofwarlabs.sc4j.screnhanced.net;

import org.fogofwarlabs.sc4j.engine.client.ui.definition.ControlDefinition;
import org.fogofwarlabs.sc4j.engine.client.ui.definition.DialogDefinition;
import org.fogofwarlabs.sc4j.engine.lockstep.ConnectionState;
import org.fogofwarlabs.sc4j.engine.lockstep.LockstepPeer;
import org.fogofwarlabs.sc4j.engine.lockstep.WaitPolicy;
import org.fogofwarlabs.sc4j.engine.lockstep.WaitingPeers;
import org.fogofwarlabs.sc4j.scr.data.resource.dialog.ScrControlKinds;
import org.fogofwarlabs.sc4j.scr.data.resource.dialog.ScrControlType;
import org.fogofwarlabs.sc4j.scr.data.resource.dialog.ScrDialogControlUtils;
import org.fogofwarlabs.sc4j.scr.data.resource.dialog.ScrDialogFormat;
import org.fogofwarlabs.sc4j.scr.game.extension.ScrNetworkRequester;
import org.fogofwarlabs.sc4j.screnhanced.ScrEnhancedTestResources;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Checks SC:R Enhanced's handling of the waiting-for-players dialog ({@link WaitExtension}): the countdown holds while an awaited player has no
 * connection up to the hold limit, the Leave button leaves the game and no other control does, the player lines show the connection state, and
 * the mod's overlay of the dialog adds the Leave button in a taller dialog, with the mod's own text and no hotkey.
 */
final class WaitExtensionTest {
    private static final @NotNull Locale ENGLISH = Locale.of("en", "US");
    private static final @NotNull Locale KOREAN = Locale.of("ko", "KR");
    private static final @NotNull String PLAYER_NAME = "Player B";

    private static final long FIRST_WAIT_MILLISECONDS = 3_000L;
    /**
     * The longest wait the countdown holds through: 90 seconds.
     */
    private static final long LAST_HELD_MILLISECONDS = 89_999L;
    private static final long HOLD_LIMIT_MILLISECONDS = 90_000L;
    /**
     * The time after which an awaited player is overdue and the time after which it is dropped, of the waiting states of the tests.
     */
    private static final long OVERDUE_MILLISECONDS = 2_000L;
    private static final long DROP_MILLISECONDS = 30_000L;

    private static final int DROP_CONTROL = 2;
    private static final int OTHER_CONTROL = 4;

    private static final @NotNull String OVERLAY_FILE = "rez/timeout.ui.json";
    private static final @NotNull String DIALOG_NAME = "TimeOut";
    private static final @NotNull String DROP_TEXT = "Drop Players";
    private static final int INSTALLED_X = 184;
    private static final int INSTALLED_Y = 32;
    private static final int INSTALLED_WIDTH = 264;
    private static final int INSTALLED_HEIGHT = 286;
    private static final int INSTALLED_DROP_X = 20;
    private static final int INSTALLED_DROP_Y = 246;
    private static final int INSTALLED_DROP_WIDTH = 224;
    private static final int INSTALLED_DROP_HEIGHT = 28;

    private static final @NotNull String OTHER_TEXT_KEY = "screnhanced.other";
    /**
     * The code that marks the hotkey letter of a text.
     */
    private static final char HOTKEY_MARK = 0x04;

    /**
     * A requester that counts its actions.
     */
    private static final class CountingRequester implements ScrNetworkRequester {
        private int leaves;
        private int drops;

        private CountingRequester() {
            this.leaves = 0;
            this.drops  = 0;
        }

        @Override
        public void leaveGame() {
            this.leaves++;
        }

        @Override
        public void dropWaitingPlayers() {
            this.drops++;
        }
    }

    /**
     * Creates a waiting state that awaits players with the given connection states.
     */
    private static @NotNull WaitingPeers createWaiting(@NotNull ConnectionState @NotNull ... connectionStates) {
        Map<LockstepPeer, ConnectionState> connections = new HashMap<>();
        List<LockstepPeer> awaited = new ArrayList<>();

        for (ConnectionState connectionState : connectionStates) {
            LockstepPeer peer = new LockstepPeer(awaited.size());

            connections.put(peer, connectionState);
            awaited.add(peer);
        }

        WaitingPeers waiting = new WaitingPeers(OVERDUE_MILLISECONDS, DROP_MILLISECONDS, connections::get);

        waiting.update(awaited, 0L);

        return waiting;
    }


    @Test
    void wait_policy_holds_the_countdown_while_a_player_has_no_connection_up_to_the_limit() {
        WaitPolicy policy = new WaitExtension.Plugin().findWaitPolicy();
        WaitingPeers reconnecting = createWaiting(ConnectionState.CONNECTED, ConnectionState.CONNECTING);
        WaitingPeers unreachable = createWaiting(ConnectionState.DISCONNECTED);
        WaitingPeers connected = createWaiting(ConnectionState.CONNECTED);

        Assertions.assertTrue(policy.holdsCountdown(reconnecting, FIRST_WAIT_MILLISECONDS));
        Assertions.assertTrue(policy.holdsCountdown(unreachable, LAST_HELD_MILLISECONDS), "a failing reopen holds too");
        Assertions.assertFalse(policy.holdsCountdown(connected, FIRST_WAIT_MILLISECONDS), "late turns over a connection");
        Assertions.assertFalse(policy.holdsCountdown(reconnecting, HOLD_LIMIT_MILLISECONDS), "the native countdown runs after the limit");
    }

    @Test
    void on_wait_dialog_press_should_leave_the_game_for_the_leave_button_only() {
        WaitExtension.Plugin plugin = new WaitExtension.Plugin();
        CountingRequester requester = new CountingRequester();

        Assertions.assertFalse(plugin.onWaitDialogPress(DROP_CONTROL, requester));
        Assertions.assertFalse(plugin.onWaitDialogPress(OTHER_CONTROL, requester));
        Assertions.assertEquals(0, requester.leaves);

        Assertions.assertTrue(plugin.onWaitDialogPress(WaitExtension.LEAVE_CONTROL, requester));
        Assertions.assertEquals(1, requester.leaves);
        Assertions.assertEquals(0, requester.drops);
    }

    @Test
    void find_waiting_player_text_should_show_the_connection_state() {
        WaitExtension.Plugin plugin = new WaitExtension.Plugin();

        Assertions.assertEquals("Player B (Reconnecting)", plugin.findWaitingPlayerText(PLAYER_NAME, ConnectionState.CONNECTING, ENGLISH));
        Assertions.assertEquals("Player B (No connection)", plugin.findWaitingPlayerText(PLAYER_NAME, ConnectionState.DISCONNECTED, ENGLISH));
        Assertions.assertNull(plugin.findWaitingPlayerText(PLAYER_NAME, ConnectionState.CONNECTED, ENGLISH), "the native line is the name");
    }

    @Test
    void dialog_overlay_adds_the_leave_button_in_a_taller_dialog() throws IOException {
        ControlDefinition drop = ScrDialogControlUtils.createControl(ScrControlKinds.of(ScrControlType.PUSHBUTTON), DROP_CONTROL,
                                                                     INSTALLED_DROP_X, INSTALLED_DROP_Y, INSTALLED_DROP_WIDTH, INSTALLED_DROP_HEIGHT,
                                                                     Set.of(), DROP_TEXT, List.of());
        DialogDefinition installed = new DialogDefinition(DIALOG_NAME, INSTALLED_X, INSTALLED_Y, INSTALLED_WIDTH, INSTALLED_HEIGHT, List.of(drop));
        byte[] contents = Files.readAllBytes(ScrEnhancedTestResources.getModResources().resolve(OVERLAY_FILE));
        DialogDefinition merged = ScrDialogFormat.overlay(installed, contents, OVERLAY_FILE, ScrControlKinds.createRegistry());
        ControlDefinition leave = ScrDialogControlUtils.findControl(merged, WaitExtension.LEAVE_CONTROL);

        Assertions.assertNotNull(leave);
        Assertions.assertEquals(ScrControlType.PUSHBUTTON, ScrDialogControlUtils.getType(leave));
        Assertions.assertEquals(NetworkTextExtension.LEAVE_GAME_KEY, ScrDialogControlUtils.getModTextKey(leave), "the mod's own text");
        Assertions.assertEquals(List.of(drop, leave), merged.getControls(), "the installed controls stay and the button follows them");
        Assertions.assertTrue(merged.getHeight() > INSTALLED_HEIGHT, "the dialog grows");
        Assertions.assertTrue(leave.getY() + leave.getHeight() <= merged.getHeight(), "the dialog holds the button");
    }

    @Test
    void find_text_should_give_the_leave_button_text_without_a_hotkey() {
        NetworkTextExtension extension = new NetworkTextExtension();
        String english = extension.findText(NetworkTextExtension.LEAVE_GAME_KEY, ENGLISH);
        String korean = extension.findText(NetworkTextExtension.LEAVE_GAME_KEY, KOREAN);

        Assertions.assertEquals("Leave Game", english);
        Assertions.assertNotNull(korean);
        Assertions.assertNotEquals(english, korean, "a Korean client gets the Korean text");
        Assertions.assertEquals(-1, english.indexOf(HOTKEY_MARK));
        Assertions.assertEquals(-1, korean.indexOf(HOTKEY_MARK));
        Assertions.assertNull(extension.findText(OTHER_TEXT_KEY, ENGLISH), "the extension has no text for other keys");
    }
}
