package org.fogofwarlabs.sc4j.screnhanced.net;

import org.fogofwarlabs.sc4j.beaconlink.test.nat.NatType;
import org.fogofwarlabs.sc4j.engine.net.game.NetworkGame;
import org.fogofwarlabs.sc4j.engine.net.lobby.LobbyHost;
import org.fogofwarlabs.sc4j.net.udp.DatagramEndpoint;
import org.fogofwarlabs.sc4j.scr.client.ChatPrompt;
import org.fogofwarlabs.sc4j.scr.client.ClientSession;
import org.fogofwarlabs.sc4j.scr.client.ScrInstallation;
import org.fogofwarlabs.sc4j.scr.client.ui.menu.NetworkWaitDialog;
import org.fogofwarlabs.sc4j.scr.content.ScrUnitIds;
import org.fogofwarlabs.sc4j.scr.core.test.ExternalInput;
import org.fogofwarlabs.sc4j.scr.core.test.RequiresInstallation;
import org.fogofwarlabs.sc4j.scr.data.format.chk.ChkFile;
import org.fogofwarlabs.sc4j.scr.data.format.mpq.MpqArchive;
import org.fogofwarlabs.sc4j.scr.data.format.replay.ReplayCommand;
import org.fogofwarlabs.sc4j.scr.data.format.replay.ReplayCommandIds;
import org.fogofwarlabs.sc4j.scr.game.frame.GameSpeed;
import org.fogofwarlabs.sc4j.scr.game.session.LiveGame;
import org.fogofwarlabs.sc4j.scr.game.session.NativePeerIds;
import org.fogofwarlabs.sc4j.scr.game.session.setup.MeleeGameSetup;
import org.fogofwarlabs.sc4j.scr.game.state.Game;
import org.fogofwarlabs.sc4j.scr.game.state.GameEnd;
import org.fogofwarlabs.sc4j.scr.game.test.RunningGameScenario;
import org.fogofwarlabs.sc4j.scr.game.unit.Unit;
import org.fogofwarlabs.sc4j.scr.game.unit.UnitPool;
import org.fogofwarlabs.sc4j.scr.net.room.EngineGameRoom;
import org.fogofwarlabs.sc4j.scr.net.room.EngineRoomClient;
import org.fogofwarlabs.sc4j.scr.net.room.RoomGameOptions;
import org.fogofwarlabs.sc4j.scr.net.room.ScrGameStartSource;
import org.fogofwarlabs.sc4j.scr.net.room.ScrRoomClient;
import org.fogofwarlabs.sc4j.scr.net.room.ScrRoomResolution;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * Plays SC:R Enhanced games from a Beacon.Link room to the end on the SC4J engine's lobby and network protocol, each player behind an emulated
 * NAT on 127.0.0.1 and each machine's game a headless {@link ClientSession} on its room's network game: every machine runs the same commands at
 * the same frames with the same shared state hashes and no desync, a chat line reaches the other machines, a player that leaves is recorded as
 * Leave Game, and a player whose connection is cut is awaited in the waiting dialog with its connection state, without a drop, until its
 * connection returns.
 */
@RequiresInstallation
final class LinkSessionGameTest {
    private static final @NotNull String MELEE_MAP = "(4)Blood Bath.scm";
    private static final @NotNull String MELEE_MAP_NAME = "Blood Bath";
    private static final @NotNull String ROOM_NAME = "s4jsessiongame";
    private static final @NotNull String PLAYER_NAME_PREFIX = "player";

    private static final int FRAMES = 240;
    private static final int FIRST_MOVE_FRAME = 30;
    private static final int SECOND_MOVE_FRAME = 150;
    private static final int CHAT_FRAME = 60;
    private static final int LEAVE_FRAME = 200;
    private static final int CUT_FRAME = 90;
    private static final int MOVES = 2;
    private static final int COMMANDS_PER_MOVE = 2;

    /**
     * The real time a cut connection stays cut: longer than a channel stays open without a signal, shorter than any automatic drop.
     */
    private static final long CUT_MILLISECONDS = 20_000L;

