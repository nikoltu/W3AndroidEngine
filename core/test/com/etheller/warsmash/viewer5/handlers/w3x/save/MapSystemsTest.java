package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.StreamUtils;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * The systems large maps are made of, each small in a script of its own that says WRONG when its rules are broken. Each
 * goes the same way as JASS, as JASS written out as Lua, as Lua written by hand, over saves and in a replay.
 *
 * -Dsystems.minutes=120 (to the test process, as by JAVA_TOOL_OPTIONS) plays longer games; from 20 minutes on it also
 * tells what never stops growing in memory, and prints how long the steps took.
 */
class MapSystemsTest {
	private static final int MINUTES = Integer.getInteger("systems.minutes", 2);
	private static final int END = MINUTES * 20 * 60;
	/** Steps between two looks at the whole world. */
	private static final int APART = 20 * MINUTES;

	private static String read(final String name) throws IOException {
		try (InputStream in = MapSystemsTest.class.getResourceAsStream("/systems/" + name)) {
			return StreamUtils.copyStreamToString(in, 1 << 14, StandardCharsets.UTF_8.name()).replace("\r", "");
		}
	}

	/** The script of a system, or of several that share a map, as "damage.j+waves.j"; each keeps its names to itself. */
	private static String system(final String name) throws IOException {
		final String[] names = name.split("\\+");
		if (names.length == 1) {
			return read(name);
		}
		final StringBuilder globals = new StringBuilder("globals\n");
		final StringBuilder functions = new StringBuilder();
		final StringBuilder main = new StringBuilder("function main takes nothing returns nothing\n");
		for (int i = 0; i < names.length; i++) {
			String text = read(names[i]);
			final Set<String> own = new TreeSet<>();
			final Matcher named = Pattern.compile("(?m)^function (\\w+)").matcher(text);
			while (named.find()) {
				own.add(named.group(1));
			}
			for (final String line : text.substring(text.indexOf("globals\n") + 8, text.indexOf("\nendglobals")).trim().split("\n")) {
				own.add(line.replaceFirst("^\\w+( array)? (\\w+).*", "$2"));
			}
			for (final String word : own) {
				text = text.replaceAll("(?m)\\b" + word + "\\b(?=([^\"\n]*\"[^\"\n]*\")*[^\"\n]*$)", word + "Of" + i)
						.replace("ExecuteFunc(\"" + word + "\")", "ExecuteFunc(\"" + word + "Of" + i + "\")");
			}
			globals.append(text, text.indexOf("globals\n") + 8, text.indexOf("endglobals"));
			functions.append(text.substring(text.indexOf("endglobals\n") + 11));
			main.append("call ExecuteFunc(\"mainOf").append(i).append("\")\n");
		}
		return globals.append("endglobals\n").append(functions).append(main).append("endfunction\n").toString();
	}

	/** The system with the types and those of the natives it calls. */
	private static String withNatives(final String system) throws IOException {
		final StringBuilder script = new StringBuilder();
		for (final String line : read("natives.j").split("\n")) {
			if (line.startsWith("type ") || Pattern.compile("\\b" + line.split(" ")[1] + "\\b").matcher(system).find()) {
				script.append(line).append('\n');
			}
		}
		return script + system;
	}

