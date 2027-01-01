package net.warsmash.lan;

import static net.warsmash.lan.LanTestSupport.waitFor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.util.Collections;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import net.warsmash.lan.LanTestSupport.Node;
import net.warsmash.lan.LanTestSupport.Recorder;
import net.warsmash.lan.transport.LanDatagrams;
import net.warsmash.lan.transport.LanFaultInjector;
import net.warsmash.lan.transport.LanLoop;

/** The datagrams beside the links over the sockets of this machine: its loopback address is played on without them. */
class LanDatagramGameTest {
	private final LanTestSupport env = new LanTestSupport();

	@AfterEach
	void tearDown() throws Exception {
		this.env.close();
		waitFor("network threads to end", 3000, () -> LanTestSupport.liveLanThreads().isEmpty());
	}

	private static InetAddress ownAddress() throws Exception {
		for (final NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
			for (final InetAddress a : Collections.list(ni.getInetAddresses())) {
				if (ni.isUp() && !a.isLoopbackAddress() && (a instanceof Inet4Address)) {
					return a;
				}
			}
		}
		return null;
	}

	@Test
	void anOrderDoesNotWaitForASlowLink() throws Exception {
		final InetAddress own = ownAddress();
		Assumptions.assumeTrue(own != null);
		this.env.startHost();
		final Node a = this.env.joinAt(LanTestSupport.clientConfig("A"), new Recorder(),
				new InetSocketAddress(own, this.env.port));
		waitFor("A", () -> a.rec.welcome != null);
		final Node b = this.env.joinAt(LanTestSupport.clientConfig("B"), new Recorder(),
				new InetSocketAddress(own, this.env.port));
		waitFor("B", () -> b.rec.welcome != null);
		this.env.startGame(a, b);
		waitFor("turns", () -> b.rec.turns.size() > 20);
		final LanFaultInjector f = new LanFaultInjector(5);
		final int linkMs = 20000;
		f.setDelay(linkMs, 0);
		b.loop.setFaultInjector(f);
		final long from = System.nanoTime();
		for (int i = 1; i <= 5; i++) {
			b.client.sendCommand(LanTestSupport.command(1, i));
			a.client.sendCommand(LanTestSupport.command(0, i));
		}
		for (final Node n : new Node[] { a, b }) {
			waitFor("the orders", () -> n.rec.turns.stream().mapToInt(t -> t.cmds.size()).sum() == 10);
		}
		assertTrue(((System.nanoTime() - from) / 1000000) < linkMs, "they came over the slow link");
		LanTestSupport.assertConsistent(5, a, b);
	}

	@Test
	void whereNobodyListensASocketGoesOn() throws Exception {
		final LanLoop loop = this.env.newLoop("datagrams");
		final int port = 23571;
		final InetSocketAddress there = new InetSocketAddress(InetAddress.getLoopbackAddress(), port);
		final int[] heard = new int[2];
		final LanDatagrams asking = loop.call(() -> LanDatagrams.connect(loop, there, (data, length, from) -> heard[0] = data[0]));
		loop.execute(() -> asking.send(new byte[] { 1 }, null));
		Thread.sleep(50);
		final LanDatagrams[] host = new LanDatagrams[1];
		host[0] = loop.call(() -> LanDatagrams.listen(loop, port, (data, length, from) -> {
			heard[1] = data[0];
			host[0].send(new byte[] { 7 }, from);
		}));
		waitFor("an answer", () -> {
			loop.execute(() -> asking.send(new byte[] { 2 }, null));
			return heard[0] == 7;
		});
		assertEquals(2, heard[1]);
		loop.execute(asking::close);
		loop.execute(host[0]::close);
	}
}
