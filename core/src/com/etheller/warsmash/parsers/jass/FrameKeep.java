package com.etheller.warsmash.parsers.jass;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.FramePointAssignment;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;

/**
 * What the frame natives keep for each frame a script reaches: its number, the triggers listening to it and the
 * values a script set on it. A frame's numbers are never given again, so a place in the list stays after the frame
 * is forgotten.
 */
final class FrameKeep {
	private final FramePoint[] framePoints = FramePoint.values();
	// The numbers are given where the script makes a frame known and looked up where an event of the interface or a
	// command reaches the simulation, so both threads use them.
	final List<UIFrame> frames = new ArrayList<>();
	final Map<UIFrame, Integer> frameIds = new IdentityHashMap<>();
	final Set<UIFrame> scriptFrames = java.util.Collections.synchronizedSet(new LinkedHashSet<>());
	final Map<Integer, List<FrameNatives.Registration>> registrations = new ConcurrentHashMap<>();
	final Map<UIFrame, UIFrame> tooltips = new IdentityHashMap<>();
	final Map<UIFrame, Integer> textSizeLimits = new IdentityHashMap<>();
	/** Minimum, maximum and step a script gave a slider or a status bar; the frames count in whole steps. */
	final Map<UIFrame, float[]> ranges = new IdentityHashMap<>();
	/** The value a script gave a slider or a status bar, and where that put the frame; no longer true once it moved. */
	final Map<UIFrame, float[]> values = new IdentityHashMap<>();
	/** Frames a script disabled that have no disabled state of their own. */
	final Set<UIFrame> disabled = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
	final Set<UIFrame> layoutDirty = new LinkedHashSet<>();
	/** By a frame, the ones a script placed by it; some may have been placed elsewhere since. */
	final Map<UIFrame, Set<AbstractRenderableFrame>> followers = new IdentityHashMap<>();
	/** The other way round, so that taking a frame away does not ask every other one. */
	private final Map<UIFrame, List<UIFrame>> leadersOf = new IdentityHashMap<>();
	/** The frames others are placed by, under themselves and under each frame they are in; null until looked for again. */
	Map<UIFrame, List<UIFrame>> leadersIn;
	/**
	 * What was last laid out at once: the frames a script placed, the ones they were placed by, and after them in turn
	 * every frame that had to be laid out. Windows that move every picture need the same again each time.
	 */
	private final List<UIFrame> planFor = new ArrayList<>();
	private final List<UIFrame> planLeaders = new ArrayList<>();
	private List<UIFrame> plan;
	final List<UIFrame> hiddenByScript = new ArrayList<>();
	/** The game's frames a script showed one by one after it had hidden them all. */
	final Set<UIFrame> shownAgain = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
	/** The frames with a tooltip in the order they were given one, to look through without an iterator. */
	final List<UIFrame> tooltipOwners = new ArrayList<>();
	/** The frame whose tooltip the pointer brought up. */
	UIFrame hoveredOwner;
	/** The tooltip the pointer brought up. */
	UIFrame hoveredTooltip;
	final FrameJournal journal = new FrameJournal();
	/** Frames that were destroyed, for as long as a script holds them: such a variable is not a null one. */
	private final Set<UIFrame> gone = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

	/** Frame by frame in the order of their numbers, those of one frame in the order they were made. */
	List<Object> allRegistrations() {
		final List<Object> all = new ArrayList<>();
		for (final List<FrameNatives.Registration> list : new TreeMap<>(this.registrations).values()) {
			all.addAll(list);
		}
		return all;
	}

	int idOf(final UIFrame frame) {
		synchronized (this.frames) {
			Integer id = this.frameIds.get(frame);
			if (id == null) {
				this.frames.add(frame);
				id = this.frames.size();
				this.frameIds.put(frame, id);
			}
			return id;
		}
	}

	Integer knownId(final UIFrame frame) {
		synchronized (this.frames) {
			return this.frameIds.get(frame);
		}
	}

	/** The frame of the number, or null when the number was never given or the frame was forgotten. */
	UIFrame frameOf(final int frameId) {
		synchronized (this.frames) {
			return (frameId < 1) || (frameId > this.frames.size()) ? null : this.frames.get(frameId - 1);
		}
	}

	int idCount() {
		synchronized (this.frames) {
			return this.frames.size();
		}
	}

	/** Gives the frames of a loaded game the numbers they had; null for a number that is no frame's any more. */
	void restoreIds(final UIFrame[] numbered) {
		synchronized (this.frames) {
			this.frames.clear();
			this.frameIds.clear();
			for (final UIFrame frame : numbered) {
				this.frames.add(frame);
				if (frame != null) {
					this.frameIds.put(frame, this.frames.size());
				}
			}
		}
	}

	void addGone(final UIFrame frame) {
		synchronized (this.frames) {
			this.gone.add(frame);
		}
	}

	boolean isGone(final UIFrame frame) {
		synchronized (this.frames) {
			return !this.gone.isEmpty() && this.gone.contains(frame);
		}
	}

