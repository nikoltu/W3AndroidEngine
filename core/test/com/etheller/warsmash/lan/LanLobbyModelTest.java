package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.warsmash.lan.LanTestGame.Player;

import net.warsmash.lan.maps.MapSeats;
import net.warsmash.lan.protocol.LanData;
import net.warsmash.lan.protocol.LanData.MapInfo;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;

/**
 * Random lobbies. What their people do one after the other is also done to a small model of the rules, and every device
 * has to show what the model says; what they do all at once on a bad network has to end in one lobby that all show. The
 * game then starts with just that. {@code JAVA_TOOL_OPTIONS=-Dlan.lobby.seeds=500} plays more of them.
 */
class LanLobbyModelTest {
	private static final int SEEDS = Integer.getInteger("lan.lobby.seeds", 40);
	private static final int SEATS = 6;
	private static final int ACTIONS = 40;

	private static final class Seat {
		int kind = LanProtocol.SLOT_OPEN;
		Player who;
		int race;
		int team;
		int color;
		int handicap = 100;
		int level;

		boolean inPlay() {
			return (this.kind == LanProtocol.SLOT_HUMAN) || (this.kind == LanProtocol.SLOT_COMPUTER);
		}
	}

	private static final class Model {
		final List<Seat> seats = new ArrayList<Seat>();
		/** Who watches, and as what. */
		final TreeMap<Integer, Integer> watchers = new TreeMap<Integer, Integer>();
		final List<Integer> ready = new ArrayList<Integer>();
		int observers = LanProtocol.OBSERVERS_REFEREES;

		Model() {
			for (int i = 0; i < SEATS; i++) {
				this.seats.add(new Seat());
				empty(i);
			}
		}

		void empty(final int number) {
			final Seat s = new Seat();
			s.team = number;
			s.color = number;
			s.level = this.seats.get(number).level;
			this.seats.set(number, s);
		}

		Seat of(final Player p) {
			return this.seats.stream().filter(s -> s.who == p).findFirst().orElse(null);
		}

		boolean taken(final int color, final Seat except) {
			return this.seats.stream().anyMatch(s -> (s != except) && s.inPlay() && (s.color == color));
		}

		int free(final int wanted, final Seat of) {
			if (!taken(wanted, of)) {
				return wanted;
			}
			int color = 0;
			while (taken(color, of)) {
				color++;
			}
			return color;
		}

		void stands(final Player p) {
			final Seat s = of(p);
			if (s != null) {
				empty(this.seats.indexOf(s));
			}
			this.watchers.remove(p.number);
			this.ready.remove((Integer) p.number);
		}

		void sits(final Player p, final int number) {
			final Seat s = this.seats.get(number);
			s.kind = LanProtocol.SLOT_HUMAN;
			s.who = p;
		}

		boolean joins(final Player p) {
			for (int i = 0; i < this.seats.size(); i++) {
				if (this.seats.get(i).kind == LanProtocol.SLOT_OPEN) {
					sits(p, i);
					this.seats.get(i).color = free(this.seats.get(i).color, this.seats.get(i));
					return true;
				}
			}
			return false;
		}

		void wants(final Seat s, final int race, final int team, final int color, final int handicap) {
			s.race = race;
			s.team = Math.min(team, this.seats.size() - 1);
			s.color = taken(color, s) ? free(s.color, s) : color;
			s.handicap = handicap;
		}

		/** Whether those who sit in the seats a smaller map has not find others. */
		boolean fits(final int count) {
			int moving = 0;
			int open = 0;
			for (int i = 0; i < Math.max(count, this.seats.size()); i++) {
				final int kind = i < this.seats.size() ? this.seats.get(i).kind : LanProtocol.SLOT_OPEN;
				moving += (i >= count) && (kind == LanProtocol.SLOT_HUMAN) ? 1 : 0;
				open += (i < count) && (kind == LanProtocol.SLOT_OPEN) ? 1 : 0;
			}
			return moving <= open;
		}

