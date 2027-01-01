package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.NoTexture;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.ReplayPanel;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.WatcherStats;

/**
 * The lists of who watches, of the same game for a long time: players come and go with a jump, heroes fall, are brought
 * back and change places, and what is in work changes. Each line says what its player has now and nothing of before.
 */
class WatcherPanelsByChanceTest {
	private static final int ROUNDS = 400;
	private static final int STATISTICS = 1;
	private static final int PRODUCTION = 2;
	private static final int HEROES = 3;
	private static final int[][] SHAPES = { { 1024, 768 }, { 1920, 1080 }, { 2400, 1080 }, { 2208, 1840 } };

	private static final War3ID RESEARCH = War3ID.fromString("Rh01");

	@TempDir
	Path saves;

	private final Random random = new Random(5);
	private final Set<String> reached = new TreeSet<>();
	private final Map<Texture, String> pictures = new IdentityHashMap<>();

	private WatcherStats stats() {
		final WatcherStats stats = new WatcherStats();
		stats.playerCount = 2 + this.random.nextInt(23);
		stats.players = new WatcherStats.PlayerRow[stats.playerCount];
		for (int i = 0; i < stats.playerCount; i++) {
			final WatcherStats.PlayerRow row = new WatcherStats.PlayerRow();
			stats.players[i] = row;
			row.playerIndex = i;
			row.computer = this.random.nextInt(3) == 0;
			row.name = "P" + this.random.nextInt(4);
			row.color = this.random.nextInt(24);
			row.team = this.random.nextInt(12);
			row.gold = this.random.nextInt(3) == 0 ? 0 : this.random.nextInt(1000000);
			row.lumber = this.random.nextInt(90000);
			row.foodUsed = this.random.nextInt(300);
			row.foodCap = this.random.nextInt(300);
			row.upkeepLevel = this.random.nextInt(3);
			row.actionsPerMinute = row.computer ? -1 : this.random.nextInt(400);
			row.heroCount = this.random.nextInt(9);
			row.heroes = new WatcherStats.HeroRow[row.heroCount];
			for (int j = 0; j < row.heroCount; j++) {
				final WatcherStats.HeroRow hero = new WatcherStats.HeroRow();
				row.heroes[j] = hero;
				hero.typeId = type();
				hero.level = 1 + this.random.nextInt(10);
				hero.dead = this.random.nextInt(3) == 0;
				hero.reviving = hero.dead && this.random.nextBoolean();
				hero.reviveProgress = hero.reviving ? this.random.nextInt(100) / 100f : 0;
				hero.life = hero.dead ? 0 : this.random.nextInt(100) / 100f;
				hero.mana = hero.dead ? 0 : this.random.nextInt(100) / 100f;
			}
			row.productionCount = this.random.nextInt(10);
			row.production = new WatcherStats.ProductionEntry[row.productionCount];
			for (int j = 0; j < row.productionCount; j++) {
				final WatcherStats.ProductionEntry entry = new WatcherStats.ProductionEntry();
				row.production[j] = entry;
				entry.typeId = type();
				if (this.random.nextInt(3) == 0) {
					entry.kind = WatcherStats.ProductionEntry.RESEARCH;
					entry.typeId = RESEARCH.getValue();
					entry.level = this.random.nextInt(3);
				}
				entry.count = 1 + this.random.nextInt(3);
				entry.progress = this.random.nextInt(100) / 100f;
			}
		}
		return stats;
	}

	private int type() {
		return War3ID.fromString("xh0" + this.random.nextInt(5)).getValue();
	}

