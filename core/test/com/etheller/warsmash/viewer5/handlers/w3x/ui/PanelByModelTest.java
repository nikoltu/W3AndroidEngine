package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.NoTexture;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.FastNumberFormat;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.BuffUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PickupWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.TooltipModelBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSpellArt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/**
 * What stands in the info panel and in the slots of the items, against what the unit is, has and does, after every step
 * of a game in which bonuses, experience, queues, buildings, passengers, buffs and items come and go at random.
 */
class PanelByModelTest {
	private static final int SEEDS = 60;
	private static final int ACTS = 160;
	private static final int BUFF_PLACES = 8;
	private static final String BUILDING = String.join("\n", "isbldg=1", "HP=900", "defType=fort", "collision=72",
			"sight=900", "nsight=900", "targType=structure", "type=mechanical", "pathTex=own4", "race=human", "def=5");
	private static final String UNITS = String.join("\n", "", "[Xq01]", "FIGHTER", "Name=Keeper", "acquire=0", "STR=22",
			"AGI=13", "INT=17", "Primary=AGI", "manaN=100", "mana0=100", "Propernames=First", "nameCount=1", "abilList=AInv",
			"[xq02]", "FIGHTER", "Name=Axes", "acquire=0", "weapsOn=3", "showUI1=1", "showUI2=1", "atkType2=pierce", "weapTp2=missile", "cool2=1",
			"dmgpt2=0.4", "dmgplus2=30", "dice2=2", "sides2=4", "rangeN2=300", "targs2=air", "upgrades=Rx01", "cargoSize=1",
			"[xq03]", "FIGHTER", "Name=Ship", "acquire=0", "abilList=Acar,Aloa,Adro", "[xq04]", BUILDING, "Name=Hall",
			"Trains=xf01,xq02", "Researches=Rx01", "Upgrade=xq08", "[xq08]", BUILDING, "Name=Keep", "bldtm=5", "[xq05]", "FIGHTER", "Name=Peace", "weapsOn=0", "acquire=0", "manaN=80",
			"mana0=40", "regenMana=1", "cargoSize=1", "type=", "[xq06]", BUILDING, "Name=Farm", "bldtm=4", "fmade=6", "[xq07]", BUILDING,
			"Name=Mine", "abilList=Agld", "");
	private static final String ITEMS = String.join("\n", "", "[xj01]", "HP=75", "Level=1", "abilList=AIhe", "class=Charged",
			"usable=1", "uses=3", "droppable=1", "pawnable=1", "goldcost=100", "[xj02]", "HP=75", "Level=1", "abilList=AIab",
			"class=Permanent", "droppable=0", "goldcost=50", "");
	private static final String ABILITIES = String.join("\n", "", "[AIhe]", "code=AIhe", "levels=1", "Cool1=3",
			"DataA1=150", "[Acar]", "code=Acar", "levels=1", "DataA1=8", "Dur1=0.4", "Rng1=150", "targs1=ground,friend",
			"[Aloa]", "code=Aloa", "levels=1", "Rng1=250", "targs1=ground,friend", "[Adro]", "code=Adro", "levels=1",
			"Rng1=250", "targs1=ground,friend", "[Agld]", "code=Agld", "levels=1", "DataA1=12000", "DataB1=1", "DataC1=1");
	private static final String[] BUFFS = { "Bq01", "Bq02", "Bq03", "Bq04", "Bq05", "Bq06", "Bq07", "Bq08", "Bq09",
			"Bq10" };

	@TempDir
	Path saves;

	private final Set<String> reached = new TreeSet<>();

	private final class Play {
		private final PlayedCard card;
		private final MeleeUI ui;
		private final Random random;
		private final CSimulation game;
		private final List<RenderUnit> units = new ArrayList<>();
		private final List<String> done = new ArrayList<>();
		private final Map<String, IconUI> icons = new HashMap<>();
		private final Map<Texture, String> pictures = new IdentityHashMap<>();

		private Play(final PlayedCard card, final int seed) {
			this.card = card;
			this.ui = card.ui;
			this.random = new Random(seed);
			this.game = card.world.game();
			card.grid();
			pictures();
			frames();
			card.jumpPlaces();
			TestObjects.set(this.ui.minimapPanel, "pingScene", card.stage.viewer.worldScene);
			for (int player = 0; player < 2; player++) {
				this.game.getPlayer(player).setGold(90000);
				this.game.getPlayer(player).setLumber(90000);
				this.game.getPlayer(player).setFoodCap(90);
				this.game.getPlayer(player).setAlliance(1 - player, CAllianceType.PASSIVE, true);
			}
			int place = 0;
			for (final String type : "Xq01 xq02 xq03 xq04 xq05 xq06 xq07 xq02 xq05 xq06 xq02 xq05 xq06 xq02 xq05 xq06 Xq01 xq04 xq02".split(" ")) {
				this.units.add(card.seen(type, place < 15 ? 0 : 1, 300 + ((place % 6) * 200), 400 + ((place++ / 6) * 320)));
			}
			((FrameTemplateEnvironment) TestObjects.get(
					TestObjects.get(this.ui.commands.frames().writer(), "tooltipBuilder"), "templates"))
					.addDecoratedString("UPGRADE_TOOLTIP", "%s %d");
			this.ui.rootFrame.getTemplates().addDecoratedString("INFOPANEL_LEVEL_CLASS", "Level %u %s");
		}