		void resize(final int count) {
			while (this.seats.size() < count) {
				final Seat s = new Seat();
				s.team = this.seats.size();
				s.color = free(this.seats.size(), null);
				this.seats.add(s);
			}
			for (int i = count; i < this.seats.size(); i++) {
				final Seat gone = this.seats.get(i);
				if (gone.kind == LanProtocol.SLOT_HUMAN) {
					final Seat to = this.seats.stream().filter(s -> s.kind == LanProtocol.SLOT_OPEN).findFirst().get();
					gone.kind = LanProtocol.SLOT_OPEN;
					to.kind = LanProtocol.SLOT_HUMAN;
					to.who = gone.who;
					gone.who = null;
					to.race = gone.race;
					to.team = gone.team;
					to.handicap = gone.handicap;
					// the computers of the seats that go still have theirs while the players move
					to.color = free(gone.color, to);
				}
				else {
					gone.kind = LanProtocol.SLOT_OPEN;
				}
			}
			this.seats.subList(count, this.seats.size()).clear();
			this.seats.forEach(s -> s.team = Math.min(s.team, count - 1));
			this.ready.clear();
		}

		/** What a device shows of it. */
		String shown() {
			final StringBuilder b = new StringBuilder();
			for (final Seat s : this.seats) {
				line(b, s.kind, s.who == null ? "" : "P" + s.who.number, s.race, s.team, s.color, s.handicap,
						s.kind == LanProtocol.SLOT_COMPUTER ? s.level : 0,
						(s.who != null) && ((s.who.number == 0) || this.ready.contains(s.who.number)));
			}
			final List<String> watching = new ArrayList<String>();
			this.watchers.forEach((number, role) -> watching.add("P" + number + " " + role));
			return b.append(watching).append(this.observers).toString();
		}
	}

	private static void line(final StringBuilder b, final int kind, final String name, final int race, final int team,
			final int color, final int handicap, final int level, final boolean ready) {
		b.append(kind).append(' ').append(name);
		if ((kind == LanProtocol.SLOT_HUMAN) || (kind == LanProtocol.SLOT_COMPUTER)) {
			b.append(" race ").append(race).append(" team ").append(team).append(" color ").append(color)
					.append(" handicap ").append(handicap).append(" level ").append(level).append(ready ? " ready" : "");
		}
		b.append('\n');
	}

	private static String shown(final LanMessages.LobbyState lobby) {
		final StringBuilder b = new StringBuilder();
		seats(b, lobby.slots);
		final TreeMap<String, Integer> watching = new TreeMap<String, Integer>();
		lobby.observers.forEach(o -> watching.put(o.name, o.role));
		final List<String> lines = new ArrayList<String>();
		watching.forEach((name, role) -> lines.add(name + " " + role));
		return b.append(lines).append(lobby.options.observers).toString();
	}

	private static void seats(final StringBuilder b, final List<SlotInfo> slots) {
		for (final SlotInfo s : slots) {
			line(b, s.kind, s.kind == LanProtocol.SLOT_HUMAN ? s.name : "", s.race, s.team, s.color, s.handicap,
					s.kind == LanProtocol.SLOT_COMPUTER ? s.computerLevel : 0, s.ready);
		}
	}

	/** What a map may say of its seats. */
	private static MapSeats seats(final Random random) {
		final MapSeats seats = new MapSeats();
		seats.customForces = random.nextBoolean();
		seats.fixed = seats.customForces && random.nextBoolean();
		seats.computers = random.nextInt(1 << SEATS) & random.nextInt(1 << SEATS);
		for (int i = 0; i < SEATS; i++) {
			seats.team[i] = random.nextInt(9) - 1;
			seats.race[i] = random.nextInt(5);
		}
		return seats;
	}

