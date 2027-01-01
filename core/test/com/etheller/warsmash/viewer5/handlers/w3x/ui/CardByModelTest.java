package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PickupWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandButtonModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModelBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/**
 * Every button of the card, its place, look, costs, key and tip, against what the tables of the units say, while the
 * units change at random in every step. The places of the buttons are drawn by lot, so that many want the same one.
 */
class CardByModelTest {
	private static final int SEEDS = 40;
	private static final int STEPS = 250;
	private static final String BUILDING = String.join("\n", "isbldg=1", "HP=900", "defType=fort", "collision=72",
			"sight=900", "nsight=900", "targType=structure", "type=mechanical", "pathTex=own4", "race=human");
	private static final String UNITS = String.join("\n", "", "[Xh02]", "FIGHTER", "acquire=0", "STR=22", "AGI=13",
			"INT=17", "Primary=STR", "manaN=100", "mana0=100", "Propernames=First", "nameCount=1", "abilList=",
			"heroAbilList=AHtb,AHhb", "goldcost=425", "lumbercost=100", "fused=5", "[xw02]", "FIGHTER", "acquire=0",
			"Builds=xb01,xb05", "[xs02]", "FIGHTER", "acquire=0", "manaN=100", "mana0=100", "abilList=Ahea", "[xf05]",
			"FIGHTER", "acquire=0", "goldcost=135", "lumbercost=0", "fused=2", "Requires=xb05", "[xb03]", BUILDING,
			"Trains=Xh02,xf01,xf05", "Researches=Rx01", "[xb05]", BUILDING, "goldcost=160", "lumbercost=60",
			"Requires=xb01", "[xb06]", BUILDING, "Researches=Rx02",
			"Sellitems=xs21,xs22", "[xb07]", BUILDING, "abilList=Aneu", "Sellitems=xs21,xs23", "[xf06]", "FIGHTER", "acquire=0",
			"abilList=AInv", "");
	private static final String ITEMS = String.join("\n", "", "[xs21]", "HP=75", "goldcost=30", "lumbercost=4", "stockMax=3",
			"stockRegen=9000", "stockStart=0", "[xs22]", "HP=75", "goldcost=7", "stockMax=3", "stockRegen=9000",
			"stockStart=0", "[xs23]", "HP=75", "goldcost=9", "stockMax=3", "stockRegen=2", "stockStart=0", "");
	/** The steps after which the shop has one more of the ware that comes back soon. */
	private static final int RESTOCK = Math.round(2 / WarsmashConstants.SIMULATION_STEP_TIME);
	private static final int CREEPS = 12;
	private static final int NEUTRAL = 15;
	private static final String ABILITIES = String.join("\n", "", "[AHtb]", "code=AHtb", "levels=3", "Cost1=75",
			"Cost2=75", "Cost3=75", "Cool1=2", "Cool2=2", "Cool3=2", "Rng1=600", "Rng2=600", "Rng3=600",
			"targs1=ground,enemy", "targs2=ground,enemy", "targs3=ground,enemy", "DataA1=1", "DataA2=1", "DataA3=1",
			"Dur1=1", "Dur2=1", "Dur3=1", "HeroDur1=1", "HeroDur2=1", "HeroDur3=1", "reqLevel=1", "levelSkip=2",
			"BuffID1=BPSE", "BuffID2=BPSE", "BuffID3=BPSE", "[AHhb]", "code=AHhb", "levels=1", "Cost1=65", "Cool1=1",
			"Rng1=800", "targs1=ground,friend", "DataA1=200", "reqLevel=1", "[Aneu]", "code=Aneu", "levels=1",
			"DataA1=600", "DataB1=1", "DataC1=1", "DataD1=1");
	private static final String[] TYPES = { "Xh02", "xw02", "xs02", "xb03", "xf01", "xb06" };

	private final Set<String> reached = new TreeSet<>();

	private static final class Button {
		private final String id;
		private final IconUI icon;
		private final int cost;
		private boolean grey;
		/** The steps until it is ready again. */
		private int waits;
		private int number = -1;
		private String tip;
		private String requires = "";

		private Button(final String id, final IconUI icon, final int cost) {
			this.id = id;
			this.icon = icon;
			this.cost = cost;
			this.tip = icon.getToolTip();
		}
	}

