package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.ScriptFieldValues;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;

/**
 * Every column of an ability's row set by a script on the ability of one unit, for every ability the engine knows. The
 * unit must be as one is whose ability has the value in its data. A fixed part of the columns is played; the environment
 * variable BEHAVIOR_CASES=all plays them all.
 */
class EveryAbilityFieldTest {
	private static final int STEPS = 80;
	/**
	 * Where the values a script set are kept, which the ability with the data's value has not, and what depends on the
	 * other units or on how often something was done: numbers given in turn, a drawn name, the gold mine under another
	 * mine, places in lists of the game.
	 */
	private static final Set<String> LEFT_OUT = Set.of("scriptFields", "manaCostOverrides", "cooldownOverrides",
			"creationSerial", "handleId", "abilityChanges", "steppingAbilities", "steppingAbilitiesChange", "scriptValue", "abilityHandleId", "enumStamp", "nameIndex", "properName",
			"parentGoldMineAbility", "valuesSet", "auraValuesSet", "nextCheckTick", "queueIndex",
			"expireTime", "sequence", "queuedSequence", "queuedOrder",
			"startSequence", "place", "cellEntry");
	private static final Class<?>[] NOT_ENTERED = { CSimulation.class, CUnitType.class, CPlayer.class,
			CAbilityData.class, CAbilityType.class, GameObject.class, ObjectData.class, Class.class };

	/** The values that do not show on the unit at once or never, and why. */
	private static final Map<String, String> KNOWN = known();

	private static final Set<String> ALWAYS_PLAYED = Set.of("Cool1", "Area1", "DataA1", "BuffID1");

	private static final String[] NUMBERS = { "3", "0", "0.5" };

	private static Map<String, String> known() {
		final Map<String, String> known = new TreeMap<>();
		final String growing = "blight that has started to grow takes it with its next growth";
		known.put("Area1 Abli CAbilityBlight", growing);
		known.put("DataA1 Abli CAbilityBlight", growing);
		known.put("Dur1 Abli CAbilityBlight", growing);
		final String given = "a buff already given stays";
		known.put("BuffID1 AEim CAbilityImmolation", given);
		known.put("BuffID1 AUss CAbilityAbilityBuilderPassive", given);
		known.put("BuffID1 AUts CAbilityAbilityBuilderPassive", given);
		known.put("Cool1 Asph CAbilityAbilityBuilderNoIcon", "read when the next sphere is used");
		known.put("DataA1 AInv CAbilityInventory", "the number of slots is the unit's own");
		known.put("DataA1 Aatp CAbilityPrioritize", "whether it is on when the unit gets it");
		known.put("DataA1 Aegm CAbilityEntangledMine", "the payment on its way keeps its time");
		known.put("DataA1 Agld CAbilityGoldMine", "the gold a new mine has");
		known.put("DataB1 ANcl CAbilityChannelUnitTarget", "the kind of target makes another class of ability");
		known.put("DataC1 Abgm CAbilityBlightedGoldMine", "the ring is laid when the mine is made");
		known.put("DataD1 Abgm CAbilityBlightedGoldMine", "the ring is laid when the mine is made");
		return known;
	}

	private static Map<String, String[]> columns() {
		final Map<String, String[]> columns = new TreeMap<>();
		for (final String column : new String[] { "Cool1", "Cost1", "Rng1", "Area1", "Dur1", "HeroDur1", "Cast1" }) {
			columns.put(column, new String[] { "3", "0" });
		}
		for (char field = 'A'; field <= 'I'; field++) {
			columns.put("Data" + field + "1", NUMBERS);
		}
		columns.put("Missilespeed", new String[] { "900" });
		columns.put("reqLevel", new String[] { "6" });
		columns.put("targs1", new String[] { "ground,structure,enemy" });
		for (final String column : new String[] { "BuffID1", "EfctID1" }) {
			columns.put(column, new String[] { "Bslo" });
		}
		columns.put("UnitID1", new String[] { StepBenchWorld.SOLDIER.toString() });
		if (!"all".equals(System.getenv("BEHAVIOR_CASES"))) {
			columns.keySet().retainAll(ALWAYS_PLAYED);
		}
		return columns;
	}

	/** Goes through what a unit holds and writes it down. */
	private static final class Description {
		private final CUnit unit;
		private final Map<Object, Integer> met = new IdentityHashMap<>();
		private final List<String> lines = new ArrayList<>();

		private Description(final CUnit unit, final Object described) {
			this.unit = unit;
			write("", described);
		}