	/** What holds for a lobby whatever was done: no color twice, teams the game has, nobody where only a computer sits. */
	private static void sound(final List<SlotInfo> slots, final String what) {
		final List<Integer> colors = new ArrayList<Integer>();
		final long offered = slots.stream().filter(s -> s.kind != LanProtocol.SLOT_UNUSED).count();
		for (final SlotInfo s : slots) {
			if ((s.kind == LanProtocol.SLOT_HUMAN) || (s.kind == LanProtocol.SLOT_COMPUTER)) {
				assertFalse(colors.contains(s.color), "color " + s.color + " twice after " + what);
				colors.add(s.color);
				assertTrue((s.team < offered) || ((s.fixed & SlotInfo.TEAMS_ARE_FORCES) != 0), "team " + s.team + " of " + offered + " after " + what);
			}
			if ((s.fixed & SlotInfo.FIXED_CONTROLLER) != 0) {
				assertEquals(LanProtocol.SLOT_COMPUTER, s.kind, what);
			}
		}
	}

	private static List<Player> here(final LanTestGame game) {
		final List<Player> here = new ArrayList<Player>();
		for (final Player p : game.players) {
			if (!p.gone && (p.end == null) && !p.over) {
				here.add(p);
			}
		}
		return here;
	}

	/** Every device shows one and the same lobby, which is returned. */
	private static String one(final LanTestGame game, final String what) {
		final String first = shown(game.player(0).lobby);
		for (final Player p : here(game)) {
			assertEquals(first, shown(p.lobby), "P" + p.number + " after " + what);
		}
		return first;
	}

