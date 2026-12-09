package org.fogofwarlabs.sc4j.screnhanced.net;

import org.fogofwarlabs.sc4j.base.exception.Exceptions;
import org.fogofwarlabs.sc4j.engine.animation.effect.SoundEffect;
import org.fogofwarlabs.sc4j.engine.animation.effect.SoundEffectListener;
import org.fogofwarlabs.sc4j.engine.animation.effect.SoundPlayback;
import org.fogofwarlabs.sc4j.engine.animation.effect.SoundPlayer;
import org.fogofwarlabs.sc4j.engine.command.CommandSink;
import org.fogofwarlabs.sc4j.engine.command.CommandType;
import org.fogofwarlabs.sc4j.engine.lockstep.*;
import org.fogofwarlabs.sc4j.engine.net.transport.SimulatedLockstepNetwork;
import org.fogofwarlabs.sc4j.engine.player.Player;
import org.fogofwarlabs.sc4j.engine.rollback.DelayChoice;
import org.fogofwarlabs.sc4j.engine.rollback.DelayContext;
import org.fogofwarlabs.sc4j.engine.rollback.DelayPolicy;
import org.fogofwarlabs.sc4j.engine.rollback.InputPrediction;
import org.fogofwarlabs.sc4j.engine.rollback.RollbackSession;
import org.fogofwarlabs.sc4j.engine.session.*;
import org.fogofwarlabs.sc4j.engine.simulation.Simulation;
import org.fogofwarlabs.sc4j.engine.simulation.SimulationDriver;
import org.fogofwarlabs.sc4j.scr.content.ScrRaceIds;
import org.fogofwarlabs.sc4j.scr.data.format.chk.ChkFile;
import org.fogofwarlabs.sc4j.scr.data.format.mpq.MpqArchive;
import org.fogofwarlabs.sc4j.scr.data.type.constant.ButtonSetIds;
import org.fogofwarlabs.sc4j.scr.game.extension.ScrGamePlugin;
import org.fogofwarlabs.sc4j.scr.game.extension.ScrGamePluginSystem;
import org.fogofwarlabs.sc4j.scr.game.frame.GameSpeed;
import org.fogofwarlabs.sc4j.scr.game.order.UnitSelection;
import org.fogofwarlabs.sc4j.scr.game.player.PlayerTable;
import org.fogofwarlabs.sc4j.scr.game.presentation.CommandErrorEvents;
import org.fogofwarlabs.sc4j.scr.game.presentation.MessageLines;
import org.fogofwarlabs.sc4j.scr.game.presentation.NotificationEvents;
import org.fogofwarlabs.sc4j.scr.game.presentation.PresentationSink;
import org.fogofwarlabs.sc4j.scr.game.presentation.PresentedUnit;
import org.fogofwarlabs.sc4j.scr.game.presentation.TextReport;
import org.fogofwarlabs.sc4j.scr.game.replay.GameSourceFile;
import org.fogofwarlabs.sc4j.scr.game.replay.ReplayRuntime;
import org.fogofwarlabs.sc4j.scr.game.replay.ReplaySession;
import org.fogofwarlabs.sc4j.scr.game.session.LatencyNotice;
import org.fogofwarlabs.sc4j.scr.game.session.LiveGame;
import org.fogofwarlabs.sc4j.scr.game.session.NativePeerIds;
import org.fogofwarlabs.sc4j.scr.game.session.PauseNotice;
import org.fogofwarlabs.sc4j.scr.game.session.ScrSessionLoop;
import org.fogofwarlabs.sc4j.scr.game.session.setup.GameTemplate;
import org.fogofwarlabs.sc4j.scr.game.session.setup.LobbyResolution;
import org.fogofwarlabs.sc4j.scr.game.session.setup.MeleeGameSetup;
import org.fogofwarlabs.sc4j.scr.game.state.Game;
import org.fogofwarlabs.sc4j.scr.game.state.GameData;
import org.fogofwarlabs.sc4j.scr.game.test.RunningGameScenario;
import org.fogofwarlabs.sc4j.scr.game.test.SystemSnapshotScenario;
import org.fogofwarlabs.sc4j.scr.game.trigger.eud.region.LocalInterfaceState;
import org.fogofwarlabs.sc4j.scr.game.unit.UnitSystem;
import org.fogofwarlabs.sc4j.scr.game.unit.finder.SearchCounter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.function.IntConsumer;