	/** The system as someone would write it in Lua; the scripts divide no integers. */
	private static String byHand(final String jass) {
		final StringBuilder lua = new StringBuilder();
		boolean globals = false;
		for (final String line : jass.split("\n")) {
			if (line.startsWith("//")) {
				continue;
			}
			if (line.equals("globals") || line.equals("endglobals")) {
				globals = line.equals("globals");
				continue;
			}
			String text = line;
			final Matcher variable = Pattern.compile("(local )?(\\w+)( array)? (\\w+)( = .*)?").matcher(line);
			if ((globals || line.startsWith("local ")) && variable.matches()) {
				final String type = variable.group(2);
				text = (globals ? "" : "local ") + variable.group(4)
						+ (variable.group(3) == null ? variable.group(5) == null ? " = nil" : variable.group(5)
								: " = __jarray(" + (type.equals("integer") ? "0"
										: type.equals("real") ? "0.0" : type.equals("boolean") ? "false" : "nil") + ")");
			}
			final Matcher head = Pattern.compile("function (\\w+) takes (.*) returns \\w+").matcher(text);
			if (head.matches()) {
				final String takes = head.group(2);
				text = "function " + head.group(1) + "(" + (takes.equals("nothing") ? "" : takes.replaceAll("\\w+ (\\w+)", "$1"))
						+ ")";
			}
			else {
				text = text.replaceFirst("^(call|set) ", "").replaceFirst("^exitwhen (.*)$", "if $1 then break end")
						.replaceFirst("^loop$", "while true do").replaceFirst("^end(if|loop|function)$", "end")
						.replaceAll("\\bfunction (\\w+)", "$1").replaceAll("\\bnull\\b", "nil").replace("!=", "~=")
						.replaceAll("'(\\w{4})'", "FourCC('$1')")
						.replaceFirst("^return a / b$", "return a // b");
				if (text.contains("\"")) {
					text = text.replace(" + ", " .. ");
				}
			}
			lua.append(text).append('\n');
		}
		return lua.toString();
	}

	private enum Way {
		JASS, WRITTEN_OUT, BY_HAND
	}

	private static final class SystemMap extends SameScriptBothWays.Told {
		private final Way way;
		private final String system;
		private final boolean played;
		private final boolean reads;
		private int told;
		private Matcher vote;
		private String code;

		/** @param played whether the players give their commands; a replay has them */
		SystemMap(final String name, final Way way, final boolean played) throws IOException {
			super(withNatives(system(name)));
			this.way = way;
			this.system = way == Way.BY_HAND ? byHand(system(name)) : null;
			this.played = played;
			this.reads = name.contains("heroes.j");
		}

		@Override
		boolean inLua() {
			return this.way != Way.JASS;
		}

		@Override
		String lua() {
			return this.system;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String still = "movetp=\nspd=0\nweapsOn=0\nacquire=0\ncollision=0\n";
			return "[x001]\n" + OldSaveWorld.FIGHTER + "\nHP=200\ntype=\n[x004]\n" + OldSaveWorld.FIGHTER
					+ "\nrangeN1=400\nweapTp1=missile\nMissilespeed=900\nMissileHoming=1\nHP=150\ntype=\n[x0p1]\n"
					+ OldSaveWorld.FIGHTER + '\n' + still + "HP=100000\nregenHP=0\n[x0d1]\n" + OldSaveWorld.FIGHTER + '\n' + still
					+ "abilList=Aloc\nmanaN=1000\nmana0=1000\ncastpt=0\ncastbsw=0\nHP=100\ntype=\n[x0c1]\n" + OldSaveWorld.FIGHTER
					+ "\nweapsOn=0\nacquire=0\nHP=70\ntype=\n[x0b2]\n"
					+ "isbldg=1\ndefType=fort\ncollision=36\nsight=900\nnsight=600\ntargType=structure\nrace=human\n"
					+ "pathTex=own4\nHP=500\nweapsOn=1\natkType1=pierce\nweapTp1=missile\nrangeN1=600\ncool1=0.8\n"
					+ "dmgpt1=0.3\ndmgplus1=20\ndice1=1\nsides1=5\ntargs1=ground\nacquire=600\n"
					+ "Missilespeed=900\nMissileHoming=1\n[Xh01]\n" + OldSaveWorld.FIGHTER
					+ "\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nmanaN=0\nPropernames=First\nnameCount=1\n"
					+ sold("Xh02") + sold("Xh03") + sold("Xh04") + "[x0t1]\n" + OldSaveWorld.FIGHTER
					+ "\nisbldg=1\ndefType=fort\ncollision=72\ntargType=structure\npathTex=own4\nHP=50000\nweapsOn=0\n"
					+ "abilList=Aneu,Avul,Asud\nSellunits=Xh02,Xh03,Xh04\n[x0r1]\n" + OldSaveWorld.FIGHTER
					+ "\nHP=120\nspd=0\nmovetp=\n[x0h1]\n" + OldSaveWorld.FIGHTER
					+ "\nHP=100000\nacquire=0\nweapsOn=0\nabilList=Axch\nmanaN=1000\nmana0=1000\nregenMana=100\ncastpt=0\ncastbsw=0\n";
		}

