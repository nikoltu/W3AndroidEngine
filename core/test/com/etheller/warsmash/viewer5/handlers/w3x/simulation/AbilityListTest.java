package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.CAbilityTypeDefinition;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Writes the list of the abilities the engine has to build/reports/abilities.txt: the code, what is made for it, the
 * data fields that are read (u the unit, b the buff) and the tests that name it.
 */
class AbilityListTest {
	private static final Path LIST = Paths.get("build", "reports", "abilities.txt");
	private static final Pattern DATA = Pattern.compile("Data([A-I])\\d*");
	private static final Pattern DESCRIBED_DATA = Pattern.compile("Field\":\"([A-I])\"");

	private final Map<String, JsonObject> described = new TreeMap<>();

	private void readDescribed() throws IOException {
		for (final File file : new File("assets/abilityBehaviors").listFiles((dir, name) -> name.endsWith(".json"))) {
			collect(JsonParser.parseString(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)));
		}
	}

	private void collect(final JsonElement element) {
		if (element.isJsonArray()) {
			element.getAsJsonArray().forEach(this::collect);
		}
		else if (element.isJsonObject()) {
			final JsonElement ids = element.getAsJsonObject().get("ids");
			if ((ids != null) && ids.isJsonArray()) {
				for (final JsonElement id : (JsonArray) ids) {
					this.described.put(id.isJsonObject() ? id.getAsJsonObject().get("id").getAsString() : id.getAsString(),
							element.getAsJsonObject());
				}
			}
			else {
				element.getAsJsonObject().entrySet().forEach(entry -> collect(entry.getValue()));
			}
		}
	}

	private void addDescribedFields(final String code, final TreeSet<String> fields) {
		final JsonObject ability = this.described.get(code);
		if (ability == null) {
			return;
		}
		final String text = ability.toString();
		final Matcher matcher = DESCRIBED_DATA.matcher(text);
		while (matcher.find()) {
			fields.add(matcher.group(1));
		}
		if (text.contains("getAbilityUnitId")) {
			fields.add("u");
		}
		if (text.contains("BuffId")) {
			fields.add("b");
		}
		if (ability.has("parentId")) {
			addDescribedFields(ability.get("parentId").getAsString(), fields);
		}
	}

	private static Map<String, String> tests() throws IOException {
		final Map<String, String> tests = new TreeMap<>();
		try (Stream<Path> files = Files.walk(Paths.get("test"))) {
			for (final Path file : files.filter(path -> path.toString().endsWith(".java")).sorted()
					.collect(Collectors.toList())) {
				tests.put(file.getFileName().toString().replace(".java", ""),
						new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
			}
		}
		return tests;
	}

	@Test
	void everyAbilityIsMadeAndNamedByATest() throws Exception {
		final EveryAbilityWorld world = new EveryAbilityWorld();
		final Map<?, ?> definitions = (Map<?, ?>) TestObjects.get(world.game.getAbilityData(),
				"codeToAbilityTypeDefinition");
		readDescribed();
		final Map<String, String> tests = tests();
		final List<String> lines = new ArrayList<>();
		final List<String> untested = new ArrayList<>();
		for (final String code : new TreeSet<>(EveryAbilityWorld.codes())) {
			final War3ID id = War3ID.fromString(code);
			final TreeSet<String> fields = new TreeSet<>();
			final CAbility ability = ((CAbilityTypeDefinition) definitions.get(id))
					.createAbilityType(id, watched(world.game.getAbilityData().getEditorData(code), fields))
					.createAbility(99999);
			assertNotNull(ability, code);
			addDescribedFields(code, fields);
			final List<String> naming = tests.entrySet().stream().filter(test -> test.getValue().contains(code))
					.map(Map.Entry::getKey).collect(Collectors.toList());
			if (naming.isEmpty()) {
				untested.add(code);
			}
			lines.add(code + "\t" + (this.described.containsKey(code) ? "described" : ability.getClass().getSimpleName())
					+ "\t" + String.join("", fields) + "\t" + String.join(" ", naming));
		}
		Files.createDirectories(LIST.getParent());
		Files.write(LIST, lines, StandardCharsets.UTF_8);
		assertEquals(List.of(), untested);
	}

	private static GameObject watched(final GameObject row, final TreeSet<String> fields) {
		return (GameObject) Proxy.newProxyInstance(GameObject.class.getClassLoader(), new Class<?>[] { GameObject.class },
				(proxy, method, arguments) -> {
					if ((arguments != null) && (arguments.length > 0) && (arguments[0] instanceof String)) {
						final String field = (String) arguments[0];
						final Matcher matcher = DATA.matcher(field);
						if (matcher.matches()) {
							fields.add(matcher.group(1));
						}
						else if (field.startsWith("UnitID")) {
							fields.add("u");
						}
						else if (field.startsWith("BuffID")) {
							fields.add("b");
						}
					}
					try {
						return method.invoke(row, arguments);
					}
					catch (final InvocationTargetException e) {
						throw e.getCause();
					}
				});
	}
}
