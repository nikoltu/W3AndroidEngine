package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandHost;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** Who reads a line said in a LAN game: every machine gets all of them and shows those its player is meant to read. */
class LanChatTest {
	private static final int OBSERVER = 4;

	@TempDir
	Path saves;

	/** The seats at which a line of player 0 is read; 0 and 1 are allies, 2 and 3 are not, 4 only watches. */
	private String read(final MeleeChat.Recipient recipient, final int recipientPlayer, final boolean defeated)
			throws Exception {
		final StringBuilder seats = new StringBuilder();
		try (GameWindows windows = new GameWindows(new HudStage(1920, 1080, 100, HudStage.Data.values()[0], false, 3,
				WindowFrames.all(0.4f)), 4, this.saves)) {
			TestObjects.set(windows.hud.stage.viewer, "gameTurnManager",
					TestObjects.allocate(LockstepTurnManager.class));
			TestObjects.set(windows.hud.stage.viewer, "fastForwardTarget", -1);
			final CSimulation simulation = windows.hud.stage.viewer.simulation;
			simulation.getPlayer(0).setAlliance(1, CAllianceType.PASSIVE, true);
			simulation.getPlayer(1).setAlliance(0, CAllianceType.PASSIVE, true);
			if (defeated) {
				simulation.getPlayer(0).setSlotState(CPlayerSlotState.LEFT);
			}
			final List<String> shown = new ArrayList<>();
			TestObjects.set(windows.chat(), "host", Proxy.newProxyInstance(MeleeChat.Host.class.getClassLoader(),
					new Class<?>[] { MeleeChat.Host.class }, (proxy, method, arguments) -> {
						if (method.getName().equals("showChatMessage")) {
							shown.add((String) arguments[0]);
						}
						return method.getReturnType() == boolean.class ? (Object) true : null;
					}));
			final Constructor<?> host = Class.forName(MeleeUI.class.getName() + "$CommandHost")
					.getDeclaredConstructor(MeleeUI.class);
			host.setAccessible(true);
			final CPlayerCommandHost commands = (CPlayerCommandHost) host.newInstance(windows.hud.stage.ui);
			for (int seat = 0; seat <= OBSERVER; seat++) {
				TestObjects.set(windows.hud.stage.viewer, "localPlayerIndex", seat);
				shown.clear();
				commands.chatMessage(0, recipient.ordinal(), recipientPlayer, "hello");
				if (!shown.isEmpty()) {
					seats.append(seat);
				}
			}
		}
		return seats.toString();
	}

	@Test
	void aLineIsReadByThoseItIsFor() throws Exception {
		for (final boolean defeated : new boolean[] { false, true }) {
			assertEquals("01234", read(MeleeChat.Recipient.ALL, -1, defeated));
			assertEquals("01", read(MeleeChat.Recipient.ALLIES, -1, defeated));
			assertEquals("03", read(MeleeChat.Recipient.PLAYER, 3, defeated));
		}
	}
}