		private static String sold(final String id) {
			return "[" + id + "]\n" + OldSaveWorld.FIGHTER
					+ "\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nmanaN=0\nPropernames=First\nnameCount=1\nabilList=AInv\n"
					+ "heroAbilList=AHtb\ngoldcost=0\nlumbercost=0\nfused=0\nstockMax=5\nstockInitial=5\nstockStart=0\nstockRegen=1\n";
		}

		@Override
		String items() {
			final String item = "HP=75\ndroppable=1\nclass=Permanent\n";
			return "[xi01]\nHP=75\nclass=Permanent\n[xi02]\n" + item + "[xi03]\n" + item + "[xi04]\n" + item + "[xi05]\n" + item
					+ "uses=1\n";
		}

		@Override
		String misc() {
			return "MaxHeroLevel=10\nNeedHeroXP=200\nNeedHeroXPFormulaA=1\nNeedHeroXPFormulaB=100\nNeedHeroXPFormulaC=0\n";
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder("[Aloc]\ncode=Aloc\nlevels=1\n[Amrf]\ncode=Amrf\nlevels=1\n"
					+ "[Adef]\ncode=Adef\nlevels=1\nDataA1=0.5\nDataB1=0\nDataC1=0.3\nDataD1=0.1\nDataF1=0.3\nBuffID1=Bdef\n");
			text.append("[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n[Aneu]\ncode=Aneu\nlevels=1\n"
					+ "DataA1=4000\nDataB1=4\nDataC1=1\nDataD1=1\n[Avul]\ncode=Avul\nlevels=1\n"
					+ "[Axch]\ncode=ANcl\nlevels=1\nRng1=900\nCost1=0\nCool1=0\nDataA1=3\nDataB1=0\nDataC1=1\nDataD1=0\n"
					+ "DataE1=0\nDataF1=channel\n[Axau]\ncode=Aasl\nlevels=1\nArea1=10\nDataA1=-0.3\nDataB1=0\ntargs1=self\n"
					+ "BuffID1=Bxau\n[Axbk]\ncode=Aspb\nlevels=1\nDataA1=Axau\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=spellbook\n");
			for (final String spell : new String[] { "AHtb", "AHtc" }) {
				text.append('[').append(spell).append("]\ncode=").append(spell).append("\nlevels=3\n");
				for (int level = 1; level <= 3; level++) {
					for (final String field : new String[] { "Rng=900", "Dur=1", "HeroDur=1", "Area=250", "Cost=10", "Cool=5",
							"DataA=" + (30 * level), "targs=ground,enemy", "BuffID=" + (spell.equals("AHtb") ? "BPSE" : "BHtc") }) {
						text.append(field.replace("=", level + "=")).append('\n');
					}
				}
				text.append("Missilespeed=900\nMissileHoming=1\n");
			}
			return text.toString();
		}

		@Override
		void clicked(final ContinuedGame game, final int player, final int dialog, final int button) {
			final CScriptDialogButton clicked = (CScriptDialogButton) game.game.getHandleIdAllocator().handleOfId(button,
					"button");
			clicked.click((CScriptDialog) game.game.getHandleIdAllocator().handleOfId(dialog, "dialog"),
					game.game.getPlayer(player), false);
		}

		/** What a script draws and plays for one player is only told. */
		@Override
		boolean showsAtOnce() {
			return false;
		}