	private final class Play {
		private final Random random;
		private final PickupWorld world = new PickupWorld(UNITS, ITEMS, ABILITIES);
		private final CSimulation game = this.world.game();
		private final List<CUnit> units = new ArrayList<>();
		private final Map<String, IconUI> icons = new HashMap<>();
		private final CommandCardModelBuilder builder;
		private final CommandCardModel card = new CommandCardModel();
		/** When a skill of a unit is ready again. */
		private final Map<String, Integer> ready = new HashMap<>();
		private final Map<String, Integer> stock = new HashMap<>();
		private final CUnit buyer;
		private final CUnit shop;
		/** What the neutral shop has of the ware that comes back soon, and the step of the next one, -1 for none. */
		private int left = 3;
		private int restock = -1;

		private Play(final int seed) throws IOException {
			this.random = new Random(seed);
			final FrameTemplateEnvironment texts = new FrameTemplateEnvironment();
			texts.addDecoratedString("REQUIRESTOOLTIP", "Requires:");
			texts.addDecoratedString("REQUIRESNEARPATRON", "somebody");
			texts.addDecoratedString("INFOPANEL_LEVEL", "Level %u");
			texts.addDecoratedString("COOLDOWNSTOCKTOOLTIP", "Not yet.");
			this.builder = new CommandCardModelBuilder(pictures(), texts);
			for (int i = 0; i < TYPES.length; i++) {
				this.units.add(this.world.unit(TYPES[i], 0, 500 + (i * 300), 900));
			}
			this.units.add(this.world.unit("Xh02", 1, 800, 1500));
			this.units.add(this.world.unit("xb03", 1, 1500, 1500));
			for (final String type : new String[] { "Xh02", "xs02" }) {
				final CUnit illusion = this.world.unit(type, 0, 600, 1800);
				illusion.makeIllusion(this.game, 1, 1, War3ID.fromString("BIil"));
				this.units.add(illusion);
			}
			this.units.add(this.world.unit("xs02", CREEPS, 1100, 1800));
			this.shop = this.world.unit("xb07", NEUTRAL, 3000, 3000);
			this.units.add(this.shop);
			this.buyer = this.world.unit("xf06", 0, 2700, 3000);
			this.world.steps(1);
		}

		private IconUI icon(final String name) {
			return this.icons.computeIfAbsent(name, key -> new IconUI(new IconTexture(null, key),
					new IconTexture(null, "dark " + key), this.random.nextInt(5), this.random.nextInt(4) - 1, "tip " + key,
					"text " + key, (char) ('A' + this.random.nextInt(26))));
		}

		private UnitIconUI unitIcon(final String name) {
			final IconUI icon = icon(name);
			return new UnitIconUI(new IconTexture(null, name), new IconTexture(null, "dark " + name),
					icon.getButtonPositionX(), icon.getButtonPositionY(), icon.getToolTip(), icon.getUberTip(),
					icon.getHotkey(), "", "");
		}

		private AbilityDataUI pictures() {
			final AbilityDataUI pictures = TestObjects.allocate(AbilityDataUI.class);
			for (final Field field : AbilityDataUI.class.getDeclaredFields()) {
				if (Map.class.isAssignableFrom(field.getType())) {
					TestObjects.set(pictures, field.getName(), new HashMap<>());
				}
				else if (field.getType() == IconUI.class) {
					TestObjects.set(pictures, field.getName(), icon(field.getName()));
				}
			}
			final Map<War3ID, AbilityUI> abilities = map(pictures, "rawcodeToUI");
			for (final String code : "Ahea AHtb AHhb".split(" ")) {
				final AbilityUI ui = TestObjects.allocate(AbilityUI.class);
				TestObjects.set(ui, "learnIconUI", icon("learn " + code));
				TestObjects.set(ui, "onIconUIs", Collections.nCopies(3, icon(code)));
				TestObjects.set(ui, "offIconUIs", Collections.nCopies(3, icon(code)));
				abilities.put(War3ID.fromString(code), ui);
			}
			final Map<War3ID, UnitIconUI> units = map(pictures, "rawcodeToUnitUI");
			for (final String code : "Xh02 xf01 xf05 xb01 xb05".split(" ")) {
				units.put(War3ID.fromString(code), unitIcon(code));
			}
			final Map<War3ID, List<IconUI>> upgrades = map(pictures, "rawcodeToUpgradeUI");
			upgrades.put(War3ID.fromString("Rx01"), Collections.singletonList(icon("Rx01")));
			upgrades.put(War3ID.fromString("Rx02"), Arrays.asList(icon("Rx02 0"), icon("Rx02 1"), icon("Rx02 2")));
			final Map<War3ID, ItemUI> items = map(pictures, "rawcodeToItemUI");
			for (final String code : "xs21 xs22 xs23".split(" ")) {
				items.put(War3ID.fromString(code), new ItemUI(icon(code), "", "", ""));
			}
			return pictures;
		}

