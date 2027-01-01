package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A unit sent after a far friend comes up to it, goes for an enemy by itself, and the enemy is gone before it is there. */
class FollowerAfterAFightTest {
	private PickupWorld world;
	private CUnit friend;
	private CUnit follower;
	private CUnit enemy;

	@BeforeEach
	void chase() throws IOException {
		this.world = new PickupWorld("[xg01]\nFIGHTER\nacquire=500\n[xg02]\nFIGHTER\nacquire=0\n", "", "");
		this.friend = this.world.unit("xg02", 0, 2400, 1000);
		this.follower = this.world.unit("xg01", 0, 1000, 1000);
		this.world.steps(2);
		this.world.orders().issueTargetOrder(this.follower.getHandleId(),
				this.follower.getFirstAbilityOfType(CAbilityMove.class).getHandleId(), OrderIds.smart,
				this.friend.getHandleId(), false);
		this.world.steps(140);
		assertTrue(this.follower.getX() > 1900, "it has come up to its friend: " + this.follower.getX());
		this.enemy = this.world.unit("xg02", 1, this.follower.getX(), 1420);
		for (int i = 0; (i < 80) && (this.follower.getY() < 1050); i++) {
			this.world.steps(1);
		}
		assertTrue(this.follower.getY() >= 1050, "it goes for the enemy");
	}

	@Test
	void itsOrderEndsWhenTheFriendIsGoneToo() {
		this.world.game().removeUnit(this.friend);
		this.world.steps(1);
		this.world.game().removeUnit(this.enemy);
		this.world.steps(20);
		assertEquals(0, this.follower.getCurrentOrderId());
		assertTrue(!(this.follower.getCurrentBehavior() instanceof CBehaviorMove), "it stands still and still walks");
	}

	@Test
	void itGoesOnAfterAFriendWhoWalkedOff() {
		this.world.orders().issuePointOrder(this.friend.getHandleId(),
				this.friend.getFirstAbilityOfType(CAbilityMove.class).getHandleId(), OrderIds.move, 2400, 3000, false);
		this.world.steps(10);
		this.world.game().removeUnit(this.enemy);
		this.world.steps(250);
		assertTrue(this.follower.getY() > 2500, "it stopped at " + this.follower.getY());
	}
}