/**
 * Plays a melee network game of several humans of SC:R Enhanced in one process over engine network sessions, as an Enhanced Beacon.Link game
 * runs them: every human is a peer with a {@link LiveGame} attached to a {@link RollbackSession} and a {@link ReplayRuntime} whose game loops
 * the session runs through a {@link ScrSessionLoop}, which also records the session's confirmed ticks. Each peer chooses its delay and mode by
 * its own {@link DelayPolicy} and sends its inputs over the transports of a {@link SimulatedLockstepNetwork}, whose links have their own
 * latency, jitter and loss, or over a perfect {@link InMemoryLockstepNetwork}. Every round moves the network's clock by
 * {@value #ROUND_MILLIS} ms.
 * <p>
 * Each peer's runtime presents through a recording sink ({@link ReplayRuntime#setPresentationSink}) and plays its sounds through a recording
 * player, both at the play step after each game loop; the sink tells the game plugins of every played frame, as the client does, so that the
 * map script's local hooks run. The peer keeps the confirmed shared state hash of every hash tick, and what it presented: the text reports,
 * pause and latency notices, trigger sounds and sounds, less the ones a rollback took back. Each game has a unit finder search counter of its
 * own, as each machine has.
 */
final class RollbackSessionScenario implements AutoCloseable {
    /**
     * The network time of one round.
     */
    static final long ROUND_MILLIS = 10L;

    /**
     * The time after which the perfect network finds an awaited player overdue, and after which it drops it, far beyond the scenarios' clock.
     */
    private static final long OVERDUE_MILLIS = 2500L;
    private static final long DROP_MILLIS = 600_000L;

    private static final @NotNull String GAME_NAME = "rollback";
    private static final @NotNull String PLAYER_NAME_PREFIX = "player";
    /**
     * The turns per second of the game information.
     */
    private static final int TURNS_PER_SECOND = 24;
    /**
     * The force of every melee player.
     */
    private static final int MELEE_FORCE = 1;
    /**
     * The resolution options of a melee network game whose start slots are shuffled by the seed.
     */
    private static final LobbyResolution.@NotNull Options MELEE_OPTIONS = new LobbyResolution.Options(true, false, 0, false, false);
    /**
     * The rounds a run may take before it fails.
     */
    private static final int MAXIMUM_ROUNDS = 100_000;
    /**
     * The remaining time of a recorded sound, so that a rollback that takes it back stops it.
     */
    private static final long SOUND_REMAINING_NANOS = Long.MAX_VALUE;

    private static final @NotNull String LEFT_GAME_FORMAT = "%s has left the game.";
    private static final @NotNull String DROPPED_GAME_FORMAT = "%s was dropped from the game.";

    private static final @NotNull String TEXT = "text ";
    private static final @NotNull String PAUSE = "pause ";
    private static final @NotNull String LATENCY = "latency ";
    private static final @NotNull String TRIGGER_SOUND = "trigger sound ";
    private static final @NotNull String SOUND = "sound ";
    private static final @NotNull String TRANSMISSION = "transmission ";

    /**
     * Chooses the same delay and mode at every choice.
     */
    static final class FixedPolicy implements DelayPolicy {
        private final @NotNull DelayChoice choice;

        /**
         * Creates a {@link FixedPolicy} instance.
         *
         * @param delay the delay
         * @param mode  the mode
         */
        FixedPolicy(int delay, @NotNull InputMode mode) {
            this.choice = new DelayChoice(delay, mode);
        }

        @Override
        public @NotNull DelayChoice chooseInitial(@NotNull SessionRules rules) {
            return this.choice;
        }