		@SuppressWarnings("unchecked")
		private <T> Map<War3ID, T> map(final String name) {
			final Map<War3ID, T> map = new HashMap<>();
			TestObjects.set(this.card.stage.viewer.getAbilityDataUI(), name, map);
			return map;
		}

		private IconUI icon(final String name) {
			return this.icons.computeIfAbsent(name, key -> new IconUI(picture(key), picture("dark " + key), 0, 0,
					"tip " + key, "text " + key, 'A'));
		}

		@SuppressWarnings("unchecked")
		private IconTexture picture(final String name) {
			final Texture texture = NoTexture.make();
			this.pictures.put(texture, name);
			final Texture dark = NoTexture.make();
			this.pictures.put(dark, "dark " + name);
			((Map<String, Texture>) TestObjects.get(this.ui.rootFrame, "pathToTexture")).put(name, texture);
			((Map<String, Texture>) TestObjects.get(this.ui.rootFrame, "pathToTexture"))
					.put(AbilityDataUI.disable(name, this.ui.rootFrame.getSkinField("CommandButtonDisabledArtPath")), dark);
			return new IconTexture(this.ui.rootFrame, name);
		}

		private void pictures() {
			final Map<War3ID, UnitIconUI> units = map("rawcodeToUnitUI");
			for (final String code : "Xq01 xq02 xq03 xq04 xq05 xq06 xq07 xq08 xf01".split(" ")) {
				final IconUI icon = icon(code);
				units.put(War3ID.fromString(code), new UnitIconUI(picture(code), picture("dark " + code), 0, 0,
						icon.getToolTip(), icon.getUberTip(), 'A', "", ""));
			}
			final Map<War3ID, ItemUI> items = map("rawcodeToItemUI");
			for (final String code : "xj01 xj02".split(" ")) {
				items.put(War3ID.fromString(code), new ItemUI(icon(code), "name " + code, "", ""));
			}
			final Map<War3ID, BuffUI> buffs = map("rawcodeToBuffUI");
			for (final String code : BUFFS) {
				buffs.put(War3ID.fromString(code), new BuffUI(icon(code), null, null, null, null, null, null, null));
			}
			buffs.put(War3ID.fromString("BTLF"), new BuffUI(icon("BTLF"), null, null, null, null, null, null, null));
			final Map<War3ID, List<IconUI>> upgrades = map("rawcodeToUpgradeUI");
			upgrades.put(War3ID.fromString("Rx01"), Collections.nCopies(3, icon("Rx01")));
		}

		private void frames() {
			final QueueIcon[] queue = new QueueIcon[7];
			for (int i = 0; i < queue.length; i++) {
				queue[i] = new QueueIcon("Queue" + i, null, null, i);
				queue[i].set(new TextureFrame("picture", queue[i], false, null));
			}
			TestObjects.set(this.ui, "queueIconFrames", queue);
			for (int i = 0; i < this.ui.buffBarIcons.length; i++) {
				this.ui.buffBarIcons[i] = new BuffBarIcon("Buff" + i, null, "Level:");
				this.ui.buffBarIcons[i].setIconFrame(new TextureFrame("picture", this.ui.buffBarIcons[i], false, null));
			}
			final Object[] cargo = (Object[]) TestObjects.get(this.ui.infoPanel, "cargoUnitFrames");
			for (int i = 0; i < cargo.length; i++) {
				final MultiSelectionIcon icon = new MultiSelectionIcon("Cargo" + i, null, null, i);
				icon.set(new TextureFrame("picture", icon, false, null), new SimpleStatusBarFrame("life", icon, true, true, 3),
						new SimpleStatusBarFrame("mana", icon, true, true, 3));
				cargo[i] = icon;
			}
		}

		private CUnit chosen() {
			return this.ui.selectedUnit == null ? null : this.ui.selectedUnit.getSimulationUnit();
		}

		private RenderUnit any() {
			for (final CUnit unit : this.game.getUnitsIncludingNew()) {
				if (this.units.stream().noneMatch(shown -> shown.getSimulationUnit() == unit)) {
					this.units.add(this.card.shown(unit));
				}
			}
			final List<RenderUnit> there = new ArrayList<>(this.units);
			there.removeIf(shown -> shown.getSimulationUnit().isDead() || shown.getSimulationUnit().isHidden()
					|| shown.getSimulationUnit().isRemovedFromGame());
			return there.get(this.random.nextInt(there.size()));
		}

		private CAbility ability(final CUnit unit, final String code) {
			for (final CAbility ability : unit.getAbilities()) {
				if (War3ID.fromString(code).equals(ability.getAlias())) {
					return ability;
				}
			}
			return null;
		}

