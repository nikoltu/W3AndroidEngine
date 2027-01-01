package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;

/** The roll and the pitch a script makes a destructable with stay with it. */
class DestructableTiltTest {
	private static final int TREE = War3ID.fromString("xt01").getValue();

	/** Every one of the natives, with what it takes between the facing and the size. */
	private static List<String> names() {
		final List<String> names = new ArrayList<>();
		for (final String kind : new String[] { "BlzCreateDestructable", "BlzCreateDeadDestructable" }) {
			for (final String height : new String[] { "", "Z" }) {
				for (final String look : new String[] { "PitchRoll", "PitchRollWithColor", "WithSkinPitchRoll",
						"WithSkinPitchRollColor" }) {
					names.add(kind + height + look);
				}
			}
		}
		return names;
	}

	private static final class Story extends ContinuedGame.Story {
		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}

		@Override
		String script() {
			final StringBuilder script = new StringBuilder(
					"type destructable extends widget\ntype playercolor extends handle\n"
							+ "native ConvertPlayerColor takes integer i returns playercolor\n");
			for (final String name : names()) {
				script.append("native ").append(name).append(" takes integer id, real x, real y, ")
						.append(isHigh(name) ? "real z, " : "").append("real f, real roll, real pitch, real s, integer v")
						.append(name.contains("Skin") ? ", integer skin" : "")
						.append(name.contains("Color") ? ", playercolor c" : "").append(" returns destructable\n");
			}
			return script.toString();
		}
	}

	private static boolean isHigh(final String name) {
		return name.contains("DestructableZ");
	}

	private static CDestructable make(final ContinuedGame game, final String name, final int index) {
		final List<Object> arguments = new ArrayList<>();
		arguments.add(TREE);
		arguments.add(300f + (200 * (index % 8)));
		arguments.add(500f + (300 * (index / 8)));
		if (isHigh(name)) {
			arguments.add(40f);
		}
		arguments.add(90f);
		arguments.add(10f + index);
		arguments.add(-20f - index);
		arguments.add(1f);
		arguments.add(0);
		if (name.contains("Skin")) {
			arguments.add(TREE);
		}
		if (name.contains("Color")) {
			arguments.add(game.call("ConvertPlayerColor", 4));
		}
		return game.call(name, arguments.toArray()).visit(ObjectJassValueVisitor.<CDestructable>getInstance());
	}

	@Test
	void everyNativeGivesTheTiltAndALoadedGameHasIt() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Story());
		final List<String> names = names();
		for (int i = 0; i < names.size(); i++) {
			final CDestructable made = make(game, names.get(i), i);
			assertNotNull(made, names.get(i));
			assertEquals(10f + i, made.getScriptRoll(), names.get(i));
			assertEquals(-20f - i, made.getScriptPitch(), names.get(i));
			assertEquals(names.get(i).contains("Dead"), made.isDead(), names.get(i));
			assertEquals(names.get(i).contains("Color") ? 4 : null, made.getScriptPlayerColor(), names.get(i));
		}
		game.playTo(2);
		final ContinuedGame loaded = game.savedAndLoaded();
		final List<CDestructable> again = new ArrayList<>(loaded.game.getDestructables());
		assertEquals(names.size(), again.size());
		for (int i = 0; i < names.size(); i++) {
			assertEquals(10f + i, again.get(i).getScriptRoll(), names.get(i));
			assertEquals(-20f - i, again.get(i).getScriptPitch(), names.get(i));
		}
		loaded.close();
		game.close();
	}

	@Test
	void aSaveFromBeforeTheTiltLoadsUpright() throws Exception {
		final CDestructable saved = TestObjects.allocate(CDestructable.class);
		saved.setScriptTilt(30, 40);
		final CDestructable loaded = TestObjects.allocate(CDestructable.class);
		InPlaceOldSave.of(saved, "destructable").without(CDestructable.class, "scriptRoll", "scriptPitch")
				.loadInto(loaded, "destructable");
		assertEquals(0f, loaded.getScriptRoll());
		assertEquals(0f, loaded.getScriptPitch());
	}
}
