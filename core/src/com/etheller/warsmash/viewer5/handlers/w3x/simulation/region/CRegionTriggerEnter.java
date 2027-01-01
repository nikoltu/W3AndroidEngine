package com.etheller.warsmash.viewer5.handlers.w3x.simulation.region;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

public class CRegionTriggerEnter {
	private final GlobalScope globalScope;
	private final Trigger trigger;
	private final TriggerBooleanExpression filter;

	public CRegionTriggerEnter(final GlobalScope globalScope, final Trigger trigger,
			final TriggerBooleanExpression filter) {
		this.globalScope = globalScope;
		this.trigger = trigger;
		this.filter = filter;
	}

	/**
	 * @param previous what the trigger before this one was told of the same event, or null
	 * @return what this one was told
	 */
	public CommonTriggerExecutionScope fire(final CUnit unit, final CRegion region,
			final CommonTriggerExecutionScope previous) {
		if (!this.trigger.isEnabled()) {
			return previous;
		}
		CommonTriggerExecutionScope eventScope = CommonTriggerExecutionScope.forNextTrigger(previous, this.trigger);
		if (eventScope == null) {
			eventScope = CommonTriggerExecutionScope.unitEnterRegionScope(JassGameEventsWar3.EVENT_GAME_ENTER_REGION,
					this.trigger, TriggerExecutionScope.EMPTY, unit, region);
		}
		this.globalScope.queueTrigger(this.filter,
				this.filter == null ? null : CommonTriggerExecutionScope.filterScope(TriggerExecutionScope.EMPTY, unit),
				this.trigger, eventScope, eventScope);
		return eventScope;
	}

	public Trigger getTrigger() {
		return this.trigger;
	}
}
