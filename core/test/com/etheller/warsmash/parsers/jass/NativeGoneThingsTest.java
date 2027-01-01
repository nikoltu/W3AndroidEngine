package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.File;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassLog;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.jass.triggers.CForce;
import com.etheller.warsmash.parsers.jass.triggers.EnumSetHandle;
import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.testing.OwnTime;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.TextTag;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.COrderButton.JassOrderButtonType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

import com.sun.management.ThreadMXBean;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * Every native a map can call, with things that are there no more: a script keeps the handle of a timer, a group or an
 * item long after it destroyed it. The things are made and destroyed by the natives themselves, and tried in one
 * argument at a time around a call that works; others go right after the call. The computer players' natives also get
 * the wrong numbers here that {@link NativeStrangeValuesTest} gives the others. None may fail, nor log an error,
 * neither in the call nor in the next steps of the game.
 *
 * The ordinary run changes one working call of each native instead of two, and where a native does not say of what kind
 * its argument is, it gets only some of the things, others in the next native. BEHAVIOR_CASES=all tries everything.
 */
@NoSurvivedErrors.Expected("Natives called in a world without data, map or interface")
@Execution(ExecutionMode.SAME_THREAD)
class NativeGoneThingsTest {
	private static final int[] NUMBERS = { id("x001"), id("AHds"), 1, id("xi01") };
	private static final int[] STRANGE_NUMBERS = { 0, -1, 2, 12, 28, 10_000_000, Integer.MAX_VALUE, Integer.MIN_VALUE,
			id("zzzz") };
	/** Those not among the numbers of the other test: the players after the last one there is. */
	private static final int[] PLAYER_NUMBERS = { 12, 16, 24, 27, 28 };
	private static final float[] STRANGE_REALS = { 0, -1, 1e9f, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN };
	private static final Pattern TOLD_ERROR = Pattern.compile("Exception|failed|stopped: ");
	private static final boolean ALL = "all".equals(System.getenv("BEHAVIOR_CASES"));
	private static final int CALLS_CHANGED = ALL ? 2 : 1;
	private static final int THINGS_OF_NO_KIND_SKIPPED = ALL ? 1 : 8;
	private static final int STEPS_AFTER = 3;
	private static final long SLOW_NANOS = 2_000_000_000L;
	private static final long MOST_BYTES = 4_000_000;
	private static final Set<String> LEFT_OUT = new HashSet<>(Arrays.asList("Sleep", "TriggerSleepAction",
			"TriggerWaitForSound", "GetObjectName",
			// reads the height of the drawn ground at once, as there is nothing here to draw it later
			"SetTextTagPosUnit"));