	/** Does one thing, and the same to the model unless that is null. */
	private static String act(final LanTestGame game, final Model model, final Random random) throws Exception {
		final List<Player> here = here(game);
		final Player who = here.get(random.nextInt(here.size()));
		final Player host = game.player(0);
		final int number = random.nextInt(model == null ? SEATS : model.seats.size());
		final Seat seat = model == null ? null : model.seats.get(number);
		final int race = random.nextInt(5);
		final int team = random.nextInt(SEATS + 2);
		final int color = random.nextInt(12);
		final int handicap = 50 + (10 * random.nextInt(6));
		switch (random.nextInt(12)) {
		case 0:
		case 1: {
			who.client.slotRequest(number, race, team, color, handicap);
			if ((model != null) && ((seat.kind == LanProtocol.SLOT_OPEN) || (seat.who == who))) {
				final boolean own = seat.who == who;
				if (!own) {
					model.stands(who);
					model.sits(who, number);
				}
				model.wants(model.seats.get(number), race, team, color, handicap);
				model.ready.remove((Integer) who.number);
			}
			return "P" + who.number + " asks for seat " + number + ", race " + race + ", team " + team + ", color " + color;
		}
		case 2: {
			final SlotInfo own = who.lobby.slots.stream().filter(s -> (s.kind == LanProtocol.SLOT_HUMAN)
					&& s.name.equals("P" + who.number)).findFirst().orElse(null);
			if (own != null) {
				who.client.slotRequest(own.index, race, team, color, handicap);
				if (model != null) {
					model.wants(model.of(who), race, team, color, handicap);
					model.ready.remove((Integer) who.number);
				}
			}
			return "P" + who.number + " chooses race " + race + ", team " + team + ", color " + color;
		}
		case 3: {
			final boolean referee = random.nextBoolean();
			who.client.slotRequest(referee ? LanProtocol.REQUEST_REFEREE : LanProtocol.REQUEST_OBSERVER, 0, 0, 0, 100);
			if ((model != null) && ((model.observers == LanProtocol.OBSERVERS_REFEREES)
					|| (!referee && (model.observers == LanProtocol.OBSERVERS_OBSERVERS)))) {
				model.stands(who);
				model.watchers.put(who.number, referee ? LanProtocol.ROLE_REFEREE : LanProtocol.ROLE_OBSERVER);
			}
			return "P" + who.number + " watches, referee " + referee;
		}
		case 4:
		case 5: {
			final boolean ready = random.nextInt(4) != 0;
			who.client.setReady(ready);
			if ((model != null) && (who != host)) {
				model.ready.remove((Integer) who.number);
				if (ready) {
					model.ready.add(who.number);
				}
			}
			return "P" + who.number + " ready " + ready;
		}
		case 6:
		case 7: {
			final int action = random.nextInt(3);
			final int level = random.nextInt(3);
			host.client.hostSlot(number, action, level);
			if (model != null) {
				if (action == LanProtocol.ACTION_COMPUTER) {
					if (seat.kind != LanProtocol.SLOT_HUMAN) {
						seat.kind = LanProtocol.SLOT_COMPUTER;
						seat.level = level;
						seat.color = model.free(seat.color, seat);
					}
				}
				else if (seat.kind != LanProtocol.SLOT_HUMAN) {
					if (seat.kind == LanProtocol.SLOT_COMPUTER) {
						model.empty(number);
					}
					model.seats.get(number).kind = action == LanProtocol.ACTION_OPEN ? LanProtocol.SLOT_OPEN
							: LanProtocol.SLOT_CLOSED;
				}
				model.ready.clear();
			}
			return "the host does " + action + " to seat " + number;
		}
		case 8:
			host.client.hostSetup(number, race, team, color, handicap);
			if ((model != null) && (seat.kind == LanProtocol.SLOT_COMPUTER)) {
				model.wants(seat, race, team, color, handicap);
			}
			return "the host sets seat " + number + ", race " + race + ", team " + team + ", color " + color;
		case 9: {
			final LanData.Options o = new LanData.Options();
			o.observers = random.nextInt(3);
			host.client.hostOptions(o);
			if (model != null) {
				model.observers = o.observers;
				model.ready.clear();
			}
			return "watchers allowed: " + o.observers;
		}
		case 10: {
			final int count = 2 + random.nextInt(SEATS - 1);
			final MapInfo map = new MapInfo();
			map.name = "Map" + random.nextInt(1000) + ".w3x";
			map.size = 1000 + random.nextInt(1000);
			map.crc32 = random.nextInt();
			final boolean fits = (model == null) || model.fits(count);
			final boolean changed = model != null ? game.host.changeMap(map, null, count, false)
					: game.host.changeMap(map, null, count, random.nextBoolean() ? 0 : 3 | random.nextInt(1 << count),
							random.nextBoolean() ? null : seats(random), false);
			if (model != null) {
				assertEquals(fits, changed, "a map of " + count);
				if (changed) {
					model.resize(count);
				}
			}
			return "a map of " + count + " seats: " + changed;
		}
		default:
			if (random.nextBoolean() && (game.players.size() < 10)) {
				final Player p = game.joins();
				final boolean in = (model == null) || model.joins(p);
				game.until("P" + p.number + " is answered", 20000, () -> p.client.isConnected() || (p.end != null));
				if (model != null) {
					assertEquals(in, p.client.isConnected(), "P" + p.number + " joins " + p.end);
				}
				return "P" + p.number + " joins";
			}
			if (who != host) {
				final SlotInfo s = host.lobby.slots.stream().filter(i -> i.name.equals("P" + who.number)).findFirst().orElse(null);
				if (random.nextBoolean() && (s != null)) {
					host.client.hostSlot(s.index, LanProtocol.ACTION_KICK, 0);
				}
				else {
					who.over = true;
					who.client.leave(LanProtocol.LEAVE_QUIT);
				}
				if (model != null) {
					model.stands(who);
				}
				return "P" + who.number + " goes";
			}
			return "nothing";
		}
	}