		@SuppressWarnings("unchecked")
		private <T> Map<War3ID, T> map(final AbilityDataUI pictures, final String name) {
			return (Map<War3ID, T>) TestObjects.get(pictures, name);
		}

		private String change() {
			final CUnit unit = this.units.get(this.random.nextInt(this.units.size()));
			switch (this.random.nextInt(16)) {
			case 0:
				unit.setMana(this.random.nextInt(2) * unit.getMaximumMana());
				return "mana";
			case 1:
				unit.setPaused(this.random.nextInt(3) == 0, this.game);
				return "pause";
			case 2: {
				final CAbility heal = ability(unit, "Ahea");
				if (heal instanceof CAutocastAbility) {
					((CAutocastAbility) heal).setAutoCastOn(this.game, unit, this.random.nextBoolean(), false);
				}
				return "autocast";
			}
			case 3:
				this.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, this.random.nextBoolean());
				return "share";
			case 4:
				if ((unit.getHeroData() != null) && !unit.isIllusion()) {
					unit.getHeroData().setSkillPoints(this.random.nextInt(3));
					final War3ID skill = War3ID.fromString(this.random.nextBoolean() ? "AHtb" : "AHhb");
					if ((unit.getHeroData().getSkillPoints() > 0) && (unit.getAbilityLevel(skill) == 0)) {
						unit.getHeroData().selectHeroSkill(this.game, unit, skill);
					}
				}
				return "skill";
			case 5: {
				// What the trained units ask for comes and goes.
				final String needed = this.random.nextBoolean() ? "xb01" : "xb05";
				final CUnit there = standing(unit.getPlayerIndex(), needed);
				if (there != null) {
					there.kill(this.game);
				}
				else {
					this.world.unit(needed, unit.getPlayerIndex(), 600 + (this.random.nextInt(6) * 300), 2200);
					// The units of this world are put there without being counted.
					this.game.getPlayer(unit.getPlayerIndex()).addTechtreeUnlocked(this.game, War3ID.fromString(needed));
				}
				return "building";
			}
			case 6:
			case 7: {
				final String code = new String[] { "AHtb", "AHhb", "Ahea" }[this.random.nextInt(3)];
				if (ability(unit, code) != null) {
					final int steps = this.random.nextInt(60);
					unit.beginCooldown(this.game, War3ID.fromString(code), steps * WarsmashConstants.SIMULATION_STEP_TIME);
					this.ready.put(unit.getHandleId() + code, this.game.getGameTurnTick() + steps);
				}
				return "cooldown";
			}
			case 8:
			case 9:
				for (final CUnit shop : this.units) {
					if (shop.getTypeId().toString().equals("xb06")) {
						final CAbilitySellItems goods = goods(shop);
						final War3ID item = War3ID.fromString(this.random.nextBoolean() ? "xs21" : "xs22");
						final int stock = this.random.nextInt(4);
						goods.addToStock(this.game, item, stock, 3);
						this.stock.put(item.toString(), stock);
					}
				}
				return "stock";
			case 10:
				this.game.getPlayer(0).setTechtreeUnlocked(this.game, War3ID.fromString("Rx02"), this.random.nextInt(4));
				return "research";
			case 11:
				this.buyer.setPointAndCheckUnstuck(this.random.nextBoolean() ? 2700 : 500, 3000, this.game);
				return "buyer";
			case 12:
			case 13:
				this.left = this.random.nextInt(4);
				this.restock = -1;
				goods(this.shop).addToStock(this.game, War3ID.fromString("xs23"), this.left, 3);
				return "neutral stock";
			default:
				return "nothing";
			}
		}

		private CUnit standing(final int player, final String type) {
			for (final CUnit unit : this.game.getUnits()) {
				if ((unit.getPlayerIndex() == player) && !unit.isDead()
						&& unit.getTypeId().equals(War3ID.fromString(type))) {
					return unit;
				}
			}
			return null;
		}

