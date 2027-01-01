package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.function.Consumer;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityView;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * What the cursor of a chosen command says about the unit under it. The render thread asks every frame and never waits:
 * the thread of the simulation looks between two steps, and until it has, the cursor is the plain one.
 */
final class TargetCursor {
	static final String PLAIN = "Target";
	static final String ON_TARGET = "TargetSelect";
	static final String INVALID = "InvalidTarget";

	private final CSimulation game;
	private final int localPlayer;
	private final Consumer<Runnable> simulationSide;
	private final StepGate gate = new StepGate();
	private CAbilityView ability;
	private int orderId;
	private CWidget target;
	private volatile Answer answer;

	private static final class Answer {
		private final CAbilityView ability;
		private final int orderId;
		private final CWidget target;
		private final String sequence;

		Answer(final CAbilityView ability, final int orderId, final CWidget target, final String sequence) {
			this.ability = ability;
			this.orderId = orderId;
			this.target = target;
			this.sequence = sequence;
		}
	}

	/** @param simulationSide runs the job between two steps, without the caller waiting for it */
	TargetCursor(final CSimulation game, final int localPlayer, final Consumer<Runnable> simulationSide) {
		this.game = game;
		this.localPlayer = localPlayer;
		this.simulationSide = simulationSide;
	}

	/** The animation of the cursor over the unit, item or destructable, null when it is over none. */
	String over(final CAbilityView command, final CUnit caster, final int order, final CWidget widget, final int tick,
			final long now) {
		if (widget == null) {
			return PLAIN;
		}
		if ((command != this.ability) || (order != this.orderId) || (widget != this.target)
				|| this.gate.isDue(tick, now)) {
			this.ability = command;
			this.orderId = order;
			this.target = widget;
			this.gate.passed(tick, now);
			this.simulationSide.accept(() -> this.answer = new Answer(command, order, widget,
					look(command, caster, order, widget)));
		}
		final Answer last = this.answer;
		return (last != null) && (last.ability == command) && (last.orderId == order) && (last.target == widget)
				? last.sequence
				: PLAIN;
	}

	private String look(final CAbilityView command, final CUnit caster, final int order, final CWidget widget) {
		final BooleanAbilityTargetCheckReceiver<CWidget> onWidget = new BooleanAbilityTargetCheckReceiver<>();
		command.checkCanTarget(this.game, caster, this.localPlayer, order, false, widget, onWidget);
		if (onWidget.isTargetable()) {
			return ON_TARGET;
		}
		// A command that takes the ground as well goes to the ground under the unit.
		final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> onPoint = new BooleanAbilityTargetCheckReceiver<>();
		command.checkCanTarget(this.game, caster, this.localPlayer, order, false,
				new AbilityPointTarget(widget.getX(), widget.getY()), onPoint);
		return onPoint.isTargetable() ? PLAIN : INVALID;
	}
}
