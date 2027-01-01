package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityDevourCargo;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Carriers, workers of every race and ancients that board, mine, build, change their form, walk and eat trees at
 * random, while spells and scripts befall them. Whoever lives is inside of a living carrier or outside, the books are
 * right, and when all is quiet again everybody has its own form and goes where it is sent. -Dcarriers.seeds= plays more.
 */
class CarriersByChanceTest {
	private static final int PASSIVE = 15;
	private static final int FIRST = 8;
	private static final int LAST = 420;
	private static final int QUIET = 560;
	private static final int WALK = 700;
	private static final int END = 860;
	private static final int HIDDEN_FOR_GOOD = 220;
	private static final String CARRIERS = "x0z1|x0u1|x00k|x00v";
	private static final String WORKERS = "x00[2359pm]";

	static final class Land extends ContinuedGame.Story {
		private static final String[] COUNTED = { "x001", "x002", "x003", "x005", "x00p", "x0h1", "x0b5", "x0r1", "x0m2", "x0m3",
				"ushd", "x00v", "x0p1" };
		private static final String[] IN_WORK = { "x001", "x005", "x0b5", "x0m3" };

		private final int seed;
		/** Nothing costs or refunds anything, so gold comes from the mines only. */
		private final boolean free;
		private final Map<CUnit, Integer> goldOf = new HashMap<>();
		private int gold;
		private ContinuedGame story;
		private int step;
		private int eventOfStep;
		private int depth;
		final Map<Integer, float[]> walkedFrom = new HashMap<>();
		private final Map<CUnit, Integer> hiddenSince = new HashMap<>();
		final TreeSet<String> seen = new TreeSet<>();

		Land(final int seed) {
			this(seed, false);
		}

		Land(final int seed, final boolean free) {
			this.seed = seed;
			this.free = free;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER.replace("type=mechanical", "type=_").replace("fused=2", "fused=1")
					+ "\nacquire=0\ncargoSize=1\nbldtm=1\nraise=1\n";
			final String worker = unit + "type=peon\nBuilds=x0b5\nabilList=";
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
					+ "\ntype=mechanical\npathTex=own4\nHP=900\nrace=human\ndeath=2\nregenType=always\nregenHP=0.5\n"
					+ "goldcost=60\nlumbercost=20\nbldtm=2\nreptm=2\ngoldRep=60\nlumberRep=20\n";
			final String all = "[x001]" + unit + "[x002]" + worker + "Ahar,Arep,Amil\n[x00m]" + unit + "abilList=Amil\n[x00p]"
					+ worker.replace("race=human", "race=orc") + "Ahar,Arep\n[x003]" + worker.replace("race=human", "race=undead")
					+ "Aaha,Auns,Alam\n[ushd]" + unit + "[x00v]" + unit + "abilList=Amtc,Amel,Amed\n[x0p1]" + building
					+ "abilList=Asac\n[x005]" + worker.replace("race=human", "race=nightelf") + "Awha\n[x009]" + unit
					+ "weapsOn=0\n[x00c]" + unit + "manaN=9000\nmana0=9000\nHP=6000\nabilList=Aply,Apos,AUsl,AHmt\n[x0z1]"
					+ unit.replace("movetp=foot", "movetp=fly") + "moveHeight=200\nabilList=Acar,Aloa,Adro\n[x00k]" + unit
					+ "abilList=Adev,Advc\n[x0h1]" + building + "type=townhall\nfmade=90\nabilList=Artn,Abtl,Amic\n[x0b5]" + building
					+ "fmade=4\n[x0u1]" + building + "abilList=Abun,Astd\n[x0r1]" + building
					+ "type=ancient\nTrains=x001,x005\nabilList=Aro9,Aent,Aeat\nmovetp=foot\nspd=200\nturnRate=0.5\npropWin=60\nweapsOn=1\n"
					+ "atkType1=normal\ncool1=1\ndmgplus1=5\ndice1=1\nsides1=3\nrangeN1=90\ntargs1=ground,tree\n[x0m1]" + building
					+ "abilList=Agld\nrace=commoner\n[x0m2]" + building + "abilList=Abgm\n[x0m3]" + building
					+ "fused=1\nfmade=2\nbldtm=1\nabilList=Aegm,Aenc,Aloa\n";
			return this.free ? all.replaceAll("(gold|lumber)(cost|Rep)=\\d+", "$1$2=0") : all;
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}

