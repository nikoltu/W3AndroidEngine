package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.util.War3ID;

/**
 * Four missions of a made-up campaign, whose script takes the heroes out of the game cache as it begins and puts them
 * back as it ends: one hero ends the second mission dead and the third aboard, and the fourth does not know it.
 */
class CampaignChainTest {
	private static final int SECOND = 20;
	private static final int END = 14 * SECOND;
	private static final int STORED = 12 * SECOND;

	private byte[] before;
	private byte[] file;
	/** What the mission that is played saved last. */
	private byte[] written;

	@BeforeEach
	void ownFile() {
		this.before = CGameCache.snapshot();
		CGameCache.dropUnsaved();
		CGameCache.setDisk(new CGameCache.Disk() {
			@Override
			public byte[] read() {
				return CampaignChainTest.this.file;
			}

			@Override
			public boolean write(final byte[] bytes) {
				CampaignChainTest.this.written = bytes;
				return true;
			}
		});
	}

	@AfterEach
	void profilesFile() throws IOException {
		CGameCache.setDisk(null);
		CGameCache.restoreSnapshot(this.before);
	}

	/** As ChangeLevel does: what was stored after the last save is gone. */
	private void nextMission() {
		this.file = this.written;
		CGameCache.dropUnsaved();
	}

	private static final class Mission extends ContinuedGameTest.Scripted {
		private final int number;

		Mission(final int number) {
			super("type gamecache extends agent", "native InitGameCache takes string s returns gamecache",
					"native SaveGameCache takes gamecache c returns boolean",
					"native StoreUnit takes gamecache c, string m, string k, unit u returns boolean",
					"native RestoreUnit takes gamecache c, string m, string k, player p, real x, real y, real f returns unit",
					"native StoreInteger takes gamecache c, string m, string k, integer i returns nothing",
					"native GetStoredInteger takes gamecache c, string m, string k returns integer",
					"native SetPlayerHandicap takes player p, real r returns nothing",
					"native SetHeroLevel takes unit u, integer n, boolean b returns nothing",
					"native AddHeroXP takes unit u, integer n, boolean b returns nothing",
					"native SelectHeroSkill takes unit u, integer id returns nothing",
					"native UnitAddItemById takes unit u, integer id returns item",
					"native GetHeroLevel takes unit u returns integer", "native GetHeroXP takes unit u returns integer",
					"native GetHeroStr takes unit u, boolean b returns integer", "globals", "gamecache cache",
					"unit first", "unit second", "integer count = 0", "integer mission = " + number, "endglobals",
					"function Take takes string key, integer id, real x returns unit",
					"local unit u = RestoreUnit(cache, \"chain\", key, Player(0), x, 1000, 0)", "if u == null then",
					"call Say(key + \" is new\")", "set u = CreateUnit(Player(0), id, x, 1000, 0)", "endif", "return u",
					"endfunction", "function Show takes unit u returns nothing",
					"call Say(I2S(GetHeroLevel(u)) + \" xp \" + I2S(GetHeroXP(u)) + \" strength \" + I2S(GetHeroStr(u, true)))",
					"endfunction", "function Tick takes nothing returns nothing", "set count = count + 1",
					"if count == 1 then", "call Show(first)", "call Show(second)", "elseif count == 3 then",
					"call AddHeroXP(first, 300, true)", "call AddHeroXP(second, 250, true)",
					"call UnitAddItemById(first, 'xi03')", "elseif count == 4 then",
					"call SelectHeroSkill(first, 'AHs1')", "call SelectHeroSkill(second, 'AHs2')",
					"elseif count == 5 then", "if mission == 1 then", "call UnitAddItemById(first, 'xi01')",
					"call UnitAddItemById(second, 'xi04')", "elseif mission == 2 then",
					"call UnitAddItemById(second, 'xi02')", "endif", "elseif count == 8 then", "if mission == 2 then",
					"call KillUnit(second)", "endif", "elseif count == 12 then",
					"call StoreUnit(cache, \"chain\", \"first\", first)",
					"call StoreUnit(cache, \"chain\", \"second\", second)",
					"call StoreInteger(cache, \"chain\", \"missions\", GetStoredInteger(cache, \"chain\", \"missions\") + 1)",
					"call SaveGameCache(cache)", "call Say(\"stored\")",
					"call StoreInteger(cache, \"chain\", \"missions\", 99)", "endif", "endfunction",
					"function main takes nothing returns nothing", "set cache = InitGameCache(\"Chain.w3v\")",
					"call Say(\"missions \" + I2S(GetStoredInteger(cache, \"chain\", \"missions\")))",
					"call SetPlayerHandicap(Player(0), " + (number == 2 ? "0.5" : "1") + ")",
					"set first = Take(\"first\", 'Xh01', 1000)", "set second = Take(\"second\", 'Xh02', 1200)",
					"call TimerStart(CreateTimer(), 1, true, function Tick)", "endfunction");
			this.number = number;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String hero = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nSTR=22\nAGI=13\nINT=17\nSTRplus=2.7\nAGIplus=1.5\n"
					+ "INTplus=1.8\nHP=400\nmanaN=100\nnameCount=1\nabilList=AInv\nheroAbilList=AHs1,AHs2\n";
			return "[Xh01]" + hero + "Primary=STR\nPropernames=First\n[" + (this.number == 4 ? "Xh09" : "Xh02") + "]" + hero
					+ "Primary=AGI\nPropernames=Second\n[x0z1]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nabilList=Slo1,Adr1\n";
		}