		/** The fields of abilities the scripts change, by the table of the game's own data. */
		@Override
		void placed(final ContinuedGame game) {
			// Maps hear of a player who leaves only while another human plays.
			for (int player = 0; player < 3; player++) {
				game.game.getPlayer(player).setController(CMapControl.USER);
				game.game.getPlayer(player).setSlotState(CPlayerSlotState.PLAYING);
			}
			final byte[] fields = String.join("\r\n", "ID;PWXL;N;E", "B;X6;Y3;D0", "C;Y1;X1;K\"ID\"", "C;X2;K\"field\"",
					"C;X3;K\"slk\"", "C;X4;K\"repeat\"", "C;X5;K\"data\"", "C;X6;K\"type\"", "C;Y2;X1;K\"Htb1\"",
					"C;X2;K\"Data\"", "C;X3;K\"AbilityData\"", "C;X4;K3", "C;X5;K1", "C;X6;K\"unreal\"", "C;Y3;X1;K\"Htc1\"",
					"C;X2;K\"Data\"", "C;X3;K\"AbilityData\"", "C;X4;K3", "C;X5;K1", "C;X6;K\"unreal\"", "E", "")
					.getBytes(StandardCharsets.UTF_8);
			TestObjects.set(game.viewer(), "dataSource", Proxy.newProxyInstance(MapSystemsTest.class.getClassLoader(),
					new Class<?>[] { DataSource.class },
					(proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) true
							: method.getReturnType() == DataSource.class ? proxy
									: method.getReturnType() == InputStream.class
													? new ByteArrayInputStream(String.valueOf(args[0]).endsWith("AbilityMetaData.slk")
															? fields : new byte[0]) : null));
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (this.played && (step == ((END * 3) / 4))) {
				game.command(1, player -> player.leaveGame());
			}
			if (this.played) {
				answer(step, game);
			}
		}

		private static boolean isThere(final int player, final int step) {
			return (player == 0) || (step < ((END * 3) / 4));
		}

		/** The players of heroes.j, who read what it tells them. */
		private void answer(final int step, final ContinuedGame game) {
			this.told = Math.min(this.told, game.said.size());
			for (; this.told < game.said.size(); this.told++) {
				final String line = game.said.get(this.told);
				final Matcher asked = Pattern.compile("vote (\\d+) (\\d+) (\\d+)").matcher(line);
				final Matcher written = Pattern.compile("code (\\S{18})").matcher(line);
				if (asked.find()) {
					this.vote = asked;
				}
				if (written.find()) {
					this.code = written.group(1);
				}
			}
			if ((this.vote != null) && ((step % 20) < 2)) {
				final int dialog = Integer.parseInt(this.vote.group(1));
				final int button = Integer.parseInt(this.vote.group((step % 300) < 200 ? 3 : 2));
				if (isThere(step % 20, step)) {
					game.command(step % 20, player -> player.clickDialogButton(dialog, button));
				}
				if ((step % 20) == 1) {
					this.vote = null;
				}
			}
			final int part = step % 400;
			if (!this.reads) {
				return;
			}
			final String says = part == 150 ? "-save" : (part == 170) && (this.code != null) ? "-load " + this.code
					: (part == 180) && (this.code != null) ? "-load 1" + this.code.substring(1, 17) + "-" : part == 330 ? "-repick" : null;
			if ((says != null) && isThere((step / 400) % 2, step)) {
				game.command((step / 400) % 2, player -> player.chatMessage(0, 0, says));
			}
		}
	}

	/** What a game said and was: the whole world now and then. */
	private static final class Played {
		final List<String> said = new ArrayList<>();
		final List<List<String>> worlds = new ArrayList<>();
		/** What a long game holds after each quarter but the first steps. */
		final List<Map<String, Integer>> held = new ArrayList<>();
		/** Microseconds of a step, for each stretch of the game. */
		final List<String> times = new ArrayList<>();