        @Override
        public @NotNull DelayChoice choose(@NotNull DelayContext context) {
            return this.choice;
        }
    }

    /**
     * The network session of one peer, created after its runtime started: the live game's session status and outgoing sink, and the runtime's
     * driver.
     */
    private static final class PeerSession implements SimulationDriver, SessionStatus, CommandSink {
        private @Nullable RollbackSession session;

        private PeerSession() {
            this.session = null;
        }

        private @NotNull RollbackSession requireSession() {
            RollbackSession current = this.session;

            if (current == null) {
                throw Exceptions.newIllegalStateException("The peer's session is not created yet.");
            }

            return current;
        }

        @Override
        public @NotNull Simulation getSimulation() {
            return this.requireSession().getSimulation();
        }

        @Override
        public boolean runTick() {
            return this.requireSession().runTick();
        }

        @Override
        public @NotNull SessionRoster getRoster() {
            return this.requireSession().getRoster();
        }

        @Override
        public @NotNull List<@NotNull PeerDeparture> getDepartures() {
            return this.requireSession().getDepartures();
        }

        @Override
        public @Nullable WaitingState getWaitingState() {
            RollbackSession current = this.session;

            return current == null ? null : current.getWaitingState();
        }

        @Override
        public @NotNull SessionStatistics getStatistics() {
            return this.requireSession().getStatistics();
        }

        @Override
        public boolean isSettled() {
            return this.requireSession().isSettled();
        }

        @Override
        public void dropWaitingPeers() {
            this.requireSession().dropWaitingPeers();
        }

        @Override
        public void leave(@NotNull DepartureReason reason) {
            this.requireSession().leave(reason);
        }

        @Override
        public <C> void submit(@NotNull Player player, @NotNull CommandType<C> type, @NotNull C command) {
            this.requireSession().getOutgoingSink().submit(player, type, command);
        }
    }

    /**
     * Records what a peer presents and the sounds it plays, and tells the game plugins of every played frame.
     */
    private static final class RecordingSink implements PresentationSink, SoundPlayer {
        private final @NotNull LiveGame live;
        private final @NotNull List<@NotNull String> played;
        private final @NotNull List<@NotNull String> cancelled;

        private @Nullable Game game;

        private RecordingSink(@NotNull LiveGame live) {
            this.live      = live;
            this.played    = new ArrayList<>();
            this.cancelled = new ArrayList<>();

            this.game = null;
        }

        private @NotNull Handle record(@NotNull String line) {
            this.played.add(line);

            return () -> this.cancelled.add(line);
        }

        @Override
        public void presentText(@NotNull TextReport report) {
            this.played.add(TEXT + report.getKind() + " " + new String(report.getText(), StandardCharsets.ISO_8859_1));
        }

        @Override
        public void recheckPlacement() {
        }

        @Override
        public void leavePlacement() {
        }

        @Override
        public void leaveModes() {
        }

        @Override
        public void framePlayed(int frame) {
            Game current = Objects.requireNonNull(this.game);

            for (ScrGamePlugin plugin : current.getPlugins()) {
                plugin.onFramePlayed(frame);
            }
        }

        @Override
        public void applyInterfaceWrite(int mouseButtons, int chatMode, int gluePalette, int displayedButtonSet) {
        }

        @Override
        public void moveView(int screenX, int screenY, int mouseX, int mouseY) {
        }

        @Override
        public void presentTriggerEvent(int kind, int first, int second, int third, int fourth) {
        }

        @Override
        public @NotNull Handle playTriggerSound(byte @NotNull [] path) {
            return this.record(TRIGGER_SOUND + new String(path, StandardCharsets.ISO_8859_1));
        }

        @Override
        public @NotNull Handle showTransmission(int unitType, int positionX, int positionY, int durationMilliseconds) {
            return this.record(TRANSMISSION + unitType + " " + positionX + " " + positionY + " " + durationMilliseconds);
        }

        @Override
        public void presentMinimapPing(int player, int positionX, int positionY) {
        }

