package net.warsmash.lan;

import static net.warsmash.lan.LanTestSupport.waitFor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.channels.SocketChannel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import net.warsmash.lan.LanTestSupport.Node;
import net.warsmash.lan.LanTestSupport.Recorder;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.transport.DefaultLanNetwork;

/** A player whose connection is lost and who is not back after three minutes has left the game. */
@Timeout(360)
class LanLongGoneTest {
	private final LanTestSupport env = new LanTestSupport();

	private static final class Guest extends Recorder {
		volatile LanHost promoted;

		@Override
		public void onPromoted(final LanHost host) {
			this.promoted = host;
		}
	}

	@AfterEach
	void tearDown() throws Exception {
		this.env.close();
		waitFor("network threads to end", 3000, () -> LanTestSupport.liveLanThreads().isEmpty());
	}

	private Node startHost() throws Exception {
		this.env.timings.absentAfterMs = 60000;
		this.env.timings.hostGoneMs = 300;
		this.env.timings.migrateWaitMs = 1500;
		this.env.startHost();
		return this.env.joinAndWait("Host");
	}

	private Node guest(final String name) throws Exception {
		final LanClient.Config c = LanTestSupport.clientConfig(name);
		c.hostTemplate = LanTestSupport.hostConfig();
		c.reconnectMs = 20000;
		final Node n = this.env.join(c, new Guest());
		waitFor("welcome of " + name, () -> n.rec.welcome != null);
		return n;
	}

	/** The turns that say the participant has left. */
	private static List<Integer> left(final Node n, final int participant) {
		final List<Integer> turns = new ArrayList<Integer>();
		for (final TurnData t : n.rec.turns) {
			for (final PresenceEntry e : t.presence) {
				if (e.participant == participant && e.state == LanProtocol.PRESENCE_LEFT) {
					turns.add(t.n);
				}
			}
		}
		return turns;
	}

	private static void assertLeftOnce(final int participant, final Node... nodes) {
		final List<Integer> first = left(nodes[0], participant);
		assertEquals(1, first.size());
		for (final Node n : nodes) {
			assertEquals(first, left(n, participant));
		}
	}

	private Node comesBack(final RejoinKey key) throws Exception {
		final LanClient.Config c = LanTestSupport.clientConfig("B");
		c.rejoinKey = key;
		return this.env.join(c);
	}

	@Test
	void whoIsGoneForThreeMinutesHasLeftOnEveryMachineInTheSameStep() throws Exception {
		final Node host = startHost();
		final Node a = guest("A");
		final Node b = guest("B");
		this.env.startGame(host, a, b);
		final int gone = b.client.participantId();
		final RejoinKey key = b.client.rejoinKey();
		b.loop.shutdown();
		LanTestSupport.sleep(170000);
		assertEquals(LanProtocol.PRESENCE_ABSENT, this.env.host.presenceOf(gone));
		LanTestSupport.sleep(20000);
		assertEquals(LanProtocol.PRESENCE_LEFT, this.env.host.presenceOf(gone));
		assertLeftOnce(gone, host, a);
		final Node late = comesBack(key);
		waitFor("the answer", () -> !late.rec.rejects.isEmpty());
		assertEquals(LanProtocol.REJECT_LEFT, late.rec.rejects.get(0).reason);
		LanTestSupport.sleep(200000);
		assertLeftOnce(gone, host, a);
	}

	@Test
	void whoIsBackBeforeThatPlaysOn() throws Exception {
		final Node host = startHost();
		final Node a = guest("A");
		final Node b = guest("B");
		this.env.startGame(host, a, b);
		final int gone = b.client.participantId();
		final RejoinKey key = b.client.rejoinKey();
		b.loop.shutdown();
		LanTestSupport.sleep(170000);
		final Node back = comesBack(key);
		waitFor("B plays", () -> back.rec.caughtUp > 0
				&& this.env.host.presenceOf(gone) == LanProtocol.PRESENCE_PLAYING);
		LanTestSupport.sleep(200000);
		assertEquals(LanProtocol.PRESENCE_PLAYING, this.env.host.presenceOf(gone));
		assertTrue(left(a, gone).isEmpty());
	}

