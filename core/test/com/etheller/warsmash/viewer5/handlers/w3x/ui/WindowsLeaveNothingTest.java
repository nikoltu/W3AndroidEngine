package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.lan.LanPlay;
import com.etheller.warsmash.lan.ui.LanOverlay;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.protocol.LanData.LagEntry;
import net.warsmash.lan.protocol.LanData.ParticipantInfo;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;

/**
 * A window opened and closed fifty times leaves no more behind than one opened twice: everything the interface holds is
 * counted. WARSMASH_ALL_WINDOWS=1 in the environment tells what an opening costs.
 */
class WindowsLeaveNothingTest {
	private static final int TIMES = 50;

	@TempDir
	Path saves;

	private int lines;

	@AfterEach
	void noKeyboard() {
		OnscreenKeyboard.setTextFieldFocused(false);
	}

	/** Everything that hangs on the object, counted by its class. */
	private static Map<String, Integer> held(final Object... from) throws IllegalAccessException {
		final Map<String, Integer> counts = new TreeMap<>();
		final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
		final ArrayDeque<Object> open = new ArrayDeque<>(Arrays.asList(from));
		while (!open.isEmpty()) {
			final Object one = open.pop();
			if (!seen.add(one)) {
				continue;
			}
			counts.merge(one.getClass().getName().replaceAll("\\$\\$Lambda.*", " lambda"), 1, Integer::sum);
			if (one instanceof Map) {
				for (final Map.Entry<?, ?> entry : ((Map<?, ?>) one).entrySet()) {
					add(open, entry.getKey());
					add(open, entry.getValue());
				}
			}
			else if (one instanceof Collection) {
				for (final Object element : (Collection<?>) one) {
					add(open, element);
				}
			}
			else if (one.getClass().isArray()) {
				if (!one.getClass().getComponentType().isPrimitive()) {
					for (int i = 0; i < Array.getLength(one); i++) {
						add(open, Array.get(one, i));
					}
				}
			}
			else {
				for (Class<?> type = one.getClass(); isOwn(type); type = type.getSuperclass()) {
					for (final Field field : type.getDeclaredFields()) {
						if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
							field.setAccessible(true);
							add(open, field.get(one));
						}
					}
				}
			}
		}
		return counts;
	}

	private static boolean isOwn(final Class<?> type) {
		return (type != null) && (type.getName().startsWith("com.etheller.") || type.getName().startsWith("com.badlogic.")
				|| type.getName().startsWith("net.warsmash."));
	}

	private static void add(final ArrayDeque<Object> open, final Object one) {
		if ((one != null) && !(one instanceof Class) && !(one instanceof Thread) && !(one instanceof ClassLoader)) {
			open.push(one);
		}
	}

	private static void click(final GameFingers fingers, final String button) {
		((GlueButtonFrame) fingers.windows.hud.stage.root.getFrameByName(button, 0)).onClick(Input.Buttons.LEFT);
	}

	private Map<String, Runnable> windows(final GameFingers fingers) {
		final MeleeUI ui = fingers.ui;
		final Map<String, Runnable> windows = new LinkedHashMap<>();
		windows.put("menu", () -> {
			ui.keyDown(Input.Keys.F10);
			ui.keyDown(Input.Keys.F10);
		});
		for (final String[] page : new String[][] { { "HelpButton" }, { "TipsButton" }, { "SaveGameButton" },
				{ "LoadGameButton" }, { "OptionsButton", "GameplayButton" }, { "OptionsButton", "VideoButton" },
				{ "OptionsButton", "SoundButton" }, { "EndGameButton", "ExitButton" } }) {
			windows.put("menu, " + page[page.length - 1], () -> {
				ui.keyDown(Input.Keys.F10);
				for (final String button : page) {
					click(fingers, button);
				}
				for (int i = 0; (i < 5) && ui.smashEscMenu.isVisible(); i++) {
					ui.keyDown(Input.Keys.ESCAPE);
				}
			});
		}
		windows.put("quest log", () -> {
			ui.questDialog.setVisible(true);
			ui.keyDown(Input.Keys.ESCAPE);
		});
		windows.put("allies", () -> {
			ui.allianceDialog.setVisible(true);
			ui.keyDown(Input.Keys.ESCAPE);
		});
		windows.put("chat", () -> {
			ui.chat.showDialog();
			ui.keyDown(Input.Keys.ESCAPE);
		});
		windows.put("chat line", () -> {
			ui.chat.openEntry(null);
			ui.keyDown(Input.Keys.ESCAPE);
		});
		windows.put("message log", () -> {
			ui.messageLog.setVisible(true);
			ui.keyDown(Input.Keys.ESCAPE);
		});
		windows.put("dialog of a map", () -> {
			final CScriptDialog dialog = ui.messages.createScriptDialog(null);
			ui.messages.setScriptDialogTitle(dialog, "Choose");
			for (int i = 0; i < 4; i++) {
				ui.messages.createScriptDialogButton(dialog, "Way " + i, 'A');
			}
			ui.messages.displayScriptDialog(dialog, true);
			ui.messages.destroyDialog(dialog);
		});
		final CScriptDialog kept = ui.messages.createScriptDialog(null);
		windows.put("dialog of a map, cleared", () -> {
			ui.messages.setScriptDialogTitle(kept, "Choose");
			for (int i = 0; i < 4; i++) {
				ui.messages.createScriptDialogButton(kept, "Way " + i, 'A');
			}
			ui.messages.displayScriptDialog(kept, true);
			ui.messages.clearDialog(kept);
		});
		final LanPlay play = lan();
		ui.createLanOverlay(play);
		final LanOverlay overlay = (LanOverlay) TestObjects.get(ui, "lanOverlay");
		windows.put("waiting for a player", () -> {
			play.onLag(Arrays.asList(new LagEntry(2, LanProtocol.LAG_BACKGROUND, 70000)));
			overlay.update(0);
			play.onLagEnd();
			overlay.update(0);
		});
		return windows;
	}

	private static LanPlay lan() {
		final LanGameSetup setup = new LanGameSetup();
		for (int i = 0; i < 2; i++) {
			final SlotInfo slot = new SlotInfo();
			slot.index = i;
			slot.kind = LanProtocol.SLOT_HUMAN;
			setup.slots.add(slot);
			final ParticipantInfo player = new ParticipantInfo();
			player.id = i + 1;
			player.name = "Player " + (i + 1);
			player.slot = i;
			setup.participants.add(player);
		}
		return new LanPlay(setup, 1, new LanTimings(), vote -> {
		}, () -> 0L);
	}

	/** A line somebody wrote costs the same late in a long game as at its start, and the window still opens at once. */
	@Test
	void aLineOfTheChatCostsTheSameAfterThousands() throws IOException {
		try (GameFingers fingers = GameFingers.ofAWholeGame(new int[] { 2400, 1080 }, 100, HudStage.Data.WIDE, 4,
				this.saves, () -> {
				})) {
			fingers.ui.chat.prepare();
			fingers.ui.chat.showDialog();
			fingers.ui.chat.hideDialog();
			final long early = chatBytes(fingers, 100);
			chatBytes(fingers, 2000);
			final long late = chatBytes(fingers, 100);
			assertTrue(late < (3 * early), early + " bytes a line, after thousands " + late);
			final TextAreaFrame area = (TextAreaFrame) fingers.windows.hud.stage.root.getFrameByName("ChatHistoryDisplay",
					0);
			fingers.ui.chat.showDialog();
			assertEquals(Math.min(this.lines, MeleeChat.MAX_HISTORY_LINES), ((List<?>) TestObjects.get(area, "listItems")).size() - 1);
		}
	}

	private long chatBytes(final GameFingers fingers, final int count) {
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long before = threads.getThreadAllocatedBytes(Thread.currentThread().getId());
		for (int i = 0; i < count; i++) {
			fingers.ui.chat.showWatcherLine("Player", MeleeChat.Recipient.ALL, "a word " + this.lines++);
		}
		return (threads.getThreadAllocatedBytes(Thread.currentThread().getId()) - before) / count;
	}

	@Test
	void nothingGrows() throws Exception {
		final List<String> faults = new ArrayList<>();
		try (GameFingers fingers = GameFingers.ofAWholeGame(new int[] { 2400, 1080 }, 100, HudStage.Data.WIDE, 12,
				this.saves, () -> {
				})) {
			for (int i = 0; i < 30; i++) {
				final Path save = CSaveStorage.savedGame("Game " + i).file().toPath();
				Files.createDirectories(save.getParent());
				Files.write(save, new byte[4]);
				final CQuest quest = fingers.windows.hud.stage.simulation.getQuestLog().createQuest();
				quest.setTitle("Quest " + i);
				quest.setDescription("Hold it");
				quest.setDiscovered(true);
				quest.setEnabled(true);
				fingers.ui.messageLog.add("Line " + i);
			}
			final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
					.getThreadMXBean();
			final long thread = Thread.currentThread().getId();
			for (final Map.Entry<String, Runnable> window : windows(fingers).entrySet()) {
				window.getValue().run();
				window.getValue().run();
				final Map<String, Integer> before = held(fingers.ui, fingers.windows.hud.stage.root);
				final long[] times = new long[TIMES];
				final long bytes = threads.getThreadAllocatedBytes(thread);
				for (int i = 0; i < TIMES; i++) {
					final long start = System.nanoTime();
					window.getValue().run();
					times[i] = System.nanoTime() - start;
				}
				final long used = threads.getThreadAllocatedBytes(thread) - bytes;
				final Map<String, Integer> after = held(fingers.ui, fingers.windows.hud.stage.root);
				for (final Map.Entry<String, Integer> one : after.entrySet()) {
					final int more = one.getValue() - before.getOrDefault(one.getKey(), 0);
					if (more >= (TIMES / 2)) {
						faults.add(window.getKey() + " leaves " + more + " " + one.getKey());
					}
				}
				Arrays.sort(times);
				if (System.getenv("WARSMASH_ALL_WINDOWS") != null) {
					System.out.println(String.format(Locale.ROOT, "%-28s %7.3f ms, longest %7.3f ms, %7d KB", window.getKey(),
							times[TIMES / 2] / 1e6, times[TIMES - 1] / 1e6, used / TIMES / 1024));
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}
}