		private void write(final String path, final Object value) {
			if (value == null) {
				this.lines.add(path + "=null");
				return;
			}
			final Class<?> type = value.getClass();
			if ((value instanceof Number) || (value instanceof Boolean) || (value instanceof String)
					|| (value instanceof Character) || (value instanceof War3ID) || (value instanceof Enum)
					|| (value instanceof Vector2)) {
				this.lines.add(path + "=" + value);
				return;
			}
			if ((value instanceof CWidget) && (value != this.unit)) {
				this.lines.add(path + "=other");
				return;
			}
			for (final Class<?> left : NOT_ENTERED) {
				if (left.isInstance(value)) {
					return;
				}
			}
			if (type.isSynthetic() || type.getName().contains("$$Lambda")) {
				return;
			}
			final Integer before = this.met.putIfAbsent(value, this.met.size());
			if (before != null) {
				return;
			}
			if (type.isArray()) {
				for (int i = 0; i < Array.getLength(value); i++) {
					write(path + "[" + i + "]", Array.get(value, i));
				}
			}
			else if ((value instanceof Collection) && path.endsWith("stateModBuffs")) {
				// what they do together does not depend on their order
				final TreeSet<String> kinds = new TreeSet<>();
				for (final Object part : (Collection<?>) value) {
					final StateModBuff buff = (StateModBuff) part;
					kinds.add(buff.getBuffType() + " " + buff.getValue());
				}
				this.lines.add(path + "=" + kinds);
			}
			else if ((value instanceof Collection) && ((Collection<?>) value).isEmpty() && path.endsWith("}")) {
				// a list by key that is empty again
				return;
			}
			else if (value instanceof Collection) {
				int index = 0;
				for (final Object part : (Collection<?>) value) {
					// a buff that was given anew stands behind the others
					write(path + "[" + (part instanceof CBuff ? ((CBuff) part).getAlias() : index) + "]", part);
					index++;
				}
				this.lines.add(path + ".size=" + index);
			}
			else if (value instanceof Map) {
				final TreeMap<String, Object> sorted = new TreeMap<>();
				for (final Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
					sorted.put(entry.getKey().getClass().getName().startsWith("com.etheller.warsmash.util.War3ID")
							|| (entry.getKey() instanceof String) || (entry.getKey() instanceof Number)
							|| (entry.getKey() instanceof Enum) ? entry.getKey().toString()
									: entry.getKey().getClass().getSimpleName(), entry.getValue());
				}
				for (final Map.Entry<String, Object> entry : sorted.entrySet()) {
					// a value of the store may be kept under the handle of its ability
					write(path + "{" + entry.getKey().replaceAll("\\d{5,}", "") + "}", entry.getValue());
				}
			}
			else if (type.getName().startsWith("com.etheller.")) {
				for (Class<?> declaring = type; declaring != Object.class; declaring = declaring.getSuperclass()) {
					for (final Field field : declaring.getDeclaredFields()) {
						if (!Modifier.isStatic(field.getModifiers()) && !field.isSynthetic()
								&& !LEFT_OUT.contains(field.getName())) {
							try {
								field.setAccessible(true);
								write(path + "." + field.getName(), field.get(value));
							}
							catch (final IllegalAccessException e) {
								throw new IllegalStateException(e);
							}
						}
					}
				}
			}
		}

		private String difference(final Description other) {
			final TreeSet<String> own = new TreeSet<>(this.lines);
			own.removeAll(other.lines);
			return own.size() > 6 ? new ArrayList<>(own).subList(0, 6) + "..." : own.toString();
		}
	}

	private static List<List<Description>> run(final EveryAbilityWorld world) {
		final List<List<Description>> descriptions = new ArrayList<>();
		final List<Description> casters = new ArrayList<>();
		for (final CUnit caster : world.casters) {
			casters.add(new Description(caster, caster));
		}
		descriptions.add(casters);
		for (int i = 0; i < STEPS; i++) {
			world.game.update();
		}
		// by now the auras of the neighbours work on the unit
		final List<Description> abilities = new ArrayList<>();
		for (int i = 0; i < world.casters.size(); i++) {
			abilities.add(new Description(world.casters.get(i), world.abilities.get(i)));
		}
		descriptions.add(abilities);
		final List<Description> later = new ArrayList<>();
		for (final CUnit caster : world.casters) {
			later.add(new Description(caster, caster));
		}
		descriptions.add(later);
		return descriptions;
	}