	@Test
	void aPauseDoesNotStopTheWait() throws Exception {
		final Node host = startHost();
		final Node a = guest("A");
		final Node b = guest("B");
		this.env.startGame(host, a, b);
		final int gone = b.client.participantId();
		host.client.simPaused(true);
		a.client.simPaused(true);
		b.client.simPaused(true);
		LanTestSupport.sleep(2000);
		b.loop.shutdown();
		LanTestSupport.sleep(190000);
		assertEquals(0, a.rec.turns.get(a.rec.turns.size() - 1).steps);
		assertLeftOnce(gone, host, a);
	}

	/** The next host goes on with the wait, and the one before is waited for as long. */
	@Test
	void theWaitGoesOnWhenTheHostChanges() throws Exception {
		final Node host = startHost();
		final Node a = guest("A");
		final Node b = guest("B");
		final Node c = guest("C");
		this.env.startGame(host, a, b, c);
		final int gone = b.client.participantId();
		final int first = host.client.participantId();
		b.loop.shutdown();
		LanTestSupport.sleep(100000);
		host.loop.shutdown();
		this.env.hostLoop.shutdown();
		LanTestSupport.sleep(70000);
		assertTrue(left(a, gone).isEmpty());
		LanTestSupport.sleep(20000);
		assertLeftOnce(gone, a, c);
		assertTrue(left(a, first).isEmpty());
		LanTestSupport.sleep(100000);
		assertLeftOnce(first, a, c);
		assertLeftOnce(gone, a, c);
	}

	private static DefaultLanNetwork network(final boolean there, final InetSocketAddress... routers) {
		return new DefaultLanNetwork() {
			@Override
			public boolean isNetworkAvailable() {
				return there;
			}

			@Override
			public List<InetSocketAddress> routers() {
				return Arrays.asList(routers);
			}
		};
	}

	/** A player who reaches nobody: whether it is the one who is gone its own network tells. */
	@Test
	void whoReachesNobodyForThreeMinutesAndHasNoNetworkHasLeftItself() throws Exception {
		final Node host = startHost();
		final Node a = guest("A");
		this.env.startGame(host, a);
		a.loop.setNetwork(network(false));
		host.loop.shutdown();
		this.env.hostLoop.shutdown();
		waitFor("a game of its own", 200000, () -> ((Guest) a.rec).promoted != null);
		LanTestSupport.sleep(200000);
		assertTrue(left(a, host.client.participantId()).isEmpty());
		assertTrue(a.client.countsAsLeft());
		assertEquals(LanClient.COUNTED_AS_LEFT_REASON, a.client.disconnectReason());
	}

	@Test
	void whoReachesNobodyButTheRouterStaysAndTheOthersHaveLeft() throws Exception {
		final Node host = startHost();
		final Node a = guest("A");
		this.env.startGame(host, a);
		// nothing listens there: it refuses, which is an answer too
		this.env.hostLoop.setNetwork(network(true, new InetSocketAddress("127.0.0.2", 1)));
		a.loop.shutdown();
		LanTestSupport.sleep(190000);
		assertLeftOnce(a.client.participantId(), host);
		assertFalse(host.client.countsAsLeft());
		assertNull(host.client.disconnectReason());
	}

	@Test
	void aHostWhoseRouterIsSilentTooHasLeft() throws Exception {
		final Node host = startHost();
		final Node a = guest("A");
		this.env.startGame(host, a);
		// its queue is full, so that who connects gets no answer
		try (ServerSocket router = this.env.network().serverSocket(0, 1, InetAddress.getByName("127.0.0.2"));
				SocketChannel first = this.env.network().openSocketChannel();
				SocketChannel second = this.env.network().openSocketChannel()) {
			first.connect(router.getLocalSocketAddress());
			second.connect(router.getLocalSocketAddress());
			this.env.hostLoop.setNetwork(network(true, (InetSocketAddress) router.getLocalSocketAddress()));
			a.loop.shutdown();
			LanTestSupport.sleep(190000);
		}
		assertTrue(left(host, a.client.participantId()).isEmpty());
		assertTrue(host.client.countsAsLeft());
	}
}