	@SuppressWarnings("unchecked")
	private void pictures(final GameWindows windows) {
		WatcherPanelsTest.withoutUnitArt(windows);
		final Map<War3ID, UnitIconUI> icons = new HashMap<>();
		for (int i = 0; i < 5; i++) {
			final Texture texture = NoTexture.make();
			this.pictures.put(texture, "xh0" + i);
			((Map<String, Texture>) TestObjects.get(windows.hud.stage.root, "pathToTexture")).put("xh0" + i, texture);
			final IconTexture icon = new IconTexture(windows.hud.stage.root, "xh0" + i);
			icons.put(War3ID.fromString("xh0" + i), new UnitIconUI(icon, icon, 0, 0, "", "", 'A', "", ""));
		}
		TestObjects.set(windows.hud.stage.viewer.getAbilityDataUI(), "rawcodeToUnitUI", icons);
		final List<IconUI> levels = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			final Texture texture = NoTexture.make();
			this.pictures.put(texture, "level " + i);
			((Map<String, Texture>) TestObjects.get(windows.hud.stage.root, "pathToTexture")).put("level " + i, texture);
			final IconTexture icon = new IconTexture(windows.hud.stage.root, "level " + i);
			levels.add(new IconUI(icon, icon, 0, 0, "", "", 'A'));
		}
		TestObjects.set(windows.hud.stage.viewer.getAbilityDataUI(), "rawcodeToUpgradeUI",
				new HashMap<>(Collections.singletonMap(RESEARCH, levels)));
	}

	private static String name(final WatcherStats.PlayerRow player) {
		return player.computer ? "PLAYER " + (player.playerIndex + 1) : player.name;
	}

	private Map<String, String> expected(final WatcherStats stats, final int kind, final int places) {
		final Map<String, String> lines = new TreeMap<>();
		for (int i = 0; i < stats.playerCount; i++) {
			final WatcherStats.PlayerRow player = stats.players[i];
			final StringBuilder line = new StringBuilder(
					"|cff" + MeleeChat.playerTextHex(player.color) + name(player) + "|r");
			if (kind == STATISTICS) {
				line.append(" team ").append(player.team + 1).append(' ').append(player.gold).append(' ')
						.append(player.lumber).append(' ').append(player.foodUsed).append('/').append(player.foodCap)
						.append(' ').append(player.computer ? "-" : "" + player.actionsPerMinute);
			}
			else {
				final int count = kind == HEROES ? player.heroCount : player.productionCount;
				final int shown = count <= places ? count : places - 1;
				for (int j = 0; j < shown; j++) {
					line.append(" [");
					if (kind == HEROES) {
						final WatcherStats.HeroRow hero = player.heroes[j];
						this.reached.add(hero.reviving ? "brought back" : hero.dead ? "fallen" : "alive");
						line.append(new War3ID(hero.typeId)).append(' ').append(hero.level).append(hero.dead ? " dark" : "")
								.append(" life ").append(Math.round(100 * (hero.reviving ? hero.reviveProgress : hero.life)))
								.append(hero.dead ? " yellow" : " green").append(" mana ").append(Math.round(100 * hero.mana));
					}
					else {
						final WatcherStats.ProductionEntry entry = player.production[j];
						line.append(entry.kind == WatcherStats.ProductionEntry.RESEARCH ? "level " + entry.level
								: new War3ID(entry.typeId)).append(entry.count > 1 ? " x" + entry.count : "").append(' ')
								.append(Math.round(100 * entry.progress));
					}
					line.append(']');
				}
				if (shown < count) {
					this.reached.add("more than places");
					line.append(" +").append(count - shown);
				}
			}
			lines.put("line " + (10 + i), line.toString());
		}
		return lines;
	}

	private static String text(final Object number) {
		return ((StringFrame) TestObjects.get(number, "text")).getText();
	}

	private static Object[] array(final Object of, final String name) {
		return (Object[]) TestObjects.get(of, name);
	}

	private Map<String, String> shown(final Object panel, final int kind) {
		final Map<String, String> lines = new TreeMap<>();
		final Object[] rows = array(panel, "rows");
		for (int i = 0; i < rows.length; i++) {
			if (!((UIFrame) TestObjects.get(rows[i], "frame")).isVisible()) {
				continue;
			}
			final StringBuilder line = new StringBuilder(((StringFrame) TestObjects.get(rows[i], "name")).getText());
			if (kind == STATISTICS) {
				line.append(" team ").append(text(TestObjects.get(rows[i], "team")));
				for (final String value : new String[] { "gold", "lumber", "supply", "actions" }) {
					line.append(' ').append(text(TestObjects.get(rows[i], value)));
				}
			}
			else {
				for (final Object entry : array(rows[i], kind == HEROES ? "heroes" : "units")) {
					if ((entry == null) || !((UIFrame) TestObjects.get(entry, "frame")).isVisible()) {
						continue;
					}
					line.append(" [");
					if (kind == HEROES) {
						final TextureFrame icon = (TextureFrame) TestObjects.get(entry, "icon");
						line.append(this.pictures.get(texture(icon))).append(' ').append(text(TestObjects.get(entry, "level")))
								.append(color(icon).r < 1 ? " dark" : "").append(bar(entry, "life"))
								.append(color(((SimpleStatusBarFrame) TestObjects.get(entry, "life")).getBarFrame()).r > 0
										? " yellow" : " green")
								.append(bar(entry, "mana"));
					}
					else {
						final String count = text(TestObjects.get(entry, "count"));
						line.append(this.pictures.get(((BackdropFrame) TestObjects.get(entry, "icon")).getBackground())).append(count.isEmpty() ? "" : " x" + count)
								.append(' ').append(Math
										.round(100 * ((SimpleStatusBarFrame) TestObjects.get(entry, "progress")).getValue()));
					}
					line.append(']');
				}
				final String more = text(TestObjects.get(rows[i], "more"));
				line.append(more.isEmpty() ? "" : " " + more);
			}
			lines.put("line " + (10 + i), line.toString());
		}
		return lines;
	}

	private static Color color(final TextureFrame frame) {
		final Color color = (Color) TestObjects.get(frame, "color");
		return color == null ? Color.WHITE : color;
	}

	private static Texture texture(final TextureFrame frame) {
		return ((com.badlogic.gdx.graphics.g2d.TextureRegion) TestObjects.get(frame, "texture")).getTexture();
	}

	private static String bar(final Object hero, final String name) {
		return " " + name + " " + Math.round(100 * ((SimpleStatusBarFrame) TestObjects.get(hero, name)).getValue());
	}

	@Test
	void everyLineSaysWhatItsPlayerHasNow() throws IOException {
		for (final int[] shape : SHAPES) {
			try (GameWindows windows = new GameWindows(new HudStage(shape[0], shape[1], 100, HudStage.Data.OLD, false, 3,
					WindowFrames.all(0.432f) + WatcherPanelsTest.STATISTICS_FRAMES + WatcherPanelsTest.PRODUCTION_FRAMES), 8,
					this.saves)) {
				pictures(windows);
				final ReplayPanel card = windows.replayCard();
				final Object panels = TestObjects.get(WatcherPanelsTest.bar(card), "panels");
				int kind = STATISTICS;
				WatcherPanelsTest.bar(card).onClick(0, kind, false);
				for (int round = 0; round < ROUNDS; round++) {
					if (this.random.nextInt(4) == 0) {
						final int other = 1 + this.random.nextInt(3);
						if (other != kind) {
							kind = other;
							WatcherPanelsTest.bar(card).onClick(0, kind, false);
						}
					}
					final WatcherStats stats = stats();
					WatcherPanelsTest.show(windows, card, stats);
					final Object panel = array(panels, "panels")[kind - 1];
					final int places = kind == STATISTICS ? 0 : (int) TestObjects.get(array(panel, "rows")[0], "places");
					assertEquals(expected(stats, kind, places).toString().replace(",", "\n"),
							shown(panel, kind).toString().replace(",", "\n"), shape[0] + " round " + round + " panel " + kind);
					final Rectangle at = WatcherPanelsTest.panel(windows, card);
					assertTrue((at.x >= 0) && (at.y >= 0) && ((at.x + at.width) <= (windows.hud.stage.viewport.getWorldWidth() + 0.001f))
							&& ((at.y + at.height) <= (windows.hud.stage.viewport.getWorldHeight() + 0.001f)),
							at + " with " + stats.playerCount + " players on " + shape[0] + "x" + shape[1]);
				}
			}
		}
		assertEquals("[alive, brought back, fallen, more than places]", this.reached.toString());
	}

	/** The player has no hero when the list is opened, trains three while it is open and loses them again. */
	@Test
	void theListMakesRoomForHeroesThatComeWhileItIsOpen() throws IOException {
		for (final int[] shape : SHAPES) {
			try (GameWindows windows = new GameWindows(new HudStage(shape[0], shape[1], 100, HudStage.Data.OLD, false, 3,
					WindowFrames.all(0.432f) + WatcherPanelsTest.STATISTICS_FRAMES + WatcherPanelsTest.PRODUCTION_FRAMES), 8,
					this.saves)) {
				pictures(windows);
				final ReplayPanel card = windows.replayCard();
				windows.hud.measure();
				final MeleeUI ui = windows.hud.stage.ui;
				for (final UIFrame button : ui.heroBar.getChildFrames()) {
					button.setVisible(false);
				}
				WatcherPanelsTest.bar(card).onClick(0, STATISTICS, false);
				WatcherPanelsTest.show(windows, card, stats());
				final float alone = WatcherPanelsTest.panel(windows, card).x;
				final Rectangle first = windows.place(ui.groups.getHeroBarIcon(0));
				assertTrue(alone < (first.x + first.width), "no room is kept for heroes nobody has");
				for (int i = 0; i < 3; i++) {
					ui.groups.getHeroBarIcon(i).setVisible(true);
					windows.updateReplayCard();
					final Rectangle hero = windows.place(ui.groups.getHeroBarIcon(i));
					final Rectangle list = WatcherPanelsTest.panel(windows, card);
					assertTrue(list.x >= (hero.x + hero.width), "hero " + i + hero + " under " + list + " at " + shape[0]);
				}
				for (int i = 0; i < 3; i++) {
					ui.groups.getHeroBarIcon(i).setVisible(false);
				}
				windows.updateReplayCard();
				assertEquals(alone, WatcherPanelsTest.panel(windows, card).x, 0.0001f);
			}
		}
	}
}