		private String act() {
			final int chance = this.random.nextInt(100);
			if ((this.ui.selectedUnit == null) || (chance < 12)) {
				final List<RenderUnit> chosen = new ArrayList<>();
				final int count = this.random.nextInt(3) != 0 ? 1 : 2 + this.random.nextInt(40);
				for (int i = 0; i < count; i++) {
					final RenderUnit unit = any();
					if (!chosen.contains(unit)) {
						chosen.add(unit);
					}
				}
				this.ui.input.selectUnits(chosen);
				return "select " + chosen.size();
			}
			if (chance < 16) {
				this.ui.keyDown(Input.Keys.TAB);
				this.ui.keyUp(Input.Keys.TAB);
				return "tab";
			}
			final RenderUnit shown = this.random.nextInt(4) == 0 ? any() : this.ui.selectedUnit;
			final CUnit unit = shown.getSimulationUnit();
			return befall(unit) + " " + unit.getTypeId();
		}

		private String befall(final CUnit unit) {
			final List<CUnitAttack> attacks = unit.getCurrentAttacks();
			final CAbilityInventory bag = unit.getInventoryData();
			final CAbilityHero hero = unit.getHeroData();
			switch (this.random.nextInt(26)) {
			case 0:
				unit.setLife(this.game, 1 + this.random.nextInt((int) unit.getMaximumLife()));
				return "life";
			case 1:
				unit.setMana(this.random.nextInt(1 + unit.getMaximumMana()));
				return "mana";
			case 2:
				unit.addMaxLifeRelative(this.game, 10 + this.random.nextInt(50));
				return "most life";
			case 3:
				if (unit.getMaximumMana() > 0) {
					unit.addMaxManaRelative(5);
				}
				return "most mana";
			case 4:
			case 5:
				if (!attacks.isEmpty()) {
					attacks.get(this.random.nextInt(attacks.size())).setTemporaryDamageBonus(this.random.nextInt(21) - 10);
				}
				return "damage";
			case 6:
				unit.setTemporaryDefenseBonus((this.random.nextInt(9) - 4) / 2f);
				return "armour";
			case 7:
				unit.setName("Name" + this.random.nextInt(9));
				return "name";
			case 8:
				unit.setInvulnerable(this.game, this.random.nextInt(3) == 0);
				return "invulnerable";
			case 9:
				if (hero != null) {
					hero.addXp(this.game, unit, this.random.nextInt(400), false);
				}
				return "xp";
			case 10:
				if (hero != null) {
					hero.addStrengthBonus(this.game, unit, this.random.nextInt(5) - 2);
				}
				return "strength";
			case 11:
			case 12: {
				final CAbility queue = ability(unit, "AQtr");
				if (unit.getTypeId().toString().equals("xq04") && !unit.isConstructingOrUpgrading()) {
					final String what = new String[] { "xf01", "xq02", "Rx01" }[this.random.nextInt(3)];
					for (final CommandCardIcon[] row : this.ui.commandCard) {
						for (final CommandCardIcon icon : row) {
							if (icon.isVisible() && icon.answers() && (unit == chosen())
									&& ((int) TestObjects.get(icon, "command") == War3ID.fromString(what).getValue())) {
								this.card.press(icon);
								return "queue " + what;
							}
						}
					}
				}
				return "no queue " + (queue != null);
			}
			case 13:
				this.ui.infoPanel.queueIconClicked(this.random.nextInt(4));
				return "cancel";
			case 14:
			case 15: {
				for (final RenderUnit ship : this.units) {
					final CUnit transport = ship.getSimulationUnit();
					if ((transport.getCargoData() != null) && !transport.isDead() && (transport != unit)
							&& !unit.isBuilding() && (unit.getPlayerIndex() == 0)) {
						unit.setPointAndCheckUnstuck(transport.getX() + 60, transport.getY(), this.game);
						this.card.orders.issueTargetOrder(transport.getHandleId(), ability(transport, "Aloa").getHandleId(),
								OrderIds.load, unit.getHandleId(), false);
						return "board";
					}
				}
				return "no ship";
			}
			case 16:
				if (unit.getCargoData() != null) {
					this.card.orders.issueImmediateOrder(unit.getHandleId(), ability(unit, "Adro").getHandleId(),
							OrderIds.unloadallinstant, false);
				}
				return "unload";
			case 17:
			case 18: {
				if (this.random.nextInt(5) == 0) {
					for (final String code : BUFFS) {
						if (ability(unit, code) != null) {
							unit.remove(this.game, ability(unit, code));
						}
						else if (this.random.nextInt(6) != 0) {
							unit.add(this.game, buff(code));
						}
					}
					return "buffs";
				}
				final String code = BUFFS[this.random.nextInt(BUFFS.length)];
				final CAbility there = ability(unit, code);
				if (there != null) {
					unit.remove(this.game, there);
				}
				else {
					unit.add(this.game, buff(code));
				}
				return "buff " + code;
			}
			case 19:
				if ((ability(unit, "BTLF") == null) && !unit.isHero() && !unit.isBuilding()) {
					unit.add(this.game, new CBuffTimedLife(this.game.getHandleIdAllocator().createId(),
							War3ID.fromString("BTLF"), 5 + this.random.nextInt(60), false));
				}
				return "timed";
			case 20:
			case 21:
				if (bag != null) {
					final CItem held = bag.getItemInSlot(this.random.nextInt(6));
					if (held == null) {
						bag.giveItem(this.game, unit, this.card.world.item(this.random.nextBoolean() ? "xj01" : "xj02",
								unit.getX(), unit.getY()), false);
						return "give";
					}
					switch (this.random.nextInt(4)) {
					case 0:
						this.game.removeItem(held);
						return "lose";
					case 1:
						held.setChargesByScript(this.random.nextInt(5));
						return "charges";
					case 2:
						held.setNameOverride("called " + this.random.nextInt(9));
						return "item name";
					default:
						held.setDroppable(this.random.nextBoolean());
						return "droppable";
					}
				}
				return "no bag";
			case 22:
				if (unit.isBuilding() && (unit.getPlayerIndex() == 0) && !unit.isConstructingOrUpgrading()
						&& unit.getTypeId().toString().equals("xq06")) {
					unit.setConstructing(true);
				}
				return "construct";
			case 23:
			case 24:
				if (unit.getTypeId().toString().equals("xq04") && !unit.isConstructingOrUpgrading()
						&& (unit.getBuildQueue()[0] == null)) {
					unit.beginUpgrade(this.game, War3ID.fromString("xq08"));
				}
				return "upgrade";
			default:
				if (this.random.nextInt(4) == 0) {
					unit.changeOwner(this.game, 1 - unit.getPlayerIndex(), true);
					return "owner";
				}
				if (unit.getGoldMineData() != null) {
					unit.getGoldMineData().setGold(this.random.nextInt(20000));
				}
				return "gold";
			}
		}