        @Override
        public void presentCommandError(CommandErrorEvents.@NotNull Event event, @Nullable PresentedUnit unit) {
        }

        @Override
        public void presentAttackAlert(int owner, int poolIndex, @Nullable PresentedUnit unit, int positionX, int positionY) {
        }

        @Override
        public void presentNotification(NotificationEvents.@NotNull Event event, @Nullable PresentedUnit unit) {
        }

        @Override
        public void presentPauseNotice(@NotNull PauseNotice notice) {
            this.played.add(PAUSE + notice.getSlot() + " " + notice.isPaused());
        }

        @Override
        public void presentLatencyNotice(@NotNull LatencyNotice notice) {
            this.played.add(LATENCY + notice.getSlot() + " " + notice.getLatency());
        }

        @Override
        public void presentOutcome(int outcome) {
            this.live.retainOutcome(outcome);
        }

        @Override
        public @NotNull SoundPlayback play(@NotNull SoundEffect effect) {
            String line = SOUND + effect.getSound() + " " + effect.getX() + " " + effect.getY();

            this.played.add(line);

            return new RecordedPlayback(this, line);
        }
    }

    /**
     * A sound the recording player started: a rollback that takes it back stops it.
     */
    private static final class RecordedPlayback implements SoundPlayback {
        private final @NotNull RecordingSink sink;
        private final @NotNull String line;

        private boolean stopped;

        private RecordedPlayback(@NotNull RecordingSink sink, @NotNull String line) {
            this.sink = sink;
            this.line = line;

            this.stopped = false;
        }

        @Override
        public long getRemainingNanos() {
            return this.stopped ? 0L : SOUND_REMAINING_NANOS;
        }

        @Override
        public void stop() {
            if (!this.stopped) {
                this.stopped = true;
                this.sink.cancelled.add(this.line);
            }
        }
    }

    /**
     * The live game, runtime and session of one peer, with the confirmed hashes and what it presented.
     */
    private static final class Peer {
        private final @NotNull LiveGame live;
        private final @NotNull ReplayRuntime runtime;
        private final @NotNull RollbackSession session;
        private final @NotNull RecordingSink sink;

        private final @NotNull List<@NotNull Long> confirmedHashes;

        private boolean ended;

        private Peer(@NotNull LiveGame live, @NotNull ReplayRuntime runtime, @NotNull RollbackSession session, @NotNull RecordingSink sink) {
            this.live    = live;
            this.runtime = runtime;
            this.session = session;
            this.sink    = sink;

            this.confirmedHashes = new ArrayList<>();

            this.ended = false;
        }
    }


