package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** Who comes when a unit under attack calls for help. All units are made up. */
class HelpAmongAlliesTest {
	private static final class Men extends ContinuedGame.Story {
		@Override
		String units() {
			return "[c001]\n" + OldSaveWorld.FIGHTER.replace("acquire=600", "acquire=0") + "\n";
		}
	}

	private static void ally(final ContinuedGame game, final int player, final int other) {
		for (final CAllianceType type : new CAllianceType[] { CAllianceType.PASSIVE, CAllianceType.HELP_REQUEST,
				CAllianceType.HELP_RESPONSE }) {
			game.game.getPlayer(player).setAlliance(other, type, true);
			game.game.getPlayer(other).setAlliance(player, type, true);
		}
	}

	/** How far a friend of the victim walks away in three seconds, a bystander of a third side near him. */
	private static double wayOfTheFriend(final boolean friendOfBoth) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Men());
		game.playTo(1);
		ally(game, 0, 3);
		if (friendOfBoth) {
			ally(game, 1, 3);
		}
		final CUnit victim = game.place("c001", 0, 1500, 2000);
		final CUnit attacker = game.place("c001", 1, 1600, 2000);
		final CUnit friend = game.place("c001", 3, 1500, 1600);
		game.place("c001", 2, 1500, 1300);
		game.playTo(4);
		attacker.order(game.game, new COrderTargetWidget(1, attacker.getFirstAbilityOfType(CAbilityAttack.class).getHandleId(),
				OrderIds.attack, victim.getHandleId(), false), false);
		game.playTo(64);
		return Math.hypot(friend.getX() - 1500, friend.getY() - 1600);
	}

	@Test
	void aFriendOfBothSidesStaysOutOfIt() throws IOException {
		assertEquals(0, wayOfTheFriend(true), 1);
	}

	@Test
	void aFriendOfOneSideComes() throws IOException {
		assertEquals(210, wayOfTheFriend(false), 60);
	}
}
