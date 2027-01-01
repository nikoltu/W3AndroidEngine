package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Units on which many buffs lie at once for a long time, and what is left of them, to the last bit of every number. */
class LongPlayOfBuffsTest extends LifeWorld {
	private static final int TARGETS = 6;
	private static final int ROUNDS = 60;
	/** They give a new owner, kill, or last for ever. */
	private static final Set<String> LEFT_OUT = Set.of("Apos", "Aps2", "AIdg", "ANmr", "Ashs");
	private static final Set<String> OF_THE_MOMENT = Set.of("mana", "lifeAfterRegen", "manaAfterRegen", "lifeRegenGiven", "manaRegenGiven", "drawnFacing", "drawnTurnVelocity", "drawnFacingTick", "newLifeRegenFrom", "newManaRegenFrom");

	private static final class Told extends World {
		Told(final List<String> ids) {
			super(ids, 3);
		}

		/** Shares that no float holds exactly. */
		@Override
		void write(final StringBuilder text, final String id, final String code, final int... numbers) {
			super.write(text, id, code, numbers);
			for (int level = 1; level <= numbers.length; level++) {
				for (char data = 'A'; data <= 'I'; data++) {
					text.append("Data" + data + level + "=" + (0.1 + (0.07 * (data - 'A')) + (0.13 * numbers[level - 1])) + "\n");
				}
				text.append("Cool" + level + "=0\n");
			}
		}
	}

	/** Every number of the unit's strength by its name, as its bits. */
	private static Map<String, String> numbers(final CUnit unit) throws IllegalAccessException {
		final Map<String, String> numbers = new TreeMap<>();
		collect(numbers, "stats", TestObjects.get(unit, "stats"));
		collect(numbers, "defense", TestObjects.get(unit, "defenseState"));
		int i = 0;
		for (final CUnitAttack attack : unit.getUnitSpecificAttacks()) {
			collect(numbers, "attack" + i++, attack);
		}
		if (unit.getHeroData() != null) {
			for (final String attribute : new String[] { "strength", "agility", "intelligence" }) {
				collect(numbers, attribute, TestObjects.get(unit.getHeroData(), attribute));
			}
		}
		numbers.put("speed", "" + unit.getSpeed());
		numbers.put("maximum", unit.getMaximumLife() + " " + unit.getMaximumMana());
		return numbers;
	}

	private static void collect(final Map<String, String> numbers, final String name, final Object object) throws IllegalAccessException {
		for (Class<?> type = object.getClass(); type != Object.class; type = type.getSuperclass()) {
			for (final Field field : type.getDeclaredFields()) {
				if (field.getType().isPrimitive() && !Modifier.isStatic(field.getModifiers()) && !OF_THE_MOMENT.contains(field.getName())) {
					field.setAccessible(true);
					numbers.put(name + "." + field.getName(), "" + field.get(object));
				}
			}
		}
	}

	private List<String> ids() throws IOException {
		newWorld(new ArrayList<>(BehaviorSpells.KINDS.keySet()));
		final TreeSet<String> ids = new TreeSet<>();
		for (final Object id : ((Map<?, ?>) TestObjects.get(this.world.game.getAbilityData(), "codeToAbilityTypeDefinition")).keySet()) {
			final String text = ((War3ID) id).asStringValue();
			if (text.startsWith("A") && !LEFT_OUT.contains(text)) {
				ids.add(text);
			}
		}
		return new ArrayList<>(ids);
	}

	/** The abilities that put a buff on a unit they are used on, each alone. */
	private List<String> giving() throws IOException {
		final List<String> ids = ids();
		final List<String> giving = new ArrayList<>();
		final Told told = new Told(ids);
		newWorld(told);
		for (final String id : ids) {
			if (this.uses > 30) {
				newWorld(told);
			}
			final CUnit caster = this.world.place("Xh01", 0, 600, 600);
			final CUnit[] targets = { this.world.place("x001", 1, 800, 600), this.world.place("x001", 0, 600, 800) };
			final CAbility ability = add(caster, War3ID.fromString(id));
			boolean had = false;
			for (final CUnit target : targets) {
				target.setLife(this.world.game, 1000);
				use(caster, ability, target);
				for (int i = 0; i < 25; i++) {
					steps(1);
					had |= !buffs(targets[0]).isEmpty() || !buffs(targets[1]).isEmpty();
				}
			}
			if (had) {
				giving.add(id);
			}
			clear("");
			steps(30);
		}
		return giving;
	}

