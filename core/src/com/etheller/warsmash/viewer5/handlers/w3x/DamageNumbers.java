package com.etheller.warsmash.viewer5.handlers.w3x;

import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;

/**
 * The numbers of the damage the local player's units deal and take and of the life they are healed, floating over the
 * unit that was hit. What comes to the picture at once for one unit, as the hits of a step do, is one number, and so are
 * heals that follow each other step by step. They rise and fade as the game's own texts do. There is a fixed count of them, each used
 * again and again: with more than that the least makes room, by the size of the blow and by how near to a hero of the
 * player it fell, of equal ones the oldest. Once there are many, one that lies under a greater one is not drawn.
 */
public final class DamageNumbers {
	public static final int MOST = 32;
	/** Up to this many are all drawn, over each other or not. */
	private static final int FEW = 8;
	/** A blow this far from the player's nearest hero counts half of one on the hero. */
	private static final float HALF_WAY = 600f;
	private static final int MOST_HEROES = 8;
	/** Of a figure, as a part of the height of the font. */
	private static final float GLYPH_WIDTH = 0.55f;
	private static final float SECONDS = 1f;
	private static final float FADE_START = 0.6f;
	/** How far a number has risen at its end, as a part of the height of the screen. */
	private static final float RISE = 0.06f;
	private static final float HEIGHT_OVER_UNIT = 90f;
	/** Numbers that follow each other quickly stand side by side, this part of the width of the screen apart. */
	private static final float SIDE_STEP = 0.012f;
	private static final int SIDE_STEPS = 3;
	/** A heal this soon after another of the same unit is counted to it: some give life at every step. */
	private static final float HEAL_TOGETHER_SECONDS = 0.5f;

	public enum Kind {
		DEALT, TAKEN, HEALED
	}

	private final Number[] numbers = new Number[MOST];
	private final Motion ordinary = new Motion();
	private final Motion critical = new Motion();
	private int nextSide;
	private final float[] heroes = new float[2 * MOST_HEROES];
	private int heroCount;
	private int alive;

	public DamageNumbers() {
		for (int i = 0; i < MOST; i++) {
			this.numbers[i] = new Number();
		}
	}

	/** Has the numbers rise and fade like the game's text of gold, and the critical ones like that of critical hits. */
	public void moveLike(final TextTagConfig ordinaryText, final TextTagConfig criticalText) {
		this.ordinary.set(ordinaryText);
		this.critical.set(criticalText);
	}

	/** In every frame, before those of the living heroes of the player are told again. */
	public void forgetHeroes() {
		this.heroCount = 0;
	}

	public void heroAt(final float x, final float y) {
		if (this.heroCount < MOST_HEROES) {
			this.heroes[2 * this.heroCount] = x;
			this.heroes[(2 * this.heroCount) + 1] = y;
			this.heroCount++;
		}
	}

	private float nearness(final float x, final float y) {
		if (this.heroCount == 0) {
			return 1;
		}
		float nearest = Float.MAX_VALUE;
		for (int i = 0; i < this.heroCount; i++) {
			final float dx = x - this.heroes[2 * i];
			final float dy = y - this.heroes[(2 * i) + 1];
			nearest = Math.min(nearest, (dx * dx) + (dy * dy));
		}
		return HALF_WAY / (HALF_WAY + (float) Math.sqrt(nearest));
	}

	public void add(final float damage, final boolean taken, final RenderUnit unit) {
		add(damage, taken ? Kind.TAKEN : Kind.DEALT, false, unit);
	}

	public void add(final float amount, final Kind kind, final boolean critical, final RenderUnit unit) {
		if (!(amount > 0)) {
			return;
		}
		final float together = kind == Kind.HEALED ? HEAL_TOGETHER_SECONDS : 0;
		Number number = this.numbers[0];
		for (final Number other : this.numbers) {
			if ((other.unit == unit) && (other.kind == kind) && (other.age <= together)) {
				if (critical) {
					other.critical = true;
					other.motion = this.critical;
				}
				other.show(other.amount + amount);
				return;
			}
			if ((number.unit != null) && ((other.unit == null) || (other.weight() < number.weight())
					|| ((other.weight() == number.weight()) && (other.age > number.age)))) {
				number = other;
			}
		}
		final float nearness = nearness(unit.location[0], unit.location[1]);
		if (number.unit == null) {
			this.alive++;
		}
		else if ((amount * nearness) < number.weight()) {
			return;
		}
		number.nearness = nearness;
		number.covered = false;
		number.unit = unit;
		number.kind = kind;
		number.critical = critical;
		number.motion = critical ? this.critical : this.ordinary;
		number.x = unit.location[0];
		number.y = unit.location[1];
		number.z = unit.location[2] + HEIGHT_OVER_UNIT;
		number.side = (this.nextSide - (SIDE_STEPS / 2)) * SIDE_STEP;
		this.nextSide = (this.nextSide + 1) % SIDE_STEPS;
		number.age = 0;
		number.show(amount);
	}

