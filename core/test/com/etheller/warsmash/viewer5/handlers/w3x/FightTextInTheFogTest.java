package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.TextTagConfigType;

/** The texts over a fight tell nothing of units that the player does not see. */
class FightTextInTheFogTest {
	private final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
	private final RenderUnit peer = TestObjects.allocate(RenderUnit.class);
	private final CUnit unit = TestObjects.allocate(CUnit.class);
	private final War3MapRenderController controller = TestObjects.allocate(War3MapRenderController.class);

	@BeforeEach
	void setUp() {
		final Map<String, TextTagConfig> configs = new HashMap<>();
		for (final TextTagConfigType type : TextTagConfigType.VALUES) {
			configs.put(type.getKey(), new TextTagConfig(Color.WHITE, new float[] { 0, 0.03f }, 2, 1, 0.024f));
		}
		TestObjects.set(this.viewer, "keyToTextTagConfig", configs);
		TestObjects.set(this.viewer, "textTags", new ArrayList<>());
		TestObjects.set(this.viewer, "unitToRenderPeer", new HashMap<>(Map.of(this.unit, this.peer)));
		TestObjects.set(this.controller, "viewer", this.viewer);
		TestObjects.set(this.peer, "location", new float[] { 1, 2, 3 });
	}

	private Map<TextTagConfigType, Boolean> shown(final boolean unitShown) {
		TestObjects.set(this.peer, "shownToLocalPlayer", unitShown);
		final Map<TextTagConfigType, Boolean> shown = new EnumMap<>(TextTagConfigType.class);
		for (final TextTagConfigType type : TextTagConfigType.VALUES) {
			shown.put(type, this.controller.spawnTextTag(this.unit, type, 10).isVisible());
		}
		return shown;
	}

	@Test
	void textsOfAFightAreShownOverUnitsInSightOnly() {
		for (final Map.Entry<TextTagConfigType, Boolean> text : shown(true).entrySet()) {
			assertEquals(true, text.getValue(), text.getKey().toString());
		}
		for (final Map.Entry<TextTagConfigType, Boolean> text : shown(false).entrySet()) {
			assertEquals(text.getKey().isShownToReceiverOnly(), text.getValue(), text.getKey().toString());
		}
	}

	@Test
	void oneThatIsNotShownEndsInItsTime() {
		shown(false);
		assertEquals(TextTagConfigType.VALUES.length, this.viewer.textTags.size());
		this.viewer.textTags.removeIf(tag -> tag.update(60));
		assertEquals(0, this.viewer.textTags.size());
	}
}