		@Override
		String misc() {
			return "FoodCeiling=200\n";
		}

		private static String ability(final String id, final String code, final String... data) {
			return "[" + id + "]\ncode=" + code + "\nlevels=1\n" + String.join("\n", data) + "\n"
					+ "targs1=ground,air,structure,friend,enemy,self,player,neutral,organic,mechanical,tree,vuln,invu,nonhero\n";
		}

		@Override
		String abilities() {
			return ability("Auns", "Auns", "Rng1=100", "DataA1=0.5", "DataB1=300")
					+ ability("Alam", "Alam", "Rng1=100", "UnitID1=ushd", "Dur1=2", "HeroDur1=2", "DataA1=ushd")
					+ ability("Asac", "Asac", "Rng1=100", "UnitID1=ushd", "Dur1=2", "HeroDur1=2", "DataA1=ushd")
					+ ability("Amtc", "Amtc", "DataA1=5", "Dur1=0.3", "Rng1=100").replace("targs1=", "targs1=dead,")
					+ ability("Amel", "Amel", "Rng1=100", "Area1=900").replace("targs1=", "targs1=dead,") + ability("Amed", "Amed")
					+ ability("Ahar", "Ahar", "DataA1=1", "DataB1=10", "DataC1=5", "Rng1=116", "Dur1=0.5")
					+ ability("Artn", "Artn", "DataA1=1", "DataB1=1") + ability("Aaha", "Aaha", "Rng1=250", "Dur1=0.5")
					+ ability("Awha", "Awha", "DataA1=5", "Dur1=0.9", "Rng1=60")
					+ ability("Agld", "Agld", "DataA1=300", "DataB1=0.6", "DataC1=1")
					+ ability("Abgm", "Abgm", "DataA1=10", "DataB1=0.7", "DataC1=5", "DataD1=200")
					+ ability("Aegm", "Aegm", "DataA1=10", "DataB1=0.4")
					+ ability("Aenc", "Aenc", "DataA1=5", "Rng1=300", "Dur1=0.5") + ability("Aent", "Aent", "Rng1=900", "UnitID1=x0m3")
					+ ability("Aro9", "Aroo", "DataA1=1", "DataB1=1", "DataC1=1", "DataD1=1", "Dur1=0.6", "HeroDur1=0.6")
					+ ability("Aeat", "Aeat", "DataA1=0.5", "DataB1=0.5", "DataC1=300", "Dur1=3", "HeroDur1=3", "Rng1=60")
					+ ability("Acar", "Acar", "DataA1=5", "Dur1=0.4", "Rng1=150", "Area1=250") + ability("Aloa", "Aloa", "Rng1=250")
					+ ability("Adro", "Adro", "Rng1=250", "Dur1=0.3") + ability("Abun", "Abun", "DataA1=4", "Dur1=0.4", "Rng1=300")
					+ ability("Astd", "Astd") + ability("Abtl", "Abtl", "DataA1=x0u1", "Area1=1500")
					+ ability("Arep", "Arep", "Rng1=100", "DataA1=0.35", "DataB1=1.5", "DataC1=0.15", "DataD1=0.6")
					+ ability("Amil", "Amil", "Dur1=4", "HeroDur1=4", "Cast1=0.1", "Area1=2000", "Rng1=2000", "UnitID1=x00m",
							"DataA1=x002", "DataB1=x00m", "BuffID1=Bx01")
					+ ability("Amic", "Amic", "Area1=2000", "Rng1=2000")
					+ ability("Aply", "Aply", "Rng1=900", "Dur1=3", "HeroDur1=3", "Cast1=0.1", "DataA1=9", "DataB1=x009",
							"DataC1=x009", "DataD1=x009", "DataE1=x009", "BuffID1=Bply")
					+ ability("AUsl", "AUsl", "Rng1=900", "Dur1=2", "HeroDur1=2", "Cast1=0.1", "DataA1=0.5", "BuffID1=BUsl")
					+ ability("Apos", "Apos", "Rng1=900", "Dur1=0.5", "HeroDur1=0.5", "Cast1=0.1", "DataA1=9", "BuffID1=Bpos,Bpoc")
					+ ability("AHmt", "AHmt", "Rng1=9000", "Cast1=0.1", "DataA1=9", "DataB1=0.6", "DataC1=1", "Area1=500")
					+ ability("Adev", "Adev", "Rng1=200", "DataA1=9") + ability("Advc", "Advc", "DataA1=1", "DataB1=5", "DataC1=9");
		}