		private void look(final ContinuedGame game) {
			// Nothing is drawn here, so what the picture was told still waits for it.
			final LocalUiLink link = ((LocalUiLink.Holder) game.viewer()).localUiLink();
			((Collection<?>) TestObjects.get(link, "waiting")).clear();
			((Collection<?>) TestObjects.get(link.commands(), "waiting")).clear();
			final ReachableObjects reachable = new ReachableObjects(game.game, game.viewer());
			final Map<String, Integer> counts = new TreeMap<>(reachable.instances);
			reachable.held.forEach((field, count) -> counts.put("in " + field, count));
			// The path search keeps the squares and graphs of its widest searches so far, never more than the map has.
			for (final Class<?> type : new Class<?>[] { int[].class, float[].class, CUnit[].class }) {
				reachable.ways(type, array -> true).forEach((way, count) -> {
					if (way.startsWith(" .CSimulation=CSimulation .pathfinding")) {
						counts.computeIfPresent(type.getName().replace("com.etheller.warsmash.viewer5.handlers.w3x.", ""),
								(name, all) -> all - count);
					}
				});
			}
			// The parts of the map units have been to, the players' commands for the replay, the numbers of handles, of
			// which Lua gives each one once and keeps a byte or two of, what stands for a destroyed one until the garbage
			// collector comes, and the
			// buttons whose number a script asked for, which nothing gives back, with the list each of them has.
			counts.keySet().removeIf(name -> name.contains("Bucket") || name.startsWith("in ContinuedGame.")
					|| name.startsWith("java.lang.") || name.endsWith("LuaHandleNumbers$Page")
					|| name.equals("in Page.packed")
					// at most one page for each object that is there, and one set of quarters for each leaf of the tree
					|| name.equals("in Page.ids") || name.equals("in Page.values") || name.equals("in Quadtree.quarters")
					|| name.startsWith("[B") || name.contains("CPlayerCommandLog") || name.endsWith("CScriptDialogButton")
					|| name.equals("java.util.ArrayList") || name.startsWith("in Entry.")
					|| name.endsWith("LuaHandles$Released") || name.equals("in LuaHandles.releasedByHandleId"));
			counts.put("handle ids", game.game.getHandleIdAllocator().getNextHandleId() - 0x100000);
			this.held.add(counts);
		}

		String growing() {
			final StringBuilder growing = new StringBuilder();
			for (final String name : this.held.isEmpty() ? new TreeSet<String>() : this.held.get(3).keySet()) {
				final int[] counts = new int[4];
				for (int i = 0; i < 4; i++) {
					counts[i] = this.held.get(i).getOrDefault(name, 0);
				}
				// What is never let go comes in at one pace; the units in a fight go up and down.
				final float pace = (counts[3] - counts[0]) / 6f;
				if (((counts[1] - counts[0]) > pace) && ((counts[2] - counts[1]) > pace) && ((counts[3] - counts[2]) > pace)
						&& (counts[3] > ((counts[0] * 1.1f) + 12))) {
					growing.append(name).append(' ').append(Arrays.toString(counts)).append("; ");
				}
			}
			return growing.toString();
		}
	}

	private static Played play(final SystemMap story, final int... saves) throws IOException {
		return playOn(0, story, saves);
	}

	private static Played playOn(final int machine, final SystemMap story, final int... saves) throws IOException {
		final Played played = new Played();
		ContinuedGame game = new ContinuedGame(story);
		TestObjects.set(game.viewer(), "localPlayerIndex", machine);
		int saved = 0;
		final boolean looks = (MINUTES >= 20) && (machine == 0) && (saves.length == 0);
		for (int step = APART; step <= END; step += APART) {
			if ((saved < saves.length) && (saves[saved] <= step)) {
				game.playTo(saves[saved++]);
				final ContinuedGame loaded = ContinuedGame.load(story, game.save());
				played.said.addAll(game.said);
				game.close();
				game = loaded;
			}
			final long before = System.nanoTime();
			game.playTo(step);
			if (looks) {
				played.times.add(String.valueOf((System.nanoTime() - before) / APART / 1000));
				if ((step % (END / 4)) == 0) {
					played.look(game);
				}
			}
			played.worlds.add(SameScriptBothWays.world(game));
		}
		played.said.addAll(game.said);
		game.close();
		return played;
	}