	@BeforeEach
	void open(@TempDir final File folder) {
		this.filesBefore = Gdx.files;
		StorageRoot.set(folder);
		Gdx.files = (Files) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Files.class },
				(proxy, method, arguments) -> new FileHandle(new File(folder, (String) arguments[0])));
	}

	@AfterEach
	void close() {
		CSaveStorage.finishSmallWrites();
		Gdx.files = this.filesBefore;
		StorageRoot.set(null);
	}

	private static int id(final String text) {
		return War3ID.fromString(text).getValue();
	}

	private interface Making {
		Object make() throws Exception;
	}

	private interface Ending {
		void end(Object thing) throws Exception;
	}

	private static final class Kind {
		final Making making;
		final Ending ending;
		Object live;
		Object gone;

		Kind(final Making making, final Ending ending) {
			this.making = making;
			this.ending = ending;
		}
	}

	private final Map<String, Kind> kinds = new LinkedHashMap<>();
	private final Map<String, String> notMade = new TreeMap<>();
	private final List<String> logged = Collections.synchronizedList(new ArrayList<>());
	private Files filesBefore;
	private NativeTestWorld world;
	private NativeCaller caller;
	private boolean computerPlayer;
	private volatile String now = "";

	private Object call(final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(argument == null ? new HandleJassValue(this.world.program.getGlobalScope().getHandleType("handle"), null)
					: StagedNatives.value(argument));
		}
		while (true) {
			try {
				final JassValue made = function(name).call(values, this.world.program.getGlobalScope(),
						TriggerExecutionScope.EMPTY);
				return made == null ? null : made.visit(ObjectJassValueVisitor.getInstance());
			}
			catch (final RuntimeException exc) {
				if (!this.world.declareMissingType(exc)) {
					throw exc;
				}
			}
		}
	}

	private JassFunction function(final String name) {
		return this.world.program.getJassNativeManager().getUndeclaredNative(name);
	}

	private void kind(final String name, final Making making, final Ending ending) {
		this.kinds.put(name, new Kind(making, ending));
	}

	private void kind(final String name, final String destroyer, final Making making) {
		kind(name, making, thing -> call(destroyer, thing));
	}

	/** A function of a script, which says yes. */
	private CodeJassValue code() {
		return new InstructionCodeJassValue(
				this.world.program.getGlobalScope().getUserFunctionInstructionPtr("Yes"));
	}

	private Object trigger() {
		return call("CreateTrigger");
	}

	private void nameKinds() {
		this.kinds.clear();
		kind("timer", "DestroyTimer", () -> call("CreateTimer"));
		kind("running timer", "DestroyTimer", () -> {
			final Object timer = call("CreateTimer");
			call("TimerStart", timer, 0.01, true, code());
			return timer;
		});
		kind("trigger", "DestroyTrigger", this::trigger);
		kind("trigger with events", "DestroyTrigger", () -> {
			final Object trigger = trigger();
			call("TriggerRegisterTimerEvent", trigger, 0.01, true);
			call("TriggerAddAction", trigger, code());
			return trigger;
		});
		kind("triggeraction", () -> call("TriggerAddAction", this.kinds.get("trigger").live, code()),
				action -> call("TriggerRemoveAction", this.kinds.get("trigger").live, action));
		kind("triggercondition", () -> call("TriggerAddCondition", this.kinds.get("trigger").live, call("Condition", code())),
				condition -> call("TriggerRemoveCondition", this.kinds.get("trigger").live, condition));
		kind("boolexpr", "DestroyBoolExpr", () -> call("Condition", code()));
		kind("primary tags", "DestroyPrimaryTags", () -> call("CreatePrimaryTags"));
		kind("secondary tags", "DestroySecondaryTags", () -> call("CreateSecondaryTags"));
		kind("stat bonus", () -> call("CreateNonStackingStatBonus", NonStackingStatBuffType.values()[0], "some", 5.0), null);
		kind("target visitor", () -> call("CreateAbilityTargetVisitor"), null);
		kind("behavior", () -> call("CreateAbilityBehavior"), null);
		kind("ranged behavior", () -> call("CreateAbstractRangedBehavior", this.caller.hero), null);
		kind("order button", () -> call("CreateOrderButton", JassOrderButtonType.values()[0], 852000), null);
		kind("ability of a script", () -> call("CreateJassAbility", id("AHds")), null);
		kind("buff of a script", () -> call("CreateJassBuff", id("AHds"), id("AHds")), null);
		kind("handle list", () -> call("CreateHandleList"), null);
		kind("string list", () -> call("CreateStringList"), null);
		kind("group", "DestroyGroup", () -> {
			final Object group = call("CreateGroup");
			call("GroupAddUnit", group, this.caller.hero);
			call("GroupAddUnit", group, this.caller.dead);
			return group;
		});
		kind("group of a unit that is gone", () -> {
			final Object group = call("CreateGroup");
			call("GroupAddUnit", group, unit(1300));
			return group;
		}, group -> call("RemoveUnit", call("FirstOfGroup", group)));
		kind("force", "DestroyForce", () -> call("CreateForce"));
		kind("location", "RemoveLocation", () -> call("Location", 1200.0, 1200.0));
		kind("rect", "RemoveRect", () -> call("Rect", 1000.0, 1000.0, 1400.0, 1400.0));
		kind("region", "RemoveRegion", () -> {
			final Object region = call("CreateRegion");
			call("RegionAddRect", region, new Rectangle(1000, 1000, 400, 400));
			return region;
		});
		kind("effect", "DestroyEffect", () -> call("AddSpecialEffect", "some.mdx", 1200.0, 1200.0));
		kind("effect on a unit", "DestroyEffect",
				() -> call("AddSpecialEffectTarget", "some.mdx", this.caller.hero, "origin"));
		kind("lightning", "DestroyLightning", () -> call("AddLightning", "CLPB", true, 1.0, 1.0, 900.0, 900.0));
		kind("texttag", "DestroyTextTag", () -> call("CreateTextTag"));
		kind("hashtable", "FlushParentHashtable", () -> call("InitHashtable"));
		kind("gamecache", "FlushGameCache", () -> {
			final CGameCache cache = new CGameCache("some.w3v");
			call("StoreInteger", cache, "some", "some", 1);
			return cache;
		});
		kind("itempool", "DestroyItemPool", () -> call("CreateItemPool"));
		kind("unitpool", "DestroyUnitPool", () -> call("CreateUnitPool"));
		kind("sound", "KillSoundWhenDone", () -> call("CreateSound", "some.wav", false, true, true, 10, 10, ""));
		kind("weathereffect", "RemoveWeatherEffect",
				() -> call("AddWeatherEffect", new Rectangle(1000, 1000, 400, 400), id("RAhr")));
		kind("fogmodifier", "DestroyFogModifier", () -> {
			final Object fog = call("CreateFogModifierRadius", this.world.game.getPlayer(0), CFogState.VISIBLE, 1200.0,
					1200.0, 300.0, true, false);
			call("FogModifierStart", fog);
			return fog;
		});
		kind("quest", "DestroyQuest", () -> call("CreateQuest"));
		kind("questitem", () -> call("QuestCreateItem", this.kinds.get("quest").live), item -> {
			call("DestroyQuest", this.kinds.get("quest").live);
			this.kinds.get("quest").live = call("CreateQuest");
		});
		kind("defeatcondition", "DestroyDefeatCondition", () -> call("CreateDefeatCondition"));
		kind("multiboard", "DestroyMultiboard", () -> {
			final Object board = call("CreateMultiboard");
			call("MultiboardSetRowCount", board, 2);
			call("MultiboardSetColumnCount", board, 2);
			return board;
		});
		kind("multiboarditem", "MultiboardReleaseItem", () -> call("MultiboardGetItem", this.kinds.get("multiboard").live, 0, 0));
		kind("leaderboard", "DestroyLeaderboard", () -> call("CreateLeaderboard"));
		kind("trackable", () -> call("CreateTrackable", "some.mdx", 1200.0, 1200.0, 0.0), null);
		kind("image", "DestroyImage", () -> call("CreateImage", "some.blp", 64.0, 64.0, 0.0, 1200.0, 1200.0, 0.0, 0.0, 0.0,
				0.0, 1));
		kind("camerasetup", () -> call("CreateCameraSetup"), null);
		kind("unit", "RemoveUnit", () -> unit(1700));
		kind("killed unit", "KillUnit", () -> unit(1700));
		kind("hero", "RemoveUnit", () -> this.world.game.createUnit(new War3ID(id("Xh01")), 0, 1500, 1500, 90));
		kind("killed hero", "KillUnit", () -> this.world.game.createUnit(new War3ID(id("Xh01")), 0, 1500, 1500, 90));
		kind("building", "RemoveUnit", () -> this.world.game.createUnit(new War3ID(id("x0b1")), 0, 1024, 1900, 270));
		kind("item", "RemoveItem", this::item);
		kind("carried item", "RemoveItem", this::carriedItem);
		kind("carried item of a unit that is gone", this::carriedItem, item -> call("RemoveUnit", this.caller.hero));
		kind("destructable", "RemoveDestructable", () -> {
			final CDestructable tree = this.world.tree();
			return tree;
		});
		kind("killed destructable", "KillDestructable", () -> this.world.tree());
		kind("ability", () -> this.caller.hero.getAbilities().get(this.caller.hero.getAbilities().size() - 1),
				ability -> call("RemoveUnit", this.caller.hero));
	}

	private CUnit unit(final float x) {
		return this.world.game.createUnit(new War3ID(id("x001")), 0, x, 1700, 90);
	}

	private CItem item() {
		return this.world.game.createItem(new War3ID(id("xi02")), 1300, 1300);
	}

	private Object carriedItem() {
		final CItem item = item();
		call("UnitAddItem", this.caller.hero, item);
		return item;
	}

	private void newWorld() throws Exception {
		this.world = new NativeTestWorld();
		for (final String type : new String[] { "unit", "item", "destructable", "location" }) {
			try {
				this.world.program.getGlobalScope().getHandleType(type);
			}
			catch (final RuntimeException exc) {
				this.world.declareMissingType(exc);
			}
		}
		if (this.computerPlayer) {
			new JassAIEnvironment(this.world.program, null, null, null, this.world.game, 1, null);
		}
		this.world.renderAnswers.add("CreateSound");
		new SmashJassParser(new StringReader("function Yes takes nothing returns boolean\nreturn true\nendfunction\n"))
				.scanAndParse("test.j", this.world.program);
		this.world.program.initialize();
		drawnThings();
		this.caller = new NativeCaller(this.world);
		nameKinds();
	}

	/** Texts over the map and a type of lightning, which the small game has none of. */
	private void drawnThings() {
		final SimulationRenderController draws = (SimulationRenderController) TestObjects.get(this.world.game,
				"simulationRenderController");
		TestObjects.set(this.world.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> method.getName().equals("createTextTag")
								? new TextTag(new Vector3(), new Vector2(), "", Color.WHITE, 100, 0, 20, -1)
								: method.invoke(draws, args)));
		final DataTable lightnings = (DataTable) ((Map<?, ?>) TestObjects.get(this.world.viewer, "simulationTables"))
				.get("Splats\\LightningData.slk");
		final War3Map map = TestObjects.allocate(War3Map.class);
		TestObjects.set(map, "dataSource", TestObjects.get(this.world.viewer, "dataSource"));
		TestObjects.set(this.world.viewer, "mapMpq", map);
		TestObjects.set(this.world.viewer, "soundLabelParams", new HashMap<>());
		TestObjects.set(this.world.viewer, "loadedScripts", new ArrayList<>());
		TestObjects.set(this.world.viewer, "unitToRenderPeer", new HashMap<>());
		final DataTable none = new DataTable(StringBundle.EMPTY);
		final Warcraft3MapRuntimeObjectData all = new Warcraft3MapRuntimeObjectData(none, none, none, none, none, none, none,
				null, null);
		TestObjects.set(this.world.viewer, "allObjectData", all);
		final GameUI gameUI = (GameUI) TestObjects.get(this.world.viewer, "gameUI");
		final Element skin = new Element("Human", none);
		skin.setField("CommandButtonDisabledArtPath", "Disabled\\");
		TestObjects.set(gameUI, "skin", skin);
		TestObjects.set(gameUI, "skinData", none);
		TestObjects.set(this.world.viewer, "abilityDataUI", new AbilityDataUI(all, gameUI, this.world.viewer));
		final Map<War3ID, ItemUI> items = new HashMap<>();
		items.put(new War3ID(id("xi02")), (ItemUI) NativeNullHandlesTest.instanceOf(ItemUI.class));
		TestObjects.set(TestObjects.get(this.world.viewer, "abilityDataUI"), "rawcodeToItemUI", items);
		lightnings.put("CLPB", new Element("CLPB", lightnings));
	}

	private void freshThings(final Collection<String> wanted) throws Exception {
		this.caller.freshUnits();
		for (final String name : new String[] { "trigger", "timer", "multiboard", "quest" }) {
			make(name);
		}
		for (final String name : wanted) {
			make(name);
		}
	}

	private void make(final String name) throws Exception {
		final Kind kind = this.kinds.get(name);
		try {
			kind.live = kind.making.make();
			if (kind.live == null) {
				this.notMade.put(name, "null");
			}
		}
		catch (final NativeTestWorld.RenderSideAsked exc) {
			this.notMade.put(name, "render side");
			kind.live = null;
		}
		catch (final RuntimeException exc) {
			this.notMade.put(name, describe(exc));
			kind.live = null;
		}
	}

	private void end(final String name) throws Exception {
		final Kind kind = this.kinds.get(name);
		try {
			kind.ending.end(kind.live);
		}
		catch (final NativeTestWorld.RenderSideAsked exc) {
			this.notMade.put(name, "its end asks the render side");
		}
	}

	private static String describe(final Throwable error) {
		Throwable cause = error;
		while (cause.getCause() != null) {
			cause = cause.getCause();
		}
		final StringBuilder text = new StringBuilder(cause.toString());
		int frames = 0;
		for (final StackTraceElement frame : cause.getStackTrace()) {
			if (frame.getClassName().startsWith("com.etheller.") && (frames++ < 4)) {
				text.append(" at ").append(frame.getFileName()).append(':').append(frame.getLineNumber());
			}
		}
		return text.toString();
	}

	/** What a call and the steps after it end with, null for nothing; what is told to go goes between them. */
	private String line(final String name, final NativeArguments arguments, final String goesAfter) throws Exception {
		this.logged.clear();
		final long start = OwnTime.nanos();
		String line = null;
		try {
			final Throwable failure = this.caller.failure(function(name), arguments);
			if (failure != null) {
				line = describe(failure);
			}
			if (goesAfter != null) {
				end(goesAfter);
			}
		}
		catch (final Exception exc) {
			line = "when it goes: " + describe(exc);
		}
		try {
			for (int i = 0; i < STEPS_AFTER; i++) {
				this.world.game.update();
			}
		}
		catch (final Exception exc) {
			line = "in the game afterwards: " + describe(exc);
			newWorld();
		}
		if ((line == null) && !this.logged.isEmpty()) {
			line = "logged: " + this.logged.get(0);
		}
		if ((line == null) && ((OwnTime.nanos() - start) > SLOW_NANOS)) {
			line = "took " + ((OwnTime.nanos() - start) / 1_000_000) + " ms";
		}
		return line;
	}

	/** Things of the engine's own that work stand where the native takes them. */
	private NativeArguments arguments(final int number, final NativeArguments usual, final Map<Integer, String> things) {
		final NativeArguments arguments = this.caller.arguments(number, usual.flag);
		arguments.code = code();
		things.forEach((index, name) -> {
			if (this.kinds.get(name).live != null) {
				arguments.objects[index] = this.kinds.get(name).live;
				arguments.asked[index] = usual.asked[index];
			}
		});
		return arguments;
	}

	private void check(final String name, final Map<String, String> failures) throws Exception {
		int worked = 0;
		String first = null;
		for (int variant = 0; (variant < NUMBERS.length) && (worked < CALLS_CHANGED); variant++) {
			final int number = NUMBERS[variant];
			this.now = name;
			freshThings(this.kinds.keySet());
			NativeArguments usual = this.caller.arguments(number, (variant % 2) == 1);
			usual.code = code();
			String line = line(name, usual, null);
			Map<Integer, List<String>> fitting = fitting(name, usual);
			if ((line != null) && !fitting.isEmpty()) {
				// a stand-in of its class was not enough
				freshThings(this.kinds.keySet());
				usual = arguments(number, usual, first(fitting));
				line = line(name, usual, null);
				fitting = fitting(name, usual);
			}
			if (line != null) {
				first = first == null ? line : first;
				continue;
			}
			worked++;
			final Map<Integer, String> things = first(fitting);
			for (final Map.Entry<Integer, List<String>> entry : fitting.entrySet()) {
				for (final String kind : entry.getValue()) {
					final Map<Integer, String> changed = new LinkedHashMap<>(things);
					changed.put(entry.getKey(), kind);
					final boolean ends = this.kinds.get(kind).ending != null;
					for (final String way : ends ? new String[] { "a ", "a gone ", "a soon gone " } : new String[] { "a " }) {
						final String what = name + " with " + way + kind + " at " + entry.getKey();
						this.now = what;
						freshThings(changed.values());
						final NativeArguments arguments = arguments(number, usual, changed);
						if (way.equals("a gone ")) {
							end(kind);
						}
						note(failures, what, line(name, arguments, way.equals("a soon gone ") ? kind : null));
					}
				}
			}
			for (final int index : usual.objectsRead) {
				freshThings(things.values());
				final NativeArguments arguments = arguments(number, usual, things);
				arguments.nothing[index] = true;
				note(failures, name + " with nothing at " + index, line(name, arguments, null));
			}
			strangeValues(name, number, usual, things, failures);
		}
		if (worked == 0) {
			failures.put(name + " goes through with nothing", first);
		}
	}

	private Map<Integer, List<String>> fitting(final String name, final NativeArguments usual) throws Exception {
		final Map<Integer, List<String>> fitting = new LinkedHashMap<>();
		for (final int index : usual.objectsRead) {
			final Class<?> asked = usual.asked[index] == null ? null : Class.forName(usual.asked[index]);
			final List<String> names = new ArrayList<>();
			int turn = Math.floorMod(name.hashCode() + index, THINGS_OF_NO_KIND_SKIPPED);
			for (final Map.Entry<String, Kind> kind : this.kinds.entrySet()) {
				if ((asked == null) && ((turn++ % THINGS_OF_NO_KIND_SKIPPED) != 0)) {
					continue;
				}
				final Object live = kind.getValue().live;
				// units and players in a collection look the same to the cast
				final boolean players = name.contains("Force") || name.equals("CripplePlayer");
				final boolean otherTags = (live instanceof EnumSetHandle)
						&& (kind.getKey().startsWith("secondary") != isSecondary(name, index));
				final boolean other = otherTags || (asked != null) && asked.isAssignableFrom(CForce.class) && ((live instanceof List)
						|| (players ? live instanceof UnitGroup : live instanceof CForce));
				if ((live != null) && !other && ((asked == null) || asked.isInstance(live))) {
					names.add(kind.getKey());
				}
			}
			if (!names.isEmpty()) {
				fitting.put(index, names);
			}
		}
		return fitting;
	}

	private static boolean isSecondary(final String name, final int index) {
		return name.contains("SecondaryTags") || (name.equals("PopulateTags") && (index == 1));
	}

	private static Map<Integer, String> first(final Map<Integer, List<String>> fitting) {
		final Map<Integer, String> first = new LinkedHashMap<>();
		fitting.forEach((index, names) -> first.put(index, names.get(0)));
		return first;
	}

	private void strangeValues(final String name, final int number, final NativeArguments usual,
			final Map<Integer, String> things, final Map<String, String> failures) throws Exception {
		final int[] numbers = this.computerPlayer ? STRANGE_NUMBERS : PLAYER_NUMBERS;
		for (final int index : usual.numbersRead) {
			for (final int strange : numbers) {
				freshThings(things.values());
				final NativeArguments arguments = arguments(number, usual, things);
				arguments.numbers[index] = strange;
				note(failures, name + " with " + strange + " at " + index, line(name, arguments, null));
			}
		}
		for (final int index : usual.realsRead) {
			for (final float strange : this.computerPlayer ? STRANGE_REALS : new float[] { Float.NEGATIVE_INFINITY }) {
				freshThings(things.values());
				final NativeArguments arguments = arguments(number, usual, things);
				arguments.reals[index] = strange;
				note(failures, name + " with " + strange + " at " + index, line(name, arguments, null));
			}
		}
		for (final int index : usual.textsRead) {
			for (final String strange : new String[] { "", null }) {
				freshThings(things.values());
				final NativeArguments arguments = arguments(number, usual, things);
				arguments.texts[index] = strange;
				note(failures, name + " with the text " + (strange == null ? "null" : "''") + " at " + index,
						line(name, arguments, null));
			}
		}
		for (final CodeJassValue strange : usual.codeRead.isEmpty() ? new CodeJassValue[0]
				: new CodeJassValue[] { null, new InstructionCodeJassValue(-1) }) {
			freshThings(things.values());
			final NativeArguments arguments = arguments(number, usual, things);
			arguments.code = strange;
			note(failures, name + " with no function", line(name, arguments, null));
		}
		if (this.computerPlayer) {
			for (final CUnit strange : new CUnit[] { null, this.caller.dead, this.caller.gone }) {
				freshThings(things.values());
				final NativeArguments arguments = this.caller.arguments(number, usual.flag);
				if (strange == null) {
					Arrays.fill(arguments.nothing, true);
				}
				arguments.unit = strange == null ? null : strange.isDead() ? this.caller.dead : this.caller.gone;
				note(failures, name + " with a strange unit", line(name, arguments, null));
			}
		}
	}

	private static void note(final Map<String, String> failures, final String what, final String line) {
		if (line != null) {
			failures.put(what, line);
		}
	}

	private final class Listening extends PrintStream {
		Listening() {
			super(OutputStream.nullOutputStream());
		}

		@Override
		public void println(final Object said) {
			if (said instanceof Throwable) {
				// asked for by a name there is no file for
				if (!String.valueOf(((Throwable) said).getMessage()).startsWith("No preload file")) {
					NativeGoneThingsTest.this.logged.add(describe((Throwable) said));
				}
			}
			else {
				println(String.valueOf(said));
			}
		}

		@Override
		public void println(final String said) {
			if (TOLD_ERROR.matcher(String.valueOf(said)).find()) {
				NativeGoneThingsTest.this.logged.add(said);
			}
		}
	}

	private Map<String, String> failures(final Collection<String> names) throws Exception {
		final Map<String, String> failures = Collections.synchronizedMap(new TreeMap<>());
		final PrintStream errors = System.err;
		final PrintStream scriptErrors = JassLog.jassLogWriter;
		System.setErr(new Listening());
		JassLog.jassLogWriter = new Listening();
		try {
			assertTimeoutPreemptively(Duration.ofSeconds(170), () -> {
				int count = 0;
				for (final String name : names) {
					if ((count++ % 25) == 0) {
						newWorld();
					}
					try {
						check(name, failures);
					}
					catch (final RuntimeException exc) {
						failures.put(this.now + ", in the preparations after it", describe(exc));
						newWorld();
					}
				}
			}, () -> "it hangs in " + this.now);
		}
		finally {
			System.setErr(errors);
			JassLog.jassLogWriter = scriptErrors;
		}
		return failures;
	}

	private static String lines(final Map<String, String> failures) {
		final StringBuilder lines = new StringBuilder();
		failures.forEach((what, line) -> lines.append(what).append(": ").append(line).append('\n'));
		return lines.toString();
	}

	private Set<String> names() throws Exception {
		newWorld();
		final Set<String> names = new TreeSet<>(this.world.program.getJassNativeManager().getUndeclaredNativeNames());
		names.removeAll(LEFT_OUT);
		return names;
	}

	private void noneFails(final int from, final int to) throws Exception {
		final List<String> names = new ArrayList<>(names());
		final Map<String, String> failures = failures(
				names.subList((names.size() * from) / 3, (names.size() * to) / 3));
		assertEquals("", lines(this.notMade), "a thing the test makes is not there");
		assertEquals("", lines(failures));
	}

	@Test
	void theFirstNativesOfTheMapsDoNotFail() throws Exception {
		noneFails(0, 1);
	}

	@Test
	void theNextNativesOfTheMapsDoNotFail() throws Exception {
		noneFails(1, 2);
	}

	@Test
	void theLastNativesOfTheMapsDoNotFail() throws Exception {
		noneFails(2, 3);
	}

	@Test
	void noNativeOfTheComputerPlayersFails() throws Exception {
		final Set<String> maps = names();
		this.computerPlayer = true;
		final Set<String> names = names();
		names.removeAll(maps);
		assertEquals("", lines(failures(names)));
	}

	/** The frames a script made, those it destroyed and one under them, in every place a native of the frames has. */
	@Test
	void noNativeOfTheFramesFails() throws Exception {
		final SavedFramesTest.Game game = new SavedFramesTest.Game();
		game.program.getGlobalScope().registerHandleType("event");
		game.program.getGlobalScope().registerHandleType("frameeventtype");
		final Map<String, String> failures = new TreeMap<>();
		for (final String type : new String[] { "FRAME", "BACKDROP", "TEXT", "GLUEBUTTON", "SLIDER", "CHECKBOX", "EDITBOX",
				"TEXTAREA", "SIMPLEFRAME", "STATUSBAR", "SPRITE" }) {
			for (final String name : new TreeSet<>(game.program.getJassNativeManager().getUndeclaredNativeNames())) {
				frames(game, name, type, failures);
			}
		}
		assertEquals("", lines(failures));
	}

	private static long allocated() {
		return ((ThreadMXBean) ManagementFactory.getThreadMXBean()).getThreadAllocatedBytes(Thread.currentThread().getId());
	}

	private static void frames(final SavedFramesTest.Game game, final String name, final String type,
			final Map<String, String> failures) throws Exception {
		final String[] ways = { "live", "none", "gone", "under a gone one", "soon gone" };
		for (final String way : ways) {
			for (final int number : new int[] { 0, -1, Integer.MAX_VALUE, Integer.MIN_VALUE }) {
				for (final float real : new float[] { 0.1f, 0, -1, 1e9f, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
						Float.NaN }) {
					for (final String text : new String[] { "some", "", null }) {
						if ((number != 0 ? 1 : 0) + (real != 0.1f ? 1 : 0) + ("some".equals(text) ? 0 : 1) > 1) {
							continue;
						}
						final UIFrame root = game.ui;
						final UIFrame parent = game.frame("BlzCreateFrameByType", "FRAME", "Parent", root, "", 0);
						final UIFrame frame = game.frame("BlzCreateFrameByType", type, "Some", parent, "", 0);
						final UIFrame other = game.frame("BlzCreateFrameByType", "FRAME", "Other", root, "", 0);
						if (way.contains("gone") && !way.startsWith("soon")) {
							game.call("BlzDestroyFrame", way.equals("gone") ? frame : parent);
						}
						final long before = allocated();
						final NativeArguments arguments = new NativeArguments(null, number, true, null);
						Arrays.fill(arguments.reals, real);
						Arrays.fill(arguments.texts, text);
						String line = null;
						try {
							callWithFrames(game, name, arguments, way.equals("none") ? null : frame, other);
							game.state.flushFrames();
							if (way.equals("soon gone")) {
								game.call("BlzDestroyFrame", parent);
								game.state.flushFrames();
							}
							else {
								game.call("BlzDestroyFrame", other);
								game.state.flushFrames();
							}
						}
						catch (final RuntimeException exc) {
							line = describe(exc);
						}
						if ((line == null) && ((allocated() - before) > MOST_BYTES)) {
							line = "takes " + ((allocated() - before) >> 20) + " MB";
						}
						note(failures, name + " with a " + type + " " + way + ", " + number + ", " + real + ", " + text, line);
						game.call("BlzDestroyFrame", parent);
						game.call("BlzDestroyFrame", other);
					}
				}
			}
		}
	}

	private static void callWithFrames(final SavedFramesTest.Game game, final String name,
			final NativeArguments arguments, final UIFrame frame, final UIFrame other) throws Exception {
		int frames = 0;
		for (int learnt = 0;; learnt++) {
			try {
				game.program.getJassNativeManager().getUndeclaredNative(name).call(arguments.values,
						game.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
				return;
			}
			catch (final ClassCastException exc) {
				final Matcher matcher = NativeNullHandlesTest.CAST.matcher(String.valueOf(exc.getMessage()));
				final int index = matcher.find() ? arguments.wronglyTyped(matcher.group(1)) : -1;
				if ((index == -1) || (learnt > NativeArguments.MOST_ARGUMENTS)) {
					throw exc;
				}
				final Class<?> asked = Class.forName(matcher.group(2));
				if (UIFrame.class.isAssignableFrom(asked)) {
					arguments.objects[index] = frames++ == 0 ? frame : other;
				}
				else if (asked == ConvertedConstant.class) {
					arguments.objects[index] = SavedFramesTest.origin(0);
				}
				else {
					arguments.objects[index] = NativeNullHandlesTest.instanceOf(asked);
				}
			}
		}
	}
}