		private CUnit put(final String type, final int player, final float x, final float y) {
			final CUnit unit = this.story.place(type, player, x, y);
			if (player < 2) {
				final CPlayer owner = this.story.game.getPlayer(player);
				owner.setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
				owner.setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
				owner.addTechtreeUnlocked(this.story.game, unit.getTypeId());
			}
			return unit;
		}

		@Override
		void placed(final ContinuedGame game) {
			this.story = game;
			TestObjects.set(game, "said", new ArrayList<String>() {
				@Override
				public boolean add(final String line) {
					super.add(line);
					inEvent();
					return true;
				}
			});
			for (int i = 0; i < 24; i++) {
				game.game.createDestructable(War3ID.fromString("xt01"), 2300 + ((i % 8) * 128), 1700 + ((i / 8) * 192), 0, 1, 0);
			}
		}

		private void build() {
			for (int player = 0; player < 2; player++) {
				final float y = 700 + (player * 2400);
				this.story.game.getPlayer(player).setGold(5000);
				this.story.game.getPlayer(player).setLumber(5000);
				put("x0h1", player, 800, y);
				put("x0h1", player, 1900, y);
				put("x0u1", player, 1100, y + 300);
				put("x0p1", player, 600, y + 500);
				put("x0r1", player, 2200, y + 300);
				put("x0r1", player, 2500, y + 300);
				put("x0m1", PASSIVE, 1350, y);
				put("x0m1", PASSIVE, 2500, y);
				final CUnit beneath = put("x0m1", PASSIVE, 3000, y);
				put("x0m2", player, 3000, y).getOverlayedGoldMineData().setParentMine(beneath, beneath.getGoldMineData());
				beneath.setHidden(true);
				beneath.setPaused(true, this.story.game);
				final String[] units = { "x002", "x002", "x002", "x00p", "x00p", "x003", "x003", "x005", "x005", "x005", "x001",
						"x001", "x00k", "x0z1", "x0z1", "x00c", "x00v" };
				for (int i = 0; i < units.length; i++) {
					put(units[i], player, 1300 + ((i % 8) * 90), (y + 420) + ((i / 8) * 90));
				}
			}
		}

		static boolean isThere(final CUnit unit) {
			return !unit.isDead() && !unit.isRemovedFromGame() && !unit.isRemovalPending();
		}

		List<CUnit> all(final Predicate<CUnit> which) {
			final List<CUnit> found = new ArrayList<>();
			for (final CUnit unit : this.story.game.getUnitsIncludingNew()) {
				if (isThere(unit) && which.test(unit)) {
					found.add(unit);
				}
			}
			return found;
		}

		private CUnit any(final Random random, final Predicate<CUnit> which) {
			final List<CUnit> found = all(which);
			return found.isEmpty() ? null : found.get(random.nextInt(found.size()));
		}

		private static Predicate<CUnit> of(final int player, final String types) {
			return unit -> ((player < 0) || (unit.getPlayerIndex() == player)) && unit.getTypeId().toString().matches(types);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			this.story = game;
			this.step = step;
			this.eventOfStep = 0;
			if (step == 1) {
				build();
			}
			if ((step >= FIRST) && (step <= LAST)) {
				final Random random = new Random((this.seed * 1000003L) + step);
				random.nextInt();
				for (int i = random.nextInt(3); i > 0; i--) {
					act(random);
				}
			}
			if (step == QUIET) {
				for (final CUnit caster : all(of(-1, "x00c"))) {
					caster.kill(game.game);
				}
				for (final CUnit unit : all(any -> any.getPlayerIndex() < 2)) {
					unit.setPaused(false, game.game);
				}
				for (final CUnit unit : all(of(-1, "x0z1|x0u1"))) {
					unit.order(game.game, unit.isBuilding() ? OrderIds.standdown : OrderIds.unloadall,
							unit.isBuilding() ? null : new AbilityPointTarget(unit.getX(), unit.getY()));
				}
			}
			if (step == WALK) {
				this.walkedFrom.clear();
				for (final CUnit unit : all(any -> isFree(any) && (any.getSpeed() > 0))) {
					this.walkedFrom.put(unit.getHandleId(), new float[] { unit.getX(), unit.getY() });
					unit.order(game.game, OrderIds.move, new AbilityPointTarget(1600, 2048));
				}
			}
		}