	private static String difference(final Played first, final Played other, final boolean worlds) {
		for (int i = 0; worlds && (i < first.worlds.size()); i++) {
			if (!first.worlds.get(i).equals(other.worlds.get(i))) {
				return "the world at step " + ((i + 1) * APART)
						+ ContinuedGame.rowDifference(first.worlds.get(i), other.worlds.get(i));
			}
		}
		final List<String> said = new ArrayList<>(first.said);
		final List<String> others = new ArrayList<>(other.said);
		if (!worlds) {
			said.replaceAll(MapSystemsTest::ofAll);
			others.replaceAll(MapSystemsTest::ofAll);
		}
		return said.equals(others) ? "" : "said" + ContinuedGame.rowDifference(said, others);
	}

	private static Played replayed(final String name, final Way way) throws IOException {
		final ContinuedGame game = new ContinuedGame(new SystemMap(name, way, true));
		game.playTo(0);
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final CReplayRecorder recorder = new CReplayRecorder(game.game,
				new CReplayWriter(bytes, new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 1, 1, 1, 1L, 7, 0, 1f,
						CMapDifficulty.NORMAL, 10, Collections.emptyList(), null)),
				SimulationChecksum.sliced(10));
		for (int step = 1; step <= END; step++) {
			game.playTo(step);
			recorder.afterStep();
		}
		recorder.finish();
		game.close();
		final CReplay replay = CReplay.read(new ByteArrayInputStream(bytes.toByteArray()));
		assertTrue(replay.getCommands().size() > 0);
		final ContinuedGame again = new ContinuedGame(new SystemMap(name, way, false));
		again.playTo(0);
		final CReplayPlayer player = new CReplayPlayer(replay, again.game, SimulationChecksum.sliced(10));
		final Played played = new Played();
		for (int step = 1; step <= END; step++) {
			player.beforeStep();
			again.playTo(step);
			player.afterStep();
			if ((step % APART) == 0) {
				played.worlds.add(SameScriptBothWays.world(again));
			}
		}
		assertEquals(-1, player.getDesyncTick(), player.report());
		played.said.addAll(again.said);
		again.close();
		return played;
	}

	private static void tellWrong(final StringBuilder report, final Way way, final Played played) {
		for (final String line : played.said) {
			if (line.contains("WRONG") && (report.length() < 3000)) {
				report.append(way).append(' ').append(line).append('\n');
			}
		}
	}

	/**
	 * @param sameByHand whether a map in Lua says the same as one in JASS. It does not where the sums of reals decide, which
	 *                   JASS rounds its own way, or a unit made in a region, which enters it a step earlier in Lua.
	 */
	private static List<String> goesOneWay(final String name, final boolean sameByHand) throws IOException {
		final int[] saves = { 37, (END / 3) + 7, (END / 2) + 13, END - 111 };
		final StringBuilder report = new StringBuilder();
		final Played jass = play(new SystemMap(name, Way.JASS, true));
		for (final Way way : Way.values()) {
			if ((way == Way.BY_HAND) && (name.indexOf('+') >= 0) && (MINUTES < 20)) {
				continue;
			}
			final boolean worlds = way != Way.BY_HAND;
			final Played whole = way == Way.JASS ? jass : play(new SystemMap(name, way, true));
			if (name.indexOf('+') < 0) {
				// Systems that share a map get in each other's way.
				tellWrong(report, way, whole);
			}
			if ((way == Way.BY_HAND) || name.contains("heroes.j")) {
				// Not given again: the numbers of destroyed handles there, and of the buttons of a dialog anywhere.
				whole.held.forEach(held -> held.remove("handle ids"));
			}
			append(report, way + " grows", whole.growing());
			if (worlds || sameByHand) {
				append(report, way + " otherwise than JASS", difference(jass, whole, worlds));
			}
			append(report, way + " saved", difference(whole, play(new SystemMap(name, way, true), saves), true));
			if (way != Way.WRITTEN_OUT) {
				final Played other = playOn(1, new SystemMap(name, way, true));
				other.said.replaceAll(MapSystemsTest::ofAll);
				final Played one = new Played();
				one.worlds.addAll(whole.worlds);
				whole.said.forEach(line -> one.said.add(ofAll(line)));
				append(report, way + " on the other machine", difference(one, other, true));
			}
			append(report, way + " replayed", difference(whole, replayed(name, way), true));
		}
		if (!jass.times.isEmpty()) {
			System.err.println("Steps of " + name + " in microseconds: " + jass.times);
		}
		assertEquals("", report.toString());
		return jass.said;
	}

	/** What each player's machine counts by itself is left out, and the numbers of handles, which Lua frees later. */
	private static String ofAll(final String line) {
		return line.replaceAll("views \\d+", "views").replaceAll("vote .*", "vote");
	}

	private static void append(final StringBuilder report, final String what, final String difference) {
		if (!difference.isEmpty()) {
			report.append(what).append(": ").append(difference).append('\n');
		}
	}

	/** Each of these was counted, so the rules were put to the test at all. */
	private static void didAll(final List<String> said, final String... counts) {
		for (final String count : counts) {
			final Pattern pattern = Pattern.compile("\\b" + count + " (\\d+)");
			int most = 0;
			for (final String line : said) {
				final Matcher matcher = pattern.matcher(line);
				if (matcher.find()) {
					most = Math.max(most, Integer.parseInt(matcher.group(1)));
				}
			}
			assertTrue(most > 0, count);
		}
	}

	@Test
	void aDamageEngine() throws IOException {
		didAll(goesOneWay("damage.j", true), "hits", "crits", "blocked", "returned", "stolen", "prevented", "slain", "died");
	}

	@Test
	void movementByScript() throws IOException {
		didAll(goesOneWay("movement.j", false), "pushes", "stopped", "jumps", "shots", "struck", "lost", "walked", "killed");
	}

	@Test
	void castersForOneSpell() throws IOException {
		didAll(goesOneWay("dummies.j", true), "made", "casts", "hits", "killed");
	}

	@Test
	void numbersListsAndTimersUsedAgain() throws IOException {
		didAll(goesOneWay("structures.j", false), "born", "gone", "deaths", "fired", "rounds", "refused");
	}

	@Test
	void wavesAndTowers() throws IOException {
		didAll(goesOneWay("waves.j", true), "left", "spawned", "killed", "leaked", "turned", "falls", "revived");
	}

	@Test
	void itemsInStacksAndCampsThatComeBack() throws IOException {
		didAll(goesOneWay("items.j", false), "deaths", "bounties", "returned", "picked", "dropped", "stacks", "recipes", "tags");
	}

	@Test
	void spellsOfAScript() throws IOException {
		didAll(goesOneWay("spells.j", false), "effects", "finished", "broken", "pulses", "struck", "marks", "renewed", "faded",
				"seen", "booked", "landed");
	}

	@Test
	void votesHeroesAndCodes() throws IOException {
		didAll(goesOneWay("heroes.j", true), "sold", "repicks", "written", "read", "refused", "answered", "decided", "kicked",
				"pans", "shakes");
	}

	@Test
	void aHeroMap() throws IOException {
		didAll(goesOneWay("damage.j+items.j+spells.j", false), "hits", "crits", "deaths", "recipes", "pulses", "booked");
	}

	@Test
	void aDefenceMapWithHeroesToPick() throws IOException {
		didAll(goesOneWay("heroes.j+waves.j+dummies.j", false), "sold", "read", "kicked", "spawned", "killed", "casts");
	}

	@Test
	void aMapOfMovedUnitsWithNumbers() throws IOException {
		didAll(goesOneWay("structures.j+movement.j+items.j", false), "born", "gone", "pushes", "struck", "deaths", "bounties");
	}

	@Test
	void theOrderThingsHappenIn() throws IOException {
		didAll(goesOneWay("order.j", true), "entered", "echoes", "wakes", "texts", "killed");
	}
}
