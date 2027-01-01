package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAttackProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/**
 * A unit that is given a value by a script is played beside one whose data have it from the start, in the same place of
 * a game with the same seed: in each step both do the same.
 */
class EveryFieldPlayedTest {
	private static final int STEPS = 130;
	/** Where the unit stands, that has to be inside the map. */
	private static final float X = 1500;
	private static final float Y = 1500;

	private enum Scene {
		HITS_GROUND, HITS_AIR, HITS_BUILDING, HITS_WARD, HITS_TREE, HITS_FAR, KILLS, IS_HIT, STANDS, STANDS_AT_NIGHT, WALKS, CASTS, BOARDS, IS_KILLED
	}

	/** What a script sets and what the data have for it. */
	private static final class Case {
		private final String name;
		private final Map<String, String> before = new LinkedHashMap<>();
		private final Map<String, String> data = new LinkedHashMap<>();
		private final List<Object[]> calls = new ArrayList<>();

		private Case(final String name) {
			this.name = name;
		}

		private Case on(final String... fields) {
			for (final String field : fields) {
				this.before.put(field.substring(0, field.indexOf('=')), field.substring(field.indexOf('=') + 1));
			}
			return this;
		}

		private Case data(final String... fields) {
			for (final String field : fields) {
				this.data.put(field.substring(0, field.indexOf('=')), field.substring(field.indexOf('=') + 1));
			}
			return this;
		}

		private Case call(final String name, final Object... arguments) {
			final Object[] call = new Object[arguments.length + 1];
			call[0] = name;
			System.arraycopy(arguments, 0, call, 1, arguments.length);
			this.calls.add(call);
			return this;
		}

		private Case field(final String kind, final String code, final Object value) {
			return call("BlzSetUnit" + kind + "Field", new ConvertedConstant("field", EveryUnitFieldTest.id(code).getValue()), value);
		}

		private Case weapon(final String kind, final String code, final int weapon, final Object value) {
			return call("BlzSetUnitWeapon" + kind + "Field",
					new ConvertedConstant("field", EveryUnitFieldTest.id(code).getValue()), weapon, value);
		}

		private String type() {
			return this.before.containsKey("STR") ? "Xs01" : "xs01";
		}

		private void set(final ContinuedGame game, final CUnit unit) {
			for (final Object[] call : this.calls) {
				final List<Object> arguments = new ArrayList<>(Arrays.asList(call));
				arguments.set(0, unit);
				EveryUnitFieldTest.call(game, (String) call[0], arguments);
			}
		}
	}

	private static final class World extends ContinuedGame.Story {
		private final Map<String, String> subject = new LinkedHashMap<>();
		private final String type;

		World(final Case played, final boolean fromTheData) {
			this.type = played.type();
			for (final String line : (OldSaveWorld.FIGHTER + "\nacquire=0\nweapsOn=3\nmanaN=300\nmana0=300\nregenMana=0.5\n"
					+ "abilList=AHtb\ncastpt=0.3\ncastbsw=0.5\nrangeN1=300\ntargs1=ground,ward,tree\nweapTp1=msplash\n"
					+ "targs2=air,structure\nweapTp2=msplash\natkType2=normal\ncool2=1.7\ndmgpt2=0.3\nbackSw2=0.3\ndmgplus2=21\n"
					+ "dice2=2\nsides2=4\nrangeN2=350\nMissilespeed=600,700\nMissilearc=0.1,0.2\nMissileHoming=1,1\n"
					+ "Missileart=a.mdx,b.mdx\nlaunchZ=60\nFarea1=50\nHarea1=80\nQarea1=200\nHfact1=0.5\nQfact1=0.25\n"
					+ "splashTargs1=ground,air,structure,ward\ndamageLoss1=0.5\ntargCount1=2\nspillDist1=100\nspillRadius1=50\n"
					+ "Farea2=50\nHarea2=80\nQarea2=200\nHfact2=0.5\nQfact2=0.25\nsplashTargs2=ground,air,structure,ward\n"
					+ "damageLoss2=0.5\ntargCount2=2\nspillDist2=100\nspillRadius2=50\nbountyplus=10\nbountydice=2\nbountysides=5\n"
					+ "lumberbountyplus=3\nlumberbountydice=1\nlumberbountysides=3").split("\n")) {
				this.subject.put(line.substring(0, line.indexOf('=')), line.substring(line.indexOf('=') + 1));
			}
			this.subject.putAll(played.before);
			if (fromTheData) {
				this.subject.putAll(played.data);
			}
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder("[" + this.type + "]\n");
			this.subject.forEach((name, value) -> text.append(name).append('=').append(value).append('\n'));
			final String target = OldSaveWorld.FIGHTER.replace("weapsOn=1", "weapsOn=0")
					+ "\nacquire=0\nHP=3000\ndefType=small\n";
			return text + "[x0t1]\n" + target + "[x0t2]\n" + target + "movetp=fly\nmoveHeight=200\ntargType=air\n[x0t3]\n"
					+ target + "isbldg=1\ntargType=structure\ndefType=fort\n[x0t4]\n" + target
					+ "targType=ward\ntype=ward\nmovetp=none\nspd=0\n[x0t5]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\ndmgplus1=60\ntargs1=ground\n[x0t6]\n" + target + "HP=15\n[x0t7]\n" + target
					+ "movetp=fly\ntargType=air\nabilList=Aloa,Acar\n";
		}

