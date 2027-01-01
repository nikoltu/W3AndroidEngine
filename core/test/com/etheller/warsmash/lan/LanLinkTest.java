package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.transport.LanConnection;
import net.warsmash.lan.transport.LanLoop;

/** One link of two devices on a {@link TestNetwork}. */
class LanLinkTest {
	private final TestNetwork net = new TestNetwork(1);
	private final TestNetwork.Machine here = this.net.machine();
	private final TestNetwork.Machine there = this.net.machine();
	private final List<Integer> heard = new ArrayList<Integer>();
	private LanLoop loop;
	private LanLoop other;
	private LanConnection link;
	private LanConnection otherEnd;
	private boolean closed;

	@BeforeEach
	void connect() throws IOException {
		this.loop = new LanLoop("here", new LanTimings(), this.here.provider, this.net::now);
		this.other = new LanLoop("there", new LanTimings(), this.there.provider, this.net::now);
		final LanLoop.ServerHandle server = this.other.listen(6112, 1, c -> {
			this.otherEnd = c;
			c.setListener(new LanConnection.Listener() {
				@Override
				public void onMessage(final LanConnection connection, final LanMessage m) {
					LanLinkTest.this.heard.add(((LanMessages.TurnDone) m).turn);
				}

				@Override
				public void onClosed(final LanConnection connection, final String reason) {
				}
			});
		});
		this.loop.connect(new InetSocketAddress(this.there.address, server.port()), 1000, new LanLoop.ConnectCallback() {
			@Override
			public void onConnected(final LanConnection c) {
				LanLinkTest.this.link = c;
				c.setListener(new LanConnection.Listener() {
					@Override
					public void onMessage(final LanConnection connection, final LanMessage m) {
					}

					@Override
					public void onClosed(final LanConnection connection, final String reason) {
						LanLinkTest.this.closed = true;
					}
				});
			}

			@Override
			public void onFailed(final IOException error) {
				throw new AssertionError(error);
			}
		});
		run(200);
	}

	private void run(final int ms) throws IOException {
		for (int i = 0; i < ms; i++) {
			this.net.tick();
			this.loop.turnOnce();
			this.other.turnOnce();
		}
	}

	@Test
	void whatOneRoundOfTheLoopSendsGoesInOnePacket() throws IOException {
		final long before = this.here.packetsOut;
		this.loop.execute(() -> {
			for (int n = 0; n < 5; n++) {
				this.link.send(new LanMessages.TurnDone(n));
			}
		});
		run(5);
		assertEquals(Arrays.asList(0, 1, 2, 3, 4), this.heard);
		assertEquals(1, this.here.packetsOut - before);
	}

	@Test
	void aFrameThePeerHasFromElsewhereIsNotSent() throws IOException {
		for (int n = 1; n <= 3; n++) {
			this.link.sendLater(n, LanConnection.encode(new LanMessages.TurnDone(n)), 100);
		}
		run(50);
		this.link.has(2);
		run(40);
		assertEquals(Arrays.asList(), this.heard);
		run(20);
		assertEquals(Arrays.asList(3), this.heard);
	}

	@Test
	void aFrameHeldBackKeepsItsPlaceAmongTheOthers() throws IOException {
		this.link.sendLater(1, LanConnection.encode(new LanMessages.TurnDone(1)), 1000);
		this.link.send(new LanMessages.TurnDone(2));
		run(5);
		assertEquals(Arrays.asList(1, 2), this.heard);
	}

	@Test
	void aLinkWhosePeerIsHeardElsewhereOutlivesALongerSilence() throws IOException {
		this.there.stop(10_000);
		this.link.send(new LanMessages.TurnDone(1));
		for (int i = 0; i < 180; i++) {
			this.link.heardBeside();
			this.otherEnd.heardBeside();
			run(100);
		}
		assertFalse(this.closed);
		assertEquals(Arrays.asList(1), this.heard);
	}

	@Test
	void aLinkWhosePeerIsHeardNowhereEnds() throws IOException {
		this.there.stop(10_000);
		run(7000);
		assertTrue(this.closed);
	}
}