    /**
     * Starts a melee game of one human per policy, the peers in execution order, the human of peer {@code n} with network id {@code n}.
     *
     * @param gameData the installed game data, which every peer's game reads
     * @param mapPath  the map archive
     * @param seed     the game seed
     * @param rules    the session rules
     * @param policies the delay policy of each peer
     * @param network  the simulated network of the peers, one participant per policy, or {@code null} for a perfect network
     * @return the started scenario, its peers past the game start
     * @throws IOException if the map cannot be read or a game cannot start
     */
    static @NotNull RollbackSessionScenario start(@NotNull GameData gameData, @NotNull Path mapPath, int seed, @NotNull SessionRules rules,
                                                  @NotNull List<@NotNull DelayPolicy> policies,
                                                  @Nullable SimulatedLockstepNetwork network) throws IOException {
        MpqArchive mapArchive = MpqArchive.open(mapPath);
        byte[] mapData = mapArchive.readFile(ChkFile.ARCHIVE_ENTRY);
        LobbyResolution.Table table = createTable(ChkFile.parseTolerant(mapData), policies.size());
        long[] clock = new long[1];
        List<LockstepPeer> peers = new ArrayList<>();
        Map<LockstepPeer, Integer> ids = new IdentityHashMap<>();

        if (network == null) {
            for (int index = 0; index < policies.size(); index++) {
                peers.add(new LockstepPeer(index));
            }
        } else {
            peers.addAll(network.getPeers());
        }

        for (int index = 0; index < peers.size(); index++) {
            ids.put(peers.get(index), index);
        }

        InMemoryLockstepNetwork perfect = network == null ? new InMemoryLockstepNetwork(peers, () -> clock[0], OVERDUE_MILLIS, DROP_MILLIS) : null;
        RollbackSessionScenario scenario = new RollbackSessionScenario(network, clock);

        for (int index = 0; index < peers.size(); index++) {
            LockstepPeer peer = peers.get(index);
            MeleeGameSetup setup = MeleeGameSetup.createNetwork(mapData, getPlayerName(0), table, MELEE_OPTIONS, GameTemplate.MELEE,
                                                                GameSpeed.FASTEST, true);

            setup.setMapArchive(mapArchive);
            setup.setNetworkGameInformation(GAME_NAME, TURNS_PER_SECOND);

            LiveGame live = new LiveGame(setup, seed, index);
            NativePeerIds peerIds = new NativePeerIds(ids, peer);
            PeerSession peerSession = new PeerSession();
            RecordingSink sink = new RecordingSink(live);

            live.attachSession(peerSession, peerSession, peerIds);

            ReplayRuntime runtime = startRuntime(gameData, live, mapPath, peerSession, sink);
            ScrSessionLoop loop = new ScrSessionLoop(live, runtime, peerIds);
            TickInputTransport transport = network == null ? Objects.requireNonNull(perfect).getTransport(peer) : network.getTransport(peer);
            Simulation simulation = runtime.getSimulation();

            peerSession.session = new RollbackSession(simulation, loop, transport, Objects.requireNonNull(runtime.getCommandTypes()),
                                                      createRoster(live, runtime.getGame(), peers, ids, peer), rules, policies.get(index),
                                                      InputPrediction.NO_COMMANDS, live::onSessionDesync, loop);

            Peer created = new Peer(live, runtime, peerSession.session, sink);

            simulation.setRecorder(loop);
            simulation.addTickListener(new SoundEffectListener(simulation.getEffects(), sink));
            peerSession.session.getHashExchange().setHashListener((tick, hash) -> created.confirmedHashes.add(hash));
            scenario.peers.add(created);
        }

        return scenario;
    }

    /**
     * @param playerId the network id of a human
     * @return the human's name in the lobby table: {@value #PLAYER_NAME_PREFIX} and the network id plus one
     */
    private static @NotNull String getPlayerName(int playerId) {
        return PLAYER_NAME_PREFIX + (playerId + 1);
    }

    /**
     * Creates the runtime of a peer's live game in session mode, with the recording sink, and starts it, as the client starts a live game.
     *
     * @throws IOException if the map, its source file or the installed text files cannot be read
     */
    private static @NotNull ReplayRuntime startRuntime(@NotNull GameData gameData, @NotNull LiveGame live, @NotNull Path mapPath,
                                                       @NotNull SimulationDriver driver, @NotNull RecordingSink sink) throws IOException {
        ReplayRuntime runtime = ReplayRuntime.createLiveGame(live.getReplay(),
                                                             ChkFile.parseTolerant(live.getSetup().getMapData()),
                                                             gameData,
                                                             live.getLocalPlayer(),
                                                             false,
                                                             live.getTeamSlotRaces(),
                                                             RunningGameScenario.VIEWPORT_WIDTH, RunningGameScenario.VIEWPORT_HEIGHT,
                                                             RunningGameScenario.INSTRUCTION_LIMIT);

        sink.game = runtime.getGame();

        prepareInterface(runtime.getGame());
        separateSearchCounter(runtime.getGame());

        runtime.setSourceFile(GameSourceFile.read(mapPath));
        runtime.setSimulationDriver(driver);
        runtime.setPresentationSink(sink);
        live.startSession(runtime.getGame(), runtime.getFrameTiming());
        runtime.start(0);

        Assertions.assertNull(runtime.getFailure());

        ReplaySession session = runtime.getSession();

        Assertions.assertNotNull(session);

        live.attachReplaySession(session);

        return runtime;
    }

