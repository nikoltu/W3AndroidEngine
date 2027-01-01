package com.etheller.warsmash.parsers.jass.ai;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.Locale;
import java.util.TimeZone;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.OutsideQuestions;

/**
 * The machine of the second player of a game: Turkish, on Tokyo's time, with a phone's screen, every switch of the
 * graphics on and the units under other names; its interface shows the game as the second player sees it.
 */
final class PlayersMachine {
	private static final int PLAYER = 1;

	private final GameOptions options = TestObjects.allocate(GameOptions.class);
	private final OutsideQuestions screen = new OutsideQuestions(PLAYER, War3ID.fromString("bFar"), 5);
	private Locale locale;
	private TimeZone zone;
	private Graphics graphics;
	private com.badlogic.gdx.Files files;
	private GameOptions optionsBefore;
	private float particles;
	private int firePoints;

	PlayersMachine() throws IllegalAccessException {
		for (final Field field : GameOptions.class.getDeclaredFields()) {
			if (!Modifier.isStatic(field.getModifiers())) {
				field.setAccessible(true);
				if (field.getType() == boolean.class) {
					field.setBoolean(this.options, true);
				}
				else if (field.getType() == int.class) {
					field.setInt(this.options, 2);
				}
			}
		}
	}

	void enter() {
		this.locale = Locale.getDefault();
		this.zone = TimeZone.getDefault();
		this.graphics = Gdx.graphics;
		this.files = Gdx.files;
		this.optionsBefore = (GameOptions) TestObjects.get(this.options, "current");
		this.particles = WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR;
		this.firePoints = WarsmashConstants.MODEL_DETAIL_FIRE_POINTS;
		Locale.setDefault(Locale.forLanguageTag("tr-TR"));
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"));
		TestObjects.set(this.options, "current", this.options);
		WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR = 0.5f;
		WarsmashConstants.MODEL_DETAIL_FIRE_POINTS = 1;
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class },
				(proxy, method, args) -> new FileHandle(new File("assets", (String) args[0])));
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, args) -> {
					final Class<?> type = method.getReturnType();
					if (type == int.class) {
						return method.getName().endsWith("Width") ? 2400 : 1080;
					}
					return type == float.class ? (Object) 0.008f : type == boolean.class ? (Object) true : null;
				});
	}

	void leave() {
		Locale.setDefault(this.locale);
		TimeZone.setDefault(this.zone);
		Gdx.graphics = this.graphics;
		Gdx.files = this.files;
		TestObjects.set(this.options, "current", this.optionsBefore);
		WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR = this.particles;
		WarsmashConstants.MODEL_DETAIL_FIRE_POINTS = this.firePoints;
	}

	/** The units have the names of another language. */
	void rename(final CSimulation game) {
		final WarcraftData units = (WarcraftData) TestObjects.get(game.getUnitData(), "unitData");
		for (final String id : units.keySet()) {
			units.get(id).setField("Profile", "Name", "\u0130\u015f\u00e7i " + (id.hashCode() % 7));
		}
	}

	/** Between two steps: the frame, the panels and the pointer ask the game for what they show. */
	void show(final CSimulation game) {
		this.screen.askAll(game);
	}
}