		private void inEvent() {
			this.eventOfStep++;
			if ((this.depth > 0) || (this.step < FIRST) || (this.step > LAST)) {
				return;
			}
			final Random random = new Random((this.seed * 7919L) + (this.step * 131L) + (this.eventOfStep * 31L));
			random.nextInt();
			if (random.nextInt(12) == 0) {
				this.depth++;
				act(random);
				this.depth--;
				this.seen.add("something in an event");
			}
		}

		/** Somebody of a player that no mine, building or carrier holds. */
		static boolean isFree(final CUnit unit) {
			return (unit.getPlayerIndex() < 2) && !unit.isBuilding() && !unit.isHidden() && !unit.isPaused() && !unit.isLoaded();
		}

		private void act(final Random random) {
			final CSimulation game = this.story.game;
			final int player = random.nextInt(2);
			final int chance = random.nextInt(100);
			if (chance < 30) {
				carry(random, player);
			}
			else if (chance < 55) {
				work(random, player);
			}
			else if (chance < 68) {
				tree(random, player);
			}
			else if (chance < 84) {
				cast(random, player);
			}
			else {
				befall(random, any(random, of(player, random.nextInt(3) == 0 ? CARRIERS : random.nextInt(3) == 0 ? "x0.." : "x00.")),
						player);
			}
		}

		private AbilityPointTarget somewhere(final Random random) {
			return new AbilityPointTarget(300 + random.nextInt(3300), 300 + random.nextInt(3300));
		}

		private void carry(final Random random, final int player) {
			final CSimulation game = this.story.game;
			final CUnit carrier = any(random, of(player, "x0z1|x0u1|x0z1"));
			final CUnit one = any(random, of(player, "x00[1235pm]"));
			if ((carrier == null) || (one == null)) {
				return;
			}
			final boolean queued = random.nextInt(3) == 0;
			switch (random.nextInt(9)) {
			case 8:
				final CUnit wagon = any(random, of(player, "x00v"));
				if (wagon != null) {
					wagon.order(game, random.nextInt(4) == 0 ? OrderIds.unloadallcorpses : OrderIds.loadcorpse, null, queued);
				}
				break;
			case 0:
			case 1:
				carrier.order(game, OrderIds.load, one, queued);
				break;
			case 2:
				for (final CUnit unit : all(of(player, "x00[1235pm]"))) {
					if (unit.distance(carrier) < 600) {
						unit.order(game, OrderIds.smart, carrier, queued);
					}
				}
				break;
			case 3:
				carrier.order(game, OrderIds.unloadall, somewhere(random), queued);
				break;
			case 4:
				final CUnit inside = any(random, unit -> unit.getLoadedIn() == carrier);
				if (inside != null) {
					carrier.order(game, OrderIds.unload, inside, queued);
				}
				break;
			case 5:
				for (final CUnit hall : all(of(player, "x0h1"))) {
					hall.order(game, OrderIds.battlestations, null);
				}
				break;
			case 6:
				if (carrier.isBuilding()) {
					carrier.order(game, OrderIds.standdown, null);
				}
				else {
					carrier.order(game, OrderIds.move, somewhere(random), queued);
				}
				break;
			default:
				final CUnit devourer = any(random, of(player, "x00k"));
				final CUnit victim = any(random, of(1 - player, "x00[1235pmc]"));
				if ((devourer != null) && (victim != null)) {
					devourer.order(game, OrderIds.devour, victim);
				}
				break;
			}
		}

