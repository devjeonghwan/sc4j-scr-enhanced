package org.fogofwarlabs.sc4j.screnhanced.net;

import org.fogofwarlabs.sc4j.engine.lockstep.LockstepPeer;
import org.fogofwarlabs.sc4j.engine.lockstep.WaitingTimes;
import org.fogofwarlabs.sc4j.engine.net.transport.SimulatedLockstepNetwork;
import org.fogofwarlabs.sc4j.engine.net.transport.TransportTimeouts;
import org.fogofwarlabs.sc4j.engine.rollback.DelayPolicy;
import org.fogofwarlabs.sc4j.engine.session.InputMode;
import org.fogofwarlabs.sc4j.engine.session.SessionKind;
import org.fogofwarlabs.sc4j.engine.session.SessionRules;
import org.fogofwarlabs.sc4j.engine.session.SessionStatistics;
import org.fogofwarlabs.sc4j.net.LinkConditions;
import org.fogofwarlabs.sc4j.scr.core.test.ExternalInput;
import org.fogofwarlabs.sc4j.scr.core.test.RequiresInstallation;
import org.fogofwarlabs.sc4j.scr.game.extension.ScrGamePlugin;
import org.fogofwarlabs.sc4j.scr.game.state.GameData;
import org.fogofwarlabs.sc4j.scr.game.test.SystemSnapshotScenario;
import org.fogofwarlabs.sc4j.scr.net.room.ScrNetworkGameFactory;
import org.fogofwarlabs.sc4j.screnhanced.script.ScriptInputPlugin;
import org.fogofwarlabs.sc4j.screnhanced.script.ScriptManifest;
import org.fogofwarlabs.sc4j.screnhanced.script.ScriptPackage;
import org.fogofwarlabs.sc4j.screnhanced.script.ScriptStorageUtils;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Checks SC:R Enhanced session games in rollback mode, as {@link OwnProtocolExtension#RULES} allow them, over simulated links with uneven
 * latencies, jitter and loss: on a map with a script whose local hooks send over a channel, play local sounds and take a chat line, and whose
 * shared code prints, plays sounds and draws script random numbers, a game in rollback mode and a game in mixed modes confirm the hashes,
 * record the replay, present the effects and end with the script state of the same game on a perfect network in delay mode with the same
 * delays; a game whose players pause and resume by the cooldown pause rule does the same; and machines with the delay policy of the Enhanced
 * network games play the same game.
 * <p>
 * The text reports are compared as the distinct texts presented: a text report has no cancel, and its effect key holds the line it took, so a
 * run again of its tick after an earlier text changed presents a text on its new line again.
 */
@RequiresInstallation
final class RollbackSessionGameTest {
    private static final @NotNull String MAP_NAME = "(4)Blood Bath.scm";
    private static final @NotNull String PACKED_MAP_NAME = "rollback-blood-bath.scm";
    private static final @NotNull String MAIN_NAME = "main.js";
    private static final @NotNull String MANIFEST = "{\"name\": \"Rollback\", \"main\": \"" + MAIN_NAME + "\", \"api\": \"1\"}";
    private static final int SEED = 0x7A11;

    /**
     * The script: local code sends the frame over a channel every 15 frames and plays a local sound every 20 frames, at frames that differ by
     * player, and sends a vote for a chat line; shared code prints and plays a sound for every value it receives and prints a script random
     * number every 40 frames.
     */
    private static final @NotNull String SCRIPT = """
                                                  var received = 0;
                                                  var total = 0;
                                                  var localFrames = 0;
                                                  var localSends = 0;
                                                  var localSounds = 0;
                                                  var votes = 0;
                                                  var values = sync.createChannel(function (player, value) {
                                                      if (typeof value === 'number') {
                                                          received++;
                                                          total += value;
                                                          game.print('ES got ' + player.getName() + ' ' + value);
                                                          display.sound.playAt(23, Position.of(64 + 32 * player.getId(), 64));
                                                      }
                                                  });
                                                  function onFrame(frame) {
                                                      if (frame % 40 === 0) {
                                                          game.print('ES frame ' + frame + ' ' + random.nextInt(1000));
                                                      }
                                                  }
                                                  function onLocalFrame(frame) {
                                                      var player = local.getPlayer();
                                                      localFrames++;
                                                      if (player === null) {
                                                          return;
                                                      }
                                                      if ((frame + 5 * player.getId()) % 15 === 0) {
                                                          localSends++;
                                                          values.send(frame);
                                                      }
                                                      if ((frame + 7 * player.getId()) % 20 === 0) {
                                                          localSounds++;
                                                          display.sound.playAt(24, Position.of(32, 32 + 32 * player.getId()));
                                                      }
                                                  }
                                                  function onLocalChat(event) {
                                                      if (event.getText() === 'vote') {
                                                          votes++;
                                                          values.send(1000 + localFrames);
                                                          event.consume();
                                                      }
                                                  }
                                                  """;
    /**
     * The script of the pause game: the first player's local code requests a pause at frame 100 and again at frame 150, which the cooldown
     * refuses, and the second player's at frame 300.
     */
    private static final @NotNull String PAUSE_SCRIPT = """
                                                        var requested = {};
                                                        var pauses = {player1: [100, 150], player2: [300]};
                                                        function onLocalFrame(frame) {
                                                            var player = local.getPlayer();
                                                            if (player === null) {
                                                                return;
                                                            }
                                                            var frames = pauses[player.getName()] || [];
                                                            if (frames.indexOf(frame) >= 0 && requested[frame] === undefined) {
                                                                requested[frame] = true;
                                                                local.requestPause();
                                                            }
                                                        }
                                                        """;

    private static final int PEER_COUNT = 3;
    private static final int TICKS = 360;
    private static final int PAUSE_GAME_TICKS = 640;
    /**
     * The tick after which the chat line reaches the second peer's script.
     */
    private static final int CHAT_TICK = 200;
    private static final int CHAT_PEER = 1;
    private static final @NotNull String CHAT_LINE = "vote";

    /**
     * The pausing peers with the frame from which their pause is due, and the ticks each pause lasts until its player resumes.
     */
    private static final int @NotNull [] PAUSING_PEERS = {0, 1};
    private static final int @NotNull [] PAUSE_FRAMES = {100, 300};
    private static final int PAUSE_TICKS = 100;

    private static final long BASE_LATENCY_MILLIS = 20L;
    private static final long LATENCY_STEP_MILLIS = 20L;
    private static final int LATENCY_STEPS = 3;
    private static final long JITTER_MILLIS = 25L;
    private static final int LOSS_PERCENT = 10;
    private static final long LINK_SEED = 0xE7_2026_1209L;

    private static final @NotNull String GOT_TEXT = " ES got ";
    private static final @NotNull String SOUND = "sound ";
    private static final @NotNull String PAUSED = " true";

    /**
     * Tracks the pause of one peer's player: the tick at which the peer saw the pause, and whether its player asked to resume.
     */
    private static final class PauseTrack {
        private int pausedTick;
        private boolean resumed;

        private PauseTrack() {
            this.pausedTick = -1;
            this.resumed    = false;
        }
    }

    /**
     * Packs a main script into the installed four-player map.
     */
    private static @NotNull Path packMap(@NotNull Path folder, @NotNull String mainSource) throws IOException {
        Path map = ExternalInput.INSTALLATION.resolveFile(ExternalInput.MAPS_FOLDER, MAP_NAME);
        ScriptPackage scriptPackage = ScriptPackage.create(ScriptManifest.parse(MANIFEST.getBytes(StandardCharsets.UTF_8)),
                                                           Map.of(MAIN_NAME, mainSource.getBytes(StandardCharsets.UTF_8)), Map.of());
        Path packedMap = folder.resolve(PACKED_MAP_NAME);

        Files.write(packedMap, ScriptStorageUtils.writePackage(Files.readAllBytes(map), MAP_NAME, scriptPackage, false));

        return packedMap;
    }

    /**
     * @return the rules of the Enhanced network games with a state hash at every tick, so that every tick's confirmed hash is compared
     */
    private static @NotNull SessionRules createRules() {
        SessionRules rules = OwnProtocolExtension.RULES;

        return SessionRules.tickStamped(rules.getMaximumDelay(), rules.getAllowedModes(), rules.getMaximumRollbackTicks(), 1);
    }

    /**
     * Creates a simulated network of the transports of the Enhanced network games whose links have mixed one-way latencies, jitter and loss:
     * the latency of each direction depends on both peers, so that the two directions between two peers may differ.
     */
    private static @NotNull SimulatedLockstepNetwork createNetwork() {
        List<LockstepPeer> peers = new ArrayList<>();

        for (int index = 0; index < PEER_COUNT; index++) {
            peers.add(new LockstepPeer(index));
        }

        TransportTimeouts timeouts = new ScrNetworkGameFactory<InetSocketAddress>(WaitingTimes.STANDARD).getTimeouts();
        SimulatedLockstepNetwork network = new SimulatedLockstepNetwork(peers, SessionKind.TICK_STAMPED, timeouts, LINK_SEED);

        for (int source = 0; source < PEER_COUNT; source++) {
            for (int target = 0; target < PEER_COUNT; target++) {
                if (source != target) {
                    long latencyMillis = BASE_LATENCY_MILLIS + LATENCY_STEP_MILLIS * ((source + 2 * target) % LATENCY_STEPS);

                    network.setConditions(peers.get(source), peers.get(target), new LinkConditions(latencyMillis, JITTER_MILLIS, LOSS_PERCENT));
                }
            }
        }

        return network;
    }

    private static @NotNull List<@NotNull DelayPolicy> createPolicies(int @NotNull [] delays, @NotNull InputMode @NotNull [] modes) {
        List<DelayPolicy> policies = new ArrayList<>();

        for (int index = 0; index < delays.length; index++) {
            policies.add(new RollbackSessionScenario.FixedPolicy(delays[index], modes[index]));
        }

        return policies;
    }

    private static @NotNull InputMode @NotNull [] createModes(@NotNull InputMode mode) {
        InputMode[] modes = new InputMode[PEER_COUNT];

        Arrays.fill(modes, mode);

        return modes;
    }

    /**
     * Delivers the chat line to the script of the chat peer once it ran the chat tick, as the client does between game loops.
     */
    private static void deliverChat(@NotNull RollbackSessionScenario scenario, int peer, boolean @NotNull [] delivered) {
        if (peer != CHAT_PEER || delivered[0] || scenario.getSession(peer).getTick() < CHAT_TICK) {
            return;
        }

        for (ScrGamePlugin plugin : scenario.getGame(peer).getPlugins()) {
            if (plugin instanceof ScriptInputPlugin input) {
                delivered[0] = true;

                Assertions.assertTrue(input.onChatInput(CHAT_LINE), "the script's local chat hook consumes the line");
            }
        }
    }

    /**
     * Lets the player of a pausing peer resume its own pause {@value #PAUSE_TICKS} ticks after the peer saw it.
     */
    private static void resumeOwnPause(@NotNull RollbackSessionScenario scenario, int peer, @NotNull PauseTrack @NotNull [] tracks) {
        int index = Arrays.binarySearch(PAUSING_PEERS, peer);

        if (index < 0) {
            return;
        }

        PauseTrack track = tracks[index];
        int tick = scenario.getSession(peer).getTick();

        if (track.pausedTick < 0) {
            if (scenario.getLiveGame(peer).isPaused() && scenario.getGame(peer).getCurrentFrame() >= PAUSE_FRAMES[index]) {
                track.pausedTick = tick;
            }
        } else if (!track.resumed && tick >= track.pausedTick + PAUSE_TICKS) {
            track.resumed = true;
            scenario.getLiveGame(peer).requestResume();
        }
    }

    /**
     * Checks that a peer presented the distinct texts of the peer of the reference game.
     */
    private static void assertTexts(@NotNull RollbackSessionScenario reference, @NotNull RollbackSessionScenario game, int peer) {
        Assertions.assertEquals(new TreeSet<>(reference.getPresentedTexts(peer)), new TreeSet<>(game.getPresentedTexts(peer)), "peer " + peer);
    }

    /**
     * Plays a game over the simulated links and the same game on the perfect network in delay mode with the same delays, settles both and
     * checks that every peer confirmed the same hashes, recorded the same replay, presented the same effects and texts and holds the same state
     * of its game plugins, local state included, as the peer of the reference game; and that the game over the simulated links rolled back.
     */
    private static void assertReferenceGame(@NotNull Path folder, int @NotNull [] delays, @NotNull InputMode @NotNull [] modes) throws IOException {
        Path map = packMap(folder, SCRIPT);

        try (GameData gameData = GameData.loadFrom(ExternalInput.INSTALLATION.getPath());
             SimulatedLockstepNetwork network = createNetwork();
             RollbackSessionScenario game = RollbackSessionScenario.start(gameData, map, SEED, createRules(), createPolicies(delays, modes), network);
             RollbackSessionScenario reference = RollbackSessionScenario.start(gameData, map, SEED, createRules(),
                                                                               createPolicies(delays, createModes(InputMode.DELAY)), null)) {
            boolean[] delivered = new boolean[1];
            boolean[] referenceDelivered = new boolean[1];

            game.run(TICKS, peer -> deliverChat(game, peer, delivered));
            game.settle();
            reference.run(TICKS, peer -> deliverChat(reference, peer, referenceDelivered));
            reference.settle();

            Assertions.assertTrue(delivered[0] && referenceDelivered[0]);
            Assertions.assertTrue(network.getLostCount() > 0, "the links lose datagrams");

            int rollbacks = 0;
            int mispredictions = 0;

            for (int peer = 0; peer < PEER_COUNT; peer++) {
                SessionStatistics statistics = game.getSession(peer).getStatistics();
                long frames = reference.getGame(peer).getCurrentFrame();
                List<String> presented = reference.getPresented(peer);

                rollbacks += statistics.getRollbackCount();
                mispredictions += statistics.getMispredictionCount();

                Assertions.assertEquals(TICKS - 1, game.getConfirmedHashes(peer).size(), "peer " + peer);
                Assertions.assertEquals(reference.getConfirmedHashes(peer), game.getConfirmedHashes(peer), "peer " + peer);
                Assertions.assertEquals(frames, game.getGame(peer).getCurrentFrame(), "peer " + peer);
                Assertions.assertArrayEquals(reference.writeReplay(peer, frames), game.writeReplay(peer, frames), "peer " + peer);
                Assertions.assertArrayEquals(reference.writeReplay(0, frames), game.writeReplay(peer, frames), "peer " + peer);
                Assertions.assertEquals(presented, game.getPresented(peer), "peer " + peer);
                Assertions.assertTrue(presented.stream().anyMatch(line -> line.startsWith(SOUND)), "peer " + peer + " " + presented);
                Assertions.assertTrue(reference.getPresentedTexts(peer).stream().anyMatch(line -> line.contains(GOT_TEXT)), "peer " + peer);
                assertTexts(reference, game, peer);
                Assertions.assertArrayEquals(reference.capturePluginState(peer), game.capturePluginState(peer), "peer " + peer);
                Assertions.assertEquals(0, game.getLiveGame(peer).getSyncMismatches(), "peer " + peer);
            }

            Assertions.assertTrue(rollbacks > 0, "the game rolls back");
            Assertions.assertTrue(mispredictions > 0, "the predictions miss the channel values");
        }
    }


    @Test
    void rollback_game_with_a_script_over_uneven_links_matches_the_game_on_a_perfect_network(@TempDir @NotNull Path folder) throws IOException {
        assertReferenceGame(folder, new int[]{1, 1, 2}, createModes(InputMode.ROLLBACK));
    }

    @Test
    void mixed_mode_game_with_a_script_over_uneven_links_matches_the_game_on_a_perfect_network(@TempDir @NotNull Path folder) throws IOException {
        assertReferenceGame(folder, new int[]{1, 3, 2}, new InputMode[]{InputMode.ROLLBACK, InputMode.DELAY, InputMode.ROLLBACK});
    }

    @Test
    void cooldown_pause_rule_over_uneven_links_matches_the_game_on_a_perfect_network(@TempDir @NotNull Path folder) throws IOException {
        Path map = packMap(folder, PAUSE_SCRIPT);
        int[] delays = {1, 2, 1};

        try (GameData gameData = GameData.loadFrom(ExternalInput.INSTALLATION.getPath());
             SimulatedLockstepNetwork network = createNetwork();
             RollbackSessionScenario game = RollbackSessionScenario.start(gameData, map, SEED, createRules(),
                                                                          createPolicies(delays, createModes(InputMode.ROLLBACK)), network);
             RollbackSessionScenario reference = RollbackSessionScenario.start(gameData, map, SEED, createRules(),
                                                                               createPolicies(delays, createModes(InputMode.DELAY)), null)) {
            PauseTrack[] tracks = {new PauseTrack(), new PauseTrack()};
            PauseTrack[] referenceTracks = {new PauseTrack(), new PauseTrack()};

            game.run(PAUSE_GAME_TICKS, peer -> resumeOwnPause(game, peer, tracks));
            game.settle();
            reference.run(PAUSE_GAME_TICKS, peer -> resumeOwnPause(reference, peer, referenceTracks));
            reference.settle();

            int rollbacks = 0;
            byte[] rule = SystemSnapshotScenario.captureSnapshot(reference.getLiveGame(0).getPauseRule());

            for (int index = 0; index < PAUSING_PEERS.length; index++) {
                Assertions.assertTrue(tracks[index].resumed && referenceTracks[index].resumed, "pausing peer " + index);
                Assertions.assertEquals(referenceTracks[index].pausedTick, tracks[index].pausedTick, "pausing peer " + index);
            }

            for (int peer = 0; peer < PEER_COUNT; peer++) {
                long frames = reference.getGame(peer).getCurrentFrame();
                List<String> presented = reference.getPresented(peer);

                rollbacks += game.getSession(peer).getStatistics().getRollbackCount();

                Assertions.assertFalse(game.getLiveGame(peer).isPaused(), "peer " + peer);
                Assertions.assertEquals(PAUSE_GAME_TICKS - 1, game.getConfirmedHashes(peer).size(), "peer " + peer);
                Assertions.assertEquals(reference.getConfirmedHashes(peer), game.getConfirmedHashes(peer), "peer " + peer);
                Assertions.assertEquals(frames, game.getGame(peer).getCurrentFrame(), "peer " + peer);
                Assertions.assertArrayEquals(reference.writeReplay(peer, frames), game.writeReplay(peer, frames), "peer " + peer);
                Assertions.assertEquals(presented, game.getPresented(peer), "peer " + peer);
                Assertions.assertEquals(2, presented.stream().filter(line -> line.endsWith(PAUSED)).count(), "peer " + peer + " " + presented);
                assertTexts(reference, game, peer);
                Assertions.assertArrayEquals(rule, SystemSnapshotScenario.captureSnapshot(game.getLiveGame(peer).getPauseRule()), "peer " + peer);
                Assertions.assertEquals(0, game.getLiveGame(peer).getSyncMismatches(), "peer " + peer);
            }

            Assertions.assertTrue(rollbacks > 0, "the pauses make the game roll back");
        }
    }

    @Test
    void machines_with_the_delay_policy_of_the_network_games_play_the_same_game(@TempDir @NotNull Path folder) throws IOException {
        Path map = packMap(folder, SCRIPT);
        List<DelayPolicy> policies = new ArrayList<>();

        for (int index = 0; index < PEER_COUNT; index++) {
            policies.add(new ScrNetworkGameFactory<InetSocketAddress>(WaitingTimes.STANDARD).createDelayPolicy());
        }

        try (GameData gameData = GameData.loadFrom(ExternalInput.INSTALLATION.getPath());
             SimulatedLockstepNetwork network = createNetwork();
             RollbackSessionScenario game = RollbackSessionScenario.start(gameData, map, SEED, OwnProtocolExtension.RULES, policies, network)) {
            boolean[] delivered = new boolean[1];

            game.run(TICKS, peer -> deliverChat(game, peer, delivered));
            game.settle();

            long frames = game.getGame(0).getCurrentFrame();
            int hashCount = game.getConfirmedHashes(0).size();
            int rollbacks = 0;

            Assertions.assertTrue(hashCount > 0);

            for (int peer = 0; peer < PEER_COUNT; peer++) {
                rollbacks += game.getSession(peer).getStatistics().getRollbackCount();

                Assertions.assertEquals(game.getConfirmedHashes(0), game.getConfirmedHashes(peer), "peer " + peer);
                Assertions.assertEquals(frames, game.getGame(peer).getCurrentFrame(), "peer " + peer);
                Assertions.assertArrayEquals(game.writeReplay(0, frames), game.writeReplay(peer, frames), "peer " + peer);
                Assertions.assertEquals(0, game.getLiveGame(peer).getSyncMismatches(), "peer " + peer);
            }

            Assertions.assertTrue(rollbacks > 0, "the machines start in rollback mode and roll back");
        }
    }
}
