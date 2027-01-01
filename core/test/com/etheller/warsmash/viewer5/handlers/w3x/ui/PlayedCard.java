package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.input.touch.ArenaSettings;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.CustomKeys;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.NoTexture;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.PlayedFrames;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSoundset;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PickupWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.MultiSelectionIconListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListenerDelaying;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.MeleeUIAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.sound.KeyedSounds;

/** The command card of a game that is played: its buttons are those of the selected units and give them their orders. */
final class PlayedCard implements AutoCloseable {
	private static final String SHOP = String.join("\n", "isbldg=1", "HP=900", "defType=fort", "collision=72",
			"sight=900", "nsight=900", "targType=structure", "type=mechanical", "pathTex=own4", "race=human",
			"abilList=Aneu");
	private static final String GOODS = String.join("\n", "", "HP=75", "Level=1", "droppable=1", "pawnable=1",
			"sellable=1", "");
	private static final String UNITS = String.join("\n", "", "[Xh02]", "FIGHTER", "acquire=0", "STR=22", "AGI=13",
			"INT=17", "Primary=STR", "manaN=100", "mana0=100", "Propernames=First", "nameCount=1", "abilList=AInv",
			"heroAbilList=AHtb,AHhb", "[xf02]", "FIGHTER", "acquire=0", "abilList=Abrf", "[xf03]", "FIGHTER", "acquire=0",
			"abilList=Abrf", "[xt01]", "FIGHTER", "acquire=0", "abilList=Acar,Aloa,Adro", "[xw02]", "FIGHTER", "acquire=0",
			"Builds=xb01,xb02", "[xw03]", "FIGHTER", "acquire=0", "Builds=xb02", "[xw04]", "FIGHTER", "acquire=0",
			"abilList=Ahar,Arep", "[xp01]", "FIGHTER", "type=peon", "acquire=0", "[xb05]", "isbldg=1", "HP=900",
			"defType=fort", "collision=72", "sight=900", "nsight=900", "targType=structure", "type=mechanical,townhall",
			"pathTex=own4", "race=human", "[xa01]", "FIGHTER", "acquire=0", "movetp=fly", "moveHeight=200", "[xb03]", "isbldg=1", "HP=900",
			"defType=fort", "collision=72", "sight=900", "nsight=900", "targType=structure", "type=mechanical",
			"pathTex=own4", "race=human", "Trains=Xh02,xf01", "[xb04]", "isbldg=1", "HP=900",
			"defType=fort", "collision=72", "sight=900", "nsight=900", "targType=structure", "type=mechanical",
			"pathTex=own4", "race=human", "abilList=Apit", "[xf04]", "FIGHTER",
			"type=", "acquire=0", "cargoSize=1", "[xs02]", "FIGHTER", "type=", "acquire=0", "cargoSize=1", "manaN=100",
			"mana0=100", "abilList=Ahea", "[xm01]", SHOP + ",Apit", "Sellitems=xs11,xs12,xs13,xs14", "[xm02]", SHOP,
			"Sellunits=xs15", "[xm03]", SHOP + ",Apit", "Makeitems=xs11,xs12", "[xs15]", "FIGHTER", "acquire=0",
			"goldcost=1000", "lumbercost=0", "fused=2", "stockMax=2", "stockRegen=9000", "stockStart=0", "[xr01]", "isbldg=1",
			"spd=100", "HP=900", "defType=fort", "collision=72", "sight=900", "nsight=900", "targType=structure",
			"type=mechanical,ancient", "pathTex=own4", "race=nightelf", "Trains=xf01", "abilList=Aro1");
	private static final String ITEMS = String.join("\n", "[xi02]", "HP=75", "Level=1", "abilList=AIhe", "class=Permanent",
			"usable=1", "droppable=1", "pawnable=1", "goldcost=100", "[xi03]", "HP=75", "Level=1",
			"abilList=Ahb2", "class=Permanent", "usable=1", "droppable=1", "[xs11]" + GOODS + "abilList=AIab",
			"class=Permanent", "goldcost=100", "stockMax=3", "stockRegen=9000", "[xs12]" + GOODS + "abilList=AIhe",
			"class=Charged", "usable=1", "uses=2", "perishable=1", "goldcost=10", "stockMax=4", "stockRegen=9000",
			"[xs13]" + GOODS + "abilList=AIxm", "class=PowerUp", "powerup=1", "usable=1", "uses=1", "perishable=1",
			"lumbercost=7", "stockMax=3", "stockRegen=1", "[xs14]" + GOODS + "abilList=Ahb2", "class=Permanent", "usable=1",
			"goldcost=1", "stockMax=3", "stockRegen=9000", "");
	private static final String ABILITIES = String.join("\n", "", "[Ahar]", "code=Ahar", "levels=1", "DataA1=1",
			"DataB1=10", "DataC1=5", "Rng1=116", "Dur1=0.5", "[Aneu]", "code=Aneu", "levels=1", "DataA1=600",
			"DataB1=1", "DataC1=1", "DataD1=1", "[AHtb]", "code=AHtb", "levels=3", "Cost1=75",
			"Cool1=9", "Rng1=600", "targs1=ground,enemy", "DataA1=100", "Dur1=5", "HeroDur1=3", "reqLevel=1", "levelSkip=2",
			"BuffID1=BPSE", "[AHhb]", "code=AHhb", "levels=1", "Cost1=65", "Cool1=5", "Rng1=800",
			"targs1=ground,friend", "DataA1=200", "reqLevel=1", "[AIhe]", "code=AIhe", "levels=1", "Cool1=20",
			"DataA1=150", "[Ahb2]", "code=AHhb", "levels=1", "Cost1=5", "Cool1=5", "Rng1=800",
			"targs1=ground,friend", "DataA1=200", "[Abrf]", "code=Abrf", "levels=1", "DataA1=xf02", "UnitID1=xf03", "DataB1=0",
			"DataC1=0.3", "DataD1=0.2", "Cast1=0.1", "Dur1=1.5", "[Acar]", "code=Acar", "levels=1", "DataA1=8",
			"Dur1=0.4", "Rng1=150", "targs1=ground,friend", "[Aloa]", "code=Aloa", "levels=1", "Rng1=250",
			"targs1=ground,friend", "[Apit]", "code=Apit", "levels=1", "Rng1=600", "targs1=ground,friend",
			"[Aro1]", "code=Aroo", "levels=1", "DataA1=1", "DataB1=1", "DataD1=1",
			"Dur1=0.5", "HeroDur1=0.5", "[Adro]", "code=Adro", "levels=1", "Rng1=250", "targs1=ground,friend");