		private void work(final Random random, final int player) {
			final CSimulation game = this.story.game;
			final CUnit worker = any(random, of(player, WORKERS));
			if (worker == null) {
				return;
			}
			final boolean queued = random.nextInt(3) == 0;
			final AbilityTarget goal;
			switch (random.nextInt(9)) {
			case 7:
				final CUnit unsummoner = any(random, of(player, "x003"));
				final CUnit unwanted = any(random, of(player, "x0b5|x0u1|x0z1|x0r1|x0m2"));
				if ((unsummoner != null) && (unwanted != null)) {
					unsummoner.order(game, OrderIds.unsummon, unwanted, queued);
				}
				return;
			case 8:
				final CUnit victim = any(random, of(player, "x003"));
				final CUnit pit = any(random, of(player, "x0p1"));
				if ((victim != null) && (pit != null)) {
					if (random.nextBoolean()) {
						pit.order(game, OrderIds.sacrifice, victim);
					}
					else {
						victim.order(game, OrderIds.requestsacrifice, pit, queued);
					}
				}
				return;
			case 0:
			case 1:
				goal = any(random, of(-1, "x0m[123]"));
				break;
			case 2:
				goal = game.getDestructables().isEmpty() ? null
						: game.getDestructables().get(random.nextInt(game.getDestructables().size()));
				break;
			case 3:
				worker.order(game, War3ID.fromString("x0b5").getValue(),
						new AbilityPointTarget(64 * (6 + random.nextInt(48)), 64 * (6 + random.nextInt(48))), queued);
				return;
			case 4:
				worker.order(game, OrderIds.returnresources, null, queued);
				return;
			case 5:
				for (final CUnit peasant : all(of(player, "x002|x00m"))) {
					peasant.order(game, peasant.getTypeId().toString().equals("x002") ? OrderIds.militia : OrderIds.militiaoff, null);
				}
				return;
			default:
				final CUnit site = any(random, unit -> (unit.getPlayerIndex() == player) && unit.isConstructing());
				if ((site != null) && random.nextBoolean()) {
					site.order(game, OrderIds.cancel, null);
					return;
				}
				goal = any(random, of(player, "x0.."));
				break;
			}
			if (goal != null) {
				worker.order(game, OrderIds.smart, goal, queued);
			}
		}

		private void tree(final Random random, final int player) {
			final CSimulation game = this.story.game;
			final CUnit tree = any(random, of(player, "x0r1"));
			if (tree == null) {
				return;
			}
			final boolean queued = random.nextInt(3) == 0;
			switch (random.nextInt(7)) {
			case 0:
			case 1:
				tree.order(game, OrderIds.unroot, null, queued);
				break;
			case 2:
				tree.order(game, OrderIds.root, new AbilityPointTarget(64 * (6 + random.nextInt(48)), 64 * (6 + random.nextInt(48))),
						queued);
				break;
			case 3:
			case 4:
				if (!game.getDestructables().isEmpty()) {
					tree.order(game, OrderIds.eattree,
							game.getDestructables().get(random.nextInt(game.getDestructables().size())), queued);
				}
				break;
			case 5:
				final CUnit mine = any(random, unit -> unit.getTypeId().toString().equals("x0m1") && !unit.isHidden());
				if (mine != null) {
					tree.order(game, OrderIds.entangle, mine, queued);
				}
				break;
			default:
				if (random.nextBoolean()) {
					tree.order(game, War3ID.fromString(random.nextBoolean() ? "x001" : "x005").getValue(), null);
				}
				else {
					tree.order(game, OrderIds.move, somewhere(random), queued);
				}
				break;
			}
		}

		private void cast(final Random random, final int player) {
			final CUnit caster = any(random, of(player, "x00c"));
			if (caster == null) {
				return;
			}
			final int what = random.nextInt(4);
			final CUnit goal = any(random, of(what == 3 ? player : random.nextInt(2),
					what == 3 ? "x0h1" : random.nextBoolean() ? CARRIERS : "x00."));
			if (goal != null) {
				caster.order(this.story.game, new int[] { OrderIds.polymorph, OrderIds.sleep, OrderIds.possession,
						OrderIds.massteleport }[what], goal);
			}
		}

		private void befall(final Random random, final CUnit unit, final int player) {
			if (unit == null) {
				return;
			}
			final CSimulation game = this.story.game;
			switch (random.nextInt(9)) {
			case 0:
				unit.kill(game);
				break;
			case 1:
				game.removeUnit(unit);
				break;
			case 2:
			case 3:
				unit.changeOwner(game, 1 - player, true);
				break;
			case 4:
				unit.setPaused(!unit.isPaused(), game);
				break;
			case 5:
			case 6:
				final StateModBuff stun = new StateModBuff(StateModBuffType.STUN, 1);
				unit.addStateModBuff(stun);
				unit.computeUnitState(game, StateModBuffType.STUN);
				unit.removeStateModBuff(stun);
				unit.computeUnitState(game, StateModBuffType.STUN);
				break;
			case 7:
				unit.setLife(game, unit.getMaximumLife() * 0.1f);
				break;
			default:
				if (!unit.isBuilding() && !unit.isHidden()) {
					final AbilityPointTarget place = somewhere(random);
					unit.setPointAndCheckUnstuck(place.x, place.y, game);
				}
				break;
			}
		}

