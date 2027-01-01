package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Replays and saves of an earlier build play as they did. After a change that is meant to alter how a game plays:
 * <pre>./gradlew core:test --tests "*KeptGamesTest" -PkeptGames=renew</pre> writes the checksums anew and keeps the
 * commands and the saves, so an old save still has to load; -PkeptGames=anew makes those anew as well, for when
 * {@link RandomWorld} itself is another.
 */
class KeptGamesTest {
	@ParameterizedTest
	@EnumSource(RandomWorld.Kind.class)
	void isPlayedAsItWas(final RandomWorld.Kind kind) throws IOException {
		final String how = System.getProperty("warsmash.keptGames", "0");
		if (!how.equals("0")) {
			KeptGames.renew(kind, how.equals("anew"));
		}
		assertEquals("", KeptGames.difference(kind), "if that is meant, renew the kept games as the class says");
	}
}