	private static void starts(final LanTestGame game) throws Exception {
		final Player host = game.player(0);
		if (host.lobby.slots.stream().noneMatch(s -> s.kind == LanProtocol.SLOT_HUMAN)) {
			// watchers alone start no game
			return;
		}
		here(game).forEach(p -> p.client.setReady(true));
		game.run(1500);
		final List<Player> here = here(game);
		final StringBuilder lobby = new StringBuilder();
		seats(lobby, host.lobby.slots);
		host.client.requestStart();
		game.until("the start of all", 20000, () -> here.stream().allMatch(p -> p.go));
		for (final Player p : here) {
			final StringBuilder started = new StringBuilder();
			seats(started, p.setup.slots);
			assertEquals(lobby.toString().replace(" ready", ""), started.toString(), "the game of P" + p.number);
			assertEquals(host.setup.seed, p.setup.seed);
		}
		game.until("the first steps", 20000, () -> here.stream().allMatch(p -> p.world().tick() >= 20));
		for (final Player p : here) {
			assertEquals(host.world().states().subList(0, 20), p.world().states().subList(0, 20));
		}
	}

	@Test
	@Timeout(600)
	void everyDeviceShowsWhatTheRulesSayAndTheGameStartsWithIt() throws Exception {
		final List<String> failures = new ArrayList<String>();
		for (int seed = 1; seed <= SEEDS; seed++) {
			final Random random = new Random(seed * 7919L);
			final LanTestGame game = new LanTestGame(seed);
			game.seats = SEATS;
			game.observers = LanProtocol.OBSERVERS_REFEREES;
			final Model model = new Model();
			final List<String> done = new ArrayList<String>();
			try {
				game.lobby(4, p -> p.machine.radio(p.number == 0 ? 0 : 3, 5, 0));
				game.players.forEach(model::joins);
				for (int i = 0; i < ACTIONS; i++) {
					done.add(act(game, model, random));
					game.run(300);
					assertEquals(model.shown(), one(game, done.toString()), "after " + done);
				}
				starts(game);
			}
			catch (final AssertionError | RuntimeException e) {
				failures.add("seed " + seed + ": " + e.getMessage());
			}
		}
		assertTrue(failures.isEmpty(), () -> failures.size() + " of " + SEEDS + "\n" + failures.get(0));
	}

	@Test
	@Timeout(600)
	void whateverIsDoneAtOnceOnABadNetworkEndsInOneLobby() throws Exception {
		final List<String> failures = new ArrayList<String>();
		for (int seed = 1; seed <= SEEDS; seed++) {
			final Random random = new Random(seed * 104729L);
			final LanTestGame game = new LanTestGame(seed);
			game.seats = SEATS;
			game.observers = LanProtocol.OBSERVERS_REFEREES;
			final List<String> done = new ArrayList<String>();
			try {
				game.lobby(4, p -> p.machine.radio(p.number == 0 ? 0 : random.nextInt(60), 40, 0.02 * random.nextInt(4)));
				for (int i = 0; i < ACTIONS; i++) {
					done.add(act(game, null, random));
					sound(game.player(0).lobby.slots, done.toString());
					game.run(random.nextInt(4) == 0 ? random.nextInt(400) : random.nextInt(20));
				}
				game.players.subList(1, game.players.size()).forEach(p -> p.machine.radio(3, 5, 0));
				game.run(15000);
				one(game, done.toString());
				final List<SlotInfo> slots = game.player(0).lobby.slots;
				sound(slots, done.toString());
				final List<String> names = new ArrayList<String>();
				slots.stream().filter(s -> s.kind == LanProtocol.SLOT_HUMAN).forEach(s -> names.add(s.name));
				game.player(0).lobby.observers.forEach(o -> names.add(o.name));
				names.sort(null);
				final List<String> expected = new ArrayList<String>();
				here(game).forEach(p -> expected.add("P" + p.number));
				assertEquals(expected, names, "after " + done);
				starts(game);
			}
			catch (final AssertionError | RuntimeException e) {
				failures.add("seed " + seed + ": " + e.getMessage());
			}
		}
		assertTrue(failures.isEmpty(), () -> failures.size() + " of " + SEEDS + "\n" + failures.get(0));
	}
}