    private static final int SELECTION_LIMIT = 12;
    private static final int RIGHT_CLICK_SIZE = 11;
    private static final int MOVE_ORIGIN = 1000;
    private static final int MOVE_PLAYER_SPACING = 100;

    private static final @NotNull String CHAT_TEXT = "link chat";
    private static final int LEAVE_REASON_BYTE = 3;

    /**
     * Passes a NAT endpoint's datagrams until its connection is cut: a cut endpoint sends nothing and drops what it receives.
     */
    private static final class CutEndpoint implements DatagramEndpoint {
        private final @NotNull DatagramEndpoint endpoint;

        private boolean cut;

        private CutEndpoint(@NotNull DatagramEndpoint endpoint) {
            this.endpoint = endpoint;

            this.cut = false;
        }

        @Override
        public @NotNull InetSocketAddress getLocalAddress() throws IOException {
            return this.endpoint.getLocalAddress();
        }

        @Override
        public int getMaximumDatagramLength() {
            return this.endpoint.getMaximumDatagramLength();
        }

        @Override
        public void send(@NotNull ByteBuffer datagram, @NotNull InetSocketAddress target) throws IOException {
            if (this.cut) {
                datagram.position(datagram.limit());

                return;
            }

            this.endpoint.send(datagram, target);
        }

        @Override
        public @Nullable InetSocketAddress receive(@NotNull ByteBuffer buffer) throws IOException {
            int start = buffer.position();
            InetSocketAddress sender = this.endpoint.receive(buffer);

            while (sender != null && this.cut) {
                buffer.position(start);
                sender = this.endpoint.receive(buffer);
            }

            return sender;
        }

        @Override
        public void close() throws IOException {
            this.endpoint.close();
        }
    }

    /**
     * One machine: its endpoint, its room client and, once the room's game started, its game session with the shared state hash of each frame
     * it ran.
     */
    private static final class Machine {
        private final @NotNull String name;
        private final @NotNull CutEndpoint endpoint;
        private final @NotNull EngineRoomClient<?> client;

        private @Nullable ClientSession session;
        private @Nullable NativePeerIds peerIds;

        private final @NotNull Map<@NotNull Long, @NotNull Long> sharedHashes;
        private final @NotNull Set<@NotNull Long> commandedFrames;
        private final @NotNull List<@NotNull Integer> chatSenders;
        private final @NotNull Set<@NotNull String> waitingLines;

        private boolean left;
        private boolean closed;

        private Machine(@NotNull String name, @NotNull CutEndpoint endpoint, @NotNull EngineRoomClient<?> client) {
            this.name     = name;
            this.endpoint = endpoint;
            this.client   = client;

            this.session = null;
            this.peerIds = null;

            this.sharedHashes    = new HashMap<>();
            this.commandedFrames = new HashSet<>();
            this.chatSenders     = new ArrayList<>();
            this.waitingLines    = new LinkedHashSet<>();

            this.left   = false;
            this.closed = false;
        }

        private @NotNull ClientSession requireSession() {
            ClientSession current = this.session;

            Assertions.assertNotNull(current, this.name + " has a game");

            return current;
        }

        private @NotNull LiveGame requireLive() {
            LiveGame live = this.requireSession().getLiveGame();

            Assertions.assertNotNull(live);

            return live;
        }

        private @NotNull NativePeerIds requirePeerIds() {
            NativePeerIds current = this.peerIds;

            Assertions.assertNotNull(current);

            return current;
        }

        private long getFrame() {
            return this.requireSession().getGame().getCurrentFrame();
        }

        private boolean hasStart() {
            NetworkGame<?> game = this.client.getNetworkGame();

            return game != null && game.getStart() != null && game.getStartBarrier() != null;
        }