    /**
     * Gives a game a unit finder search counter of its own, at the value of the counter it shared so far: the counter belongs to the process
     * and a restore sets it to the value of the game's snapshot, so games that stand for several machines in one process each need their own.
     */
    private static void separateSearchCounter(@NotNull Game game) {
        UnitSystem units = game.getUnitSystem();
        SearchCounter counter = new SearchCounter();

        counter.setValue(units.getUnitFinderSearchCounter().getValue());
        units.setUnitFinderSearchCounter(counter);
    }

    /**
     * Supplies the key, view, interface and message line state a client supplies before the game starts.
     */
    private static void prepareInterface(@NotNull Game game) {
        game.getInterfaceLink().getLocalKeyStates().setAllReleased();
        game.getInterfaceLink().getLocalView().setView(0, 0, RunningGameScenario.VIEWPORT_WIDTH, RunningGameScenario.VIEWPORT_HEIGHT);

        LocalInterfaceState local = game.getInterfaceLink().getLocalInterface();

        local.startInterfaceTick(0);
        local.setInterfaceSelection(new int[UnitSelection.MAXIMUM_SELECTED]);
        local.setPortraitRefresh(1);
        local.setStallStamp(0);
        local.setChatLabel(new byte[LocalInterfaceState.CHAT_LABEL_SIZE]);
        local.setStatusPanelCache(new int[LocalInterfaceState.STATUS_PANEL_CACHE_DWORDS]);
        local.setMouseButtons(0);
        local.setChatMode(0);
        local.setGluePalette(0);
        local.setDisplayedButtonSet(ButtonSetIds.EMPTY);

        MessageLines lines = game.getInterfaceLink().getMessageLines();

        lines.setLayout(text -> new int[]{text.length});
        lines.setHostClock(() -> game.getCurrentFrame() * GameSpeed.FASTEST_DURATION);
        lines.setSubtitles(Boolean.TRUE);
        lines.setDepartureFormats(LEFT_GAME_FORMAT, DROPPED_GAME_FORMAT);
    }

    /**
     * Creates the roster of a peer's session: every peer plays the engine player of the slot its network id's record holds in the peer's game.
     */
    private static @NotNull SessionRoster createRoster(@NotNull LiveGame live, @NotNull Game game, @NotNull List<@NotNull LockstepPeer> peers,
                                                       @NotNull Map<@NotNull LockstepPeer, @NotNull Integer> ids, @NotNull LockstepPeer localPeer) {
        List<Participant> participants = new ArrayList<>();

        for (LockstepPeer peer : peers) {
            int slot = live.findSlot(ids.get(peer));

            participants.add(new Participant(peer, slot < 0 ? null : game.getEngineGame().getPlayer(slot)));
        }

        return new SessionRoster(participants, localPeer);
    }

    /**
     * Creates the lobby table of a melee game: a human in each of the first start slots of the map, the human of the {@code n}th start slot with
     * network id {@code n} and its name ({@link #getPlayerName}), playing Terran; the other start slots stay open and the other slots closed.
     *
     * @throws IllegalArgumentException if the map has fewer start slots than humans
     */
    private static LobbyResolution.@NotNull Table createTable(@NotNull ChkFile scenario, int humanCount) {
        byte[] owners = scenario.requireSection(ChkFile.OWNER_SECTION);
        LobbyResolution.Table table = new LobbyResolution.Table();
        int humans = 0;

        for (int slot = 0; slot < PlayerTable.PLAYABLE_PLAYER_SLOTS; slot++) {
            boolean start = slot < owners.length && Byte.toUnsignedInt(owners[slot]) == LobbyResolution.TYPE_OPEN;

            table.playerId[slot]     = -1;
            table.type[slot]         = start ? LobbyResolution.TYPE_OPEN : LobbyResolution.TYPE_CLOSED;
            table.race[slot]         = ScrRaceIds.RANDOM;
            table.team[slot]         = MELEE_FORCE;
            table.name[slot]         = "";
            table.templateType[slot] = start ? LobbyResolution.TYPE_OPEN : LobbyResolution.TYPE_CLOSED;
            table.templateRace[slot] = ScrRaceIds.RANDOM;
            table.templateTeam[slot] = MELEE_FORCE;
            table.savedType[slot]    = start ? LobbyResolution.TYPE_OPEN : LobbyResolution.TYPE_CLOSED;
            table.lobbyColor[slot]   = slot;

            if (start && humans < humanCount) {
                table.playerId[slot] = humans;
                table.type[slot]     = MeleeGameSetup.TYPE_HUMAN;
                table.race[slot]     = ScrRaceIds.TERRAN;
                table.name[slot]     = getPlayerName(humans);
                humans++;
            }
        }

        if (humans < humanCount) {
            throw Exceptions.newIllegalArgumentException("The map has {0} start slots for {1} humans.", humans, humanCount);
        }

        table.tileset = scenario.getTileset();

        return table;
    }