		private CAbility ability(final CUnit unit, final String code) {
			for (final CAbility ability : unit.getAbilities()) {
				if (War3ID.fromString(code).equals(ability.getAlias())) {
					return ability;
				}
			}
			return null;
		}

		private CAbilitySellItems goods(final CUnit shop) {
			for (final CAbility ability : shop.getAbilities()) {
				if (ability instanceof CAbilitySellItems) {
					return (CAbilitySellItems) ability;
				}
			}
			throw new AssertionError(shop.getTypeId());
		}

		/** What the hero can learn next, grey when it has no point for it or is too young. */
		private void learn(final CUnit hero, final String code, final int levels, final List<Button> buttons) {
			final int level = hero.getAbilityLevel(War3ID.fromString(code));
			if (level == levels) {
				return;
			}
			final Button button = new Button("learn " + code, icon("learn " + code), 0);
			button.tip = "tip learn " + code;
			button.number = level + 1;
			if (hero.getHeroData().getSkillPoints() == 0) {
				button.grey = true;
			}
			else if (hero.getHeroData().getHeroLevel() < (1 + (2 * level))) {
				button.grey = true;
				button.requires = "Requires:|n - Level " + (1 + (2 * level)) + "|n|r";
				CardByModelTest.this.reached.add("too young");
			}
			buttons.add(button);
		}

		private Button needing(final Button button, final CUnit unit, final String building) {
			if (standing(unit.getPlayerIndex(), building) == null) {
				button.grey = true;
				button.requires = "Requires:|n - " + this.game.getUnitData().getUnitType(War3ID.fromString(building)).getName()
						+ "|n|r";
			}
			return button;
		}

		/** Who has nobody near the shop sees its wares grey, with what they have to do; nobody sees more of it. */
		private List<Button> neutralShop() {
			final List<Button> buttons = new ArrayList<>();
			if (this.shop.isPaused()) {
				return buttons;
			}
			final boolean near = CAbilityNeutralBuilding.patronOf(this.shop, 0) != null;
			final Button chooser = new Button("" + OrderIds.neutralinteract, icon("neutralInteractUI"), 0);
			chooser.grey = !near;
			chooser.requires = near ? "" : "Requires:|n - somebody|n|r";
			buttons.add(chooser);
			CardByModelTest.this.reached.add(near ? "buyer" : "no buyer");
			for (final String code : new String[] { "xs21", "xs23" }) {
				final Button ware = new Button(code, icon(code), code.equals("xs21") ? 34 : 9);
				ware.number = code.equals("xs21") ? 3 : this.left;
				ware.grey = !near;
				if (!near) {
					ware.requires = "Requires:|n - somebody|n|r";
				}
				if (ware.number == 0) {
					if (near) {
						ware.requires = "|cffaaaaaa|rNot yet.|r|n";
					}
					ware.waits = Math.max(0, this.restock - this.game.getGameTurnTick());
					CardByModelTest.this.reached.add("comes back");
				}
				buttons.add(ware);
			}
			return buttons;
		}

		/** A shop that is paused puts nothing out, and what was due meanwhile comes when it goes on. */
		private void restock() {
			final int step = this.game.getGameTurnTick() - 1;
			if ((this.left == 3) || this.shop.isPaused()) {
				return;
			}
			if (this.restock < 0) {
				this.restock = step + RESTOCK;
			}
			else if (step >= this.restock) {
				this.left++;
				this.restock = this.left < 3 ? step + RESTOCK : -1;
			}
		}