        /**
         * Selects the local player's workers and orders them to a point.
         */
        private void moveWorkers(int targetX, int targetY) {
            Game game = this.requireSession().getGame();
            LiveGame live = this.requireLive();
            UnitPool pool = game.getUnitSystem().getUnitPool();
            List<Integer> handles = new ArrayList<>();

            Assertions.assertNotNull(pool);

            for (int index = pool.getFirstCreatedIndex(true);
                 index != 0 && handles.size() < SELECTION_LIMIT;
                 index = pool.getNextCreatedIndex(index)) {
                Unit unit = pool.getUnit(index);
                int type = unit.getUnitId();

                if (unit.getOwnerIndex() == live.getLocalPlayer() &&
                    (type == ScrUnitIds.TERRAN_SCV || type == ScrUnitIds.ZERG_DRONE || type == ScrUnitIds.PROTOSS_PROBE)) {
                    handles.add(pool.getHandle(index));
                }
            }

            Assertions.assertFalse(handles.isEmpty(), this.name + " has workers");

            ByteBuffer select = ByteBuffer.allocate(Byte.BYTES + Integer.BYTES * handles.size()).order(ByteOrder.LITTLE_ENDIAN);

            select.put((byte) handles.size());

            for (int handle : handles) {
                select.putInt(handle);
            }

            Assertions.assertTrue(live.submit(ReplayCommandIds.SELECT_121, select.array()));

            ByteBuffer order = ByteBuffer.allocate(RIGHT_CLICK_SIZE).order(ByteOrder.LITTLE_ENDIAN);

            order.putShort((short) targetX).putShort((short) targetY).putInt(0).putShort((short) ScrUnitIds.NONE).put((byte) 0);

            Assertions.assertTrue(live.submit(ReplayCommandIds.RIGHT_CLICK_121, order.array()));
        }
    }


    private final @NotNull List<@NotNull Machine> machines;

    private @Nullable LinkRoomScenario scenario;
    private @Nullable ScrInstallation installation;

    private long cutStart;

    LinkSessionGameTest() {
        this.machines = new ArrayList<>();

        this.scenario     = null;
        this.installation = null;

        this.cutStart = -1L;
    }

    @BeforeEach
    void setUp() throws IOException {
        this.scenario     = new LinkRoomScenario();
        this.installation = ScrInstallation.open(ExternalInput.INSTALLATION.getPath());
    }

    @AfterEach
    void tearDown() throws IOException {
        this.leaveGames();

        for (Machine machine : this.machines) {
            ClientSession session = machine.session;

            if (session != null) {
                session.close();
            }
        }

        if (this.scenario != null) {
            this.scenario.close();
        }

        if (this.installation != null) {
            this.installation.close();
        }
    }

    @Test
    void two_players_behind_nats_play_a_melee_game_from_the_room_alike(@TempDir @NotNull Path folder) throws Exception {
        this.openRoom(folder, NatType.PORT_RESTRICTED, NatType.ADDRESS_RESTRICTED);
        this.startGames();
        this.play(null, null);
        this.assertSameGame(2);
        this.assertChat();
    }

    @Test
    void four_players_one_behind_a_symmetric_nat_play_alike_and_a_leaving_player_is_recorded(@TempDir @NotNull Path folder) throws Exception {
        this.openRoom(folder, NatType.FULL_CONE, NatType.PORT_RESTRICTED, NatType.ADDRESS_RESTRICTED, NatType.SYMMETRIC);
        this.startGames();

        Machine leaver = this.machines.getLast();

        this.play(leaver, null);

        ClientSession leaverSession = leaver.requireSession();

        Assertions.assertEquals(GameEnd.LEFT_NETWORK, leaverSession.getEnd());
        Assertions.assertTrue(leaverSession.isNetworkGameClosed(), "the leaver's network game closed");

        int leaverId = leaver.requirePeerIds().getLocalPlayerId();

        for (Machine machine : this.machines.subList(0, this.machines.size() - 1)) {
            ReplayCommand leave = this.findLeaveGame(machine.requireLive(), leaverId);

            Assertions.assertNotNull(leave, machine.name + " records the leaver's Leave Game");
            Assertions.assertEquals(LEAVE_REASON_BYTE, Byte.toUnsignedInt(leave.getPayload()[0]), machine.name);
            Assertions.assertFalse(machine.requireSession().isNetworkGameClosed(), machine.name + " plays on");
        }

        this.assertSameGame(4);
        this.assertChat();
    }