		private CBuffSpellArt buff(final String code) {
			return new CBuffSpellArt(this.game.getHandleIdAllocator().createId(), War3ID.fromString(code),
					(code.charAt(3) % 2) == 0, false);
		}

		private String number(final float value) {
			return String.valueOf(Math.round(value * 100));
		}

		/** The bars of passengers go on by whole ones of these. */
		private int hundredths(final float share) {
			return (int) (share * 100);
		}

		private String bonus(final String text, final float bonus) {
			if (bonus == 0) {
				return text;
			}
			PanelByModelTest.this.reached.add(bonus > 0 ? "green" : "red");
			return text + (bonus > 0 ? "|cFF00FF00 +" : "|cFFFF0000 ")
					+ (bonus == (int) bonus ? String.valueOf((int) bonus)
							: String.format(Locale.ROOT, "%.1f", bonus));
		}

		private Map<String, String> expected() {
			final Map<String, String> panel = new TreeMap<>();
			final CUnit unit = chosen();
			final boolean own = (unit.getPlayerIndex() == 0);
			final boolean building = unit.isBuilding();
			panel.put("life", building && unit.isInvulnerable() ? ""
					: FastNumberFormat.formatWholeNumber(unit.getLife()) + " / "
							+ FastNumberFormat.formatWholeNumber(unit.getMaximumLife()));
			panel.put("mana", unit.getMaximumMana() <= 0 ? ""
					: FastNumberFormat.formatWholeNumber(unit.getMana()) + " / " + unit.getMaximumMana());
			items(unit, own, panel);
			if (this.ui.selectedUnits.size() > 1) {
				PanelByModelTest.this.reached.add(this.ui.selectedUnits.size() > 12 ? "crowd" : "group");
				for (int i = 0; i < this.ui.selectedUnits.size(); i++) {
					final CUnit one = this.ui.selectedUnits.get(i).getSimulationUnit();
					panel.put("group " + (10 + i), one.getTypeId() + " " + number(one.getLife() / one.getMaximumLife())
							+ (one.getMaximumMana() > 0 ? " " + number(one.getMana() / one.getMaximumMana()) : "")
							+ (one.getTypeId().equals(unit.getTypeId()) ? " lit" : ""));
				}
				return panel;
			}
			if (unit.isConstructingOrUpgrading()) {
				final War3ID next = unit.isUpgrading() ? unit.getUpgradeIdType() : unit.getTypeId();
				PanelByModelTest.this.reached.add(unit.isUpgrading() ? "upgrade" : "building site");
				panel.put("name", unit.getName());
				panel.put("queue 0", next + " tip " + next);
				panel.put("site", number(Math.min(0.99f,
						unit.getConstructionProgress() / unit.getConstructionDuration(this.game))));
				return panel;
			}
			final War3ID[] queue = unit.getBuildQueue();
			if (queue[0] != null) {
				PanelByModelTest.this.reached.add("queue");
				panel.put("building", unit.getName());
				for (int i = 0; (i < queue.length) && (queue[i] != null); i++) {
					panel.put("queue " + i, queue[i] + " tip " + queue[i]);
				}
				panel.put("work", number(Math.min(0.99f,
						unit.getConstructionProgress() / unit.getBuildQueueTimeRemaining(this.game))));
				return panel;
			}
			final CUnit[] passengers = unit.getCargoData() == null ? new CUnit[0]
					: new CUnit[unit.getCargoData().getCargoCount()];
			panel.put("name", unit.getName());
			if (!building) {
				buffs(unit, panel);
			}
			if (passengers.length > 0) {
				PanelByModelTest.this.reached.add("passengers");
				for (int i = 0; i < passengers.length; i++) {
					passengers[i] = unit.getCargoData().getUnit(i);
					panel.put("cargo " + i, passengers[i].getTypeId() + " "
							+ hundredths(passengers[i].getLife() / passengers[i].getMaximumLife()) + " "
							+ (passengers[i].isHero() ? "First" : passengers[i].getUnitType().getName()));
				}
				panel.put("class", timed(unit, panel, ""));
				return panel;
			}
			final CAbilityHero hero = unit.getHeroData();
			if (hero != null) {
				panel.put("name", "First");
				panel.put("class", "Level " + hero.getHeroLevel() + " " + unit.getName());
				final CGameplayConstants constants = this.game.getGameplayConstants();
				final int before = constants.getNeedHeroXPSum(hero.getHeroLevel() - 1);
				final int needed = constants.getNeedHeroXP(hero.getHeroLevel());
				panel.put("experience", needed <= 0 ? "100" : number((hero.getXp() - before) / (float) needed));
				panel.put("strength", hero.getStrength().getDisplayText());
				panel.put("agility", hero.getAgility().getDisplayText());
				panel.put("intelligence", hero.getIntelligence().getDisplayText());
			}
			else if (!building) {
				panel.put("class", timed(unit, panel, ""));
			}
			final boolean upgraded = unit.getTypeId().toString().equals("xq02");
			final String level = upgraded
					? " " + this.game.getPlayer(unit.getPlayerIndex()).getTechtreeUnlocked(War3ID.fromString("Rx01"))
					: "";
			final List<CUnitAttack> attacks = unit.getCurrentAttacks();
			for (int i = 0; (i < attacks.size()) && (i < (hero == null ? 2 : 1)); i++) {
				if (i == 1) {
					PanelByModelTest.this.reached.add("two attacks");
				}
				final CUnitAttack attack = attacks.get(i);
				panel.put("attack " + (i + 1), bonus(attack.getMinDamageDisplay() + " - " + attack.getMaxDamageDisplay(),
						attack.getTotalTemporaryDamageBonus()) + level);
			}
			panel.put("armour", unit.isInvulnerable() ? "INVULNERABLE"
					: bonus(String.valueOf(unit.getCurrentDefenseDisplay()), unit.getTotalTemporaryDefenseBonus()));
			if (unit.getTypeId().toString().equals("xq06")) {
				panel.put("food", "6");
			}
			else if (unit.getGoldMineData() != null) {
				PanelByModelTest.this.reached.add("gold");
				panel.put("gold", String.valueOf(unit.getGoldMineData().getGold()));
			}
			return panel;
		}

