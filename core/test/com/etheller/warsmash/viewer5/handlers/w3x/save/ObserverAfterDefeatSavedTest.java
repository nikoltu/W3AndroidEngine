package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** With observers on defeat, the defeated player watches the whole map, also in a game loaded after the defeat. */
class ObserverAfterDefeatSavedTest {
	private static final int SAVED = 20;

	private static final class Defeated extends ContinuedGame.Story {
		private final int player;

		private Defeated(final int player) {
			this.player = player;
		}

		@Override
		String script() {
			return String.join("\n", "type playergameresult extends handle",
					"native ConvertPlayerGameResult takes integer i returns playergameresult",
					"native RemovePlayer takes player p, playergameresult r returns nothing",
					"native SetMapFlag takes mapflag f, boolean b returns nothing",
					"native ConvertMapFlag takes integer i returns mapflag", "function main takes nothing returns nothing",
					"call SetMapFlag(ConvertMapFlag(32), true)",
					"call RemovePlayer(Player(" + this.player + "), ConvertPlayerGameResult(1))", "endfunction", "");
		}
	}

	@Test
	void theWholeMapIsStillShownAfterALoad() throws Exception {
		assertEquals(1, viewsAfterLoad(0));
		assertEquals(0, viewsAfterLoad(1), "another player's defeat opens nothing here");
	}

	private static int viewsAfterLoad(final int defeated) throws Exception {
		final ContinuedGame game = new ContinuedGame(new Defeated(defeated));
		game.playTo(SAVED);
		final ContinuedGame loaded = game.savedAndLoaded();
		assertEquals(defeated == 0, loaded.game.getPlayer(0).isObserver());
		assertEquals(defeated == 0 ? 1 : 0, game.observerViews());
		assertEquals(0, loaded.observerViews());
		SavedGame.showObserversView(loaded.viewer);
		return loaded.observerViews();
	}
}
