package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.save.AttackInItsEventsTest.Act;
import com.etheller.warsmash.viewer5.handlers.w3x.save.AttackInItsEventsTest.Kind;
import com.etheller.warsmash.viewer5.handlers.w3x.save.AttackInItsEventsTest.Scene;
import com.etheller.warsmash.viewer5.handlers.w3x.save.AttackInItsEventsTest.Whom;

/** The scenes of {@link AttackInItsEventsTest} saved around what the script does, a class to be played beside it. */
class AttackSavedInItsEventsTest {
	@Test
	void aGameSavedAroundTheActGoesOnTheSame() throws IOException {
		final StringBuilder report = new StringBuilder();
		int scenes = 0;
		int turn = 0;
		for (final Kind kind : Kind.values()) {
			for (final Act act : Act.values()) {
				// one event and one unit for each, taken in turns; the first that the scene comes to
				for (int tries = 0; tries < (AttackInItsEventsTest.EVENTS.length * 3); tries++) {
					final String event = AttackInItsEventsTest.EVENTS[turn % AttackInItsEventsTest.EVENTS.length].name();
					final Whom whom = Whom.values()[turn % 3];
					turn++;
					final Scene scene = new Scene(kind, event, 1, act, whom);
					new ContinuedGame(scene).playTo(AttackInItsEventsTest.NEXT);
					if (!scene.acted) {
						continue;
					}
					scene.repeats = true;
					scenes++;
					final int first = Math.max(2, scene.actStep - 1);
					final String differences = ContinuedGame.differences(scene, first, first + 6, 2, AttackInItsEventsTest.NEXT + 30);
					// the whole game, the one never saved and the one loaded from before the act
					assertEquals(3, scene.repeatedActs, kind + " " + event + " " + act + " " + whom + differences);
					if (!differences.isEmpty()) {
						report.append(kind).append(' ').append(event).append(' ').append(act).append(' ').append(whom)
								.append(": ").append(differences);
					}
					break;
				}
			}
		}
		assertEquals("", report.toString());
		assertEquals(Kind.values().length * Act.values().length, scenes);
	}
}