	public void update(final float seconds) {
		if (this.alive == 0) {
			return;
		}
		for (final Number number : this.numbers) {
			if (number.unit != null) {
				number.age += seconds;
				// damage that stayed under a half holds no place that others may need
				if ((number.age >= number.motion.seconds) || ((number.rounded == 0)
						&& ((number.kind != Kind.HEALED) || (number.age > HEAL_TOGETHER_SECONDS)))) {
					number.end();
					this.alive--;
				}
			}
		}
	}

	/**
	 * After the place of every number that is drawn is told: in a crowd the lesser of two that lie on each other is not
	 * drawn. It does not come back when the greater has gone, as it would appear from nowhere.
	 */
	public void uncrowd() {
		if (this.alive <= FEW) {
			return;
		}
		for (int i = 0; i < MOST; i++) {
			final Number number = this.numbers[i];
			for (int j = i + 1; (j < MOST) && number.isPlaced(); j++) {
				final Number other = this.numbers[j];
				if (other.isPlaced() && (Math.abs(other.placeX - number.placeX) < ((other.width + number.width) / 2))
						&& (Math.abs(other.placeY - number.placeY) < ((other.height + number.height) / 2))) {
					((other.weight() > number.weight()) || ((other.weight() == number.weight()) && (other.age < number.age))
							? number : other).covered = true;
				}
			}
		}
	}

	public void clear() {
		for (final Number number : this.numbers) {
			number.end();
		}
		this.alive = 0;
	}

	public int getAlive() {
		return this.alive;
	}

	/** @param index below {@link #MOST}; the one there may have {@link Number#isDrawn nothing to draw} */
	public Number get(final int index) {
		return this.numbers[index];
	}

	private static final class Motion {
		private float seconds = SECONDS;
		private float fadeStart = FADE_START;
		private float aside;
		private float up = RISE / SECONDS;

		private void set(final TextTagConfig text) {
			if (!(text.getLifetime() > 0)) {
				return;
			}
			this.seconds = text.getLifetime();
			this.fadeStart = text.getFadeStart();
			this.aside = text.getVelocity()[0];
			this.up = text.getVelocity()[1];
		}
	}

	public static final class Number {
		private final StringBuilder text = new StringBuilder(12);
		/** The unit that was hit, null while the number is not in use. */
		private RenderUnit unit;
		private Kind kind;
		private boolean critical;
		private Motion motion;
		private float amount;
		private int rounded;
		private float x;
		private float y;
		private float z;
		private float side;
		private float age;
		/** How much a blow there counts, 1 on a hero of the player. */
		private float nearness;
		private boolean covered;
		private boolean placed;
		private float placeX;
		private float placeY;
		private float width;
		private float height;

		private Number() {
		}

		private void show(final float sum) {
			this.amount = sum;
			this.rounded = Math.round(sum);
			this.text.setLength(0);
			if (this.kind == Kind.HEALED) {
				this.text.append('+');
			}
			this.text.append(this.rounded);
		}

		/** One that fades counts less and less, so that it makes room before it is gone. */
		private float weight() {
			return this.amount * this.nearness * getAlpha();
		}

		/** Where its middle is in this frame and how large it is, in one measure for all. */
		public void place(final float x, final float y, final float size) {
			this.placed = true;
			this.placeX = x;
			this.placeY = y;
			this.width = size * GLYPH_WIDTH * this.text.length();
			this.height = size;
		}

		public float getPlaceX() {
			return this.placeX;
		}

		public float getPlaceY() {
			return this.placeY;
		}

		/** It is not drawn in this frame, and covers none. */
		public void unplace() {
			this.placed = false;
		}

		/** Whether it has a place in this frame and no greater number lies on it. */
		public boolean isPlaced() {
			return this.placed && !this.covered && isDrawn();
		}

		private void end() {
			this.unit = null;
		}

		/** Whether it is to be seen now: like the unit it is hidden while the player does not see that. */
		public boolean isDrawn() {
			return (this.unit != null) && (this.rounded > 0) && this.unit.isShownToLocalPlayer();
		}

		public CharSequence getText() {
			return this.text;
		}

		public Kind getKind() {
			return this.kind;
		}

		/** Whether the player's own unit took the damage. */
		public boolean isTaken() {
			return this.kind == Kind.TAKEN;
		}

		/** Whether a critical hit is in it. */
		public boolean isCritical() {
			return this.critical;
		}

		public float getX() {
			return this.x;
		}

		public float getY() {
			return this.y;
		}

		public float getZ() {
			return this.z;
		}

		/** How far beside its point it stands, as a part of the width of the screen. */
		public float getSide() {
			return this.side + (this.motion.aside * this.age);
		}

		public float getRise() {
			return this.motion.up * this.age;
		}

		public float getAlpha() {
			return (this.age <= this.motion.fadeStart) || (this.motion.seconds <= this.motion.fadeStart) ? 1
					: (this.motion.seconds - this.age) / (this.motion.seconds - this.motion.fadeStart);
		}
	}
}