	private void use(final CUnit caster, final CAbility ability, final CUnit target) {
		if (!cast(caster, ability, target)) {
			caster.order(this.world.game, OrderIds.attack, target);
		}
	}

	private String play(final Told told, final List<String> ids, final int seed) throws Throwable {
		final Random random = new Random(seed);
		close();
		this.world = new ContinuedGame(told);
		this.world.playTo(3);
		final int[] targets = new int[TARGETS];
		final int[] twins = new int[TARGETS];
		for (int i = 0; i < TARGETS; i++) {
			final String type = (i % 3) == 0 ? "Xh01" : "x001";
			targets[i] = this.world.place(type, i % 2, 800 + ((i % 3) * 130), 800 + ((i / 3) * 200)).getHandleId();
			twins[i] = this.world.place(type, i % 2, 2600 + ((i % 3) * 130), 2600 + ((i / 3) * 200)).getHandleId();
		}
		steps(2);
		final StringBuilder used = new StringBuilder();
		int most = 0;
		for (int round = 0; round < ROUNDS; round++) {
			final List<CUnit> casters = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				final String id = ids.get(random.nextInt(ids.size()));
				final int target = targets[random.nextInt(TARGETS)];
				final CUnit unit = this.world.game.getUnit(target);
				final CUnit caster = this.world.place("Xh01", random.nextInt(2), 700 + (random.nextInt(5) * 100), 600 + (random.nextInt(2) * 600));
				casters.add(caster);
				final CAbility ability = add(caster, War3ID.fromString(random.nextInt(3) == 0 ? twin(id) : id));
				used.append(id).append('@').append(target).append(' ');
				use(caster, ability, unit);
			}
			steps(5 + random.nextInt(20));
			if ((round % 7) == 3) {
				final int[] handles = casters.stream().mapToInt(CUnit::getHandleId).toArray();
				final ContinuedGame loaded = this.world.savedAndLoaded();
				this.world.close();
				this.world = loaded;
				casters.clear();
				for (final int handle : handles) {
					casters.add(this.world.game.getUnit(handle));
				}
			}
			for (int i = 0; i < TARGETS; i++) {
				final CUnit unit = this.world.game.getUnit(targets[i]);
				if ((unit == null) || unit.isDead()) {
					return "seed " + seed + " round " + round + " unit " + i + " is gone: " + used;
				}
				unit.setLife(this.world.game, unit.getMaximumLife());
				most = Math.max(most, buffs(unit).size());
			}
			for (final CUnit caster : casters) {
				if (caster != null) {
					this.world.game.removeUnit(caster);
				}
			}
		}
		steps(260);
		final StringBuilder left = new StringBuilder();
		for (int i = 0; i < TARGETS; i++) {
			final CUnit unit = this.world.game.getUnit(targets[i]);
			final Map<String, String> is = numbers(unit);
			for (final Map.Entry<String, String> entry : numbers(this.world.game.getUnit(twins[i])).entrySet()) {
				if (!entry.getValue().equals(is.get(entry.getKey()))) {
					left.append(" unit ").append(i).append(' ').append(entry.getKey()).append(' ').append(entry.getValue()).append(" > ").append(is.get(entry.getKey()));
				}
			}
			if (!buffs(unit).isEmpty()) {
				left.append(" still ").append(buffs(unit).get(0).getAlias());
			}
		}
		return left.length() == 0 ? "" : "seed " + seed + " most " + most + left;
	}

	@Test
	void manyBuffsAtOnceLeaveNotABit() throws Throwable {
		final List<String> ids = giving();
		ids.removeAll(LEFT_OUT);
		assertTrue(ids.size() >= 90, "abilities " + ids.size());
		final Told told = new Told(ids);
		final StringBuilder text = new StringBuilder();
		for (int seed = 0; seed < 12; seed++) {
			final String left = play(told, ids, seed);
			if (!left.isEmpty()) {
				text.append(left).append('\n');
			}
		}
		assertEquals("", text.toString());
	}
}