	/** The frame and every frame under it, the frames a button keeps for its script too. */
	static void collect(final UIFrame frame, final Set<UIFrame> into) {
		if ((frame == null) || !into.add(frame)) {
			return;
		}
		if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : new ArrayList<>(((AbstractUIFrame) frame).getChildFrames())) {
				collect(child, into);
			}
			return;
		}
		for (final UIFrame child : new ArrayList<>(FrameNatives.scriptChildren(frame))) {
			collect(child, into);
		}
	}

	/** The pointer is over the frame, whose tooltip shows, or over none with a tooltip. */
	void hover(final UIFrame owner) {
		final UIFrame tooltip = owner == null ? null : this.tooltips.get(owner);
		this.hoveredOwner = tooltip == null ? null : owner;
		if (tooltip == this.hoveredTooltip) {
			return;
		}
		if (this.hoveredTooltip != null) {
			this.hoveredTooltip.setVisible(false);
		}
		this.hoveredTooltip = tooltip;
		if (tooltip != null) {
			tooltip.setVisible(true);
		}
	}

	void setTooltip(final UIFrame frame, final UIFrame tooltip) {
		if (tooltip == null) {
			this.tooltips.remove(frame);
			this.tooltipOwners.remove(frame);
		}
		else if (this.tooltips.put(frame, tooltip) == null) {
			this.tooltipOwners.add(frame);
		}
		if (frame == this.hoveredOwner) {
			hover(frame);
		}
	}

	/** The parents of frames or what follows what are others now. */
	void dropPlan() {
		this.plan = null;
		this.planFor.clear();
		this.planLeaders.clear();
	}

	void keepPlan(final List<UIFrame> placed, final List<UIFrame> ordered) {
		dropPlan();
		this.planFor.addAll(placed);
		for (final UIFrame frame : placed) {
			for (int i = 0; i < this.framePoints.length; i++) {
				this.planLeaders.add(leaderAt(frame, i));
			}
		}
		this.plan = ordered;
	}

	/** The frames to lay out for those in {@link #layoutDirty}, if only their places have changed; else null. */
	List<UIFrame> keptPlan() {
		if ((this.plan == null) || (this.planFor.size() != this.layoutDirty.size())) {
			return null;
		}
		int at = 0;
		for (final UIFrame frame : this.layoutDirty) {
			if (this.planFor.get(at) != frame) {
				return null;
			}
			for (int i = 0; i < this.framePoints.length; i++) {
				if (this.planLeaders.get((at * this.framePoints.length) + i) != leaderAt(frame, i)) {
					return null;
				}
			}
			at++;
		}
		return this.plan;
	}

	private UIFrame leaderAt(final UIFrame frame, final int point) {
		final FramePointAssignment assignment = frame instanceof AbstractRenderableFrame
				? ((AbstractRenderableFrame) frame).getFramePointAssignment(this.framePoints[point]) : null;
		return assignment instanceof SetPoint ? ((SetPoint) assignment).getOther() : null;
	}

	/** The first is laid out again whenever the other one is. */
	void follow(final AbstractRenderableFrame frame, final UIFrame leader) {
		Set<AbstractRenderableFrame> placed = this.followers.get(leader);
		if (placed == null) {
			if (isGone(leader)) {
				// it is laid out no more
				return;
			}
			placed = new LinkedHashSet<>();
			this.followers.put(leader, placed);
			this.leadersIn = null;
		}
		if (placed.add(frame)) {
			dropPlan();
			this.leadersOf.computeIfAbsent(frame, key -> new ArrayList<>(2)).add(leader);
		}
	}

	/** The frame has been placed by another one since; it is out of the set of the leader's followers already. */
	void followsNoMore(final AbstractRenderableFrame frame, final UIFrame leader) {
		final List<UIFrame> leaders = this.leadersOf.get(frame);
		if ((leaders != null) && leaders.remove(leader) && leaders.isEmpty()) {
			this.leadersOf.remove(frame);
		}
	}

	private void unfollow(final UIFrame gone) {
		final Set<AbstractRenderableFrame> placed = this.followers.remove(gone);
		if (placed != null) {
			this.leadersIn = null;
			for (final AbstractRenderableFrame frame : placed) {
				followsNoMore(frame, gone);
			}
		}
		final List<UIFrame> leaders = this.leadersOf.remove(gone);
		if (leaders != null) {
			for (final UIFrame leader : leaders) {
				this.followers.get(leader).remove(gone);
			}
		}
	}

	/** Takes the frames out of everything kept; a frame not kept is passed over, so it may be done again. */
	void forget(final Collection<UIFrame> gone) {
		final Set<UIFrame> set = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
		set.addAll(gone);
		synchronized (this.frames) {
			for (final UIFrame frame : set) {
				final Integer id = this.frameIds.remove(frame);
				if (id != null) {
					this.frames.set(id - 1, null);
					this.registrations.remove(id);
				}
				this.gone.add(frame);
			}
		}
		dropPlan();
		this.scriptFrames.removeAll(set);
		this.layoutDirty.removeAll(set);
		for (final UIFrame frame : set) {
			unfollow(frame);
		}
		this.hiddenByScript.removeAll(set);
		this.shownAgain.removeAll(set);
		for (final UIFrame frame : set) {
			this.textSizeLimits.remove(frame);
			this.ranges.remove(frame);
			this.values.remove(frame);
			this.disabled.remove(frame);
			this.tooltips.remove(frame);
		}
		this.tooltips.values().removeAll(set);
		this.tooltipOwners.removeIf(owner -> !this.tooltips.containsKey(owner));
		if (set.contains(this.hoveredTooltip) || set.contains(this.hoveredOwner)) {
			hover(null);
		}
		this.journal.forget(set);
	}
}
