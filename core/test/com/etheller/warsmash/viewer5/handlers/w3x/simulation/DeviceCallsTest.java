package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.warsmash.lua.LuaState;

/**
 * The compiled classes of the simulation, the scripts and the map data call nothing whose answer depends on the device:
 * its language, time zone, character set, clock, heap, processor, version of Java or the addresses of its objects. What
 * does so and cannot reach the state of a game is in {@link #ALLOWED}, each with why.
 */
class DeviceCallsTest {
	private static final String[] PACKAGES = { "com/etheller/warsmash/viewer5/handlers/w3x/simulation/",
			"com/etheller/warsmash/parsers/jass/", "com/etheller/warsmash/parsers/lua/",
			"com/etheller/warsmash/parsers/w3x/", "com/etheller/warsmash/units/", "com/etheller/interpreter/",
			"net/warsmash/", "com/etheller/warsmash/lua/", "com/etheller/warsmash/util/SafeParse",
			"com/etheller/warsmash/util/MappedData", "com/etheller/warsmash/util/War3ID",
			"com/etheller/warsmash/datasources/ListedPaths" };

	private static final Pattern FORBIDDEN = Pattern.compile(String.join("|",
			// other bits on another processor
			"java/lang/Math\\.(sin|cos|tan|asin|acos|atan|atan2|hypot|pow|exp|expm1|log|log10|log1p|cbrt|sinh|cosh|tanh|fma)\\(.*",
			"com/badlogic/gdx/math/MathUtils\\.(sin|cos|tan|atan|asin|acos).*", "com/badlogic/gdx/math/Quaternion\\..*",
			"com/badlogic/gdx/math/Vector[23]\\.(angle|rotate|setAngle|setToRandom).*",
			// other digits in another version of Java
			"java/lang/(Double|Float)\\.toString\\(.*", "java/lang/String\\.valueOf\\([DF]\\).*",
			// the language, the time zone and the character set of the device
			"java/lang/String\\.to(Lower|Upper)Case\\(\\).*", "java/lang/String\\.format\\(Ljava/lang/String;.*",
			"java/lang/String\\.formatted\\(.*", "java/text/(Collator|BreakIterator|Normalizer).*",
			"java/text/\\w+\\.get\\w*Instance\\(\\).*", "java/text/(DecimalFormat|SimpleDateFormat|MessageFormat)\\.<init>.*",
			"java/util/(Scanner|Formatter)\\.<init>.*", "java/lang/String\\.getBytes\\(\\).*",
			"java/lang/String\\.<init>\\(\\[B(II)?\\)V", "java/io/InputStreamReader\\.<init>\\(Ljava/io/InputStream;\\)V",
			"java/io/OutputStreamWriter\\.<init>\\(Ljava/io/OutputStream;\\)V",
			"java/io/File(Reader|Writer)\\.<init>\\(Ljava/(io/File|lang/String);Z?\\)V",
			"java/nio/charset/Charset\\.defaultCharset.*", "java/util/Locale\\.getDefault.*",
			"java/util/TimeZone\\.getDefault.*", "java/time/ZoneId\\.systemDefault.*", "java/time/\\w+\\.now\\(.*",
			"java/util/Date\\.<init>\\(\\)V", "java/util/(Gregorian)?Calendar\\.(getInstance|<init>)\\(.*",
			"java/util/regex/Pattern\\.compile\\(Ljava/lang/String;\\).*",
			// clock, heap, processors, environment
			"java/lang/System\\.(currentTimeMillis|nanoTime|getenv)\\(.*",
			"java/lang/Runtime\\.(freeMemory|maxMemory|totalMemory|availableProcessors)\\(.*",
			"java/lang/ref/(Weak|Soft|Phantom)Reference\\..*", "java/util/WeakHashMap\\..*",
			// chance that no seed of the game gives
			"java/lang/Math\\.random\\(.*", "java/util/Random\\.<init>\\(\\)V", "java/util/UUID\\.randomUUID.*",
			"java/util/concurrent/ThreadLocalRandom\\..*", "java/security/SecureRandom\\..*",
			"java/util/Collections\\.shuffle\\(Ljava/util/List;\\)V",
			// an order that differs from run to run, from file system to file system or between Java and Android
			"java/lang/System\\.identityHashCode\\(.*", "java/util/IdentityHashMap\\.<init>.*",
			"java/util/(Set|Map)\\.(of|ofEntries|copyOf)\\(.*", "java/util/stream/Collectors\\.toUnmodifiable(Set|Map).*",
			"java/util/\\w+\\.parallelStream\\(.*", "java/util/Arrays\\.parallel\\w+\\(.*",
			"java/lang/Class\\.get(Declared)?(Fields|Methods|Constructors|Classes)\\(.*", "java/io/File\\.list\\w*\\(.*",
			"java/nio/file/Files\\.(list|walk|find|newDirectoryStream)\\(.*"));

