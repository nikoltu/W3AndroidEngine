package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.SpellEffectModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.BufferingRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/** An ability that holds an effect through a stand-in can still end it after a load, or the effect would stay for good. */
class SavedBuffEffectTest {
	private static final War3ID BUFF = War3ID.fromString("Bblo");
	private final List<RenderEvent> waiting = new ArrayList<>();
	private final SimulationRenderController world = (SimulationRenderController) Proxy.newProxyInstance(
			getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
			(proxy, method, args) -> new SpellEffectModel(new ArrayList<>(), 40));
	private final RenderEventPlayer player = new RenderEventPlayer(this.world, null, null, null);
	private final SimulationRenderController threaded = new BufferingRenderController(new RenderEventSink() {
		@Override
		public RenderEvent begin(final int code) {
			final RenderEvent event = new RenderEvent();
			event.code = code;
			event.c = RenderEventPlayer.NO_ID;
			return event;
		}

		@Override
		public void emit(final RenderEvent event) {
			SavedBuffEffectTest.this.waiting.add(event);
		}
	}, null);

	private SavedGameRules rules() throws Exception {
		final War3MapViewer viewer = new OldSaveWorld().viewer;
		final Class<?> type = War3MapViewer.class.getDeclaredField("simThread").getType();
		final Object thread = TestObjects.allocate(type);
		TestObjects.set(thread, "player", this.player);
		TestObjects.set(viewer, "simThread", thread);
		return new SavedGameRules(viewer, Collections.singletonList(viewer.simulation.getGlobalScope()),
				Collections.emptyList());
	}

	private void playEvents() {
		this.waiting.forEach(this.player::play);
		this.waiting.clear();
	}

	private static void assertHeld(final Object saved) {
		assertEquals(SavedEffectModel.class, saved.getClass());
		assertEquals(40f, TestObjects.get(saved, "baseHeight"));
	}

	@Test
	void anEffectOfTheThreadOfTheGame() throws Exception {
		final SavedGameRules rules = rules();
		final SimulationRenderComponent held = this.threaded.spawnSpellEffectOnPoint(1, 2, 0, BUFF, CEffectType.TARGET, 0);
		assertSame(SavedRenderStubs.MODEL, rules.replace(held), "it is not there yet");
		playEvents();
		assertHeld(rules.replace(held));
	}

	@Test
	void anEffectMadeInASkip() throws Exception {
		final SavedGameRules rules = rules();
		final NoRenderController controller = new NoRenderController(this.threaded);
		controller.beginSkip();
		final SimulationRenderComponent held = controller.spawnSpellEffectOnPoint(1, 2, 0, BUFF, CEffectType.TARGET, 0);
		assertSame(SavedRenderStubs.MODEL, rules.replace(held), "nothing is made in a skip");
		controller.endSkip(5);
		playEvents();
		assertHeld(rules.replace(held));
	}
}
