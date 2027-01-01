package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * How script natives that draw or lay out things (frames, effects, doodads, the terrain fog) reach the render side.
 * A native that changes something and returns nothing is a {@link #send command}: with a simulation thread it goes into
 * the frame being built as an event and the render thread runs it when the frame is played; without one it runs at
 * once. A native whose result depends on the render side (a created frame, a read value) is a {@link #call}: the
 * render thread first runs the commands still waiting, so the script sees its own changes, then does the work.
 * <p>
 * Simulation thread: {@link #send}, {@link #call}. Render thread: the queued commands. A command captures only values
 * and render objects it finds by key.
 * <p>
 * A command must not throw for any value a script can give: the script's arguments are read and checked where the
 * native is called, and what the command does with them on the render side takes every case. Without the thread a
 * failing command would end the script's trigger, with it the render thread, so the two would play differently.
 * <p>
 * A command that changes frames (their visibility, parent, children, names) is sent with {@link #sendFrame} or
 * {@link #sendFrameKeepingNames} or {@link #sendVisibility}: while one waits, a copy of the frames kept on the simulation side is not read (see
 * {@link #hasPending}); one that changes what frames show by {@link #sendValues}, for the copy of that. The other commands ({@link #send}) leave the frames as they are.
 */
public final class RenderCommands {
	private final class Command implements Runnable {
		private final Runnable action;
		private final AtomicInteger counter;
		private final boolean names;
		private boolean done;

		Command(final Runnable action, final AtomicInteger counter, final boolean names) {
			this.action = action;
			this.counter = counter;
			this.names = names;
		}

		@Override
		public void run() {
			RenderCommands.this.waiting.remove(this);
			if (!this.done) {
				this.done = true;
				try {
					this.action.run();
				}
				finally {
					// after the action, so a copy it made stale is already marked when the count shows it done
					if (this.counter != null) {
						this.counter.decrementAndGet();
					}
					if (this.names) {
						RenderCommands.this.pendingNames.decrementAndGet();
					}
				}
			}
		}
	}

	private final LocalUiLink link;
	private final ConcurrentLinkedQueue<Command> waiting = new ConcurrentLinkedQueue<>();
	private final AtomicInteger pending = new AtomicInteger();
	private final AtomicInteger pendingNames = new AtomicInteger();
	private final AtomicInteger pendingVisibility = new AtomicInteger();
	private final AtomicInteger pendingValues = new AtomicInteger();

	public RenderCommands(final LocalUiLink link) {
		this.link = link;
	}

	public boolean isQueued() {
		return this.link.isQueued();
	}

	/**
	 * A change for the render side that nothing reads back at once, and that leaves the visibility, parent, children and
	 * names of frames as they are.
	 */
	public void send(final Runnable command) {
		send(command, null, false);
	}

	/** A change that may alter the visibility, parent, children or names of frames. */
	public void sendFrame(final Runnable command) {
		send(command, this.pending, true);
	}

	/**
	 * As {@link #sendFrame}, for a change that neither makes, destroys nor names a frame, nor moves one to or from the
	 * top of the interface, where a frame gains or loses its name.
	 */
	public void sendFrameKeepingNames(final Runnable command) {
		send(command, this.pending, false);
	}

	/** A change that can alter the visibility of frames and nothing else a copy of the frames keeps. */
	public void sendVisibility(final Runnable command) {
		send(command, this.pendingVisibility, false);
	}

	/** A change of the text, the value or the opacity of frames that leaves what the other copies keep as it is. */
	public void sendValues(final Runnable command) {
		send(command, this.pendingValues, false);
	}

	private void send(final Runnable command, final AtomicInteger counter, final boolean names) {
		if (!this.link.isQueued()) {
			command.run();
			return;
		}
		final Command queued = new Command(command, counter, names);
		if (counter != null) {
			counter.incrementAndGet();
		}
		if (names) {
			this.pendingNames.incrementAndGet();
		}
		this.waiting.add(queued);
		this.link.send(RenderEvent.FRAME_COMMAND, queued);
	}

	/**
	 * Whether a command that may change what a script reads of the frames is waiting for the render thread; a copy
	 * of the frames kept on the simulation side answers only while none is.
	 */
	public boolean hasPending() {
		return (this.pending.get() > 0) || (this.pendingVisibility.get() > 0);
	}

	/**
	 * As {@link #hasPending}, for what a copy keeps of the children, parent and names of frames, which a command that
	 * only shows or hides frames leaves as it is.
	 */
	public boolean hasPendingStructure() {
		return this.pending.get() > 0;
	}

	/** As {@link #hasPending}, for which frame a name finds. */
	public boolean hasPendingNames() {
		return this.pendingNames.get() > 0;
	}

	/** As {@link #hasPending}, for what a copy keeps of the text, the value, the opacity and the enabling of frames. */
	public boolean hasPendingValues() {
		return (this.pending.get() > 0) || (this.pendingValues.get() > 0);
	}

	/** Work whose result the script needs now; the commands sent before it have been run first. */
	public <T> T call(final String why, final Supplier<T> work) {
		if (!this.link.isQueued()) {
			return work.get();
		}
		return this.link.onRender(why, () -> {
			runWaiting();
			return work.get();
		});
	}

	/** Render thread, while the simulation waits: runs the commands sent so far ahead of the frames they came with. */
	public void runWaiting() {
		Command command;
		while ((command = this.waiting.peek()) != null) {
			command.run();
		}
	}
}