		/** What the tips of the attacks and of the armour say, with the numbers and words of the tables. */
		private Map<String, String> expectedTips() {
			final Map<String, String> tips = new TreeMap<>();
			final CUnit unit = chosen();
			final boolean axes = unit.getTypeId().toString().equals("xq02");
			final String upgrade = axes ? "|nCOLON_UPGRADE  "
					+ this.game.getPlayer(unit.getPlayerIndex()).getTechtreeUnlocked(War3ID.fromString("Rx01")) : "";
			for (int i = 0; i < 2; i++) {
				if (i < unit.getCurrentAttacks().size()) {
					final CUnitAttack attack = unit.getCurrentAttacks().get(i);
					final String kind = i == 0 ? "NORMAL" : "PIERCE";
					tips.put("attack " + (i + 1), "COLON_DAMAGE "
							+ bonus(attack.getMinDamageDisplay() + " - " + attack.getMaxDamageDisplay(),
									attack.getTotalTemporaryDamageBonus())
							+ " / DAMAGE_" + kind + "|nCOLON_RANGE " + (i == 0 ? "MELEE" : "300") + "|nCOLON_SPEED "
							// agility makes a hero quicker, in the end a step of the five
							+ (unit.isHero() ? "|cff00ff00MOVESPEED" + (attack.getCooldownTime() < 1 ? "VERY" : "") + "FAST|r"
									: "MOVESPEEDFAST")
							+ upgrade + " / DAMAGETIP_" + kind);
				}
			}
			final float armour = unit.getDefense();
			final long taken = Math.round(armour >= 0 ? (100 * armour * 0.06) / (1 + (armour * 0.06))
					: 100 * (1 - (2 - Math.pow(0.94, -armour))));
			final float bonus = unit.getTotalTemporaryDefenseBonus();
			final String kind = unit.isBuilding() ? "FORT" : "LARGE";
			tips.put("armour", "COLON_ARMOR " + (unit.isInvulnerable() ? "INVULNERABLE"
					: bonus(String.valueOf(unit.getCurrentDefenseDisplay()), bonus)) + " / ARMOR_" + kind
					+ "|nCOLON_DAMAGE_REDUCTION "
					+ (bonus > 0 ? "|cff00ff00" + taken + "|r" : bonus < 0 ? "|cffff0000" + taken + "|r" : taken) + "%"
					+ (unit.isBuilding() ? "" : "|nCOLON_MOVE_SPEED MOVESPEEDAVERAGE") + " / ARMORTIP_" + kind);
			return tips;
		}