	@Test
	void everyAbilityTakesEveryValueAScriptSets() throws Exception {
		final List<List<Description>> plain = run(new EveryAbilityWorld());
		int read = 0;
		int taken = 0;
		final TreeMap<String, String> kept = new TreeMap<>();
		for (final Map.Entry<String, String[]> column : columns().entrySet()) {
			final TreeSet<Integer> changes = new TreeSet<>();
			final TreeMap<Integer, String> faults = new TreeMap<>();
			for (final String value : column.getValue()) {
				final List<List<Description>> expected = run(new EveryAbilityWorld(Map.of(column.getKey(), value)));
				final EveryAbilityWorld world = new EveryAbilityWorld();
				for (final CUnit caster : world.casters) {
					for (final CAbility ability : new ArrayList<>(caster.getAbilities())) {
						if ((ability instanceof AbstractCAbility) && (world.game.getAbilityData()
								.getAbilityType(ability.getAlias()) != null) && caster.getAbilities().contains(ability)) {
							set(world, (AbstractCAbility) ability, column.getKey(), value);
						}
					}
				}
				final List<List<Description>> actual = run(world);
				for (int when = 0; when < 2; when++) {
					for (int i = 0; i < world.abilities.size(); i++) {
						final Description wanted = expected.get(when).get(i);
						if (wanted.lines.equals(plain.get(when).get(i).lines)) {
							if (!actual.get(when).get(i).lines.equals(wanted.lines)) {
								faults.putIfAbsent(i, "UNREAD but changed " + actual.get(when).get(i).difference(wanted));
							}
							continue;
						}
						changes.add(i);
						// what an ability has handed out it may renew at its next check
						if (!actual.get(when).get(i).lines.equals(wanted.lines) && ((when == 1)
								|| !actual.get(2).get(i).lines.equals(expected.get(2).get(i).lines))) {
							faults.putIfAbsent(i, (when == 0 ? "" : "later ") + value + ": has "
									+ actual.get(when).get(i).difference(wanted) + " wants "
									+ wanted.difference(actual.get(when).get(i)));
						}
					}
				}
			}
			final EveryAbilityWorld names = new EveryAbilityWorld();
			for (final Map.Entry<Integer, String> fault : faults.entrySet()) {
				final CAbility ability = names.abilities.get(fault.getKey());
				kept.put(column.getKey() + " " + ability.getAlias() + " " + ability.getClass().getSimpleName(),
						fault.getValue());
			}
			read += changes.size();
			changes.removeAll(faults.keySet());
			taken += changes.size();
		}
		final StringBuilder text = new StringBuilder("read " + read + " taken " + taken);
		kept.forEach((name, fault) -> text.append('\n').append(name).append(": ").append(fault));
		final TreeSet<String> known = new TreeSet<>(KNOWN.keySet());
		known.removeIf(name -> !columns().containsKey(name.substring(0, name.indexOf(' '))));
		assertEquals(known, kept.keySet(), text.toString());
	}

	@Test
	void theUnitsBesideKeepTheirNumbersAndTheLevelSetAgainKeepsTheNewOnes() throws Exception {
		final EveryAbilityWorld plain = new EveryAbilityWorld();
		final EveryAbilityWorld world = new EveryAbilityWorld();
		for (int i = 0; i < world.casters.size(); i += 2) {
			final CAbility ability = world.abilities.get(i);
			if (ability instanceof AbstractCAbility) {
				for (final String column : new String[] { "DataA1", "DataB1", "Rng1", "Cool1", "Cost1" }) {
					set(world, (AbstractCAbility) ability, column, "3");
				}
			}
		}
		for (int i = 0; i < world.casters.size(); i++) {
			final String name = world.abilities.get(i).getAlias().toString();
			final CUnit caster = world.casters.get(i);
			if ((i % 2) == 1) {
				assertEquals(new Description(plain.casters.get(i), plain.casters.get(i)).lines,
						new Description(caster, caster).lines, name);
				continue;
			}
			final CAbility ability = world.abilities.get(i);
			final CAbilityType<?> type = world.game.getAbilityData().getAbilityType(ability.getAlias());
			if ((type != null) && (ability instanceof CLevelingAbility) && caster.getAbilities().contains(ability)
					&& (((CLevelingAbility) ability).getLevel() >= 1)) {
				final List<String> before = new Description(caster, ability).lines;
				type.setLevel(world.game, caster, (CLevelingAbility) ability, ((CLevelingAbility) ability).getLevel());
				assertEquals(before, new Description(caster, ability).lines, name);
			}
		}
	}

	private static void set(final EveryAbilityWorld world, final AbstractCAbility ability, final String column,
			final String value) {
		ability.setScriptField(column + (value.contains(",") ? "#list" : "#0"), value);
		ScriptFieldValues.refill(world.game, ability);
	}
}
