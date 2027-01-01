package com.etheller.warsmash.testing;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderDupe;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParserUtil;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParserUtil.AbilityBuilderFileListener;
import com.google.gson.Gson;

/**
 * Reads the described spells of the test worlds once for the whole program: more than a third of the time of many tests
 * was that. Each world has a copy of its own, since a game writes into them; nobody else sees what was read.
 */
public final class BehaviorsAhead {
	private static final String FOLDER = "abilityBehaviors";
	static final File FILES = new File("assets", FOLDER);

	/** What was read, by the files' texts; the engine's own by their place. A test plays the few it is about over and over. */
	private static final Map<Object, List<AbilityBuilderParser>> READ = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(final Map.Entry<Object, List<AbilityBuilderParser>> eldest) {
			return size() > 8;
		}
	};

	private BehaviorsAhead() {
	}

	/** Before a world is made with the engine's own assets, with others or with none. */
	public static void handToNextWorld() {
		handToNextWorld(null);
	}

	/**
	 * The same for a world with these ability rows, or null for any: a described spell is only ever looked up by what a
	 * row of the abilities names, and to copy them all takes longer than all else a small world does.
	 */
	public static synchronized void handToNextWorld(final String abilities) {
		if (Gdx.files == null) {
			return;
		}
		final FileHandle folder = Gdx.files.internal(FOLDER);
		if (folder.list().length == 0) {
			// making the reader alone takes longer than all else such a world needs
			hand(CompletableFuture.completedFuture(new ArrayList<>()));
			return;
		}
		hand(CompletableFuture.completedFuture(copy(folder.file(), abilities)));
	}

	static List<AbilityBuilderParser> copy(final File folder) {
		return copy(folder, null);
	}

	static synchronized List<AbilityBuilderParser> copy(final File folder, final String abilities) {
		final Object key = folder.equals(FILES) ? FILES : texts(folder, new ArrayList<>());
		List<AbilityBuilderParser> asRead = READ.get(key);
		if (asRead == null) {
			asRead = read(folder);
			READ.put(key, asRead);
		}
		return OwnCopy.of(abilities == null ? asRead : named(asRead, abilities));
	}

	/** Those with an id that is in the text, and those they take over from, in the order of the files. */
	private static List<AbilityBuilderParser> named(final List<AbilityBuilderParser> all, final String abilities) {
		final Set<AbilityBuilderParser> named = Collections.newSetFromMap(new IdentityHashMap<>());
		final Set<String> parents = new HashSet<>();
		for (int before = -1; before != named.size();) {
			before = named.size();
			for (final AbilityBuilderParser behavior : all) {
				for (final AbilityBuilderDupe id : behavior.getIds()) {
					if (abilities.contains(id.getId()) || parents.contains(id.getId())) {
						named.add(behavior);
						parents.add(behavior.getParentId());
					}
				}
			}
		}
		final List<AbilityBuilderParser> inOrder = new ArrayList<>(all);
		inOrder.retainAll(named);
		return inOrder;
	}

	private static List<String> texts(final File folder, final List<String> texts) {
		final File[] files = folder.listFiles();
		Arrays.sort(files);
		for (final File file : files) {
			texts.add(file.getName());
			if (file.isDirectory()) {
				texts(file, texts);
			}
			else {
				texts.add(new FileHandle(file).readString("UTF-8"));
			}
		}
		return texts;
	}

	@SuppressWarnings("unchecked")
	private static void hand(final Future<List<AbilityBuilderParser>> behaviors) {
		synchronized (AbilityBuilderParserUtil.class) {
			((Map<String, Future<List<AbilityBuilderParser>>>) TestObjects
					.get(TestObjects.allocate(AbilityBuilderParserUtil.class), "PREPARED")).put(FOLDER, behaviors);
		}
	}

	static List<AbilityBuilderParser> read(final File folder) {
		final List<AbilityBuilderParser> behaviors = new ArrayList<>();
		TestObjects.call(TestObjects.allocate(AbilityBuilderParserUtil.class), "loadAbilityBuilderFiles",
				new Class<?>[] { Gson.class, FileHandle.class, AbilityBuilderFileListener.class }, AbilityBuilderGsonBuilder.create(),
				new FileHandle(folder), (AbilityBuilderFileListener) behaviors::add);
		return behaviors;
	}
}