    private final @Nullable SimulatedLockstepNetwork network;
    private final long @NotNull [] clock;

    private final @NotNull List<@NotNull Peer> peers;

    /**
     * Creates a {@link RollbackSessionScenario} instance without peers.
     *
     * @param network the simulated network, or {@code null} for the perfect network
     * @param clock   the clock of the perfect network in milliseconds, its only element
     */
    private RollbackSessionScenario(@Nullable SimulatedLockstepNetwork network, long @NotNull [] clock) {
        this.network = network;
        this.clock   = clock;

        this.peers = new ArrayList<>();
    }

    /**
     * @return the number of peers, one per human player
     */
    int getPeerCount() {
        return this.peers.size();
    }

    /**
     * @param peer the peer's index in execution order
     * @return the peer's live game, which takes the commands of its local player
     */
    @NotNull LiveGame getLiveGame(int peer) {
        return this.peers.get(peer).live;
    }

    /**
     * @param peer the peer's index in execution order
     * @return the peer's game
     */
    @NotNull Game getGame(int peer) {
        return this.peers.get(peer).runtime.getGame();
    }

    /**
     * @param peer the peer's index in execution order
     * @return the peer's network session
     */
    @NotNull RollbackSession getSession(int peer) {
        return this.peers.get(peer).session;
    }

    /**
     * @param peer the peer's index in execution order
     * @return the confirmed shared state hash of every hash tick so far, in tick order
     */
    @NotNull List<@NotNull Long> getConfirmedHashes(int peer) {
        return Collections.unmodifiableList(this.peers.get(peer).confirmedHashes);
    }

    /**
     * @param peer the peer's index in execution order
     * @return what the peer presented and kept, sorted: every presentation it played less those a rollback took back
     */
    @NotNull List<@NotNull String> getPresented(int peer) {
        RecordingSink sink = this.peers.get(peer).sink;
        List<String> presented = new ArrayList<>(sink.played);

        for (String line : sink.cancelled) {
            presented.remove(line);
        }

        Collections.sort(presented);

        return presented;
    }

    /**
     * Captures the state of a peer's game plugins: the map script's runtime and the graphics observers, local state included.
     *
     * @param peer the peer's index in execution order
     * @return the snapshot bytes of the plugins
     * @throws IOException if the plugins cannot be written
     */
    byte @NotNull [] capturePluginState(int peer) throws IOException {
        return SystemSnapshotScenario.captureSnapshot(this.getGame(peer).getEngineGame().getSystem(ScrGamePluginSystem.KEY));
    }

    /**
     * Writes the replay of a peer up to a frame: the commands the peer's session confirmed.
     *
     * @param peer   the peer's index in execution order
     * @param frames the frames of the replay header, at most the frames the peer confirmed
     * @return the replay file bytes
     */
    byte @NotNull [] writeReplay(int peer, long frames) {
        return this.peers.get(peer).live.writeReplay(frames, 0);
    }