    @Test
    void a_player_whose_connection_is_cut_is_awaited_without_a_drop_until_it_returns(@TempDir @NotNull Path folder) throws Exception {
        this.openRoom(folder, NatType.PORT_RESTRICTED, NatType.ADDRESS_RESTRICTED);
        this.startGames();

        Machine cut = this.machines.getLast();
        Machine waiting = this.machines.getFirst();

        this.play(null, cut);

        String cutName = PLAYER_NAME_PREFIX + (this.machines.size() - 1);

        Assertions.assertTrue(waiting.waitingLines.stream().anyMatch(line -> line.startsWith(cutName)),
                              () -> "the dialog shows the player: " + waiting.waitingLines);
        Assertions.assertTrue(waiting.waitingLines.contains(NetworkText.RECONNECTING.format(Locale.ENGLISH, cutName)) ||
                              waiting.waitingLines.contains(NetworkText.NO_CONNECTION.format(Locale.ENGLISH, cutName)),
                              () -> "the dialog shows the connection state: " + waiting.waitingLines);

        for (Machine machine : this.machines) {
            Assertions.assertNull(this.findLeaveGame(machine.requireLive(), cut.requirePeerIds().getLocalPlayerId()), machine.name);
        }

        this.assertSameGame(2);
    }

    /**
     * Opens a machine behind a NAT of each given type, hosts a room on the melee map on the first and lets the others join it and receive the
     * map, then starts the room's game.
     */
    private void openRoom(@NotNull Path folder, @NotNull NatType @NotNull ... natTypes) throws IOException, InterruptedException {
        LinkRoomScenario link = this.requireScenario();

        for (NatType natType : natTypes) {
            String name = PLAYER_NAME_PREFIX + this.machines.size();
            Path maps = Files.createDirectories(folder.resolve(name));
            CutEndpoint endpoint = new CutEndpoint(link.getLink().openNat(natType).openEndpoint());

            this.machines.add(new Machine(name, endpoint, link.openClient(name, endpoint, maps)));
        }

        Machine host = this.machines.getFirst();
        Path mapPath = ExternalInput.INSTALLATION.resolveFile(ExternalInput.MAPS_FOLDER, MELEE_MAP);
        Path hostMap = Files.copy(mapPath, folder.resolve(host.name).resolve(mapPath.getFileName().toString()));
        ChkFile scenario = ChkFile.parseTolerant(MpqArchive.open(hostMap).readFile(ChkFile.ARCHIVE_ENTRY));

        host.client.host(ROOM_NAME, ScrRoomClient.HostedMap.read(hostMap, scenario, MELEE_MAP_NAME), RoomGameOptions.MELEE, GameSpeed.FASTEST);

        for (Machine guest : this.machines.subList(1, this.machines.size())) {
            link.join(guest.client, ROOM_NAME);
        }

        link.runUntil(() -> this.machines.stream().allMatch(machine -> machine.client.getMapPath() != null), "every machine has the map");

        EngineGameRoom hostRoom = host.client.getRoom();

        Assertions.assertNotNull(hostRoom);
        link.runUntil(((LobbyHost<?>) hostRoom.getLobby())::isReadyToStart, "the room is ready to start");
        Assertions.assertTrue(hostRoom.startGame());
        link.runUntil(() -> this.machines.stream().allMatch(Machine::hasStart), "every network game takes the start");
    }

    /**
     * Starts every machine's game as the client does: the setup, the seed and the native player ids of the room's resolution, a headless
     * session on the room's network game, which its start takes over.
     */
    private void startGames() throws IOException {
        ScrInstallation opened = this.installation;

        Assertions.assertNotNull(opened);

        for (Machine machine : this.machines) {
            ScrGameStartSource<?> source = machine.client.getStartSource();
            Path mapPath = machine.client.getMapPath();

            Assertions.assertNotNull(source);
            Assertions.assertNotNull(mapPath);

            ScrRoomResolution resolution = source.getResolution();
            NativePeerIds peerIds = source.createPeerIds();

            Assertions.assertNotNull(resolution);

            MpqArchive mapArchive = MpqArchive.open(mapPath);
            MeleeGameSetup setup = resolution.createGameSetup(mapArchive.readFile(ChkFile.ARCHIVE_ENTRY), peerIds.getLocalPeer(),
                                                              ScrRoomClient.DEFAULT_TURN_RATE, true);

            setup.setMapArchive(mapArchive);

            ClientSession session = ClientSession.startSession(ExternalInput.INSTALLATION.getPath(), opened, mapPath, setup, resolution.getSeed(),
                                                               machine.client, peerIds, null);

            machine.session = session;
            machine.peerIds = peerIds;

            session.getCamera().setViewportSize(RunningGameScenario.VIEWPORT_WIDTH, RunningGameScenario.VIEWPORT_HEIGHT);
            session.startReplay();

            Assertions.assertTrue(session.canStep(), session.getStatus());
            Assertions.assertTrue(session.isNetworkGame());
            Assertions.assertNull(machine.client.getNetworkGame(), "the game took the network game over");

            session.getGame().getInterfaceLink().getMessageLines()
                   .setChatListener((line, style, color, sender, textStart, textSource) -> machine.chatSenders.add(sender));
        }
    }

