package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A small game in which units are given the states that spells put on them, and what tells such a unit from another. */
abstract class StatesWorld extends LifeWorld {
	static final String ALL = "targs1=ground,air,structure,ward,enemy,friend,self,neutral,organic,mechanical,hero,nonhero,alive,vuln,player\n";

	enum State {
		STUNNED("AHtb", 1, "DataA1=5"), ASLEEP("AUsl", 1, "DataA1=0.1"), HEXED("AOhx", 1, "DataA1=0\nDataB1=x0s1\nDataC1=x0s1\nDataD1=x0s1\nDataE1=x0s1"),
		SHEEP("Aply", 1, "DataA1=0\nDataB1=x0s1\nDataC1=x0s1\nDataD1=x0s1\nDataE1=x0s1"), ENSNARED("Aens", 1, "DataA1=0.1\nDataB1=50"),
		WEBBED("Aweb", 1, "DataA1=0.1\nDataB1=50"), CYCLONED("Acyc", 1, "DataA1=1"), BANISHED("AHbn", 1, "DataA1=0.5\nDataB1=0.5"),
		SILENCED("ANsi", 1, "DataA1=15\nDataB1=0\nDataC1=-0.3\nDataD1=-0.3"), COLD("AUfn", 1, "DataA1=5\nDataB1=5"),
		SLOWED("Aslo", 1, "DataA1=0.5\nDataB1=0.25\nDataC1=0"), INVISIBLE("Aivs", 0, "DataA1=0"), IMMUNE("Aams", 0, "DataA1=0\nDataB1=0\nDataC1=0"),
		INVULNERABLE("AHds", -1, "DataA1=1"), BURROWED("Abur", -1, "DataB1=0"), CHANGED("AEme", -1, "DataB1=0\nDataC1=0\nDataD1=0\nDataE1=100"),
		PAUSED, LOADED,
		/** What does not end: the neighbour has it as well. */
		ILLUSION, SUMMONED, CHARMED, REBORN;

		final String code;
		/** The player who casts it, or -1 for the unit itself. */
		final int by;
		final String data;

		State() {
			this(null, -2, null);
		}

		State(final String code, final int by, final String data) {
			this.code = code;
			this.by = by;
			this.data = data;
		}

		boolean isShared() {
			return compareTo(ILLUSION) >= 0;
		}

		/** Its duration is that of the change. */
		boolean isForm() {
			return (this == BURROWED) || (this == CHANGED);
		}
	}

	/** The states that the engine's files describe. */
	static final String[] DESCRIBED = { "AUsl", "AOhx", "Aply", "AHbn", "ANsi", "Aslo", "Aivs", "AHds", "Abur", "AEme", "AOre", "Amim",
			"Aprg" };

	/** Those that have cast; the computer would have them cast on. */
	final Map<Integer, String> casters = new TreeMap<>();
	/** The tags the models of the units would have. */
	final Map<Integer, EnumSet<SecondaryTag>> tags = new HashMap<>();

	static String caster(final State state) {
		return String.format("s1%02d", state.ordinal());
	}

	/** The types that put the states on others. */
	static String casterTypes() {
		final StringBuilder text = new StringBuilder();
		for (final State state : State.values()) {
			if (state.by >= 0) {
				text.append(BehaviorSpells.type(caster(state), "castpt=0", "castbsw=0", "propWin=180", "turnrate=3", "abilList="));
			}
		}
		return text.toString();
	}

	/** The data of an ability that gives the state for so long to a unit of the type. */
	static String row(final String alias, final State state, final float seconds, final String type, final String form) {
		final String tail = state.code.substring(1);
		return "[" + alias + "]\ncode=" + state.code + "\nlevels=1\nRng1=900\nArea1=100\nCost1=0\nCool1=" + (state.by >= 0 ? 60 : 0)
				+ "\nCast1=0\nMissilespeed=3000\nMissileHoming=1\nDur1=" + (state.isForm() ? 0.5f : seconds) + "\nHeroDur1="
				+ (state == State.BURROWED ? 0 : seconds) + "\nBuffID1=B" + tail + ",C" + tail + ",D" + tail + "\nEfctID1=X" + tail
				+ "\nUnitID1=" + form + "\n" + state.data + "\n" + (state.isForm() ? "DataA1=" + type + "\n" : "") + ALL;
	}

	CUnit unit(final int handle) {
		return this.world.game.getUnit(handle);
	}

	static CAbility ability(final CUnit unit, final String id) {
		return unit == null ? null : unit.getAbilityByRawcode(War3ID.fromString(id));
	}