		/** The buttons in the order they take their places. */
		private List<Button> expected(final CUnit unit, final int menu, final boolean group) {
			final List<Button> buttons = new ArrayList<>();
			if (unit.getPlayerIndex() == NEUTRAL) {
				return neutralShop();
			}
			if (unit.getPlayerIndex() == CREEPS) {
				return buttons;
			}
			if ((unit.getPlayerIndex() != 0) && !this.game.getPlayer(1).hasAlliance(0, CAllianceType.SHARED_CONTROL)) {
				return buttons;
			}
			final String type = unit.getTypeId().toString();
			if (unit.isIllusion()) {
				CardByModelTest.this.reached.add("illusion");
			}
			if (menu != 0) {
				buttons.add(new Button("0", icon("cancelUI"), 0));
				if (!unit.isPaused() && (menu == OrderIds.skillmenu)) {
					learn(unit, "AHtb", 3, buttons);
					learn(unit, "AHhb", 1, buttons);
				}
				else if (!unit.isPaused()) {
					buttons.add(new Button("xb01", icon("xb01"), 150));
					buttons.add(needing(new Button("xb05", icon("xb05"), 220), unit, "xb01"));
				}
				return buttons;
			}
			if (unit.isPaused()) {
				return buttons;
			}
			if (type.equals("xb03")) {
				buttons.add(new Button("" + OrderIds.setrally, icon("rallyUI"), 0));
				buttons.add(new Button("Rx01", icon("Rx01"), 60));
				buttons.add(new Button("Xh02", icon("Xh02"), 530));
				buttons.add(new Button("xf01", icon("xf01"), -1));
				buttons.add(needing(new Button("xf05", icon("xf05"), 137), unit, "xb05"));
				return buttons;
			}
			if (type.equals("xb06")) {
				final int level = this.game.getPlayer(0).getTechtreeUnlocked(War3ID.fromString("Rx02"));
				if (level < 3) {
					buttons.add(new Button("Rx02", icon("Rx02 " + level), 90 + (level * 15)));
					CardByModelTest.this.reached.add("level " + level);
				}
				for (final String code : new String[] { "xs21", "xs22" }) {
					final Button ware = new Button(code, icon(code), code.equals("xs21") ? 34 : 7);
					ware.number = this.stock.getOrDefault(code, 3);
					if (ware.number == 0) {
						ware.requires = "|cffaaaaaa|rNot yet.|r|n";
						CardByModelTest.this.reached.add("sold out");
					}
					buttons.add(ware);
				}
				return buttons;
			}
			for (final CAbility ability : unit.getAbilities()) {
				if (unit.isIllusion() && !(ability instanceof CAbilityMove) && !(ability instanceof CAbilityAttack)) {
					continue;
				}
				switch (ability.getClass().getSimpleName()) {
				case "CAbilityMove":
					buttons.add(new Button("" + OrderIds.move, icon("moveUI"), 0));
					buttons.add(new Button("" + OrderIds.holdposition, icon("holdPosUI"), 0));
					buttons.add(new Button("" + OrderIds.patrol, icon("patrolUI"), 0));
					stop(buttons);
					break;
				case "CAbilityAttack":
					if (!unit.getCurrentAttacks().isEmpty() && unit.getCurrentAttacks().get(0).isShowUI()) {
						buttons.add(new Button("" + OrderIds.attack, icon("attackUI"), 0));
						stop(buttons);
					}
					break;
				case "CAbilityHero":
					if (((unit.getAbilityLevel(War3ID.fromString("AHtb")) < 3)
							|| (unit.getAbilityLevel(War3ID.fromString("AHhb")) < 1))
							&& (!group || (unit.getHeroData().getSkillPoints() > 0))) {
						final Button skills = new Button("" + OrderIds.skillmenu, icon("selectSkillUI"), 0);
						skills.number = unit.getHeroData().getSkillPoints() > 0 ? unit.getHeroData().getSkillPoints() : -1;
						buttons.add(skills);
					}
					break;
				case "CAbilityHumanBuild":
					buttons.add(new Button("" + OrderIds.humanbuild, icon("buildHumanUI"), 0));
					break;
				default:
					final String code = String.valueOf(ability.getAlias());
					if (Arrays.asList("Ahea", "AHtb", "AHhb").contains(code)) {
						final Button skill = new Button(code, icon(code), code.equals("Ahea") ? 5 : code.equals("AHtb") ? 75 : 65);
						skill.waits = Math.max(0,
								this.ready.getOrDefault(unit.getHandleId() + code, 0) - this.game.getGameTurnTick());
						if (skill.waits > 0) {
							CardByModelTest.this.reached.add("waits");
						}
						buttons.add(skill);
					}
				}
			}
			return buttons;
		}

		private void stop(final List<Button> buttons) {
			if (buttons.stream().noneMatch(button -> button.id.equals("" + OrderIds.stop))) {
				buttons.add(new Button("" + OrderIds.stop, icon("stopUI"), 0));
			}
		}