		/** What is wrong with the gold: none comes from nowhere, and only what ends loses what it had. */
		String goldFaults() {
			int now = this.story.game.getPlayer(0).getGold() + this.story.game.getPlayer(1).getGold();
			final Map<CUnit, Integer> had = new HashMap<>(this.goldOf);
			this.goldOf.clear();
			for (final CUnit unit : living()) {
				// Who takes up arms leaves its load behind, and who cuts wood its gold.
				boolean leaves = unit.getTypeId().toString().equals("x00m");
				int own = unit.getTypeId().toString().equals("x0m1") ? unit.getGoldMineData().getGold() : 0;
				for (final CAbilityHarvest harvest : unit.getAbilities().stream().filter(CAbilityHarvest.class::isInstance)
						.map(CAbilityHarvest.class::cast).toList()) {
					leaves |= harvest.getCarriedResourceType() == ResourceType.LUMBER;
					own += harvest.getCarriedResourceType() == ResourceType.GOLD ? harvest.getCarriedResourceAmount() : 0;
				}
				this.goldOf.put(unit, own);
				if (!leaves) {
					had.remove(unit);
				}
				now += own;
			}
			if ((this.story.game.getPlayer(0).getGold() + this.story.game.getPlayer(1).getGold()) > 10000) {
				this.seen.add("gold brought home");
			}
			final int lost = had.values().stream().mapToInt(Integer::intValue).sum();
			final int before = this.gold;
			this.gold = now;
			return (before == 0) || ((now <= before) && (now >= (before - lost))) ? ""
					: "gold " + before + " became " + now + " while " + lost + " was lost; ";
		}

		/** One removed in an event is in the game until the next step. */
		private List<CUnit> living() {
			final List<CUnit> living = new ArrayList<>();
			for (final CUnit unit : this.story.game.getUnitsIncludingNew()) {
				if (!unit.isDead() && !unit.isRemovedFromGame()) {
					living.add(unit);
				}
			}
			return living;
		}

		/** What is wrong now with the books and with those inside. */
		String faults(final int step) {
			final CSimulation game = this.story.game;
			final StringBuilder faults = new StringBuilder();
			for (int player = 0; player < 2; player++) {
				TownsByChanceTest.Town.countPlayer(faults, game, player, COUNTED, IN_WORK);
			}
			final Map<CUnit, Integer> inside = new HashMap<>();
			final Set<CUnit> devoured = new HashSet<>();
			for (final CUnit unit : living()) {
				final CAbilityCargoHold hold = unit.getCargoData();
				if ((hold != null) && unit.isLoaded() && (hold.getCargoCount() > 0)) {
					this.seen.add("a full carrier inside another");
				}
				for (int i = 0; (hold != null) && (i < hold.getCargoCount()); i++) {
					final CUnit held = hold.getUnit(i);
					if (hold instanceof CAbilityCargoHoldCorpses) {
						this.seen.add("corpses");
						if (!held.isDead() || held.isRemovedFromGame() || (held.getLoadedIn() != unit)) {
							faults.append(name(held)).append(" is no corpse of ").append(name(unit)).append("; ");
						}
						continue;
					}
					inside.merge(held, 1, Integer::sum);
					this.seen.add(held.getTypeId() + " in " + unit.getTypeId());
					if (held.getLoadedIn() != unit) {
						faults.append(name(held)).append(" in the list of ").append(name(unit)).append("; ");
					}
				}
				final CAbilityDevourCargo stomach = unit.getFirstAbilityOfType(CAbilityDevourCargo.class);
				if ((stomach != null) && !stomach.isEmpty()) {
					devoured.add((CUnit) TestObjects.get(stomach, "devouredUnit"));
					this.seen.add("devoured");
				}
				if (unit.isUnitType(CUnitTypeJass.POLYMORPHED)) {
					this.seen.add("polymorphed " + unit.getTypeId());
				}
				this.seen.add(unit.getTypeId().toString() + (unit.getTypeId().toString().equals("x0r1") && !unit.isBuilding() ? " walks" : ""));
			}
			for (final CUnit unit : living()) {
				if (unit.isLoaded() != (inside.getOrDefault(unit, 0) == 1)) {
					faults.append(name(unit)).append(" aboard of ").append(name(unit.getLoadedIn())).append(" is in ")
							.append(inside.getOrDefault(unit, 0)).append(" lists; ");
				}
				if (!unit.isHidden() || unit.isLoaded() || devoured.contains(unit)) {
					this.hiddenSince.remove(unit);
				}
				else {
					this.hiddenSince.putIfAbsent(unit, step);
				}
				if ((unit.isLoaded() || devoured.contains(unit)) && !unit.isHidden()) {
					faults.append(name(unit)).append(" is seen inside; ");
				}
			}
			inside.forEach((unit, times) -> {
				if (unit.isDead() || unit.isRemovedFromGame()) {
					faults.append(name(unit)).append(" is gone and inside; ");
				}
			});
			if (step == END) {
				atTheEnd(faults);
			}
			return faults.toString();
		}