		private Map<String, String> shownTips() {
			final Map<String, String> tips = new TreeMap<>();
			final UiFrameSource source = this.ui.commands.frames();
			final int[] parts = { TooltipModelBuilder.ATTACK_ONE, TooltipModelBuilder.ATTACK_TWO, TooltipModelBuilder.ARMOR };
			final String[] names = { "attack 1", "attack 2", "armour" };
			for (int i = 0; i < parts.length; i++) {
				source.writer().setHoveredPanelTip(parts[i]);
				source.inputsChanged();
				final UiFrameState state = this.ui.commands.frameState(false);
				if (state.panelTipShown) {
					tips.put(names[i], state.panelTip.title + " / " + state.panelTip.extra + " / " + state.panelTip.body);
				}
			}
			source.writer().setHoveredPanelTip(-1);
			source.inputsChanged();
			return tips;
		}

		private String timed(final CUnit unit, final Map<String, String> panel, final String usual) {
			final CAbility timed = ability(unit, "BTLF");
			if ((timed == null) || (unit.getPlayerIndex() != 0)) {
				return usual;
			}
			PanelByModelTest.this.reached.add("timed life");
			final CBuffTimedLife life = (CBuffTimedLife) timed;
			panel.put("timed", number(life.getDurationRemaining(this.game, unit) / life.getDurationMax()));
			return "tip BTLF";
		}

		private void buffs(final CUnit unit, final Map<String, String> panel) {
			int place = 0;
			for (final CAbility ability : unit.getAbilities()) {
				final String code = String.valueOf(ability.getAlias());
				if (!code.startsWith("Bq")) {
					continue;
				}
				if (place < BUFF_PLACES) {
					panel.put("buff " + place, code + " |c00" + ((code.charAt(3) % 2) == 0 ? "00FF00" : "FF0000") + "tip " + code
							+ "|r");
				}
				else {
					PanelByModelTest.this.reached.add("more buffs than places");
				}
				place++;
			}
		}

		private void items(final CUnit unit, final boolean own, final Map<String, String> panel) {
			final CAbilityInventory bag = unit.getInventoryData();
			if (bag == null) {
				return;
			}
			PanelByModelTest.this.reached.add("bag");
			for (int i = 0; i < 6; i++) {
				final CItem item = bag.getItemInSlot(i);
				if (item != null) {
					final String code = item.getTypeId().toString();
					panel.put("item " + i, (own ? "" : "dark ") + code + " "
							+ (item.getNameOverride() == null ? "name " + code : item.getNameOverride())
							+ (item.getCharges() > 0 ? " x" + item.getCharges() : "") + (own && code.equals("xj01") ? " used" : ""));
				}
			}
		}

		private String picture(final TextureFrame frame) {
			final TextureRegion region = (TextureRegion) TestObjects.get(frame, "texture");
			return region == null ? null : this.pictures.get(region.getTexture());
		}

		private String text(final String field) {
			return ((StringFrame) TestObjects.get(this.ui.infoPanel, field)).getText();
		}

		private String look(final MultiSelectionIcon icon, final boolean tip) {
			return picture(icon.getIconFrame()) + " "
					+ (tip ? hundredths(icon.getHpBarFrame().getValue()) : number(icon.getHpBarFrame().getValue()))
					+ (!tip && icon.getManaBarFrame().isVisible() ? " " + number(icon.getManaBarFrame().getValue()) : "")
					+ (tip ? " " + icon.getToolTip() : "");
		}

		private void put(final Map<String, String> panel, final String name, final UIFrame frame, final String text) {
			if (frame.isVisible()) {
				panel.put(name, text);
			}
		}