		@Override
		String items() {
			final String item = "]\nHP=75\ndroppable=1\n";
			return "[xi01" + item + "abilList=AI01\nclass=Permanent\n[xi02" + item + "abilList=AI01\nclass=Permanent\n[xi03" + item
					+ "abilList=AI03\nclass=PowerUp\npowerup=1\nusable=1\nuses=1\nperishable=1\n[xi04" + item
					+ "uses=3\nusable=1\nstackMax=5\nclass=Charged\n";
		}

		@Override
		String abilities() {
			final String skill = "\ncode=AIab\nhero=1\nlevels=3\nreqLevel=1\nlevelSkip=1\n";
			return "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n[AHs1]" + skill
					+ "DataA1=1\nDataA2=2\nDataA3=3\n[AHs2]" + skill + "DataB1=1\nDataB2=2\nDataB3=3\n"
					+ "[AI01]\ncode=AIab\nlevels=1\nDataC1=6\n[AI03]\ncode=AIxm\nlevels=1\nDataA1=1\nDataB1=1\nDataC1=2\n"
					+ "[Slo1]\ncode=Aloa\nlevels=1\nDataA1=8\nRng1=600\ntargs1=ground,friend,player\n"
					+ "[Adr1]\ncode=Adro\nlevels=1\nDataA1=8\nRng1=600\n";
		}

		@Override
		String misc() {
			return "HeroReviveLifeFactor=1\nFoodCeiling=100\n";
		}

		/** Every game of the mission begins with the caches as the mission before left them. */
		@Override
		void placed(final ContinuedGame game) {
			CGameCache.dropUnsaved();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if ((this.number == 3) && (step == (9 * SECOND))) {
				game.unit("Xh02", 0, 0).setLoadedIn(game.place("x0z1", 0, 1300, 1000));
				game.unit("Xh02", 0, 0).setHidden(true);
			}
		}
	}

	private static String state(final CUnit hero) {
		final CAbilityHero data = hero.getHeroData();
		final StringBuilder state = new StringBuilder(data.getProperName()).append(' ').append(data.getHeroLevel()).append(" xp ")
				.append(data.getXp()).append(" points ").append(data.getSkillPoints()).append(" skills ")
				.append(hero.getAbilityLevel(War3ID.fromString("AHs1"))).append(hero.getAbilityLevel(War3ID.fromString("AHs2")))
				.append(' ').append(data.getStrength().getDisplayText()).append('/').append(data.getAgility().getDisplayText())
				.append('/').append(data.getIntelligence().getDisplayText());
		for (int slot = 0; slot < 6; slot++) {
			final CItem item = hero.getInventoryData().getItemInSlot(slot);
			state.append(' ').append(item == null ? "-" : item.getTypeId() + ":" + item.getCharges());
		}
		return state.toString();
	}

	private static List<String> heroes(final ContinuedGame game) {
		final List<String> heroes = new ArrayList<>();
		for (final CUnit unit : game.game.getUnits()) {
			if (unit.getHeroData() != null) {
				heroes.add(state(unit));
			}
		}
		return heroes;
	}

	@Test
	void theHeroesGoThroughAllMissions() throws IOException {
		List<String> stored = null;
		for (int number = 1; number <= 4; number++) {
			final ContinuedGame game = new ContinuedGame(new Mission(number));
			game.playTo(2);
			final List<String> begun = heroes(game);
			if (stored != null) {
				assertEquals(number == 4 ? stored.subList(0, 1) : stored, begun, "mission " + number);
				for (final CUnit unit : game.game.getUnits()) {
					assertEquals(unit.getMaximumLife(), unit.getLife(), "mission " + number);
				}
			}
			assertEquals("missions " + (number - 1), game.said.get(0).substring(game.said.get(0).indexOf("missions")));
			game.playTo(STORED + 2);
			stored = heroes(game);
			game.playTo(END);
			game.close();
			nextMission();
		}
		assertEquals("[First 4 xp 1200 points 1 skills 30 38|cFF00FF00 +6/21|cFF00FF00 +3/26 xi01:0 - - - - -]", stored.toString());
	}

	@Test
	void everyMissionGoesOnTheSameFromASave() throws IOException {
		for (int number = 1; number <= 4; number++) {
			final Mission mission = new Mission(number);
			assertEquals("", ContinuedGame.differencesSavedAt(mission, END, 2, 3 * SECOND, 5 * SECOND + 3, 9 * SECOND, STORED - 1,
					STORED + 3), "mission " + number);
			nextMission();
		}
	}
}