    /**
     * Runs one game loop of a peer if its session may run the next tick: the live game's exchange, the runtime's game loop and the play step of
     * the tick effects, which presents the tick and tells the game plugins of a played frame.
     *
     * @param peer the peer's index in execution order
     * @return {@code true} if a tick ran, {@code false} otherwise (the session waits, or the peer's game ended)
     * @throws IllegalStateException if the peer's game failed
     */
    boolean step(int peer) {
        Peer current = this.peers.get(peer);
        Game game = current.runtime.getGame();

        if (current.ended || !current.live.exchangeTurn(game.getCurrentFrame())) {
            current.ended = true;

            return false;
        }

        game.getInterfaceLink().getMessageLines().expire(game.getCurrentFrame() * GameSpeed.FASTEST_DURATION);

        boolean ran = current.runtime.step(GameSpeed.FASTEST_DURATION);

        if (current.runtime.getFailure() != null) {
            throw Exceptions.newIllegalStateException("The game of peer {0} failed: {1}", peer, current.runtime.getFailure());
        }

        current.runtime.getSimulation().getEffects().play();

        if (!ran) {
            current.ended = game.getEnd() != null;
        }

        return ran;
    }

    /**
     * Runs rounds until every running peer ran the given number of ticks and no more: in each round peer {@code p} tries {@code p + 1} game
     * loops, each after an action with the peer's index, while it ran fewer ticks, so that the peers run at different cadences; then the
     * network's clock moves by {@value #ROUND_MILLIS} ms.
     *
     * @param ticks      the ticks every running peer has run at the end
     * @param beforeStep the action before each game loop, given the peer's index
     * @throws IllegalStateException if a peer's game failed, or the peers did not get there within the scenario's rounds
     */
    void run(int ticks, @NotNull IntConsumer beforeStep) {
        for (int round = 0; round < MAXIMUM_ROUNDS; round++) {
            boolean done = true;

            for (int index = 0; index < this.peers.size(); index++) {
                Peer peer = this.peers.get(index);

                for (int attempt = 0; attempt <= index && !peer.ended && peer.session.getTick() < ticks; attempt++) {
                    beforeStep.accept(index);
                    this.step(index);
                }

                done &= peer.ended || peer.session.getTick() >= ticks;
            }

            this.advance();

            if (done) {
                return;
            }
        }

        throw Exceptions.newIllegalStateException("The peers did not run {0} ticks within {1} rounds.", ticks, MAXIMUM_ROUNDS);
    }

    /**
     * Brings every peer's game up to date without running a new tick until each one settled: every tick that ran is confirmed and ran with its
     * confirmed inputs. Then each peer runs again the local writes of its game plugins that a rollback left pending, as before its next tick,
     * and plays the tick effects.
     *
     * @throws IllegalStateException if the peers did not settle within the scenario's rounds
     */
    void settle() {
        for (int round = 0; round < MAXIMUM_ROUNDS; round++) {
            boolean settled = true;

            for (Peer peer : this.peers) {
                peer.session.update();
                settled &= peer.ended || peer.session.isSettled();
            }

            if (settled) {
                for (Peer peer : this.peers) {
                    peer.runtime.getGame().getEngineGame().getLocalActions().run(() -> {
                    });
                    peer.runtime.getSimulation().getEffects().play();
                }

                return;
            }

            this.advance();
        }

        throw Exceptions.newIllegalStateException("The peers did not settle within {0} rounds.", MAXIMUM_ROUNDS);
    }

    /**
     * Moves the network's clock by {@value #ROUND_MILLIS} ms; the simulated network then delivers what arrived and sends again what is due.
     */
    private void advance() {
        if (this.network == null) {
            this.clock[0] += ROUND_MILLIS;
        } else {
            this.network.advance(ROUND_MILLIS);
        }
    }

    /**
     * Closes the simulation plugins of every peer's game, which close their script runtimes.
     */
    @Override
    public void close() {
        for (Peer peer : this.peers) {
            peer.runtime.getGame().closeSimulationPlugins();
        }
    }
}