		private Map<String, String> shown() {
			final Map<String, String> panel = new TreeMap<>();
			final MeleeUI ui = this.ui;
			panel.put("life", ui.unitLifeText.getText());
			panel.put("mana", ui.unitManaText.getText());
			if (ui.inventoryBarFrame.isVisible()) {
				for (int i = 0; i < 6; i++) {
					final CommandCardIcon icon = ui.inventoryIcons[i / 2][i % 2];
					if (icon.isVisible()) {
						final int number = (int) TestObjects.get(icon, "numberOverlay");
						panel.put("item " + i, this.pictures.get(TestObjects.get(icon, "texture")) + " " + icon.getToolTip()
								+ (number >= 0 ? " x" + number : "") + (icon.isUsable() ? " used" : ""));
					}
				}
			}
			for (int i = 0; i < ui.selectedUnitFrames.length; i++) {
				put(panel, "group " + (10 + i), ui.selectedUnitFrames[i], look(ui.selectedUnitFrames[i], false)
						+ (ui.selectedUnitHighlightBackdrop[i].isVisible() ? " lit" : ""));
			}
			for (int i = 0; i < ui.queueIconFrames.length; i++) {
				put(panel, "queue " + i, ui.queueIconFrames[i],
						picture((TextureFrame) TestObjects.get(ui.queueIconFrames[i], "iconFrame")) + " "
								+ ui.queueIconFrames[i].getToolTip());
			}
			if (ui.simpleInfoPanelBuildingDetail.isVisible()) {
				panel.put("building", ui.simpleBuildingNameValue.getText());
				put(panel, "work", ui.simpleBuildingBuildTimeIndicator,
						number(ui.simpleBuildingBuildTimeIndicator.getValue()));
			}
			if (!ui.simpleInfoPanelUnitDetail.isVisible()) {
				return panel;
			}
			panel.put("name", ui.simpleNameValue.getText());
			put(panel, "class", ui.simpleClassValue, ui.simpleClassValue.getText());
			put(panel, "site", ui.simpleBuildTimeIndicator, number(ui.simpleBuildTimeIndicator.getValue()));
			put(panel, "timed", ui.simpleProgressIndicator, number(ui.simpleProgressIndicator.getValue()));
			put(panel, "experience", ui.simpleHeroLevelBar, number(ui.simpleHeroLevelBar.getValue()));
			if (ui.heroInfoPanel.isVisible()) {
				panel.put("strength", text("strengthValue"));
				panel.put("agility", text("agilityValue"));
				panel.put("intelligence", text("intelligenceValue"));
			}
			put(panel, "attack 1", ui.attack1Icon, text("attack1InfoPanelIconValue")
					+ (ui.attack1InfoPanelIconLevel.isVisible() ? " " + ui.attack1InfoPanelIconLevel.getText() : ""));
			put(panel, "attack 2", ui.attack2Icon, text("attack2InfoPanelIconValue")
					+ (ui.attack2InfoPanelIconLevel.isVisible() ? " " + ui.attack2InfoPanelIconLevel.getText() : ""));
			put(panel, "armour", ui.armorIcon, text("armorInfoPanelIconValue"));
			put(panel, "food", ui.foodIcon, text("foodInfoPanelIconValue"));
			put(panel, "gold", ui.goldIcon, text("goldInfoPanelIconValue"));
			final Object[] cargo = (Object[]) TestObjects.get(ui.infoPanel, "cargoUnitFrames");
			for (int i = 0; i < cargo.length; i++) {
				put(panel, "cargo " + i, (UIFrame) cargo[i], look((MultiSelectionIcon) cargo[i], true));
			}
			for (int i = 0; i < ui.buffBarIcons.length; i++) {
				put(panel, "buff " + i, ui.buffBarIcons[i],
						this.pictures.get(ui.buffBarIcons[i].getTexture()) + " " + ui.buffBarIcons[i].getToolTip());
			}
			return panel;
		}

		private String run() {
			for (int i = 0; i < ACTS; i++) {
				try {
					this.done.add(act());
				}
				catch (final RuntimeException exc) {
					throw new AssertionError(this.done.toString(), exc);
				}
				for (int steps = this.random.nextInt(4); steps >= 0; steps--) {
					this.card.orders.publishDelayedActions();
					this.card.world.steps(1);
					this.ui.runSimulationCalls();
				}
				// as the next frame does
				this.ui.infoPanel.updateBuildTimeIndicators();
				if (this.ui.selectedUnit == null) {
					continue;
				}
				final Map<String, String> expected = expected();
				final Map<String, String> shown = shown();
				if ((i % 4) == 0) {
					expectedTips().forEach((name, tip) -> expected.put("tip of " + name, tip));
					shownTips().forEach((name, tip) -> shown.put("tip of " + name, tip));
				}
				if (!expected.equals(shown)) {
					final StringBuilder fault = new StringBuilder();
					final Set<String> names = new TreeSet<>(expected.keySet());
					names.addAll(shown.keySet());
					for (final String name : names) {
						if (!String.valueOf(expected.get(name)).equals(shown.get(name))) {
							fault.append(name).append(" is ").append(expected.get(name)).append(" and shown ")
									.append(shown.get(name)).append("; ");
						}
					}
					return fault + " " + chosen().getTypeId() + " after "
							+ this.done.subList(Math.max(0, this.done.size() - 8), this.done.size());
				}
			}
			return "";
		}
	}