    /**
     * Runs every machine's game to {@value #FRAMES} frames: each player moves its workers at {@value #FIRST_MOVE_FRAME} and
     * {@value #SECOND_MOVE_FRAME}, the first machine chats at {@value #CHAT_FRAME}, a leaving machine leaves at {@value #LEAVE_FRAME} and then
     * answers the others until its network game closed, and a cut machine's connection is cut at {@value #CUT_FRAME} for
     * {@value #CUT_MILLISECONDS} ms while the others note the lines of their waiting dialogs.
     */
    private void play(@Nullable Machine leaver, @Nullable Machine cut) throws IOException, InterruptedException {
        this.requireScenario().runUntil(() -> {
            this.updateCut(cut);

            boolean done = true;

            for (Machine machine : this.machines) {
                done &= this.playFrame(machine, leaver, cut);
            }

            return done;
        }, "every game reaches frame " + FRAMES);
    }

    /**
     * Restores a cut connection once it was cut for {@value #CUT_MILLISECONDS} ms.
     */
    private void updateCut(@Nullable Machine cut) {
        if (cut != null && cut.endpoint.cut && System.nanoTime() - this.cutStart >= TimeUnit.MILLISECONDS.toNanos(CUT_MILLISECONDS)) {
            cut.endpoint.cut = false;
        }
    }

    /**
     * Runs a machine's part of a round of {@link #play}.
     *
     * @return {@code true} if the machine is done: its game reached {@value #FRAMES} frames, or it left and its network game closed
     */
    private boolean playFrame(@NotNull Machine machine, @Nullable Machine leaver, @Nullable Machine cut) {
        ClientSession session = machine.requireSession();

        if (machine.left) {
            session.stepFrame(false);
            session.updateNetworkGame();
            machine.closed |= session.isNetworkGameClosed();

            return machine.closed;
        }

        long frame = machine.getFrame();

        if (frame >= FRAMES) {
            session.updateNetworkGame();

            return true;
        }

        if ((frame == FIRST_MOVE_FRAME || frame == SECOND_MOVE_FRAME) && machine.commandedFrames.add(frame)) {
            machine.moveWorkers(MOVE_ORIGIN + MOVE_PLAYER_SPACING * machine.requireLive().getLocalPlayer(), MOVE_ORIGIN + (int) frame);
        }

        if (frame == CHAT_FRAME && machine == this.machines.getFirst() && machine.commandedFrames.add(frame)) {
            session.sendNetworkChat(CHAT_TEXT, ChatPrompt.MODE_ALL);
        }

        if (frame == CUT_FRAME && machine == cut && this.cutStart < 0L) {
            machine.endpoint.cut = true;
            this.cutStart        = System.nanoTime();
        }

        if (frame == LEAVE_FRAME && machine == leaver) {
            session.leaveNetwork();
            machine.left = true;

            return false;
        }

        if (session.stepFrame(false)) {
            Game game = session.getGame();

            machine.sharedHashes.put((long) game.getCurrentFrame(), game.getEngineGame().computeSharedStateHash());
        }

        Assertions.assertTrue(session.canStep() || session.getEnd() != null, () -> machine.name + ": " + session.getStatus());

        if (session.getNetworkWaitCountdown() >= 0) {
            machine.waitingLines.addAll(NetworkWaitDialog.describePlayers(session.getNetworkWaitingPlayers(), session.getGame().getPlugins(),
                                                                          Locale.ENGLISH));
        }

        session.receiveNetworkChat();
        session.updateNetworkGame();

        return machine.getFrame() >= FRAMES;
    }