		private void atTheEnd(final StringBuilder faults) {
			final PathingGrid grid = this.story.game.getPathingGrid();
			for (final CUnit unit : all(any -> (any.getPlayerIndex() < 2) && !any.isBuilding() && !any.isLoaded())) {
				final String type = unit.getTypeId().toString();
				if ((END - this.hiddenSince.getOrDefault(unit, END)) > HIDDEN_FOR_GOOD) {
					faults.append(name(unit)).append(" is hidden and nobody holds it; ");
				}
				if (!this.walkedFrom.containsKey(unit.getHandleId())) {
					continue;
				}
				if (type.equals("x00m") || unit.isUnitType(CUnitTypeJass.POLYMORPHED)) {
					faults.append(name(unit)).append(" kept its form; ");
				}
				if (unit.isPaused() && !unit.isHidden()) {
					faults.append(name(unit)).append(" is paused; ");
				}
				final float[] from = this.walkedFrom.get(unit.getHandleId());
				if ((from != null) && !unit.isHidden() && (unit.distance(from[0], from[1]) < 60)
						&& (unit.distance(1600, 2048) > 500)) {
					faults.append(name(unit)).append(" stays at ").append(unit.getX()).append(",").append(unit.getY()).append(" on ")
							.append(grid.isPathable(unit.getX(), unit.getY(), unit.getMovementType(),
									unit.getUnitType().getCollisionSize()) ? "free" : "closed")
							.append(" ground; ");
				}
			}
		}

		static String name(final CWidget widget) {
			return widget instanceof CUnit ? ((CUnit) widget).getTypeId() + " #" + widget.getHandleId() + " ("
					+ (((CUnit) widget).getCurrentBehavior() == null ? "-"
							: ((CUnit) widget).getCurrentBehavior().getClass().getSimpleName())
					+ ")" : "nothing";
		}
	}

	static IntStream seeds() {
		final int more = Integer.getInteger("carriers.seeds", 0);
		return more > 0 ? IntStream.range(0, more) : IntStream.concat(IntStream.range(0, 14), IntStream.of(184, 251));
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void whoLivesIsInsideOrOutside(final int seed) throws IOException {
		final Land land = new Land(seed);
		final ContinuedGame game = new ContinuedGame(land);
		for (int step = 3; step <= END; step++) {
			game.playTo(step);
			assertEquals("", land.faults(step), "step " + step);
		}
		game.close();
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void theyGoOnAfterASave(final int seed) throws IOException {
		assertEquals("", ContinuedGame.differences(new Land(seed), 13 + (seed % 40), LAST + 60, 61, END));
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void goldOnlyComesOutOfMines(final int seed) throws IOException {
		final Land land = new Land(seed, true);
		final ContinuedGame game = new ContinuedGame(land);
		for (int step = 3; step <= END; step++) {
			game.playTo(step);
			assertEquals("", land.goldFaults(), "step " + step);
		}
		game.close();
	}

	@Test
	void everythingHappens() throws IOException {
		final TreeSet<String> seen = new TreeSet<>();
		for (int seed = 0; seed < 16; seed++) {
			final Land land = new Land(seed, (seed % 2) == 0);
			final ContinuedGame game = new ContinuedGame(land);
			for (int step = 3; step <= QUIET; step += 3) {
				game.playTo(step);
				land.faults(step);
				if (land.free) {
					land.goldFaults();
				}
			}
			seen.addAll(land.seen);
			game.close();
		}
		assertTrue(seen.containsAll(List.of("gold brought home", "something in an event", "corpses", "ushd", "devoured", "polymorphed x002", "polymorphed x0z1", "x0r1 walks",
				"x00m", "x0m3", "x0b5", "x001 in x0z1", "x00p in x0u1", "x005 in x0m3")), seen.toString());
	}
}