	private static final Map<String, String> ALLOWED = new TreeMap<>();

	private static void allow(final String className, final String calls, final String why) {
		ALLOWED.put(className + " " + calls, why);
	}

	static {
		final String simulation = "com/etheller/warsmash/viewer5/handlers/w3x/simulation/";
		allow(simulation + "CGameStartTime", "System.currentTimeMillis TimeZone.getDefault",
				"read once by who starts the game; a LAN game and a replay carry it");
		allow(simulation + "CSimulation", "System.nanoTime", "the time the fog took, for the statistics");
		allow(simulation + "timers/CTimer", "System.nanoTime", "the time a callback took, for the statistics");
		allow(simulation + "data/CUnitData", "System.nanoTime",
				"slices of the loading screen; the types are put in one order once all are made");
		allow(simulation + "pathing/CPathfindingProcessor", "IdentityHashMap.<init> System.nanoTime",
				"every value of the map is counted down alike; the time a search took, for the statistics");
		allow(simulation + "pathing/CPathfindingProcessor$SharedGraph", "SoftReference.<init> SoftReference.get",
				"a part of the map is found again with the same answer when it was let go");
		allow(simulation + "pathing/CPathfindingProcessor$SharedGraph$Heap$1",
				"Runtime.freeMemory Runtime.maxMemory Runtime.totalMemory",
				"chooses between two ways to the same answer, which StepBenchmarkTest compares");
		allow(simulation + "pathing/PathingProfile", "System.nanoTime", "a report, off in the game");
		allow(simulation + "GoneUnit", "WeakReference.<init> WeakReference.get",
				"once nothing holds the unit nothing can tell it from the one made anew");
		allow(simulation + "CUnitAcquisition$AutocastTargetFinderEnum", "IdentityHashMap.<init>", "only asked by key");
		allow(simulation + "CWorldCollision", "IdentityHashMap.<init>", "only asked by key");
		allow(simulation + "SteppingAbilities", "IdentityHashMap.<init>", "only asked by key");
		allow(simulation + "data/AbilityRequirementData", "IdentityHashMap.<init>", "only asked by key");
		allow(simulation + "trigger/AskedScriptLog", "IdentityHashMap.<init> Pattern.compile", "for the log");
		allow(simulation + "orders/OrderIdUtils", "Class.getDeclaredFields",
				"the order of the fields does not show, see OrderIdUtilsTest");
		allow(simulation + "sound/CSoundParameters", "Math.random", "the pitch of a sound that is heard");
		allow(simulation + "sound/CStackedSounds", "IdentityHashMap.<init> System.nanoTime", "sounds that are heard");
		allow(simulation + "sound/VoiceFade", "System.nanoTime", "sounds that are heard");
		allow(simulation + "abilitybuilder/behavior/callback/floatcallbacks/ABCallbackRawFloat", "Float.toString",
				"writes an ability as JASS for its author");
		allow(simulation + "abilitybuilder/parser/AbilityBuilderParserUtil", "File.listFiles FileReader.<init>",
				"a tool's way in; the game reads its ability files by name and as UTF-8");
		allow(simulation + "campaign/CGameCache$ProfileDisk", "File.listFiles",
				"the player's own files, sorted by age and name; a replay carries what was read, a LAN game reads none");
		allow(simulation + "campaign/CCampaignProgress", "File.list", "the profile's folder, not the game");

		final String jass = "com/etheller/warsmash/parsers/jass/";
		allow(jass + "FrameJournal", "IdentityHashMap.<init>", "interface frames, asked by key");
		allow(jass + "FrameKeep", "IdentityHashMap.<init> WeakHashMap.<init>",
				"interface frames, asked by key; a destroyed one is kept while the script holds it");
		allow(jass + "FrameNatives", "IdentityHashMap.<init>", "interface frames, asked by key");
		allow(jass + "SavedFrames$Writer", "IdentityHashMap.<init>", "numbers of a saved game, given in the order met");
		allow(jass + "Jass2$CommonLoad", "System.nanoTime", "how long loading took, for the log");
		final String lua = "com/etheller/warsmash/parsers/lua/";
		allow(lua + "LuaHandles", "IdentityHashMap.<init>", "asked by key");
		allow(lua + "LuaHandleNumbers", "IdentityHashMap.<init>", "the places of types, asked by key");
		allow(lua + "LuaHandles$Released", "WeakReference.<init>",
				"an object nobody holds is never asked for again");
		allow(lua + "LuaMapScript", "SoftReference.<init> SoftReference.get", "the translated script, made again alike");
		allow("com/etheller/warsmash/lua/LuaState", "IdentityHashMap.<init>", "only asked by key");
		allow("com/etheller/warsmash/parsers/w3x/UnpackedMapRestore", "Files.walk", "deletes or copies every file");
		allow("com/etheller/warsmash/parsers/w3x/objectdata/Warcraft3MapRuntimeObjectData$Loading",
				"Runtime.availableProcessors", "how many threads read tables that do not touch each other");
		allow("com/etheller/warsmash/units/FieldMap", "System.identityHashCode", "finds equal rows to keep once");
		allow("com/etheller/warsmash/units/ObjectTableFiles", "File.listFiles System.currentTimeMillis",
				"the age of kept files that are deleted");
		allow("com/etheller/warsmash/units/ObjectTableFiles$Writing", "IdentityHashMap.<init>",
				"numbers of a kept file, given in the order met");

		final String script = "com/etheller/interpreter/ast/";
		allow(script + "execution/ThreadStopLog$Place", "System.identityHashCode", "counts for the log");
		allow(script + "execution/instruction/InstructionPool", "IdentityHashMap.<init>", "only asked by key");
		allow(script + "scope/GlobalScope", "System.nanoTime", "slow callbacks, for the log");
		allow(script + "scope/LongTexts", "IdentityHashMap.<init>", "only asked by key");
		allow(script + "util/CompiledScripts", "IdentityHashMap.<init>", "only asked by key");
		allow(script + "util/JassLog", "File.listFiles System.currentTimeMillis", "the script log's files");
		allow(script + "util/JassParseCache", "SoftReference.<init> SoftReference.get", "a parsed script, parsed again alike");
		allow("com/etheller/interpreter/ast/util/ScriptParts", "Runtime.availableProcessors",
				"how many threads read a large script; the parts are put together in their order");
		allow(script + "util/JassProfiler", "IdentityHashMap.<init> System.nanoTime", "a report, off in the game");
		allow(script + "util/JassProfiler$Entry", "System.nanoTime", "a report, off in the game");

		allow(script + "execution/FailurePlace", "Pattern.compile", "a message of the log");
		allow(simulation + "unit/NonStackingStatBuffs", "Pattern.compile", "a pattern without classes of letters");
		for (final String name : new String[] { "BlizzardSupplement", "CommonConstants",
				"MapScriptNatives" }) {
			allow(jass + name, "Pattern.compile", "names in a script, which the language has in ASCII only");
		}
		allow(jass + "InterfaceNatives", "Pattern.compile", "\\p{L} is every alphabet in both; for a shown text only");
		allow(jass + "ReforgedMiscNatives", "Pattern.compile", "a pattern without classes of letters");
		allow(jass + "ScriptPattern", "Pattern.compile", "a pattern of a map, its classes of letters written out");
	}

