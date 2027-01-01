package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.KEEP;
import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.TOWN_HALL;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;

/** What goes back to standing moves as it stands: an animation of no speed would hold its first picture. */
class StandsAgainTest {
	private final ProductionTestGame game = ProductionTestGame.create();
	private final CUnit building = this.game.addBuilding(TOWN_HALL);
	private String played;

	StandsAgainTest() {
		this.building.setUnitAnimationListener((CUnitAnimationListener) Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { CUnitAnimationListener.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("playAnimation")) {
						this.played = arguments[1] + " x" + arguments[3];
					}
					if (method.getReturnType() == EnumSet.class) {
						return EnumSet.noneOf(SecondaryTag.class);
					}
					return method.getReturnType() == boolean.class ? false : null;
				}));
	}

	@Test
	void aBuildingWhoseUpgradeIsCancelled() {
		this.building.beginUpgrade(this.game, KEEP);
		assertEquals("BIRTH x0.0", this.played);
		this.building.cancelUpgrade(this.game);
		assertEquals("STAND x1.0", this.played);
	}

	@Test
	void aUnitBackFromDeath() {
		this.building.kill(this.game);
		this.played = null;
		this.building.resurrect(this.game);
		assertEquals("STAND x1.0", this.played);
	}
}
