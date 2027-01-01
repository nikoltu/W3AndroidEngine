package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** A small game with a hero, a unit without an inventory and items on the ground, for tests of other packages. */
public final class PickupWorld {
	private final ContinuedGame story;
	/** The messages the game has shown a player. */
	public final List<String> messages = new ArrayList<>();

	public PickupWorld() throws IOException {
		this("", "", "");
	}

	/** With more kinds of things, as the tables of the game data write them. */
	public PickupWorld(final String moreUnits, final String moreItems, final String moreAbilities) throws IOException {
		this.story = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			String units() {
				return String.join("\n", "[Xh01]", OldSaveWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17",
						"Primary=STR", "manaN=100", "Propernames=First", "nameCount=1", "abilList=AInv", "[Xf01]",
						OldSaveWorld.FIGHTER, "acquire=0", "[xf01]", OldSaveWorld.FIGHTER, "acquire=0", "[xc01]",
						OldSaveWorld.FIGHTER, "acquire=0", "abilList=AInv", "[xw01]", OldSaveWorld.FIGHTER, "acquire=0",
						"abilList=Arep", "[xs01]", OldSaveWorld.FIGHTER, "acquire=0", "manaN=100",
						"mana0=100", "abilList=Ahea", "[xb02]", "isbldg=1", "HP=900", "defType=fort", "collision=72",
						"sight=900", "nsight=900", "targType=structure", "type=mechanical", "pathTex=own4", "race=human",
						"Trains=xf01", "Researches=Rx01", "goldcost=100", "lumbercost=40", "[xb01]", "isbldg=1", "HP=900", "defType=fort", "collision=72", "sight=900",
						"nsight=900", "targType=structure", "type=mechanical", "pathTex=own4", "race=human", "goldcost=100", "lumbercost=50", "goldRep=100",
						"lumberRep=50", "reptm=10", moreUnits.replace("FIGHTER", OldSaveWorld.FIGHTER));
			}

			/** A tree and a gate. */
			@Override
			String destructables() {
				return OldSaveWorld.TREES + "\n[xd01]\nHP=150\ntargType=debris\npathTex=own4\narmor=Wood\n";
			}

			@Override
			boolean needsDescribedSpells() {
				return true;
			}

			@Override
			String upgrades() {
				return "[Rx01]\nclass=melee\nmaxlevel=1\ngoldbase=50\nlumberbase=10\ntimebase=2\nrace=human\neffect1=ratx\nbase1=2\n"
						+ "[Rx02]\nclass=armor\nmaxlevel=3\ngoldbase=70\ngoldmod=10\nlumberbase=20\nlumbermod=5\n"
						+ "timebase=2\nrace=human\neffect1=ratx\nbase1=2";
			}

			@Override
			String items() {
				return "[xi01]\nHP=75\nLevel=1\nabilList=AIab\nclass=Permanent\n[xp01]\nHP=75\nLevel=1\n"
						+ "abilList=AIxm\npowerup=1\nclass=PowerUp\n" + moreItems;
			}

			@Override
			String abilities() {
				return String.join("\n", "[Ahea]", "code=Ahea", "levels=1", "Cost1=5", "Cool1=5", "Rng1=250",
						"targs1=ground,friend,self", "DataA1=25", "BuffID1=Bhea", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1",
						"DataD1=1", "DataE1=1", "[AIxm]", "code=AIxm", "levels=1", "DataA1=1", "DataB1=1", "DataC1=1",
						"[Arep]", "code=Arep", "levels=1", "Rng1=100", "DataA1=0.35", "DataB1=1.5", "DataC1=0.15",
						"DataD1=0.6", "targs1=ground,structure,mechanical,friend,vuln,invu", "[AIab]", "code=AIab", "levels=1", "DataA1=3", "DataB1=2", "DataC1=1", moreAbilities);
			}
		});
		this.story.playTo(2);
		tellMessages();
	}

	private PickupWorld(final ContinuedGame story) {
		this.story = story;
		tellMessages();
	}

	/** The same game, gone on with from its saved one. */
	public PickupWorld savedAndLoaded() throws IOException {
		return new PickupWorld(this.story.savedAndLoaded());
	}

	private void tellMessages() {
		TestObjects.set(game(), "commandErrorListener", Proxy.newProxyInstance(PickupWorld.class.getClassLoader(),
				new Class<?>[] { CommandErrorListener.class }, (proxy, method, arguments) -> {
					if (method.getName().startsWith("show") && (arguments[1] instanceof String)) {
						this.messages.add((String) arguments[1]);
					}
					return null;
				}));
	}

	public CSimulation game() {
		return this.story.game;
	}

	public CPlayerUnitOrderListener orders() {
		return new CPlayerUnitOrderExecutor(game(), 0);
	}

	public CUnit unit(final String type, final int player, final float x, final float y) {
		return this.story.place(type, player, x, y);
	}

	public CItem item(final String type, final float x, final float y) {
		return game().createItem(War3ID.fromString(type), x, y);
	}

	public void steps(final int steps) {
		for (int i = 0; i < steps; i++) {
			game().update();
		}
	}
}