	@Test
	void nothingOfTheGameAsksForWhatDiffersBetweenDevices() throws Exception {
		final Map<String, Set<String>> found = new TreeMap<>();
		int classes = 0;
		for (final Class<?> part : new Class<?>[] { CSimulation.class, GlobalScope.class, LuaState.class }) {
			classes += read(part.getProtectionDomain().getCodeSource().getLocation().toURI(), found);
		}
		assertTrue(classes > 3000, "classes " + classes);
		final List<String> said = new ArrayList<>();
		for (final Map.Entry<String, Set<String>> entry : found.entrySet()) {
			said.add(entry.getKey() + " " + String.join(" ", entry.getValue()));
		}
		assertEquals(String.join("\n", ALLOWED.keySet()), String.join("\n", said));
	}

	private static int read(final URI place, final Map<String, Set<String>> found) throws IOException {
		final Path path = Paths.get(place);
		if (Files.isDirectory(path)) {
			return readUnder(path, found);
		}
		try (FileSystem jar = FileSystems.newFileSystem(path, (ClassLoader) null)) {
			return readUnder(jar.getPath("/"), found);
		}
	}

	private static int readUnder(final Path root, final Map<String, Set<String>> found) throws IOException {
		final List<Path> files;
		try (Stream<Path> walked = Files.walk(root)) {
			files = walked.filter(file -> file.toString().endsWith(".class")).sorted().collect(Collectors.toList());
		}
		int read = 0;
		for (final Path file : files) {
			final String relative = root.relativize(file).toString().replace('\\', '/');
			final String name = relative.substring(0, relative.length() - ".class".length());
			if (!Stream.of(PACKAGES).anyMatch(name::startsWith)) {
				continue;
			}
			read++;
			try (InputStream in = Files.newInputStream(file)) {
				for (final String call : calls(new DataInputStream(new java.io.BufferedInputStream(in)))) {
					if (FORBIDDEN.matcher(call).matches()) {
						found.computeIfAbsent(name, key -> new TreeSet<>())
								.add(call.substring(call.substring(0, call.indexOf('.')).lastIndexOf('/') + 1, call.indexOf('(')));
					}
				}
			}
		}
		return read;
	}

