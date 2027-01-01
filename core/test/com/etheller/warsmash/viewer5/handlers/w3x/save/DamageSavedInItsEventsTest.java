package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.save.AttackInItsEventsTest.Act;
import com.etheller.warsmash.viewer5.handlers.w3x.save.AttackInItsEventsTest.Whom;
import com.etheller.warsmash.viewer5.handlers.w3x.save.DamageInItsEventsTest.Scene;
import com.etheller.warsmash.viewer5.handlers.w3x.save.DamageInItsEventsTest.Source;

/** The scenes of {@link DamageInItsEventsTest} saved around what the script does, a class to be played beside it. */
class DamageSavedInItsEventsTest {
	@Test
	void aGameSavedAroundTheActGoesOnTheSame() throws IOException {
		final StringBuilder report = new StringBuilder();
		int turn = 0;
		for (final Source source : Source.values()) {
			for (final Act act : Act.values()) {
				Scene scene = null;
				// one event and one unit for each, taken in turns; the first that the scene comes to
				while ((scene == null) || !scene.acted) {
					scene = new Scene(source, AttackInItsEventsTest.EVENTS[turn % AttackInItsEventsTest.EVENTS.length].name(), 1,
							act, Whom.values()[turn % 3]);
					turn++;
					new ContinuedGame(scene).playTo(AttackInItsEventsTest.NEXT);
				}
				scene.repeats = true;
				final int first = Math.max(2, scene.actStep - 1);
				final String differences = ContinuedGame.differences(scene, first, first + 6, 2, AttackInItsEventsTest.NEXT);
				// the whole game, the one never saved and the one loaded from before the act
				if (!differences.isEmpty() || (scene.repeatedActs != 3)) {
					report.append(source).append(' ').append(scene.event).append(' ').append(act).append(' ').append(scene.whom)
							.append(" acted ").append(scene.repeatedActs).append(": ").append(differences).append('\n');
				}
			}
		}
		assertEquals("", report.toString());
	}
}
