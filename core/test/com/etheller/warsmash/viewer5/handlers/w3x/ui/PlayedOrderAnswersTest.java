package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What the player sees and hears of an order: the mark, the flash, the error, each once and for the right unit. */
class PlayedOrderAnswersTest {
	private static final int LEFT = 1;
	private static final int RIGHT = 2;
	private static final int BOLT = 852095;
	private static final int HOLY_LIGHT = 852092;

	@TempDir
	Path saves;
	private PlayedCard card;
	private MeleeUI ui;

	@BeforeEach
	void open() throws IOException {
		this.card = new PlayedCard(this.saves);
		this.ui = this.card.ui;
		this.card.stage.viewer.things.clear();
		TestObjects.set(this.card.stage.viewer.worldScene.camera, "rect",
				new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
		TestObjects.set(this.card.stage.viewer.worldScene, "covered", new Rectangle());
	}

	@AfterEach
	void close() {
		this.card.close();
	}

	private RenderUnit hero() {
		final RenderUnit hero = this.card.seen("Xh02", 0, 700, 700);
		final CUnit unit = hero.getSimulationUnit();
		unit.setMana(100);
		this.card.stage.viewer.units.add(hero);
		unit.getCurrentAttacks().forEach(attack -> TestObjects.set(attack, "showUI", true));
		((CAbilityHero) unit.getHeroData()).setSkillPoints(5);
		((CAbilityHero) unit.getHeroData()).selectHeroSkill(this.card.world.game(), unit, War3ID.fromString("AHtb"));
		((CAbilityHero) unit.getHeroData()).selectHeroSkill(this.card.world.game(), unit, War3ID.fromString("AHhb"));
		this.ui.input.selectUnits(new ArrayList<>(List.of(hero)));
		this.card.steps(1);
		this.ui.reloadSelectedUnitUI();
		return hero;
	}

	private void clickWorld(final float x, final float y) {
		this.card.stage.fingers.mouse(this.card.pixel(x, y), 0);
		this.card.stage.fingers.mouse(this.card.pixel(x, y), LEFT);
		this.card.stage.fingers.mouse(this.card.pixel(x, y), 0);
	}

	private String seenAndHeard() {
		return this.card.stage.viewer.marked + " " + this.card.stage.viewer.flashed.size() + " " + this.card.sounds.size();
	}

	/** What came of a command: its marks, flashes, sounds, the reason of a refusal and whether it still waits. */
	private String answer() {
		return seenAndHeard() + " " + this.card.told() + " " + (this.ui.activeCommand != null);
	}

	/** A spell the hero cannot be the target of flashed him, had him say yes and was called off, and then told why not. */
	@Test
	void aCommandOnTheHeroButtonAnswersLikeAClickOnTheHero() {
		final RenderUnit hero = hero();
		final int handle = hero.getSimulationUnit().getHandleId();
		for (final int order : new int[] { BOLT, HOLY_LIGHT, OrderIds.move, OrderIds.patrol }) {
			final List<String> answers = new ArrayList<>();
			for (int how = 0; how < 2; how++) {
				hero.getSimulationUnit().setMana(100);
				this.card.orders.issueImmediateOrder(handle, 0, OrderIds.stop, false);
				this.card.steps(2);
				this.card.stage.viewer.marked.clear();
				this.card.stage.viewer.flashed.clear();
				this.card.sounds.clear();
				this.ui.messages.updateMessages(0);
				this.card.press(this.card.button(order));
				if (how == 0) {
					clickWorld(700, 700);
				}
				else {
					this.ui.groups.heroButtonPressed(0, handle, false);
				}
				final String atOnce = answer();
				this.card.steps(1);
				assertEquals(atOnce, answer(), "nothing is told late of " + order);
				answers.add(atOnce + " " + hero.getSimulationUnit().getCurrentOrderId());
				this.ui.input.cancelActiveCommand();
			}
			assertEquals(answers.get(0), answers.get(1), "order " + order);
		}
	}

	/** The hero shown cannot give himself his light, the other chosen one can. */
	@Test
	void aHeroPressedInTheGroupPanelIsHealedByTheOther() {
		final RenderUnit second = hero();
		final RenderUnit first = hero();
		first.getSimulationUnit().setLife(this.card.world.game(), 100);
		this.ui.input.selectUnits(new ArrayList<>(List.of(first, second)));
		this.card.steps(1);
		this.ui.reloadSelectedUnitUI();
		this.ui.messages.updateMessages(0);
		this.card.sounds.clear();
		this.card.press(this.card.button(HOLY_LIGHT));
		this.ui.commands.useActiveCommandOnPicture(false, first);
		this.card.steps(1);
		assertEquals(HOLY_LIGHT, second.getSimulationUnit().getCurrentOrderId());
		assertEquals(0, first.getSimulationUnit().getCurrentOrderId());
		assertEquals(List.of(first), this.card.stage.viewer.flashed);
		assertEquals(0, this.card.sounds.size());
	}

	private void rightClick(final float x, final float y) {
		this.card.stage.fingers.mouse(this.card.pixel(x, y), 0);
		this.card.stage.fingers.mouse(this.card.pixel(x, y), RIGHT);
		this.card.stage.fingers.mouse(this.card.pixel(x, y), 0);
	}

	private void aim(final int order, final float x, final float y) {
		this.card.press(this.card.button(order));
		clickWorld(x, y);
	}

	/**
	 * In a network game the order comes back turns later and in a pause it waits: the answer is there before, and
	 * nothing is said again when the order is carried out.
	 */
	@Test
	void everyOrderIsAnsweredOnceAndAtOnce() {
		final RenderUnit hero = hero();
		final RenderUnit other = this.card.seen("xf01", 0, 600, 800);
		this.card.seen("xf01", 1, 1100, 800);
		this.card.seen("xb02", 1, 1100, 500);
		this.ui.input.selectUnits(new ArrayList<>(List.of(hero, other)));
		this.card.steps(1);
		final Map<String, Runnable> acts = new LinkedHashMap<>();
		acts.put("[green 900 700] 0 0", () -> rightClick(900, 700));
		acts.put("[] 1 0", () -> rightClick(1100, 800));
		acts.put("[red 900 650] 0 0", () -> aim(OrderIds.attack, 900, 650));
		acts.put("[] 1 0 ", () -> aim(OrderIds.attack, 1100, 800));
		acts.put("[red 900 650] 1 0", () -> {
			this.card.shift = true;
			aim(OrderIds.attack, 1100, 800);
			clickWorld(900, 650);
			this.card.shift = false;
		});
		acts.put("[] 0 1", () -> {
			aim(BOLT, 900, 650);
			assertEquals("Targetunit", this.card.told());
		});
		acts.put("[] 0 1 ", () -> {
			aim(BOLT, 1100, 500);
			assertEquals("Nostructure", this.card.told());
		});
		acts.put("[] 1 0  ", () -> aim(BOLT, 1100, 800));
		acts.put("[green 900 650] 0 0", () -> aim(OrderIds.patrol, 900, 650));
		for (final Map.Entry<String, Runnable> act : acts.entrySet()) {
			this.card.stage.viewer.marked.clear();
			this.card.stage.viewer.flashed.clear();
			this.card.sounds.clear();
			this.ui.messages.updateMessages(0);
			act.getValue().run();
			assertEquals(act.getKey().trim(), seenAndHeard());
			this.card.steps(3);
			assertEquals(act.getKey().trim(), seenAndHeard(), "later");
			this.ui.input.cancelActiveCommand();
			this.card.draw();
		}
	}
}