	@Test
	void thePanelSaysWhatTheUnitIs() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 0; seed < SEEDS; seed++) {
			try (PlayedCard card = new PlayedCard(this.saves, TouchLayout.CLASSIC,
					new PickupWorld(UNITS, ITEMS, ABILITIES))) {
				final String fault = new Play(card, seed).run();
				if (!fault.isEmpty()) {
					faults.add(seed + ": " + fault);
				}
			}
		}
		assertEquals("", String.join("\n", faults));
		assertEquals("[bag, building site, crowd, gold, green, group, more buffs than places, passengers, queue, red, "
				+ "timed life, two attacks, upgrade]", this.reached.toString());
	}

	/** The tips over the resources, the clock, a hero's attributes and a farm. */
	@Test
	void theTipsOfTheResourcesSayWhatThePlayerHas() throws IOException {
		try (PlayedCard card = new PlayedCard(this.saves, TouchLayout.CLASSIC,
				new PickupWorld(UNITS, ITEMS, ABILITIES))) {
			final Play play = new Play(card, 0);
			final Object builder = TestObjects.get(card.ui.commands.frames().writer(), "tooltipBuilder");
			final FrameTemplateEnvironment texts = (FrameTemplateEnvironment) TestObjects.get(builder, "templates");
			texts.addDecoratedString("TIME_OF_DAY_TOOLTIP", "It is %s");
			texts.addDecoratedString("RESOURCE_UBERTIP_UPKEEP", "Upkeep:");
			texts.addDecoratedString("RESOURCE_UBERTIP_UPKEEP_INFO", "|n%d-%d %s %d%%");
			texts.addDecoratedString("BONUS_HITPOINTS", "life %d");
			texts.addDecoratedString("BONUS_MANA", "mana %d");
			texts.addDecoratedString("BONUS_DAMAGE", "damage %d");
			texts.addDecoratedString("BONUS_DEFENSE_FIXED", "one for %d");
			texts.addDecoratedString("BONUS_DEFENSE", "%d for %d");
			final CPlayer player = play.game.getPlayer(0);
			final CGameplayConstants rules = play.game.getGameplayConstants();
			TestObjects.set(rules, "upkeepUsage", new int[] { 50, 80 });
			TestObjects.set(rules, "upkeepGoldTax", new float[] { 0, 0.3f, 0.6f });
			TestObjects.set(rules, "upkeepLumberTax", new float[] { 0, 0, 0 });
			card.ui.input.selectUnits(new ArrayList<>(Collections.singletonList(play.units.get(0))));
			final Random random = new Random(5);
			final Set<String> faults = new TreeSet<>();
			for (int i = 0; i < 300; i++) {
				final int gold = random.nextInt(100000);
				final int lumber = random.nextInt(100000);
				final int used = random.nextInt(101);
				final int cap = random.nextInt(4) == 0 ? 0 : 10 * random.nextInt(11);
				player.setGold(gold);
				player.setLumber(lumber);
				player.setFoodCap(cap);
				player.setFoodUsed(used);
				final int hour = random.nextInt(24);
				play.game.setGameTimeOfDay(hour + 0.5f);
				final int level = used <= 50 ? 0 : used <= 80 ? 1 : 2;
				final Map<Integer, String> expected = new TreeMap<>();
				expected.put(TooltipModelBuilder.RESOURCE_GOLD, "COLON_GOLD " + gold + " / null / RESOURCE_UBERTIP_GOLD");
				expected.put(TooltipModelBuilder.RESOURCE_LUMBER, "COLON_LUMBER " + lumber + " / null / RESOURCE_UBERTIP_LUMBER");
				expected.put(TooltipModelBuilder.RESOURCE_SUPPLY, "COLON_FOOD " + (cap == 0 ? "" + used
						: (used > cap ? "|cffff0000" : "") + used + "/" + cap) + " / null / RESOURCE_UBERTIP_SUPPLY");
				expected.put(TooltipModelBuilder.RESOURCE_UPKEEP, new String[] { "UPKEEP_NONE", "UPKEEP_LOW", "UPKEEP_HIGH" }[level]
						+ " / COLON_GOLD_INCOME_RATE " + (100 - (30 * level)) + "%"
						+ " / Upkeep:|n0-50 UPKEEP_NONE 100%|n51-80 UPKEEP_LOW 70%|n81-100 UPKEEP_HIGH 40%");
				expected.put(TooltipModelBuilder.TIME_OF_DAY, "It is " + hour + ":30 / null / TIME_OF_DAY_UBERTIP");
				expected.put(TooltipModelBuilder.HERO_ATTRIBUTES, "COLON_HERO_ATTRIBUTES / null / COLON_STRENGTH|nlife "
						+ Math.round(rules.getStrHitPointBonus()) + "|nBONUS_HPREGEN|nCOLON_AGILITY|n - PRIMARY_ATTRIBUTE|ndamage "
						+ Math.round(rules.getStrAttackBonus()) + "|none for " + Math.round(1 / rules.getAgiDefenseBonus())
						+ "|nBONUS_ATTACK_SPEED|nCOLON_INTELLECT|nmana " + Math.round(rules.getIntManaBonus())
						+ "|nBONUS_MANAREGEN");
				expected.forEach((tip, text) -> {
					final UiFrameSource source = card.ui.commands.frames();
					source.writer().setHoveredPanelTip(tip);
					source.inputsChanged();
					final UiFrameState state = card.ui.commands.frameState(false);
					final String shown = state.panelTip.title + " / " + state.panelTip.extra + " / " + state.panelTip.body;
					if (!state.panelTipShown || !text.equalsIgnoreCase(shown)) {
						faults.add("tip " + tip + " is " + text + " and shown " + shown);
					}
				});
			}
			assertEquals("", String.join("\n", faults));
		}
	}
}