		private Map<Integer, String> places(final CUnit unit, final List<Button> buttons) {
			final Map<Integer, String> card = new TreeMap<>();
			for (final Button button : buttons) {
				final int x = button.icon.getButtonPositionX();
				final int y = button.icon.getButtonPositionY();
				final int wanted = (x > 3 ? 0 : x) + (4 * (y < 0 ? 0 : y));
				int place = wanted;
				while (card.containsKey(place) && (place < 12)) {
					place++;
				}
				if (place == 12) {
					place = wanted;
					while (card.containsKey(place)) {
						place--;
					}
				}
				if (place != wanted) {
					CardByModelTest.this.reached.add("moved on");
				}
				card.put(place, look(unit, button));
			}
			return card;
		}

		private String look(final CUnit unit, final Button button) {
			final CAbility ability = button.id.length() == 4 ? ability(unit, button.id) : null;
			final int mana = ability == null ? 0 : button.cost;
			final boolean automatic = (ability instanceof CAutocastAbility) && ((CAutocastAbility) ability).isAutoCastOn();
			if (button.grey) {
				CardByModelTest.this.reached.add("grey");
			}
			if (unit.getMana() < mana) {
				CardByModelTest.this.reached.add("blue");
			}
			if (automatic) {
				CardByModelTest.this.reached.add("automatic");
			}
			// what a fighter costs is the table's own
			final int cost = mana > 0 || button.grey || (button.id.startsWith("xs") && (button.number == 0)) ? 0
					: button.cost < 0 ? this.game.getUnitData().getUnitType(War3ID.fromString(button.id)).getGoldCost()
							+ this.game.getUnitData().getUnitType(War3ID.fromString(button.id)).getLumberCost()
							+ this.game.getUnitData().getUnitType(War3ID.fromString(button.id)).getFoodUsed()
							: button.cost;
			return button.icon.getIconPath() + (button.grey ? " grey" : "") + " costs " + cost + " mana " + mana
					+ (unit.getMana() < mana ? " short" : "") + (automatic ? " automatic" : "") + " number "
					+ button.number + " waits " + button.waits + " key " + button.icon.getHotkey() + " "
					+ button.tip + " " + button.requires + button.icon.getUberTip();
		}

		private Map<Integer, String> shown() {
			final Map<Integer, String> shown = new TreeMap<>();
			for (int i = 0; i < this.card.buttonCount; i++) {
				final CommandButtonModel button = this.card.buttons[i];
				// the time to the next of a ware that hardly comes back is the shop's own
				final boolean goods = button.cooldownTotal > 1000;
				shown.put(button.slot, button.iconPath + (button.enabled ? "" : " grey") + " costs "
						+ (button.goldCost + button.lumberCost + button.foodCost) + " mana " + button.manaCost
						+ (button.shortOfMana ? " short" : "") + (button.autocastOn ? " automatic" : "") + " number "
						+ button.charges + " waits "
						+ (goods ? 0 : Math.round(button.cooldownRemaining / WarsmashConstants.SIMULATION_STEP_TIME)) + " key " + (char) button.hotkey + " " + button.tooltip.title + " "
						+ button.tooltip.body);
			}
			assertEquals(this.card.buttonCount, shown.size());
			return shown;
		}

		private void run(final int seed) {
			for (int step = 0; step < STEPS; step++) {
				final String did = change();
				this.world.steps(1);
				restock();
				for (final CUnit unit : this.units) {
					if (unit.isDead()) {
						continue;
					}
					final String type = unit.getTypeId().toString();
					final int menu = ((step % 2) != 0) || unit.isIllusion() ? 0
							: type.equals("xw02") ? OrderIds.humanbuild : type.equals("Xh02") ? OrderIds.skillmenu : 0;
					final boolean group = (step % 3) == 0;
					this.builder.build(this.game, unit, menu, 0, group, 0, this.card, null);
					assertEquals(places(unit, expected(unit, menu, group)).toString(), shown().toString(),
							"game " + seed + " step " + step + " " + did + " " + unit.getTypeId() + " menu " + menu);
				}
			}
		}
	}

	@Test
	void everyButtonIsWhatTheTablesSay() throws IOException {
		for (int seed = 0; seed < SEEDS; seed++) {
			new Play(seed).run(seed);
		}
		assertEquals("[automatic, blue, buyer, comes back, grey, illusion, level 0, level 1, level 2, moved on, no buyer, sold out, too young, waits]", this.reached.toString());
	}
}