	/** Remembers the tags the model of the unit would have. */
	void listen(final CUnit unit) {
		final EnumSet<SecondaryTag> tags = this.tags.computeIfAbsent(unit.getHandleId(), handle -> EnumSet.noneOf(SecondaryTag.class));
		unit.setUnitAnimationListener((CUnitAnimationListener) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CUnitAnimationListener.class }, (proxy, method, arguments) -> {
					switch (method.getName()) {
					case "addSecondaryTag":
						return tags.add((SecondaryTag) arguments[0]);
					case "removeSecondaryTag":
						return tags.remove(arguments[0]);
					case "getSecondaryTags":
						return tags;
					default:
						return null;
					}
				}));
	}

	/** A new model has the tags of its own type only. */
	@Override
	void modelChanged(final CUnit unit) {
		if (this.tags.containsKey(unit.getHandleId())) {
			this.tags.get(unit.getHandleId()).clear();
		}
	}

	void order(final CUnit unit, final String id, final int order, final CUnit target) {
		unit.order(this.world.game, new COrderTargetWidget(unit.getPlayerIndex(), ability(unit, id).getHandleId(), order,
				target.getHandleId(), false), false);
	}

	void order(final CUnit unit, final String id, final int order, final float x, final float y) {
		unit.order(this.world.game, new COrderTargetPoint(unit.getPlayerIndex(), ability(unit, id).getHandleId(), order,
				new AbilityPointTarget(x, y), false), false);
	}

	/** Puts a unit of the player in a state that is not shared with its neighbour. */
	void give(final State state, final String alias, final CUnit unit, final int owner, final CUnit ship, final float beside) {
		if ((unit == null) || unit.isDead()) {
			return;
		}
		if (state == State.PAUSED) {
			unit.pauseByScript(true, this.world.game);
		}
		else if (state == State.LOADED) {
			order(ship, "Aloa", OrderIds.load, unit);
		}
		else if (state.by == -1) {
			final CAbility own = ability(unit, alias);
			if (own != null) {
				cast(unit, own, unit);
			}
		}
		else {
			final CUnit caster = this.world.place(caster(state), state.by == 0 ? owner : 1 - owner, unit.getX() - 60, unit.getY() + beside);
			final CAbility ability = this.world.game.getAbilityData().createAbility(War3ID.fromString(alias),
					this.world.game.getHandleIdAllocator().createId());
			caster.add(this.world.game, ability);
			cast(caster, ability, unit);
			this.casters.put(caster.getHandleId(), ability.getAlias().toString());
		}
	}

	void takeFromCasters() {
		this.casters.forEach((handle, id) -> unit(handle).remove(this.world.game, ability(unit(handle), id)));
		this.casters.clear();
	}

	/** Ends a state that would last. */
	void end(final State state, final String alias, final CUnit unit, final CUnit ship, final String type, final float x,
			final float y) {
		if ((unit == null) || unit.isDead()) {
			return;
		}
		if ((state == State.PAUSED) && unit.isPausedByScript()) {
			unit.pauseByScript(false, this.world.game);
		}
		if ((state == State.LOADED) && unit.isLoaded()) {
			order(ship, "Adro", OrderIds.unloadall, x, y);
		}
		if ((state == State.BURROWED) && (ability(unit, alias) != null)
				&& unit.getTypeId().toString().substring(1).equals(type.substring(1)) && !unit.getTypeId().toString().equals(type)) {
			unit.order(this.world.game, new COrderNoTarget(unit.getPlayerIndex(), ability(unit, alias).getHandleId(),
					((AbilityBuilderActiveAbility) ability(unit, alias)).getOffOrderId(), false), false);
		}
	}

	/** What it is, and with the pictures on it unless the game was loaded: they are counted as they are made. */
	Map<String, String> look(final int handle, final boolean pictures) {
		final CUnit unit = unit(handle);
		if (unit == null) {
			return new TreeMap<>(Map.of("there", "gone"));
		}
		final Map<String, String> look = BehaviorSpells.state(unit);
		// A unit's numbers count all that was made before it, which two units that are compared do not share.
		look.keySet().removeIf(
				key -> key.matches("orders\\..*|handleId|scriptHandleId|creationOrder|slot|formChangingBack|typeId"));
		look.put("there", unit.isDead() ? "dead" : "alive");
		look.put("type", unit.getTypeId().toString());
		look.put("height", "" + unit.getFlyHeight());
		final float[] color = unit.getShownVertexColor();
		look.put("color", color == null ? "[1.0, 1.0, 1.0, 1.0]" : Arrays.toString(color));
		look.put("tags", this.tags.get(handle).toString());
		look.put("hidden", "" + unit.isHidden());
		if (pictures) {
			look.put("scale", "" + (Math.round(this.scales.getOrDefault(unit, 1f) * 100) / 100f));
			look.put("shown", "" + shownOn(unit));
		}
		return look;
	}
}