	/** The methods of other classes that the constants of a class name, as "java/lang/Math.sin(D)D". */
	private static List<String> calls(final DataInputStream in) throws IOException {
		in.skipBytes(8);
		final int count = in.readUnsignedShort();
		final String[] texts = new String[count];
		final int[] first = new int[count];
		final int[] second = new int[count];
		final List<Integer> methods = new ArrayList<>();
		for (int i = 1; i < count; i++) {
			final int tag = in.readUnsignedByte();
			switch (tag) {
			case 1:
				texts[i] = in.readUTF();
				break;
			case 3:
			case 4:
				in.skipBytes(4);
				break;
			case 5:
			case 6:
				in.skipBytes(8);
				i++;
				break;
			case 7:
			case 8:
			case 16:
			case 19:
			case 20:
				first[i] = in.readUnsignedShort();
				break;
			case 15:
				in.skipBytes(3);
				break;
			default:
				first[i] = in.readUnsignedShort();
				second[i] = in.readUnsignedShort();
				if ((tag == 10) || (tag == 11)) {
					methods.add(i);
				}
				break;
			}
		}
		final List<String> calls = new ArrayList<>();
		for (final int method : methods) {
			final int nameAndType = second[method];
			calls.add(texts[first[first[method]]] + "." + texts[first[nameAndType]] + texts[second[nameAndType]]);
		}
		Collections.sort(calls);
		return calls;
	}
}
