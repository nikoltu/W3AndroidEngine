package com.etheller.warsmash.parsers.jass;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;

/**
 * The filter and the action of one enumeration of items, destructables or players. The things come one after the other,
 * so they share what the script can read of the event, in the way of {@link UnitFilter}, and the thread.
 */
final class EnumAction {
	private final TriggerBooleanExpression filter;
	private final CodeJassValue action;
	private final GlobalScope globalScope;
	private final TriggerExecutionScope triggerScope;
	private CommonTriggerExecutionScope filterScope;
	private CommonTriggerExecutionScope enumScope;

	/**
	 * @param filter null to accept everything
	 * @param action null when only the filter runs, which is what many maps use the call for
	 */
	EnumAction(final TriggerBooleanExpression filter, final CodeJassValue action, final GlobalScope globalScope,
			final TriggerExecutionScope triggerScope) {
		this.filter = filter;
		this.action = action;
		this.globalScope = globalScope;
		this.triggerScope = triggerScope;
	}

	void run(final CItem item) {
		if (this.filter != null) {
			this.filterScope = CommonTriggerExecutionScope.nextFilterScope(this.filterScope, this.triggerScope, item);
			if (!this.filter.evaluate(this.globalScope, this.filterScope)) {
				return;
			}
		}
		if (this.action != null) {
			this.enumScope = CommonTriggerExecutionScope.nextEnumScope(this.enumScope, this.triggerScope, item);
			runAction();
		}
	}

	void run(final CDestructable destructable) {
		if (this.filter != null) {
			this.filterScope = CommonTriggerExecutionScope.nextFilterScope(this.filterScope, this.triggerScope,
					destructable);
			if (!this.filter.evaluate(this.globalScope, this.filterScope)) {
				return;
			}
		}
		if (this.action != null) {
			this.enumScope = CommonTriggerExecutionScope.nextEnumScope(this.enumScope, this.triggerScope, destructable);
			runAction();
		}
	}

	void run(final CPlayerJass player) {
		this.enumScope = CommonTriggerExecutionScope.nextEnumScope(this.enumScope, this.triggerScope, player);
		runAction();
	}

	private void runAction() {
		final JassThread thread = this.globalScope.getCapturingThreads().take(this.globalScope, this.action, this.enumScope);
		this.globalScope.runThreadUntilCompletion(thread);
		this.globalScope.getCapturingThreads().give(thread);
	}
}