	final PickupWorld world;
	/** The orders of the player wait for the next step, as in the game. */
	final CPlayerUnitOrderListenerDelaying orders;
	final GestureEndTest.World stage;
	final MeleeUI ui;
	/** The sounds of the interface, those of the presses apart. */
	final List<String> sounds = new ArrayList<>();
	boolean shift;
	boolean control;

	PlayedCard(final Path saves) throws IOException {
		this(saves, TouchLayout.CLASSIC);
	}

	PlayedCard(final Path saves, final TouchLayout layout) throws IOException {
		this(saves, layout, world());
	}

	/** The world of these cards, to play in before a card is opened on it. */
	static PickupWorld world() throws IOException {
		return new PickupWorld(UNITS, ITEMS, ABILITIES);
	}

	PlayedCard(final Path saves, final TouchLayout layout, final PickupWorld world) throws IOException {
		this.world = world;
		this.orders = new CPlayerUnitOrderListenerDelaying(world.orders());
		this.stage = new GestureEndTest.World(saves, HudStage.Data.WIDE, layout);
		this.ui = this.stage.ui;
		this.stage.viewer.simulation = this.world.game();
		TestObjects.set(this.stage.viewer, "abilityDataUI", PlayedFrames.pictures());
		TestObjects.set(this.stage.viewer.getAbilityDataUI(), "customKeys", TestObjects.allocate(CustomKeys.class));
		TestObjects.set(this.stage.viewer, "uiFrameSource", new UiFrameSource(new UiFrameWriter(
				this.stage.viewer.getAbilityDataUI(), new FrameTemplateEnvironment(), null, null, 0)));
		TestObjects.set(this.stage.viewer, "presentation", null);
		TestObjects.set(this.ui, "commandCardGridHotkeys",
				new int[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH]);
		TestObjects.set(this.ui, "localPlayer", player());
		TestObjects.set(this.ui, "unitOrderListener", this.orders);
		TestObjects.set(this.ui, "simulationCalls", new ConcurrentLinkedQueue<>());
		this.stage.viewer.terrain = TestObjects.allocate(Flat.class);
		TestObjects.set(this.stage.viewer, "scriptDialogPause", (BooleanSupplier) () -> false);
		TestObjects.set(this.world.game(), "commandErrorListener", this.ui);
		this.ui.selectedUnits = new ArrayList<>();
		this.ui.selectedUnit = null;
		final UnitSound silent = new UnitSound(null, 0, 0, 0, 0, 0, 0, false);
		TestObjects.set(this.stage.viewer, "uiSounds", new KeyedSounds(null, null) {
			@Override
			public UnitSound getSound(final String key) {
				if (!key.equals("InterfaceClick")) {
					PlayedCard.this.sounds.add(key);
				}
				return silent;
			}
		});
		this.ui.meleeUIAbilityActivationReceiver = new MeleeUIAbilityActivationReceiver(0,
				key -> this.stage.viewer.getUiSounds().getSound("InterfaceError"));
		infoPanel();
		final Input input = Gdx.input;
		Gdx.input = (Input) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, arguments) -> method.getName().equals("isKeyPressed")
						? (Object) ((this.shift && ((Integer) arguments[0] == Input.Keys.SHIFT_LEFT))
								|| (this.control && ((Integer) arguments[0] == Input.Keys.CONTROL_LEFT)))
						: method.invoke(input, arguments));
		for (final CommandCardIcon[] row : this.ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				TestObjects.set(icon, "commandCardCommandListener", this.ui);
			}
		}
		for (final CommandCardIcon[] row : this.ui.inventoryIcons) {
			for (final CommandCardIcon icon : row) {
				if (icon != null) {
					TestObjects.set(icon, "commandCardCommandListener",
							TestObjects.get(this.ui.commands, "itemCommandCardCommandListener"));
				}
			}
		}
		if (layout == TouchLayout.HERO_ARENA) {
			startArena();
		}
	}

	/** The console of the Hero Arena scheme and what it asks the game. */
	private void startArena() {
		TestObjects.set(this.ui, "arenaHeroCheck", inner(ArenaHeroPick.Heroes.class, "counts"));
		TestObjects.set(this.ui, "arenaTargets", inner(ArenaTargetLock.Targets.class, "attackable"));
		TestObjects.set(this.ui, "arenaFrameTargets", inner(ArenaTargetLock.Targets.class, "known"));
		TestObjects.set(this.ui, "arenaCandidates", inner(ArenaAttackPick.Candidates.class, "count"));
		TestObjects.set(this.ui, "arenaLock", new ArenaTargetLock());
		TestObjects.set(this.ui, "actionRate", new ActionRate());
		TestObjects.set(this.ui, "arenaExtras", new ArenaExtras());
		TestObjects.set(this.ui, "arenaLostSelection", new ArenaLostSelection<>());
		TestObjects.set(this.ui, "minionOrders", this.orders);
		TestObjects.set(this.ui, "arenaAimWay", new float[2]);
		TestObjects.set(this.ui, "arenaHudHeld", new ArenaHudModel());
		TestObjects.set(this.ui, "stickUnits", new ArrayList<>());
		TestObjects.set(this.ui, "stickPoint", new float[3]);
		TestObjects.set(this.ui, "stickPointB", new float[3]);
		TestObjects.set(this.ui, "arenaSettingsWritten", ArenaSettings.DEFAULTS);
		TestObjects.set(this.ui, "arenaChosenSource",
				(Supplier<CUnit>) () -> (CUnit) TestObjects.get(this.ui, "arenaChosenHero"));
		TestObjects.set(this.ui, "arenaHeroSource", (Supplier<CUnit>) this.ui::arenaHudBuyer);
		final ArenaHudWriter writer = new ArenaHudWriter();
		writer.setOn(true);
		writer.setLocalPlayer(0);
		TestObjects.set(this.ui, "arenaWriter", writer);
		TestObjects.set(this.stage.viewer.worldScene.camera, "directionX", new Vector3(1, 0, 0));
		final float[] minimap = new float[4];
		this.ui.arenaHud.minimapBounds(minimap);
		this.ui.meleeUIMinimap.setDisplayArea(minimap[0], minimap[1], minimap[2], minimap[3]);
		final Runnable before = this.stage.fingers.afterInput;
		this.stage.fingers.afterInput = () -> {
			before.run();
			frame();
		};
	}

	/** Makes the one inner class of the interface that answers this, which its own constructor would. */
	private Object inner(final Class<?> type, final String method) {
		for (int i = 1; i < 200; i++) {
			try {
				final Class<?> found = Class.forName(MeleeUI.class.getName() + "$" + i);
				if (type.isAssignableFrom(found) && Arrays.stream(found.getDeclaredMethods())
						.anyMatch(declared -> declared.getName().equals(method))
						&& (method.equals("known") || Arrays.stream(found.getDeclaredMethods())
								.noneMatch(declared -> declared.getName().equals("known")))) {
					final Constructor<?> made = found.getDeclaredConstructor(MeleeUI.class);
					made.setAccessible(true);
					return made.newInstance(this.ui);
				}
			}
			catch (final ClassNotFoundException exc) {
				continue;
			}
			catch (final ReflectiveOperationException exc) {
				throw new IllegalStateException(exc);
			}
		}
		for (final Class<?> named : MeleeUI.class.getDeclaredClasses()) {
			if (type.isAssignableFrom(named)) {
				try {
					final Constructor<?> made = named.getDeclaredConstructor();
					made.setAccessible(true);
					return made.newInstance();
				}
				catch (final ReflectiveOperationException exc) {
					throw new IllegalStateException(exc);
				}
			}
		}
		throw new AssertionError(type);
	}

	/** What a frame does for the Hero Arena console, apart from drawing it. */
	void frame() {
		final Class<?>[] none = {};
		TestObjects.call(this.ui, "updateArenaChosenHero", none);
		TestObjects.call(this.ui, "updateArenaMinions", none);
		TestObjects.call(this.ui, "updateArenaLock", none);
		final long now = com.badlogic.gdx.utils.TimeUtils.millis();
		TestObjects.call(this.ui.arenaHud, "build", new Class<?>[] { ArenaHudModel.class, long.class },
				this.ui.arenaHudModel(), now);
		TestObjects.set(this.ui.arenaHud, "model", this.ui.arenaHudModel());
		this.ui.arenaHud.update(now);
	}

	private void parts(final SimpleStatusBarFrame bar) {
		TestObjects.set(bar, "renderBounds", new Rectangle());
		for (final String part : new String[] { "barFrame", "borderFrame" }) {
			TestObjects.set(bar, part, new TextureFrame(part, this.ui.rootFrame, false, new Vector4Definition(0, 1, 0, 1)));
		}
	}

	/** The frames of the info panel, which show the unit and take no press here. */
	private void infoPanel() {
		for (final Field field : MeleeUI.class.getDeclaredFields()) {
			if (UIFrame.class.isAssignableFrom(field.getType()) && !Modifier.isStatic(field.getModifiers())) {
				final Object frame = TestObjects.get(this.ui, field.getName());
				if ((frame instanceof AbstractRenderableFrame) && (TestObjects.get(frame, "renderBounds") == null)) {
					TestObjects.set(frame, "renderBounds", new Rectangle());
				}
				if (frame instanceof SimpleStatusBarFrame) {
					parts((SimpleStatusBarFrame) frame);
				}
			}
		}
		final MeleeUIInfoPanel panel = this.ui.infoPanel;
		for (final Field field : MeleeUIInfoPanel.class.getDeclaredFields()) {
			final Class<?> type = field.getType();
			if (Modifier.isStatic(field.getModifiers()) || type.isPrimitive()) {
				continue;
			}
			if (type.isArray()) {
				final Object[] frames = (Object[]) TestObjects.get(panel, field.getName());
				for (int i = 0; i < frames.length; i++) {
					frames[i] = type == UIFrame[].class ? TestObjects.allocate(SimpleFrame.class)
							: TestObjects.allocate(MultiSelectionIcon.class);
					if (type != UIFrame[].class) {
						// a picture with nothing in it
						for (final Field part : MultiSelectionIcon.class.getDeclaredFields()) {
							if (part.getType() == TextureFrame.class) {
								TestObjects.set(frames[i], part.getName(),
										new TextureFrame(part.getName(), this.ui.rootFrame, false, null));
							}
							else if (part.getType() == SimpleStatusBarFrame.class) {
								final SimpleStatusBarFrame bar = TestObjects.allocate(SimpleStatusBarFrame.class);
								parts(bar);
								TestObjects.set(frames[i], part.getName(), bar);
							}
						}
					}
				}
			}
			else if (TestObjects.get(panel, field.getName()) != null) {
				continue;
			}
			else if (type == StringFrame.class) {
				TestObjects.set(panel, field.getName(), this.ui.rootFrame.createStringFrame(field.getName(),
						this.ui.rootFrame, Color.WHITE, TextJustify.LEFT, TextJustify.MIDDLE, 0.01f));
			}
			else if (type == SimpleFrame.class) {
				TestObjects.set(panel, field.getName(), new SimpleFrame(field.getName(), this.ui.rootFrame));
			}
			else if (type == TextureFrame.class) {
				TestObjects.set(panel, field.getName(), new TextureFrame(field.getName(), this.ui.rootFrame, false, null));
			}
			else if (type.getSimpleName().equals("InfoPanelIconBackdrops")) {
				final Object pictures = TestObjects.allocate(type);
				final Texture[] textures = new Texture[16];
				Arrays.fill(textures, TestObjects.allocate(NoTexture.class));
				TestObjects.set(pictures, "damageBackdropTextures", textures);
				TestObjects.set(panel, field.getName(), pictures);
			}
		}
	}

	/** The pictures of the units of a larger selection, which take presses. */
	void grid() {
		final MultiSelectionIcon[] icons = new MultiSelectionIcon[WarsmashConstants.MAX_SELECTION_SIZE];
		final UIFrame[] highlights = new UIFrame[icons.length];
		final MultiSelectionIconListener clicks = new MultiSelectionIconListener() {
			@Override
			public void multiSelectIconClicked(final int index) {
				gridClicked(index);
			}

			@Override
			public void multiSelectIconPress(final int index) {
			}

			@Override
			public void multiSelectIconRelease(final int index) {
			}
		};
		for (int i = 0; i < icons.length; i++) {
			icons[i] = new MultiSelectionIcon("Grid" + i, null, clicks, i);
			icons[i].set(new TextureFrame("picture", icons[i], false, null),
					new SimpleStatusBarFrame("life", icons[i], true, true, 3),
					new SimpleStatusBarFrame("mana", icons[i], true, true, 3));
			highlights[i] = new SimpleFrame("highlight", null);
		}
		TestObjects.set(this.ui, "selectedUnitFrames", icons);
		TestObjects.set(this.ui, "selectedUnitHighlightBackdrop", highlights);
	}

	/** What the panel's own listener does without a command that waits for its target. */
	private void gridClicked(final int index) {
		try {
			final Method shown = MeleeUIInfoPanel.class.getDeclaredMethod("shownInGrid", int.class);
			shown.setAccessible(true);
			final Object unit = shown.invoke(this.ui.infoPanel, index);
			if (unit != null) {
				final Method clicked = MeleeUIInfoPanel.class.getDeclaredMethod("selectionGridClicked", RenderUnit.class);
				clicked.setAccessible(true);
				clicked.invoke(this.ui.infoPanel, unit);
			}
		}
		catch (final ReflectiveOperationException exc) {
			throw new AssertionError(exc);
		}
	}

	CPlayer player() {
		return this.world.game().getPlayer(0);
	}

	/** A unit in the world, seen at the pixel (y up) that is its world point. */
	RenderUnit seen(final String type, final int player, final float x, final float y) {
		final RenderUnit unit = shown(this.world.unit(type, player, x, y));
		this.stage.viewer.things.put(unit, new Vector2(x, y));
		return unit;
	}

	/** Where the pointer is for the world point. */
	float[] pixel(final float x, final float y) {
		return new float[] { x, Gdx.graphics.getHeight() - y };
	}

	/** Selects one more unit of the player, the first of which leads. */
	CUnit with(final String type, final float x, final float y) {
		final CUnit unit = this.world.unit(type, 0, x, y);
		final List<RenderUnit> units = new ArrayList<>(this.ui.selectedUnits);
		units.add(shown(unit));
		this.ui.input.selectUnits(units);
		steps(1);
		this.ui.reloadSelectedUnitUI();
		return unit;
	}

	@SuppressWarnings("unchecked")
	RenderUnit shown(final CUnit unit) {
		final RenderUnit shown = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(shown, "simulationUnit", unit);
		TestObjects.set(shown, "location", new float[] { unit.getX(), unit.getY(), 0 });
		shown.soundset = TestObjects.allocate(UnitSoundset.class);
		for (final String sound : new String[] { "yes", "yesAttack", "what", "pissed" }) {
			TestObjects.set(shown.soundset, sound, new UnitSound(null, 0, 0, 0, 0, 0, 0, false));
		}
		shown.lastUnitResponseEndTimeMillis = Long.MAX_VALUE;
		((java.util.Map<Object, Object>) TestObjects.get(this.stage.viewer, "unitToRenderPeer")).put(unit, shown);
		return shown;
	}

	/** The camera keeps the places that Space jumps to. */
	void jumpPlaces() {
		try {
			final Object places = TestObjects.allocate(
					Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.camera.QuickPositions"));
			TestObjects.set(places, "x", new float[8]);
			TestObjects.set(places, "y", new float[8]);
			TestObjects.set(places, "newest", -1);
			TestObjects.set(this.ui.getCameraManager(), "quickPositions", places);
		}
		catch (final ClassNotFoundException exc) {
			throw new AssertionError(exc);
		}
	}

	/** The card as the next frame shows it. */
	void draw() {
		this.ui.commands.clearAndRepopulateCommandCard();
	}

	void steps(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.orders.publishDelayedActions();
			this.world.steps(1);
			this.ui.runSimulationCalls();
		}
		draw();
	}

	CommandCardIcon button(final int order) {
		for (final CommandCardIcon[] row : this.ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				if (icon.isVisible() && ((int) TestObjects.get(icon, "command") == order)) {
					return icon;
				}
			}
		}
		throw new AssertionError("no button " + order + " on " + card());
	}

	CommandCardIcon button(final String code) {
		return button(War3ID.fromString(code).getValue());
	}

	/** The middle of the button on the screen, for a finger. */
	float[] at(final CommandCardIcon button) {
		for (int y = 0; y < MeleeUI.COMMAND_CARD_HEIGHT; y++) {
			for (int x = 0; x < MeleeUI.COMMAND_CARD_WIDTH; x++) {
				if (this.ui.commandCard[y][x] == button) {
					return this.stage.fingers.middle(this.stage.fingers.windows.hud.part("command " + y + x).at);
				}
			}
		}
		throw new AssertionError(button + " is not on the card");
	}

	void press(final CommandCardIcon button) {
		this.ui.input.press(button);
		this.ui.input.release(button, button, Input.Buttons.LEFT);
	}

	/** What the card shows: the commands, the grey ones in brackets. */
	List<String> card() {
		final List<String> card = new ArrayList<>();
		for (final CommandCardIcon[] row : this.ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				if (icon.isVisible()) {
					final int id = (int) TestObjects.get(icon, "command");
					final String name = id > 0x20000000 ? new War3ID(id).toString() : String.valueOf(id);
					card.add(icon.answers() ? name : "(" + name + ")");
				}
			}
		}
		return card;
	}

	/** What the player reads as the reason of the last refusal. */
	String told() {
		return ((StringFrame) TestObjects.get(this.ui.messages, "errorMessageFrame")).getText();
	}

	@Override
	public void close() {
		this.stage.close();
	}

	private static final class Flat extends Terrain {
		private Flat() throws IOException {
			super(null, null, null, null, null, null, null, null, null);
		}

		@Override
		public float getGroundHeight(final float x, final float y) {
			return 0;
		}

		@Override
		public Rectangle getPlayableMapArea() {
			return new Rectangle(-10000, -10000, 20000, 20000);
		}

		@Override
		public SplatMover addUberSplat(final String path, final float x, final float y, final float z, final float scale,
				final boolean unshaded, final boolean noDepthTest, final boolean highPriority, final boolean aboveWater) {
			final SplatModel nowhere = TestObjects.allocate(SplatModel.class);
			TestObjects.set(nowhere, "released", true);
			final SplatMover mark = TestObjects.allocate(SplatMover.class);
			TestObjects.set(mark, "splatModel", nowhere);
			return mark;
		}
	}
}
