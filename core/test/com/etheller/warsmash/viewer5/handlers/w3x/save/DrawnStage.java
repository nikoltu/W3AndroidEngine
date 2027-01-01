package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/** A {@link SpellStage} that notes the art and the sounds of the abilities in the order they come. */
class DrawnStage extends SpellStage {
	/** "TARGET of Ax01 on 268" with the handle of the unit, or "EFFECT of Xx01 at 1200 1000". */
	final List<String> drawn = new ArrayList<>();
	/** "loop of Xx01 on 268" or "sound of Xx01 on 268". */
	final List<String> sounds = new ArrayList<>();

	DrawnStage(final String... ids) {
		super(ids);
	}

	@Override
	void shown(final String method, final Object[] args) {
		if ((args == null) || (args.length < 2)) {
			return;
		}
		if (method.equals("loopAbilitySoundEffect") || method.equals("spawnAbilitySoundEffect")) {
			if (args[0] instanceof CUnit) {
				this.sounds.add((method.startsWith("loop") ? "loop of " : "sound of ") + args[1] + " on "
						+ ((CUnit) args[0]).getHandleId());
			}
			return;
		}
		CEffectType kind = null;
		War3ID alias = null;
		for (final Object arg : args) {
			if (arg instanceof CEffectType) {
				kind = (CEffectType) arg;
			}
			else if (arg instanceof War3ID) {
				alias = (War3ID) arg;
			}
		}
		if (kind != null) {
			this.drawn.add(kind + " of " + alias + (args[0] instanceof CUnit ? " on " + ((CUnit) args[0]).getHandleId()
					: " at " + Math.round((Float) args[0]) + " " + Math.round((Float) args[1])));
		}
	}
}