		@Override
		String misc() {
			return super.misc() + "\nCloseEnoughRange=0";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=500\ntargType=tree\n";
		}

		@Override
		String abilities() {
			return "[AHtb]\ncode=AHtb\nlevels=1\nDataA1=40\nCool1=2\nCost1=20\nRng1=600\nDur1=1\nHeroDur1=1\ntargs1=ground,enemy\n"
					+ "[Acar]\ncode=Acar\nlevels=1\nDataA1=2\nArea1=300\nRng1=300\nDur1=0.4\n"
					+ "[Aloa]\ncode=Aloa\nlevels=1\nRng1=200\ntargs1=ground,player,friend\n";
		}

		@Override
		String script() {
			return "function main takes nothing returns nothing\nendfunction\n";
		}
	}

	private static String state(final ContinuedGame game) {
		final StringBuilder text = new StringBuilder();
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			text.append(unit.getTypeId()).append(' ').append(unit.getLife()).append('/').append(unit.getMaximumLife()).append(' ')
					.append(unit.getMana()).append(" at ").append(unit.getX()).append(' ').append(unit.getY()).append(' ')
					.append(unit.getFlyHeight()).append(" to ").append(unit.getFacing()).append(unit.isHidden() ? " hidden" : "")
					.append(unit.isDead() ? " dead" : "").append(unit.isCorpse() ? " corpse" : "").append(unit.isRaisable())
					.append(unit.getClassifications())
					// how a unit moves changes in its next update
					.append(game.game.getGameTurnTick() > 3 ? unit.getMovementType() : "")
					.append(game.game.getUnitData().getProjectileLaunchZ(game.game, unit)).append(' ')
					.append(game.game.getUnitData().getProjectileImpactZ(game.game, unit)).append("; ");
		}
		for (final Object missile : (Iterable<?>) TestObjects.get(game.game, "projectiles")) {
			text.append("missile ").append(((CProjectile) missile).getX()).append(' ').append(((CProjectile) missile).getY())
					.append(" arc ").append(missile instanceof CAttackProjectile
							&& ((CAttackProjectile) missile).getUnitAttack() instanceof CUnitAttackMissile
									? ((CUnitAttackMissile) ((CAttackProjectile) missile).getUnitAttack()).getProjectileArc()
									: 0)
					.append("; ");
		}
		for (int player = 0; player < 2; player++) {
			text.append(game.game.getPlayer(player).getGold()).append(' ').append(game.game.getPlayer(player).getLumber()).append(' ');
		}
		return text.toString();
	}

	private static List<String> played(final Case played, final Scene scene, final boolean fromTheData)
			throws IOException {
		return played(played, scene, fromTheData, 0);
	}

	/** With a step to set the value at, or 0 for the start. */
	private static List<String> played(final Case played, final Scene scene, final boolean fromTheData, final int setAt)
			throws IOException {
		final ContinuedGame game = new ContinuedGame(new World(played, fromTheData));
		game.playTo(1);
		game.game.setGameTimeOfDay(scene == Scene.STANDS_AT_NIGHT ? 0 : 12);
		EveryUnitFieldTest.call(game, "SetPlayerState", List.of(game.game.getPlayer(0), CPlayerState.GIVES_BOUNTY, 1));
		final CUnit unit = game.place(played.type(), 0, X, Y);
		if (!fromTheData && (setAt == 0)) {
			played.set(game, unit);
		}
		final List<String> said = new ArrayList<>();
		final CUnit enemy = game.place("x0t5", 1, X + 60, Y + (scene == Scene.KILLS ? -1400 : 500));
		CWidget target = null;
		switch (scene) {
		case HITS_GROUND:
			target = around(game, "x0t1");
			break;
		case HITS_AIR:
			target = around(game, "x0t2");
			break;
		case HITS_BUILDING:
			target = around(game, "x0t3");
			break;
		case HITS_WARD:
			target = around(game, "x0t4");
			break;
		case HITS_FAR:
			target = game.place("x0t1", 1, X + 560, Y);
			break;
		case HITS_TREE:
			around(game, "x0t1");
			target = game.game.createDestructable(EveryUnitFieldTest.id("xt01"), X + 260, Y, 0, 1, 0);
			break;
		default:
			break;
		}
		unit.setLife(game.game, unit.getMaximumLife() - 150);
		unit.setMana(209);
		if (target != null) {
			unit.order(game.game, OrderIds.attack, target);
		}
		switch (scene) {
		case IS_HIT:
			enemy.order(game.game, OrderIds.attack, unit);
			break;
		case WALKS:
			EveryUnitFieldTest.call(game, "IssuePointOrderById", List.of(unit, OrderIds.move, X - 300f, Y + 200f));
			break;
		case KILLS:
			game.place("x0t6", 1, X + 260, Y);
			game.place("x0t6", 1, X + 900, Y);
			EveryUnitFieldTest.call(game, "IssuePointOrderById", List.of(unit, OrderIds.attack, X + 900f, Y));
			break;
		case CASTS:
			unit.order(game.game, OrderIds.thunderbolt, game.place("x0t1", 1, X + 200, Y + 100));
			break;
		case BOARDS:
			unit.order(game.game, OrderIds.smart, game.place("x0t7", 0, X + 300, Y));
			break;
		case IS_KILLED:
			unit.setLife(game.game, 5);
			enemy.order(game.game, OrderIds.attack, unit);
			break;
		default:
			break;
		}
		for (int step = 2; step < (scene == Scene.IS_KILLED ? 2 * STEPS : STEPS); step++) {
			if (step == setAt) {
				played.set(game, unit);
			}
			if ((scene == Scene.WALKS) && (step == 60)) {
				EveryUnitFieldTest.call(game, "IssuePointOrderById", List.of(unit, OrderIds.move, X + 300f, Y - 200f));
			}
			if (((scene == Scene.HITS_AIR) || (scene == Scene.HITS_FAR)) && (step == 35)) {
				EveryUnitFieldTest.call(game, "IssuePointOrderById", List.of(target, OrderIds.move, X + 260f, Y + 1400f));
			}
			if ((step == 20) && (unit.getHeroData() != null)) {
				EveryUnitFieldTest.call(game, "SetHeroLevel", List.of(unit, 6, false));
			}
			game.playTo(step);
			said.add(state(game));
		}
		game.close();
		return said;
	}

	private static CWidget around(final ContinuedGame game, final String type) {
		final CUnit target = game.place(type, 1, X + 260, Y);
		for (final int[] at : new int[][] { { 330, 0 }, { 260, 90 }, { 260, -110 }, { 400, 30 }, { 480, -60 }, { 560, 20 } }) {
			game.place(type, 1, X + at[0], Y + at[1]);
		}
		return target;
	}

	private static List<Case> cases() {
		final List<Case> cases = new ArrayList<>();
		for (int weapon = 0; weapon < 2; weapon++) {
			final int n = weapon + 1;
			final String end = " of weapon " + n;
			cases.add(new Case("dice" + end).weapon("Integer", "ua1d", weapon, 3).data("dice" + n + "=3"));
			cases.add(new Case("base damage" + end).weapon("Integer", "ua1b", weapon, 40).data("dmgplus" + n + "=40"));
			cases.add(new Case("sides" + end).weapon("Integer", "ua1s", weapon, 9).data("sides" + n + "=9"));
			cases.add(new Case("attack type" + end).weapon("Integer", "ua1t", weapon, 2).data("atkType" + n + "=pierce"));
			cases.add(new Case("targets" + end).weapon("Integer", "ua1g", weapon, 2 + 4).data("targs" + n + "=ground,air"));
			cases.add(new Case("backswing" + end).on("acquire=600", "weapsOn=" + n, "targs" + n + "=ground,air,structure").weapon("Real", "ubs1", weapon, 1.5f).data("backSw" + n + "=1.5"));
			cases.add(new Case("damage point" + end).weapon("Real", "udp1", weapon, 0.7f).data("dmgpt" + n + "=0.7"));
			cases.add(new Case("cooldown" + end).weapon("Real", "ua1c", weapon, 0.9f).data("cool" + n + "=0.9"));
			cases.add(new Case("range" + end).weapon("Real", "ua1r", weapon, 150f).data("rangeN" + n + "=150"));
			cases.add(new Case("longer range" + end).weapon("Real", "ua1r", weapon, 600f).data("rangeN" + n + "=600"));
			cases.add(new Case("switch" + end).weapon("Boolean", "uaen", weapon, false).data("weapsOn=" + (weapon == 0 ? 2 : 1)));
			cases.add(new Case("full area" + end).weapon("Real", "ua1f", weapon, 100f).data("Farea" + n + "=100"));
			cases.add(new Case("half area" + end).weapon("Real", "ua1h", weapon, 170f).data("Harea" + n + "=170"));
			cases.add(new Case("quarter area" + end).weapon("Real", "ua1q", weapon, 100f).data("Qarea" + n + "=100"));
			cases.add(new Case("half share" + end).weapon("Real", "uhd1", weapon, 0.9f).data("Hfact" + n + "=0.9"));
			cases.add(new Case("quarter share" + end).weapon("Real", "uqd1", weapon, 0.4f).data("Qfact" + n + "=0.4"));
			cases.add(new Case("missile speed" + end).weapon("Real", "ua1z", weapon, 300f)
					.data("Missilespeed=" + (weapon == 0 ? "300,700" : "600,300")));
			cases.add(new Case("missile arc" + end).weapon("Real", "uma1", weapon, 0.6f)
					.data("Missilearc=" + (weapon == 0 ? "0.6,0.2" : "0.1,0.6")));
			cases.add(new Case("homing" + end).weapon("Boolean", "umh1", weapon, false)
					.data("MissileHoming=" + (weapon == 0 ? "0,1" : "1,0")));
			for (final String kind : new String[] { "msplash", "mbounce", "mline" }) {
				cases.add(new Case("splash targets of " + kind + end).on("weapTp" + n + "=" + kind, "Farea" + n + "=300")
						.weapon("Integer", "ua1p", weapon, 4).data("splashTargs" + n + "=air"));
			}
			cases.add(new Case("loss" + end).on("weapTp" + n + "=mbounce", "Farea" + n + "=300").weapon("Real", "udl1", weapon, 0.1f)
					.data("damageLoss" + n + "=0.1"));
			cases.add(new Case("target count" + end).on("weapTp" + n + "=mbounce", "Farea" + n + "=300")
					.weapon("Integer", "utc1", weapon, 4).data("targCount" + n + "=4"));
			cases.add(new Case("bounce area" + end).on("weapTp" + n + "=mbounce").weapon("Real", "ua1f", weapon, 200f)
					.data("Farea" + n + "=200"));
			cases.add(new Case("spill distance" + end).on("weapTp" + n + "=mline").weapon("Real", "usd1", weapon, 300f)
					.data("spillDist" + n + "=300"));
			cases.add(new Case("spill radius" + end).on("weapTp" + n + "=mline", "spillDist" + n + "=300").weapon("Real", "usr1", weapon, 130f)
					.data("spillRadius" + n + "=130"));
		}
		cases.add(new Case("defense type").field("Integer", "udty", 1).data("defType=medium"));
		cases.add(new Case("armor").field("Real", "udfc", 12f).data("def=12"));
		cases.add(new Case("armor by its function").call("BlzSetUnitArmor", -3f).data("def=-3"));
		for (final Object[] type : new Object[][] { { 0, "none" }, { 2, "blight" }, { 3, "day" }, { 4, "night" } }) {
			cases.add(new Case("life regeneration " + type[1]).on("regenHP=6").field("Integer", "uhrt", type[0])
					.data("regenType=" + type[1]));
		}
		cases.add(new Case("life regeneration").field("Real", "uhpr", 10f).data("regenHP=10"));
		cases.add(new Case("mana regeneration").field("Real", "umpr", 5f).data("regenMana=5"));
		cases.add(new Case("maximum life").call("BlzSetUnitMaxHP", 900).data("HP=900"));
		cases.add(new Case("maximum mana").call("BlzSetUnitMaxMana", 210).data("manaN=210"));
		cases.add(new Case("speed").field("Real", "umvc", 400f).data("spd=400"));
		cases.add(new Case("speed over the highest").field("Real", "umvc", 900f).data("spd=900"));
		cases.add(new Case("speed under the lowest").on("minSpd=150").field("Real", "umvc", 20f).data("spd=20"));
		cases.add(new Case("turn rate").field("Real", "umvr", 0.2f).data("turnRate=0.2"));
		cases.add(new Case("turn window").call("SetUnitPropWindow", (float) Math.toRadians(10)).data("propWin=10"));
		cases.add(new Case("acquisition range").field("Real", "uacq", 800f).data("acquire=800"));
		cases.add(new Case("flying height").on("movetp=fly", "moveHeight=200", "targType=air").field("Real", "ufyh", 350f)
				.data("moveHeight=350"));
		for (final Object[] type : new Object[][] { { 2, "fly" }, { 4, "horse" }, { 8, "hover" }, { 32, "amph" } }) {
			cases.add(new Case("movement " + type[1]).field("Integer", "umvt", type[0]).data("movetp=" + type[1]));
		}
		final String[] bounty = { "ubba", "bountyplus", "ubdi", "bountydice", "ubsi", "bountysides", "ulba", "lumberbountyplus",
				"ulbd", "lumberbountydice", "ulbs", "lumberbountysides" };
		for (int i = 0; i < bounty.length; i += 2) {
			cases.add(new Case(bounty[i + 1]).field("Integer", bounty[i], 17).data(bounty[i + 1] + "=17"));
		}
		cases.add(new Case("death time").field("Real", "udtm", 0.5f).data("death=0.5"));
		cases.add(new Case("raising").field("Boolean", "urai", false).data("deathType=2"));
		cases.add(new Case("decay").field("Boolean", "udec", false).data("deathType=1"));
		cases.add(new Case("cast point").field("Real", "ucpt", 1f).data("castpt=1"));
		cases.add(new Case("cast backswing").on("acquire=600").field("Real", "ucbs", 2f).data("castbsw=2"));
		cases.add(new Case("least range").field("Real", "uamn", 280f).data("minRange=280"));
		final String[] hero = { "STR=22", "AGI=13", "INT=17", "STRplus=2", "AGIplus=1", "INTplus=1", "Primary=STR",
				"Propernames=First", "nameCount=1" };
		cases.add(new Case("strength").on(hero).field("Integer", "ustc", 60).data("STR=60"));
		cases.add(new Case("agility").on(hero).field("Integer", "uagc", 60).data("AGI=60"));
		cases.add(new Case("intelligence").on(hero).field("Integer", "uinc", 60).data("INT=60"));
		cases.add(new Case("base damage of a hero").on(hero).weapon("Integer", "ua1b", 0, 40).data("dmgplus1=18"));
		cases.add(new Case("primary attribute").on(hero).field("Integer", "upra", 3).data("Primary=AGI"));
		cases.add(new Case("strength of a level").on(hero).field("Real", "ustp", 4.5f).data("STRplus=4.5"));
		cases.add(new Case("agility of a level").on(hero).field("Real", "uagp", 4.5f).data("AGIplus=4.5"));
		cases.add(new Case("intelligence of a level").on(hero).field("Real", "uinp", 4.5f).data("INTplus=4.5"));
		for (final Object[] kind : new Object[][] { { 4, "air" }, { 8, "structure" }, { 16, "ward" } }) {
			cases.add(new Case("targeted as " + kind[1]).field("Integer", "utar", kind[0]).data("targType=" + kind[1]));
		}
		cases.add(new Case("classified as undead").field("Integer", "utyp", 2).data("type=undead"));
		cases.add(new Case("classified as a worker").field("Integer", "utyp", 16).data("type=peon"));
		cases.add(new Case("classified as a ward").on("type=undead,ward").field("Integer", "utyp", 512).data("type=ward"));
		cases.add(new Case("cargo size").on("cargoSize=1").field("Integer", "ucar", 3).data("cargoSize=3"));
		cases.add(new Case("cargo size of what is not carried").field("Integer", "ucar", 2).data("cargoSize=2"));
		cases.add(new Case("launch point to the side").field("Real", "ulpx", 40f).data("launchX=40"));
		cases.add(new Case("launch point ahead").field("Real", "ulpy", 40f).data("launchY=40"));
		cases.add(new Case("launch height").field("Real", "ulpz", 140f).data("launchZ=140"));
		cases.add(new Case("impact height").field("Real", "uimz", 140f).data("impactZ=140"));
		return cases;
	}

	/** The first thing that is not alike in the step, or null. */
	private static String difference(final String data, final String script) {
		if (data.equals(script)) {
			return null;
		}
		final String[] first = data.split("; ");
		final String[] second = script.split("; ");
		int place = 0;
		while ((place < first.length) && (place < second.length) && first[place].equals(second[place])) {
			place++;
		}
		return "\n     data   " + (place < first.length ? first[place] : "-") + "\n     script "
				+ (place < second.length ? second[place] : "-") + "\n";
	}

	@Test
	void aValueFromAScriptPlaysAsOneFromTheData() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		final Map<String, List<String>> untouched = new HashMap<>();
		for (final Case one : cases()) {
			boolean seen = false;
			for (final Scene scene : Scene.values()) {
				final List<String> data = played(one, scene, true);
				final List<String> script = played(one, scene, false);
				String difference = null;
				for (int i = 0; (i < data.size()) && (difference == null); i++) {
					difference = difference(data.get(i), script.get(i));
					if (difference != null) {
						wrong.append(one.name).append(", ").append(scene).append(", step ").append(i + 2).append(difference);
					}
				}
				final String before = one.before + " " + scene;
				if (!untouched.containsKey(before)) {
					final Case nothing = new Case("");
					nothing.before.putAll(one.before);
					untouched.put(before, played(nothing, scene, false));
				}
				seen |= !data.equals(untouched.get(before));
			}
			if (!seen) {
				wrong.append(one.name).append(" shows in no scene\n");
			}
		}
		assertEquals("", wrong.toString());
	}

	/** Which of the hits and walks tell first of a value set at the step: the one going on, or the one after it. */
	private static String first(final Case played, final Scene scene, final int setAt, final int nextBegins)
			throws IOException {
		final Case nothing = new Case("");
		nothing.before.putAll(played.before);
		final List<String> untouched = played(nothing, scene, false);
		final List<String> changed = played(played, scene, false, setAt);
		int step = 0;
		while ((step < changed.size()) && changed.get(step).equals(untouched.get(step))) {
			step++;
		}
		return step == changed.size() ? "never" : (step + 2) < nextBegins ? "this" : "next";
	}

	/** The first swing goes from step 8 to 18, its missile lands at 26; the next swing starts at 36. */
	@Test
	void aValueSetInTheMiddleCountsAtTheTimeTheWeaponReadsIt() throws IOException {
		// What a swing starts with goes with it, the damage is thrown when it leaves, the rest is read where it lands.
		final Map<String, String> told = new TreeMap<>();
		for (final Case one : cases()) {
			if (one.name.endsWith("of weapon 1") && !Set.of("range of weapon 1", "longer range of weapon 1",
					"backswing of weapon 1", "homing of weapon 1", "sides of weapon 1", "cooldown of weapon 1", "missile arc of weapon 1",
					"targets of weapon 1").contains(one.name)) {
				final String when = first(one, Scene.HITS_GROUND, 7, 35) + " " + first(one, Scene.HITS_GROUND, 13, 35) + " "
						+ first(one, Scene.HITS_GROUND, 22, 35);
				told.merge(when, one.name.replace(" of weapon 1", ""), (a, b) -> a + ", " + b);
			}
		}
		assertEquals("{this next next=damage point, full area, half area, quarter area, half share, quarter share, missile speed, "
				+ "this this next=dice, base damage, switch, this this this=attack type, splash targets of msplash, "
				+ "splash targets of mbounce, splash targets of mline, loss, target count, bounce area, spill distance, "
				+ "spill radius}", told.toString());
	}

	@Test
	void aValueSetOnAWalkCountsAtOnceAndOneSetInACastForTheNext() throws IOException {
		final StringBuilder told = new StringBuilder();
		for (final Case one : cases()) {
			if (Set.of("speed", "turn rate", "turn window").contains(one.name)) {
				told.append(one.name).append(' ').append(first(one, Scene.WALKS, 4, 60)).append(' ')
						.append(first(one, Scene.WALKS, 20, 60)).append('\n');
			}
			if (Set.of("cast point", "cast backswing").contains(one.name)) {
				told.append(one.name).append(' ').append(first(one, Scene.CASTS, 4, 60)).append(' ')
						.append(first(one, Scene.CASTS, 8, 60)).append('\n');
			}
		}
		// The unit walks straight on until it is sent back at step 60: only then it turns again.
		assertEquals("speed this this\nturn rate this next\nturn window this next\ncast point this never\n"
				+ "cast backswing this never\n", told.toString());
	}

	@Test
	void aStockFromAScriptFillsAsOneFromTheData() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			String units() {
				final String shop = "isbldg=1\nHP=500\nrace=other\ntargType=structure\nabilList=Asud\n";
				return "[x0s1]\n" + shop + "Sellunits=x0u1\n[x0s2]\n" + shop + "[x0u1]\n" + OldSaveWorld.FIGHTER
						+ "\nstockMax=3\nstockInitial=1\nstockStart=0\nstockRegen=2\n";
			}

			@Override
			String abilities() {
				return "[Asud]\ncode=Asud\nlevels=1\n";
			}
		});
		game.playTo(1);
		final CUnit filled = game.place("x0s1", 0, 1000, 1000);
		final CUnit empty = game.place("x0s2", 0, 1500, 1000);
		final War3ID sold = EveryUnitFieldTest.id("x0u1");
		// Of what the data have a shop sell it has all at first (measured on 1.29), a script says how many there are.
		for (final CUnit shop : new CUnit[] { filled, empty }) {
			EveryUnitFieldTest.call(game, "AddUnitToStock", List.of(shop, sold.getValue(), 1, 3));
		}
		final StringBuilder data = new StringBuilder();
		final StringBuilder script = new StringBuilder();
		for (int step = 2; step < 200; step++) {
			game.playTo(step);
			data.append(filled.getFirstAbilityOfType(CAbilitySellUnits.class).getStock(sold));
			script.append(empty.getFirstAbilityOfType(CAbilitySellUnits.class).getStock(sold));
		}
		assertEquals(data.toString(), script.toString());
		assertEquals('3', data.charAt(data.length() - 1));
		game.close();
	}

	@Test
	void aBuildingKeepsWhatItIsGivenWhileItIsBuilt() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			String units() {
				return OldSaveWorld.UNITS;
			}

			@Override
			String abilities() {
				return OldSaveWorld.ABILITIES;
			}
		});
		game.playTo(1);
		game.game.getPlayer(0).setGold(1000);
		game.game.getPlayer(0).setLumber(1000);
		final CUnit worker = game.place("x002", 0, 1000, 1000);
		EveryUnitFieldTest.call(game, "IssueBuildOrderById",
				List.of(worker, EveryUnitFieldTest.id("x0b2").getValue(), 1280f, 1280f));
		int step = 2;
		CUnit site = null;
		while ((step < 2000) && ((site == null) || (site.getConstructionProgress() < 25))) {
			game.playTo(step++);
			for (final CUnit unit : game.game.getUnits()) {
				site = unit.getTypeId().toString().equals("x0b2") ? unit : site;
			}
		}
		final float life = site.getLife();
		new Case("").call("BlzSetUnitMaxHP", 900).call("BlzSetUnitArmor", 12f).weapon("Integer", "ua1b", 0, 40)
				.field("Integer", "udty", 1).set(game, site);
		while ((step < 4000) && site.isConstructing()) {
			game.playTo(step++);
		}
		// The life stays as it is and grows on for the half of the time left as the new maximum has it.
		assertEquals(life + (0.9f * 900 * 0.5f), site.getLife(), 1f);
		assertEquals(12f, site.getDefense());
		assertEquals(CDefenseType.MEDIUM, site.getDefenseType());
		assertEquals(40, site.getUnitSpecificAttacks().get(0).getDamageBase());
		game.close();
	}

	/** Items without a cooldown group; what the picture was told of hits is written down. */
	private static final class ItemWorld extends ContinuedGame.Story {
		private final List<String> sounds = new ArrayList<>();

		@Override
		String items() {
			final String usual = "\nHP=75\narmor=Wood\ndroppable=1\nLevel=1\nclass=Permanent\nusable=1\nuses=5\n";
			return "[xi01]" + usual + "abilList=AIhe\n[xi02]" + usual + "abilList=AIma\n";
		}

		@Override
		String units() {
			return "[Xs01]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nabilList=AInv\n";
		}

		@Override
		String abilities() {
			return "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[AIhe]\ncode=AIhe\nlevels=1\nDataA1=50\nCool1=20\n[AIma]\ncode=AIma\nlevels=1\nDataA1=50\nCool1=20\n";
		}

		@Override
		void shown(final String method, final Object[] args) {
			if (method.equals("spawnDamageSound")) {
				this.sounds.add(args[1] + " " + args[2]);
			}
		}
	}

	private static CItem item(final ContinuedGame game, final String type) {
		return game.game.createItem(EveryUnitFieldTest.id(type), 1000, 1000);
	}

	private static void setItem(final ContinuedGame game, final CItem item, final String code, final int value) {
		EveryUnitFieldTest.call(game, "BlzSetItemIntegerField",
				List.of(item, new ConvertedConstant("itemintegerfield", EveryUnitFieldTest.id(code).getValue()), value));
	}

	@Test
	void theLevelOfOneItemIsTheOneItWasGiven() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ItemWorld());
		game.playTo(1);
		final CItem ring = item(game, "xi01");
		setItem(game, ring, "ilev", 6);
		assertEquals("6", EveryUnitFieldTest.call(game, "GetItemLevel", List.of(ring)).toString());
		assertEquals("1", EveryUnitFieldTest.call(game, "GetItemLevel", List.of(item(game, "xi01"))).toString());
		game.close();
	}

	@Test
	void theFullLifeOfOneItemIsTheOneItWasGiven() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ItemWorld());
		game.playTo(1);
		final CItem ring = item(game, "xi01");
		setItem(game, ring, "ihtp", 300);
		assertEquals(300f, ring.getMaxLife());
		assertEquals(75f, ring.getLife());
		assertEquals(75f, item(game, "xi01").getMaxLife());
		game.close();
	}

	@Test
	void aHitOnOneItemSoundsAsTheArmorItWasGiven() throws IOException {
		final ItemWorld world = new ItemWorld();
		final ContinuedGame game = new ContinuedGame(world);
		game.playTo(1);
		final CUnit unit = game.place("Xs01", 0, 960, 1000);
		final CItem changed = item(game, "xi01");
		setItem(game, changed, "iarm", 2);
		for (final CItem hit : new CItem[] { changed, item(game, "xi01") }) {
			hit.damage(game.game, unit, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, "MetalMediumSlice", 1);
		}
		assertEquals(List.of("MetalMediumSlice Metal", "MetalMediumSlice Wood"), world.sounds);
		game.close();
	}

	@Test
	void itemsGivenOneCooldownGroupByAScriptCoolDownTogether() throws IOException {
		for (final boolean shared : new boolean[] { false, true }) {
			final ContinuedGame game = new ContinuedGame(new ItemWorld());
			game.playTo(1);
			final CUnit hero = game.place("Xs01", 0, 1000, 1000);
			final List<CItem> items = List.of(item(game, "xi01"), item(game, "xi02"));
			for (final CItem item : items) {
				if (shared) {
					setItem(game, item, "icid", EveryUnitFieldTest.id("both").getValue());
				}
				EveryUnitFieldTest.call(game, "UnitAddItem", List.of(hero, item));
			}
			hero.setLife(game.game, 100);
			hero.setMana(0);
			for (final CItem item : items) {
				EveryUnitFieldTest.call(game, "UnitUseItem", List.of(hero, item));
				game.playTo(game.game.getGameTurnTick() + 3);
			}
			assertEquals(4, items.get(0).getCharges());
			assertEquals(shared ? 5 : 4, items.get(1).getCharges());
			game.close();
		}
	}
}