    /**
     * Asserts that the machines that played on ran the same commands at the same frames, two moves of every player, with the same shared
     * state hashes and no desync.
     */
    private void assertSameGame(int players) {
        List<Machine> playing = this.machines.stream().filter(machine -> !machine.left).toList();
        List<ReplayCommand> reference = this.getMoves(playing.getFirst().requireLive());

        Assertions.assertEquals(MOVES * COMMANDS_PER_MOVE * players, reference.size(), "two moves of every player, select and order each");

        for (Machine machine : playing) {
            List<ReplayCommand> history = this.getMoves(machine.requireLive());

            Assertions.assertEquals(FRAMES, machine.getFrame(), machine.name);
            Assertions.assertEquals(reference.size(), history.size(), machine.name);

            for (int index = 0; index < history.size(); index++) {
                Assertions.assertEquals(reference.get(index).getFrame(), history.get(index).getFrame(), machine.name);
                Assertions.assertEquals(reference.get(index).getPlayerId(), history.get(index).getPlayerId(), machine.name);
                Assertions.assertEquals(reference.get(index).getTypeId(), history.get(index).getTypeId(), machine.name);
            }

            Assertions.assertEquals(0, machine.requireLive().getSyncMismatches(), machine.name);
        }

        Map<Long, Long> hashes = playing.getFirst().sharedHashes;

        for (Machine machine : playing) {
            int compared = 0;

            for (Map.Entry<Long, Long> entry : machine.sharedHashes.entrySet()) {
                Long expected = hashes.get(entry.getKey());

                if (expected != null) {
                    Assertions.assertEquals(expected, entry.getValue(), machine.name + " at frame " + entry.getKey());
                    compared++;
                }
            }

            Assertions.assertTrue(compared > 0, machine.name);
        }
    }

    /**
     * @return the move commands of a game's history: the selections and the orders
     */
    private @NotNull List<@NotNull ReplayCommand> getMoves(@NotNull LiveGame live) {
        return live.getHistory().stream()
                   .filter(command -> command.getTypeId() == ReplayCommandIds.SELECT_121 || command.getTypeId() == ReplayCommandIds.RIGHT_CLICK_121)
                   .toList();
    }

    /**
     * Asserts that the first machine's chat line reached every other machine once, from the first machine's player.
     */
    private void assertChat() {
        int sender = this.machines.getFirst().requireLive().getLocalPlayer();

        for (Machine machine : this.machines.subList(1, this.machines.size())) {
            Assertions.assertEquals(List.of(sender), machine.chatSenders, machine.name);
        }
    }

    /**
     * Finds a player's Leave Game command in a game's history.
     */
    private @Nullable ReplayCommand findLeaveGame(@NotNull LiveGame live, int playerId) {
        for (ReplayCommand command : live.getHistory()) {
            if (command.getTypeId() == ReplayCommandIds.LEAVE_GAME && command.getPlayerId() == playerId) {
                return command;
            }
        }

        return null;
    }

    /**
     * Leaves every started game and runs the network until each network game closed, at most the departure time and one second more.
     */
    private void leaveGames() throws IOException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(NetworkGame.DEPARTURE_MILLIS + TimeUnit.SECONDS.toMillis(1L));
        LinkRoomScenario link = this.scenario;

        for (Machine machine : this.machines) {
            if (machine.session != null) {
                machine.session.leaveNetwork();
            }
        }

        while (link != null && System.nanoTime() < deadline) {
            boolean closed = true;

            link.step();

            for (Machine machine : this.machines) {
                ClientSession session = machine.session;

                if (session != null) {
                    session.updateNetworkGame();
                    closed &= session.isNetworkGameClosed();
                }
            }

            if (closed) {
                return;
            }
        }
    }

    private @NotNull LinkRoomScenario requireScenario() {
        LinkRoomScenario current = this.scenario;

        Assertions.assertNotNull(current);

        return current;
    }
}
