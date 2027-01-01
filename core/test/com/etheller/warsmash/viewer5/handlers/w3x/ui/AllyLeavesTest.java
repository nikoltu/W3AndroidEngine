package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** The window of the allies with resources entered for a player who leaves. */
class AllyLeavesTest {
	@TempDir
	Path saves;
	private GameWindows windows;
	private MeleeAllianceDialog dialog;
	private CPlayer local;

	@BeforeEach
	void open() throws IOException {
		this.windows = new GameWindows(new HudStage(2400, 1080, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.432f)),
				4, this.saves);
		this.local = player(0);
		this.local.setGold(1000000);
		this.local.setLumber(250);
		this.windows.allianceWindow();
		this.dialog = this.windows.allies();
	}

	@AfterEach
	void close() {
		this.windows.close();
	}

	private CPlayer player(final int index) {
		return this.windows.hud.stage.simulation.getPlayer(index);
	}

	private void press(final String field, final int player, final int times, final boolean decrease) {
		final Rectangle at = ((AbstractRenderableFrame) this.windows.hud.stage.root.getFrameByName(field, player))
				.getRenderBounds();
		for (int i = 0; i < times; i++) {
			this.dialog.tradeClick(at.x + (at.width / 2), at.y + (at.height / 2), decrease, true);
		}
	}

	private String text(final String frame, final int player) {
		return ((StringFrame) this.windows.hud.stage.root.getFrameByName(frame, player)).getText();
	}

	@Test
	void theAmountsEndAtNothingAndAtWhatThereIs() {
		press("GoldBackdrop", 1, 1, true);
		assertEquals("0", text("GoldText", 1));
		press("LumberBackdrop", 1, 3, false);
		assertEquals("250", text("LumberText", 1));
		press("LumberBackdrop", 2, 1, false);
		assertEquals("0", text("LumberText", 2));
		press("LumberBackdrop", 1, 1, true);
		press("LumberBackdrop", 2, 1, false);
		assertEquals("50 200", text("LumberText", 1) + " " + text("LumberText", 2));
		press("GoldBackdrop", 1, 5001, false);
		assertEquals("1000000", text("GoldText", 1));
	}

	@Test
	void whatWasMeantForAPlayerWhoLeftIsThereForTheOthers() {
		press("LumberBackdrop", 1, 3, false);
		player(1).setSlotState(CPlayerSlotState.LEFT);
		this.dialog.followLeavers();
		assertEquals("0", text("LumberText", 1));
		assertFalse(((CheckBoxFrame) this.windows.hud.stage.root.getFrameByName("AllyCheckBox", 1)).isEnabled());
		assertTrue(((CheckBoxFrame) this.windows.hud.stage.root.getFrameByName("AllyCheckBox", 2)).isEnabled());
		press("LumberBackdrop", 1, 1, false);
		assertEquals("0", text("LumberText", 1));
		press("LumberBackdrop", 2, 3, false);
		assertEquals("250", text("LumberText", 2));
	}

	@Test
	void theNextWindowKnowsNothingOfThem() {
		press("LumberBackdrop", 1, 3, false);
		player(1).setSlotState(CPlayerSlotState.LEFT);
		this.dialog.setVisible(false);
		this.dialog.setVisible(true);
		press("LumberBackdrop", 2, 3, false);
		assertEquals("250", text("LumberText", 2), Arrays.asList(this.windows.commands).toString());
	}
}
