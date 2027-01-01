package net.warsmash.lan.client;

import java.io.IOException;
import java.net.InetSocketAddress;

import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.TurnDatagram;
import net.warsmash.lan.transport.LanDatagrams;
import net.warsmash.lan.transport.LanLog;
import net.warsmash.lan.transport.LanLoop;

/**
 * A player's end of the {@link TurnDatagram}s beside one link to the host. It asks the host for them until the host
 * answers, which one that does not know them never does. Loop thread only.
 */
final class TurnLane {
	interface Owner {
		/** The orders given over this link that no turn has carried yet, oldest first. */
		Iterable<LanMessages.Cmd> orders();

		int have();

		int done();

		/** The host was heard, with turns that may be known or lie behind a gap. */
		void heard(Iterable<TurnData> turns);

		/** Called again and again while nothing is heard: what went only this way has to go over the link. */
		void silent();
	}

	private static final int TICK_MS = 50;
	/** The longest time between two datagrams: the host learns from them what is missing. */
	private static final int LEAST_OFTEN_MS = 100;
	private static final int ASK_MS = 500;
	private static final int ASK_FOR_MS = 10000;
	/** A host that has not answered so many may know only datagrams without a checksum. */
	private static final int ASK_SEALED = 3;
	private static final int SILENT_MS = 400;

	private final LanLoop loop;
	private final Owner owner;
	private final byte[] key;
	private final int participant;
	private final int run;
	private final LanDatagrams socket;
	private final long openedAt;
	private int number;
	private int heardNumber;
	private boolean sealed = true;
	private long heardAt;
	private long sentAt;
	private int takenSeq;
	private LanLoop.Timer timer;
	private boolean closed;

	TurnLane(final LanLoop loop, final InetSocketAddress host, final int participant, final byte[] token, final int run,
			final Owner owner) throws IOException {
		this.loop = loop;
		this.owner = owner;
		this.participant = participant;
		this.key = TurnDatagram.key(token);
		this.run = run;
		this.openedAt = loop.now();
		this.socket = LanDatagrams.connect(loop, host, new LanDatagrams.Listener() {
			@Override
			public void onDatagram(final byte[] data, final int length, final InetSocketAddress from) {
				received(data, length);
			}
		});
		send();
		watch();
	}

	/** Whether the host's datagrams come, so that nothing need go over the link. */
	boolean open() {
		return !this.closed && this.heardNumber > 0 && this.loop.now() - this.heardAt < SILENT_MS;
	}

	void close() {
		this.closed = true;
		if (this.timer != null) {
			this.timer.cancel();
		}
		this.socket.close();
	}

	/** Returns whether all orders that wait went with it. */
	boolean send() {
		final TurnDatagram.Up u = new TurnDatagram.Up();
		u.participant = this.participant;
		u.run = this.run;
		u.number = ++this.number;
		u.heard = this.heardNumber;
		u.have = this.owner.have();
		u.done = Math.min(u.have, this.owner.done());
		u.sealed = this.heardNumber == 0 ? this.number <= ASK_SEALED || (this.number & 1) != 0 : this.sealed;
		this.sentAt = this.loop.now();
		final java.util.List<LanMessages.Cmd> waiting = waiting();
		this.socket.send(TurnDatagram.up(u, this.key, waiting), null);
		return open() && TurnDatagram.fitting(waiting) == waiting.size();
	}

	private java.util.List<LanMessages.Cmd> waiting() {
		final java.util.List<LanMessages.Cmd> waiting = new java.util.ArrayList<LanMessages.Cmd>();
		if (open()) {
			for (final LanMessages.Cmd c : this.owner.orders()) {
				if (c.seq > this.takenSeq) {
					waiting.add(c);
				}
			}
		}
		return waiting;
	}

	private void watch() {
		this.timer = this.loop.schedule(TICK_MS, new Runnable() {
			@Override
			public void run() {
				tick();
			}
		});
	}

	private void tick() {
		final long now = this.loop.now();
		if (this.heardNumber == 0 && now - this.openedAt > ASK_FOR_MS) {
			LanLog.info("no datagrams from the host, the link carries the game");
			close();
			return;
		}
		if (!open()) {
			this.owner.silent();
		}
		final long since = now - this.sentAt;
		if (since >= (this.heardNumber == 0 ? ASK_MS : LEAST_OFTEN_MS) || (since >= TICK_MS && !waiting().isEmpty())) {
			send();
		}
		watch();
	}

	private void received(final byte[] data, final int length) {
		final TurnDatagram.Down d = TurnDatagram.readDown(data, length, this.key);
		if (d == null || this.closed || (this.heardNumber > 0 && this.sealed && !d.sealed)) {
			return;
		}
		// From the first sealed one on the host sends no other.
		this.sealed = d.sealed;
		if (d.number > this.heardNumber) {
			this.heardNumber = d.number;
			this.takenSeq = Math.max(this.takenSeq, d.lastSeq);
		}
		this.heardAt = this.loop.now();
		this.owner.heard(d.turns);
	}
}
