package com.etheller.warsmash.viewer5.handlers.w3x.save;

import com.etheller.interpreter.ast.util.JassStrings;
import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.google.gson.internal.LinkedTreeMap;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.io.UncheckedIOException;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.zip.Deflater;
import java.util.zip.GZIPOutputStream;

/**
 * Writes and reads a whole graph of game objects by their fields, so that the hundreds of ability, buff and behavior
 * classes need no code of their own. Fields are stored by declaring class, name and type. A save from an engine whose
 * classes differ still loads: fields it has that the class lost are skipped, fields the class gained get defaults
 * (see {@link SavedDefault}). It is refused when a class is gone, when a field's type no longer takes the saved value,
 * or when an anonymous class differs at all.
 *
 * Objects get numbers in the order they are first met. The table of what each number is comes after the bodies in the
 * stream because bodies are what discover objects; reading takes the table first, allocates everything, then fills.
 * Hash collections are filled last, since a key's hash can depend on fields of objects read later.
 */
public final class SavedObjectGraph {
	private static final byte KIND_OBJECT = 0;
	private static final byte KIND_ARRAY = 1;
	private static final byte KIND_STRING = 2;
	private static final byte KIND_BOX = 3;
	private static final byte KIND_ENUM = 4;
	private static final byte KIND_CLASS = 5;
	private static final byte KIND_EXTERNAL = 6;
	private static final byte KIND_LIST = 7;
	private static final byte KIND_HASH_COLLECTION = 8;
	private static final byte KIND_MAP = 9;
	private static final byte KIND_ENUM_MAP = 10;
	private static final byte KIND_ENUM_SET = 11;
	private static final byte KIND_SERIALIZED = 12;
	private static final byte KIND_BYTE_BUFFER = 13;
	/** An array whose values are here already, see {@link SavedRuns}. */
	private static final byte KIND_ARRAY_OF_RUNS = 14;

	private static final int DROPPED = -1;
	/** Counts a damaged or forged file may not exceed, so that it fails as damaged instead of exhausting memory. */
	private static final int MAX_OBJECTS = 1 << 26;
	private static final int MAX_ARRAY = 1 << 26;
	private static final int MAX_CLASSES = 1 << 20;
	private static final int MAX_FIELDS = 1 << 16;
	private static final int READ_CHUNK = 1 << 20;

	private static final Map<Class<?>, List<Field>> FIELDS = new ConcurrentHashMap<>();
	// What writing a class's fields needs, resolved once: the field array and a width code per field.
	private static final Map<Class<?>, FieldPlan> FIELD_PLANS = new ConcurrentHashMap<>();
	// The class tests below compare class names, which costs more than the rest of storing an object on Android.
	private static final Map<Class<?>, Boolean> UNSTORABLE_CLASSES = new ConcurrentHashMap<>();
	private static final Map<Class<?>, Boolean> LIST_TYPES = new ConcurrentHashMap<>();
	private static final Map<Class<?>, Boolean> HASH_COLLECTIONS = new ConcurrentHashMap<>();
	private static final Map<Class<?>, Boolean> MAP_TYPES = new ConcurrentHashMap<>();
	// The next save meets about as many objects as the last one; growing the identity table is a large part otherwise.
	private static int lastObjectCount = 1 << 16;

	private SavedObjectGraph() {
	}

	public interface Rules {
		/** A name for an object the loading game already has (the same one, found again by this name), or null. */
		String externalName(Object object);

		/** Whether an external object's fields are stored too and put back into the existing object when loading. */
		boolean isInPlace(Object object);

		/** Whether references to this object are left out, to be set again after loading. */
		boolean isDropped(Object object);

		/** What to store instead, for objects that cannot be stored themselves but stand for something. */
		Object replace(Object object);

		/** False for a class of which {@link #replace} gives every object back as it is. */
		default boolean mayReplace(final Class<?> type) {
			return true;
		}

		/** False for a class of which {@link #isDropped} is true for no object. */
		default boolean mayDrop(final Class<?> type) {
			return true;
		}

		/** False for a class no object of which has an {@link #externalName}, as long as {@link #nameChanges} stays. */
		default boolean mayName(final Class<?> type) {
			return true;
		}

		default int nameChanges() {
			return 0;
		}

		Object resolveExternal(String name);

		void reportDropped(Class<?> holder, String field, Object object);

		/**
		 * An in-place object's save lacked these fields: they still hold what the new game gave them, which may not
		 * fit the state the save puts back.
		 */
		default void inPlaceFieldsMissing(final Object object, final Set<String> fieldNames) {
		}
	}

	static List<Field> fieldsOf(final Class<?> type) {
		List<Field> fields = FIELDS.get(type);
		if (fields == null) {
			fields = new ArrayList<>();
			for (Class<?> current = type; (current != null) && !current.getName().startsWith("java."); current = current
					.getSuperclass()) {
				for (final Field field : current.getDeclaredFields()) {
					final int modifiers = field.getModifiers();
					if (!Modifier.isStatic(modifiers) && (field.getAnnotation(SavedTransient.class) == null)) {
						field.setAccessible(true);
						fields.add(field);
					}
				}
			}
			FIELDS.put(type, fields);
		}
		return fields;
	}

	private static final class FieldPlan {
		final Field[] fields;
		final byte[] kinds;
		/** The bytes the values take, a reference four. */
		final int size;
		/** The fields that hold a reference, and where theirs is among the bytes. */
		final int[] references;
		final int[] offsets;
		/** The class as the table of a save lists it, which never changes; null until the first save. */
		volatile byte[] description;

		FieldPlan(final List<Field> list) {
			this.fields = list.toArray(new Field[0]);
			this.kinds = new byte[this.fields.length];
			for (int i = 0; i < this.fields.length; i++) {
				final Class<?> type = this.fields[i].getType();
				byte kind = 0;
				if (type == int.class) {
					kind = 'I';
				}
				else if (type == float.class) {
					kind = 'F';
				}
				else if (type == boolean.class) {
					kind = 'Z';
				}
				else if (type == long.class) {
					kind = 'J';
				}
				else if (type == double.class) {
					kind = 'D';
				}
				else if (type == short.class) {
					kind = 'S';
				}
				else if (type == byte.class) {
					kind = 'B';
				}
				else if (type == char.class) {
					kind = 'C';
				}
				this.kinds[i] = kind;
			}
			final int[] references = new int[this.fields.length];
			final int[] offsets = new int[this.fields.length];
			int count = 0;
			int at = 0;
			for (int i = 0; i < this.fields.length; i++) {
				if (this.kinds[i] == 0) {
					references[count] = i;
					offsets[count++] = at;
				}
				at += widthOf(this.kinds[i]);
			}
			this.size = at;
			this.references = Arrays.copyOf(references, count);
			this.offsets = Arrays.copyOf(offsets, count);
		}

		private static int widthOf(final byte kind) {
			switch (kind) {
			case 'J':
			case 'D':
				return 8;
			case 'S':
			case 'C':
				return 2;
			case 'Z':
			case 'B':
				return 1;
			default:
				return 4;
			}
		}
	}

	/** What the writer asks about the class of every object and reference it meets, asked once for each save. */
	private static final class WrittenClass {
		static final int OBJECT = 0;
		static final int LIST = 1;
		static final int HASH_COLLECTION = 2;
		static final int MAP = 3;

		final boolean mayReplace;
		final boolean mayDrop;
		final int kind;
		/** The number of the class in the save, -1 before it has one. */
		int id = -1;
		/** Null until the fields of an object of the class are written. */
		FieldPlan plan;
		/** What a reference of the plan was last, which it mostly is again; no other class is looked up then. */
		WrittenClass[] referred;
		/** The table's whole entry of a collection of the class. */
		byte[] entry;
		/** Whether an object of the class was written by its name. */
		boolean external;
		final Class<?> type;
		/** How the body of an object of the class is read. */
		final byte body;
		private boolean mayName;
		private int nameChanges = -1;
		private Boolean unstorable;
		private final boolean pending;
		/** Whether the table says nothing of an object but its class. */
		private boolean onlyClass;

		/** Whether an object of the class may have a name, which can change as more classes are met. */
		boolean mayName(final Rules rules) {
			if (this.nameChanges != rules.nameChanges()) {
				this.mayName = rules.mayName(this.type);
				this.nameChanges = rules.nameChanges();
			}
			return this.mayName;
		}

		WrittenClass(final Class<?> type, final Rules rules) {
			this.type = type;
			this.mayReplace = rules.mayReplace(type);
			this.mayDrop = rules.mayDrop(type);
			this.kind = isListType(type) ? LIST : isHashCollection(type) ? HASH_COLLECTION : isMapType(type) ? MAP : OBJECT;
			this.pending = SavedPending.class.isAssignableFrom(type);
			if (type.isArray()) {
				this.body = type.getComponentType().isPrimitive() ? Batch.VALUES : Batch.REFERENCES;
			}
			else if ((this.kind == MAP) || EnumMap.class.isAssignableFrom(type)) {
				this.body = Batch.MAP;
			}
			else if ((this.kind != OBJECT) || EnumSet.class.isAssignableFrom(type)) {
				this.body = Batch.COLLECTION;
			}
			else {
				this.body = Collection.class.isAssignableFrom(type) ? Batch.FIELDS_AND_COLLECTION
						: Map.class.isAssignableFrom(type) ? Batch.FIELDS_AND_MAP : Batch.FIELDS;
			}
		}
	}

	static boolean isUnstorable(final Object object) {
		final Class<?> type = object.getClass();
		Boolean unstorable = UNSTORABLE_CLASSES.get(type);
		if (unstorable == null) {
			unstorable = Writer.isUnstorableClass(type, object);
			UNSTORABLE_CLASSES.put(type, unstorable);
		}
		return unstorable;
	}

	/** The class, neither an array nor an enum, as the table of a save lists it. */
	static byte[] describe(final Class<?> type) throws IOException {
		final FieldPlan plan = planOf(type);
		if (plan.description == null) {
			plan.description = Writer.describe(type, fieldsOf(type));
		}
		return plan.description;
	}

	/** Whether the table of a save can list the class with its fields. */
	static boolean isDescribed(final Class<?> type) {
		return !isPlain(type) && !Enum.class.isAssignableFrom(type) && !isAnonymous(type)
				&& !Boolean.TRUE.equals(UNSTORABLE_CLASSES.get(type)) && !SavedGameRules.isNameable(type);
	}

	/** Whether the class has no fields of its own that a save would write. */
	static boolean isPlain(final Class<?> type) {
		return type.isArray() || type.isEnum() || type.getName().startsWith("java.");
	}

	/** The enum of the set, or null when it has no constants. */
	static Class<?> typeOf(final EnumSet<?> set) {
		final EnumSet<?> some = set.isEmpty() ? EnumSet.complementOf(set) : set;
		return some.isEmpty() ? null : ((Enum<?>) some.iterator().next()).getDeclaringClass();
	}

	/** Whether writing an empty object of the class makes the next save of one quicker, and is possible. */
	static boolean isBlankUseful(final Class<?> type) {
		if (!isDescribed(type) || SavedPending.class.isAssignableFrom(type)
				|| Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type)
				|| SavedGameRules.isDroppedClass(type) || SavedGameRules.isReplaceable(type)) {
			return false;
		}
		final FieldPlan plan = FIELD_PLANS.get(type);
		return (plan == null) || (plan.description == null);
	}

	/** An object without its constructor run, all its fields zero. */
	static Object blank(final Class<?> type) throws ReflectiveOperationException {
		return ObjectAllocator.allocate(type);
	}

	/** Writes a save of the objects to nowhere. */
	static void rehearse(final Object root, final Rules rules) throws IOException {
		final Writer writer = new Writer(rules, new BytesData(new Bytes(1 << 16)), true);
		writer.writeRoot(root);
		writer.finishTableBytes();
	}

	private static FieldPlan planOf(final Class<?> type) {
		FieldPlan plan = FIELD_PLANS.get(type);
		if (plan == null) {
			plan = new FieldPlan(fieldsOf(type));
			FIELD_PLANS.put(type, plan);
		}
		return plan;
	}

	/** The type is part of the key: a field that changed type would otherwise be read with the wrong width. */
	private static String fieldKey(final Field field) {
		return field.getDeclaringClass().getName() + "#" + field.getName() + "#" + field.getType().getName();
	}

	public static final class Writer {
		private final Rules rules;
		private final DataOutput bodies;
		private final Bytes tableBytes = new Bytes(1 << 16);
		private final BytesData table = new BytesData(this.tableBytes);
		private final boolean rehearsal;
		private IdentityIds ids;
		private final Set<Object> external = Collections.newSetFromMap(new IdentityHashMap<>());
		private final Waiting queue = new Waiting();
		private final Map<Class<?>, byte[]> emptyEnumSets = new HashMap<>();
		private final Map<Class<?>, WrittenClass> classes = new HashMap<>();
		private final List<Class<?>> numberedClasses = new ArrayList<>();
		private int nextId = 1;
		private Class<?> currentHolder;
		private Field currentField;

		public Writer(final Rules rules, final DataOutput bodies) {
			this(rules, bodies, false);
		}

		private Writer(final Rules rules, final DataOutput bodies, final boolean rehearsal) {
			this.rules = rules;
			this.bodies = bodies;
			this.rehearsal = rehearsal;
			this.ids = new IdentityIds(rehearsal ? 0 : lastObjectCount);
		}

		public void writeRoot(final Object root) throws IOException {
			this.bodies.writeInt(ref(root));
			// Threads for a small game would cost more than they save.
			final Readers readers = this.rehearsal || (lastObjectCount < LEAST_OBJECTS_FOR_READERS) ? null
					: Readers.start();
			try {
				writeBodies(readers);
			}
			finally {
				if (readers != null) {
					readers.stop();
				}
			}
			if (!this.rehearsal) {
				lastObjectCount = this.nextId;
			}
			// Megabytes in a large game, which what is left of the save needs.
			this.ids = null;
		}

		/** Goes after the bodies; a reader needs it first, so the caller stores it where it can be found. */
		public byte[] finishTable() throws IOException {
			return finishTableBytes().toByteArray();
		}

		/**
		 * Like {@link #finishTable()}, without the copies of a table that runs to megabytes; the writer's own table
		 * moves into the result, so this is to be called once.
		 */
		public Bytes finishTableBytes() throws IOException {
			final Bytes result = new Bytes(1 << 16);
			final DataOutputStream out = new DataOutputStream(result);
			out.writeInt(this.nextId);
			out.writeInt(this.numberedClasses.size());
			for (final Class<?> type : this.numberedClasses) {
				if (isAnonymous(type)) {
					// Its name is its place in the source file, which the next edit there can give another class.
					Log.warn("Saved game holds the anonymous class " + type.getName());
				}
				if (type.isArray() || type.isEnum()) {
					out.write(describe(type, Collections.emptyList()));
				}
				else {
					out.write(SavedObjectGraph.describe(type));
				}
			}
			out.flush();
			result.take(this.tableBytes);
			return result;
		}

		/** A class as the table lists it: its name and its fields. */
		private static byte[] describe(final Class<?> type, final List<Field> fields) throws IOException {
			final String loadsAs = loadedClassName(type.getName());
			if (!loadsAs.equals(type.getName())) {
				// A name that older saves gave another class would come back as that class.
				throw new IOException("Saved game holds " + type.getName() + ", which would load as " + loadsAs);
			}
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final DataOutputStream out = new DataOutputStream(bytes);
			out.writeUTF(type.getName());
			out.writeInt(fields.size());
			for (final Field field : fields) {
				out.writeUTF(fieldKey(field));
			}
			return bytes.toByteArray();
		}

		public int objectCount() {
			return this.nextId - 1;
		}

		private int classId(final Class<?> type) {
			return classId(type, classOf(type));
		}

		private int classId(final Class<?> type, final WrittenClass written) {
			if (written.id < 0) {
				written.id = this.numberedClasses.size();
				this.numberedClasses.add(type);
			}
			return written.id;
		}

		private WrittenClass classOf(final Class<?> type) {
			WrittenClass written = this.classes.get(type);
			if (written == null) {
				written = new WrittenClass(type, this.rules);
				this.classes.put(type, written);
			}
			return written;
		}

		private int ref(final Object given) throws IOException {
			if (given == null) {
				return 0;
			}
			final int hash = IdentityIds.hash(given);
			final int known = this.ids.get(given, hash);
			return known != 0 ? known : refNew(given, hash, classOf(given.getClass()));
		}

		/** For an object without a number of its own; what is written in its place may have one. */
		private int refNew(final Object given, final int givenHash, final WrittenClass givenClass)
				throws IOException {
			WrittenClass written = givenClass;
			Object object = given;
			int hash = givenHash;
			if (written.mayReplace) {
				object = this.rules.replace(given);
				if (object == null) {
					return 0;
				}
				if (object != given) {
					written = classOf(object.getClass());
					hash = IdentityIds.hash(object);
					final int replaced = this.ids.get(object, hash);
					if (replaced != 0) {
						return replaced;
					}
				}
			}
			final String externalName = written.mayName(this.rules) ? this.rules.externalName(object) : null;
			if (written.unstorable == null) {
				written.unstorable = isUnstorable(object);
			}
			if ((externalName == null) && (written.unstorable || (written.mayDrop && this.rules.isDropped(object)))) {
				this.rules.reportDropped(this.currentHolder,
						this.currentField == null ? null : this.currentField.getName(), object);
				return DROPPED;
			}
			final int id = this.nextId++;
			this.ids.put(object, hash, id);
			writeTableEntry(object, externalName, written);
			return id;
		}

		/**
		 * Platform objects and lambdas cannot come back from their fields. Whatever is left to hit this is reported by
		 * the rules; the game itself must not hold such state in what a save reaches.
		 */
		private static boolean isUnstorable(final Object object) {
			return SavedObjectGraph.isUnstorable(object);
		}

		private static boolean isUnstorableClass(final Class<?> type, final Object object) {
			if (type.isArray() || (object instanceof String) || (object instanceof Number) || (object instanceof Boolean)
					|| (object instanceof Character) || (object instanceof Enum) || (object instanceof Class)) {
				return false;
			}
			final String name = type.getName();
			if (name.contains("$$Lambda") || name.contains("ExternalSyntheticLambda")) {
				return true;
			}
			return name.startsWith("java.") && !isListType(type) && !isHashCollection(type) && !isMapType(type)
					&& !(object instanceof EnumMap) && !(object instanceof EnumSet) && !(object instanceof ByteBuffer)
					&& !(object instanceof Serializable);
		}

		private void writeTableEntry(final Object object, final String externalName, final WrittenClass written)
				throws IOException {
			final Class<?> type = written.type;
			if (externalName != null) {
				written.external = true;
				this.external.add(object);
				this.table.writeByte(KIND_EXTERNAL);
				this.table.writeUTF(externalName);
				if (this.rules.isInPlace(object)) {
					classId(type, written);
				}
				this.queue.addLast(object, written);
			}
			else if (written.onlyClass) {
				this.table.writeByte(KIND_OBJECT);
				this.table.writeInt(classId(type, written));
				this.queue.addLast(object, written);
			}
			else if (written.kind != WrittenClass.OBJECT) {
				if (written.entry == null) {
					written.entry = collectionEntry(type, written.kind);
				}
				this.table.write(written.entry);
				this.queue.addLast(object, written);
			}
			else if (object instanceof String) {
				writeLongUtf(this.table, (String) object, KIND_STRING);
			}
			else if (object instanceof Number) {
				this.table.writeByte(KIND_BOX);
				if (object instanceof Integer) {
					this.table.writeByte('I');
					this.table.writeInt((Integer) object);
				}
				else if (object instanceof Float) {
					this.table.writeByte('F');
					this.table.writeFloat((Float) object);
				}
				else if (object instanceof Double) {
					this.table.writeByte('D');
					this.table.writeDouble((Double) object);
				}
				else if (object instanceof Long) {
					this.table.writeByte('J');
					this.table.writeLong((Long) object);
				}
				else if (object instanceof Short) {
					this.table.writeByte('S');
					this.table.writeShort((Short) object);
				}
				else if (object instanceof Byte) {
					this.table.writeByte('B');
					this.table.writeByte((Byte) object);
				}
				else {
					throw new IOException("Unsupported number " + type);
				}
			}
			else if (object instanceof Boolean) {
				this.table.writeByte(KIND_BOX);
				this.table.writeByte('Z');
				this.table.writeBoolean((Boolean) object);
			}
			else if (object instanceof Character) {
				this.table.writeByte(KIND_BOX);
				this.table.writeByte('C');
				this.table.writeChar((Character) object);
			}
			else if (object instanceof Enum) {
				this.table.writeByte(KIND_ENUM);
				this.table.writeInt(classId(((Enum<?>) object).getDeclaringClass()));
				this.table.writeUTF(((Enum<?>) object).name());
			}
			else if (object instanceof Class) {
				this.table.writeByte(KIND_CLASS);
				this.table.writeUTF(((Class<?>) object).getName());
			}
			else if (type.isArray()) {
				final byte[] runs = Array.getLength(object) < Batch.LARGE ? null : SavedRuns.of(object);
				if (runs != null) {
					this.table.writeByte(KIND_ARRAY_OF_RUNS);
					this.table.writeInt(classId(type, written));
					this.table.writeInt(Array.getLength(object));
					this.table.writeInt(runs.length);
					this.table.write(runs);
					return;
				}
				this.table.writeByte(KIND_ARRAY);
				this.table.writeInt(classId(type, written));
				this.table.writeInt(Array.getLength(object));
				this.queue.addLast(object, written);
			}
			else if (object instanceof EnumMap) {
				writeEmptyAwareEnumEntry(object, KIND_ENUM_MAP, ((EnumMap<?, ?>) object).isEmpty()
						? null
						: ((EnumMap<?, ?>) object).keySet().iterator().next().getDeclaringClass());
				this.queue.addLast(object, written);
			}
			else if (object instanceof EnumSet) {
				writeEmptyAwareEnumEntry(object, KIND_ENUM_SET, ((EnumSet<?>) object).isEmpty()
						? null
						: ((Enum<?>) ((EnumSet<?>) object).iterator().next()).getDeclaringClass());
				this.queue.addLast(object, written);
			}
			else if (object instanceof ByteBuffer) {
				final ByteBuffer buffer = ((ByteBuffer) object).duplicate();
				this.table.writeByte(KIND_BYTE_BUFFER);
				this.table.writeBoolean(buffer.isDirect());
				this.table.writeBoolean(buffer.order() == ByteOrder.LITTLE_ENDIAN);
				this.table.writeInt(buffer.capacity());
				this.table.writeInt(buffer.position());
				this.table.writeInt(buffer.limit());
				buffer.clear();
				final byte[] bytes = new byte[buffer.remaining()];
				buffer.get(bytes);
				this.table.write(bytes);
			}
			else if (type.getName().startsWith("java.") && (object instanceof Serializable)) {
				this.table.writeByte(KIND_SERIALIZED);
				final byte[] bytes = javaSerialize(object);
				this.table.writeInt(bytes.length);
				this.table.write(bytes);
			}
			else {
				written.onlyClass = true;
				this.table.writeByte(KIND_OBJECT);
				this.table.writeInt(classId(type, written));
				this.queue.addLast(object, written);
			}
		}

		private static byte[] collectionEntry(final Class<?> type, final int kind) throws IOException {
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final DataOutputStream entry = new DataOutputStream(bytes);
			if (kind == WrittenClass.LIST) {
				entry.writeByte(KIND_LIST);
				entry.writeUTF(listName(type));
			}
			else if (kind == WrittenClass.HASH_COLLECTION) {
				entry.writeByte(KIND_HASH_COLLECTION);
				entry.writeUTF(type.getName().startsWith("java.util.Collections$") ? HashSet.class.getName()
						: type.getName());
			}
			else {
				entry.writeByte(KIND_MAP);
				entry.writeUTF(mapName(type));
			}
			return bytes.toByteArray();
		}

		/** An empty EnumMap or EnumSet does not tell its key type, but it can go through Java's own form as it is. */
		private void writeEmptyAwareEnumEntry(final Object object, final byte kind, final Class<?> keyType)
				throws IOException {
			this.table.writeByte(kind);
			if (keyType != null) {
				this.table.writeBoolean(true);
				this.table.writeUTF(keyType.getName());
			}
			else {
				this.table.writeBoolean(false);
				final byte[] bytes = object instanceof EnumSet ? emptyEnumSet((EnumSet<?>) object)
						: javaSerialize(object);
				this.table.writeInt(bytes.length);
				this.table.write(bytes);
			}
		}

		/** Java's form of an empty set; a large game has thousands of them, of a few enums. */
		private byte[] emptyEnumSet(final EnumSet<?> set) throws IOException {
			final Class<?> keyType = typeOf(set);
			if (keyType == null) {
				return javaSerialize(set);
			}
			byte[] bytes = this.emptyEnumSets.get(keyType);
			if (bytes == null) {
				bytes = javaSerialize(set);
				this.emptyEnumSets.put(keyType, bytes);
			}
			return bytes;
		}

		/**
		 * The bodies in the order of their numbers. Reading an object's fields takes most of the time and gives the
		 * same whoever does it, as the game stands still; the numbers are given out here, one after another.
		 */
		private void writeBodies(final Readers readers) throws IOException {
			final ArrayDeque<Batch> ahead = new ArrayDeque<>();
			final ArrayDeque<Batch> free = new ArrayDeque<>();
			final int most = readers == null ? 1 : BATCHES_AHEAD;
			while (true) {
				while ((ahead.size() < most) && !this.queue.isEmpty()
						&& (ahead.isEmpty()
								|| ((this.queue.count >= Batch.OBJECTS) && !this.queue.firstClass().pending))) {
					Batch batch = free.poll();
					if (batch == null) {
						batch = new Batch();
					}
					fill(batch);
					ahead.addLast(batch);
					if (readers != null) {
						readers.read(batch);
					}
				}
				final Batch next = ahead.pollFirst();
				if (next == null) {
					return;
				}
				finish(next, ahead);
				writeBatch(next);
				next.clear();
				free.addLast(next);
			}
		}

		/** Reads the batch, or while another thread does so reads what comes after it. */
		private void finish(final Batch next, final ArrayDeque<Batch> ahead) throws IOException {
			next.readOnce();
			if (!next.read) {
				for (final Batch later : ahead) {
					later.readOnce();
					if (next.read) {
						break;
					}
				}
			}
			while (!next.read) {
				Thread.yield();
			}
			if (next.failure != null) {
				throw new IOException("Reading the game for its save failed", next.failure);
			}
		}

		private void fill(final Batch batch) {
			while ((batch.count < Batch.OBJECTS) && !this.queue.isEmpty()) {
				final WrittenClass written = this.queue.firstClass();
				if (written.pending && (batch.count > 0)) {
					// It changes when it is told, and may do so only while nothing is being read.
					break;
				}
				final Object object = this.queue.removeFirst();
				byte body = written.body;
				if (written.external && this.external.contains(object)) {
					body = this.rules.isInPlace(object) ? Batch.IN_PLACE : Batch.NAME_ONLY;
				}
				if (written.pending && (body != Batch.NAME_ONLY)) {
					((SavedPending) object).beforeSave();
				}
				if ((written.plan == null) && ((body == Batch.IN_PLACE) || (body >= Batch.FIELDS))) {
					written.plan = planOf(written.type);
					written.referred = new WrittenClass[written.plan.references.length];
				}
				batch.add(object, written, body);
			}
			batch.ready();
		}

		private void writeBatch(final Batch batch) throws IOException {
			int reference = 0;
			int from = 0;
			for (int i = 0; i < batch.count; i++) {
				final WrittenClass written = batch.classes[i];
				final int start = batch.starts[i];
				final int end = batch.starts[i + 1];
				this.currentHolder = written.type;
				this.currentField = null;
				final byte body = batch.bodies[i];
				if ((body == Batch.IN_PLACE) || (body >= Batch.FIELDS)) {
					final FieldPlan plan = written.plan;
					final WrittenClass[] referred = written.referred;
					final int first = body == Batch.IN_PLACE ? start + 1 : start;
					for (int k = 0; k < referred.length; k++) {
						final Object value = batch.references[reference];
						if (value != null) {
							// Asked first: it spares looking at the object, which another processor has read.
							int id = this.ids.get(value, batch.hashes[reference]);
							if (id == 0) {
								this.currentField = plan.fields[plan.references[k]];
								WrittenClass valueClass = referred[k];
								if ((valueClass == null) || (valueClass.type != value.getClass())) {
									valueClass = classOf(value.getClass());
									referred[k] = valueClass;
								}
								id = refNew(value, batch.hashes[reference], valueClass);
							}
							Bytes.set4(batch.bytes, first + plan.offsets[k], id);
						}
						reference++;
					}
				}
				else if (body == Batch.REFERENCES) {
					for (int at = start; at < end; at += 4) {
						final int id = elementRef(batch, reference++);
						Bytes.set4(batch.bytes, at, id == DROPPED ? 0 : id);
					}
				}
				else if (body == Batch.LARGE_VALUES) {
					this.bodies.write(batch.bytes, from, start - from);
					from = start;
					writeLargeArray(batch.objects[i]);
				}
				final int elements = batch.elements[i];
				if (elements >= 0) {
					// the count and the elements are the last of the body
					final int at = end - (elements << 2) - 4;
					final int step = (body == Batch.MAP) || (body == Batch.FIELDS_AND_MAP) ? 2 : 1;
					final int kept = numberElements(batch, reference, elements, step, at + 4);
					Bytes.set4(batch.bytes, at, kept / step);
					reference += elements;
					if (kept < elements) {
						this.bodies.write(batch.bytes, from, (at + 4 + (kept << 2)) - from);
						from = end;
					}
				}
			}
			if (batch.starts[batch.count] > from) {
				this.bodies.write(batch.bytes, from, batch.starts[batch.count] - from);
			}
		}

		/** @return how many are left without those dropped, of a map also the key or value that belongs to one */
		private int numberElements(final Batch batch, final int first, final int elements, final int step,
				final int start) throws IOException {
			int at = start;
			for (int i = 0; i < elements; i += step) {
				final int id = elementRef(batch, first + i);
				final int value = step == 2 ? elementRef(batch, first + i + 1) : 0;
				if ((id != DROPPED) && (value != DROPPED)) {
					Bytes.set4(batch.bytes, at, id);
					at += 4;
					if (step == 2) {
						Bytes.set4(batch.bytes, at, value);
						at += 4;
					}
				}
			}
			return (at - start) >> 2;
		}

		private WrittenClass elementClass;

		private int elementRef(final Batch batch, final int reference) throws IOException {
			final Object element = batch.references[reference];
			if (element == null) {
				return 0;
			}
			final int known = this.ids.get(element, batch.hashes[reference]);
			if (known != 0) {
				return known;
			}
			if ((this.elementClass == null) || (this.elementClass.type != element.getClass())) {
				this.elementClass = classOf(element.getClass());
			}
			return refNew(element, batch.hashes[reference], this.elementClass);
		}

		private void writeLargeArray(final Object array) throws IOException {
			final int[] ints = array instanceof int[] ? (int[]) array : null;
			final float[] floats = ints == null ? (float[]) array : null;
			if (this.bodies instanceof BytesData) {
				if (ints != null) {
					((BytesData) this.bodies).writeInts(ints);
				}
				else {
					((BytesData) this.bodies).writeFloats(floats);
				}
				return;
			}
			final int length = ints != null ? ints.length : floats.length;
			for (int i = 0; i < length; i++) {
				this.bodies.writeInt(ints != null ? ints[i] : Float.floatToIntBits(floats[i]));
			}
		}
	}

	/** Below as many objects a save reads them all on the thread that writes it. */
	private static final int LEAST_OBJECTS_FOR_READERS = 1 << 14;
	/** How many batches are read ahead at most; all of a large game's at once would be megabytes. */
	private static final int BATCHES_AHEAD = 32;

	/**
	 * Some objects whose bodies come one after another, and what was read of them: the bytes, with room for the numbers
	 * of the references in the fields, and the references. One thread reads a batch, whichever takes it first.
	 */
	private static final class Batch {
		static final int OBJECTS = 128;
		static final byte NAME_ONLY = 0;
		static final byte IN_PLACE = 1;
		static final byte VALUES = 2;
		static final byte LARGE_VALUES = 3;
		static final byte REFERENCES = 4;
		static final byte MAP = 5;
		static final byte COLLECTION = 6;
		/** From here on the body begins with the fields. */
		static final byte FIELDS = 7;
		static final byte FIELDS_AND_MAP = 8;
		static final byte FIELDS_AND_COLLECTION = 9;
		/** A larger array goes straight from the game into the save. */
		private static final int LARGE = 1 << 14;
		private static final int MOST_BYTES_KEPT = 1 << 18;

		final Object[] objects = new Object[OBJECTS];
		final WrittenClass[] classes = new WrittenClass[OBJECTS];
		final byte[] bodies = new byte[OBJECTS];
		int count;
		/** Where the bytes of each object start, and the end of the last one's. */
		final int[] starts = new int[OBJECTS + 1];
		/** How many of an object's references are elements of a collection, or keys and values of a map; -1 for none of these. */
		final int[] elements = new int[OBJECTS];
		byte[] bytes = new byte[1 << 13];
		private int size;
		Object[] references = new Object[1 << 10];
		int[] hashes = new int[1 << 10];
		private int referenceCount;

		private final AtomicBoolean taken = new AtomicBoolean();
		private volatile boolean read;
		private Throwable failure;

		void add(final Object object, final WrittenClass written, final byte body) {
			this.objects[this.count] = object;
			this.classes[this.count] = written;
			this.bodies[this.count] = (body == VALUES)
					&& ((written.type == int[].class) || (written.type == float[].class))
					&& (Array.getLength(object) >= LARGE) ? LARGE_VALUES : body;
			this.count++;
		}

		/** Everything is added; from now on another thread may read it. */
		void ready() {
			this.taken.set(false);
		}

		void clear() {
			Arrays.fill(this.objects, 0, this.count, null);
			Arrays.fill(this.references, 0, this.referenceCount, null);
			this.count = 0;
			this.size = 0;
			this.referenceCount = 0;
			this.read = false;
			if (this.bytes.length > MOST_BYTES_KEPT) {
				this.bytes = new byte[1 << 13];
			}
		}

		/** Reads the batch unless another thread does. */
		void readOnce() {
			if (!this.taken.compareAndSet(false, true)) {
				return;
			}
			try {
				readAll();
			}
			catch (final Throwable t) {
				this.failure = t;
			}
			this.read = true;
		}

		private void readAll() throws IllegalAccessException {
			for (int i = 0; i < this.count; i++) {
				final Object object = this.objects[i];
				this.starts[i] = this.size;
				this.elements[i] = -1;
				switch (this.bodies[i]) {
				case NAME_ONLY:
					room(1);
					this.bytes[this.size++] = 0;
					break;
				case IN_PLACE:
					room(1);
					this.bytes[this.size++] = 1;
					readFields(object, this.classes[i].plan);
					break;
				case VALUES:
					readValues(object);
					break;
				case LARGE_VALUES:
					break;
				case REFERENCES: {
					// Any array of references is an Object[]; reading it through reflection costs a call per element.
					final Object[] array = (Object[]) object;
					room(array.length << 2);
					this.size += array.length << 2;
					for (final Object element : array) {
						reference(element);
					}
					break;
				}
				case MAP:
					this.elements[i] = readMap((Map<?, ?>) object);
					break;
				case COLLECTION:
					this.elements[i] = readCollection((Collection<?>) object);
					break;
				default:
					readFields(object, this.classes[i].plan);
					if (this.bodies[i] == FIELDS_AND_MAP) {
						this.elements[i] = readMap((Map<?, ?>) object);
					}
					else if (this.bodies[i] == FIELDS_AND_COLLECTION) {
						this.elements[i] = readCollection((Collection<?>) object);
					}
					break;
				}
			}
			this.starts[this.count] = this.size;
		}

		private int readMap(final Map<?, ?> map) {
			final int before = this.referenceCount;
			for (final Map.Entry<?, ?> entry : map.entrySet()) {
				reference(entry.getKey());
				reference(entry.getValue());
			}
			if (map.getClass() == HashMap.class) {
				sortEnums(before, 2);
			}
			return roomForElements(this.referenceCount - before);
		}

		private int readCollection(final Collection<?> collection) {
			final int before = this.referenceCount;
			for (final Object element : collection) {
				reference(element);
			}
			if (collection.getClass() == HashSet.class) {
				sortEnums(before, 1);
			}
			return roomForElements(this.referenceCount - before);
		}

		/**
		 * Enum constants hash by identity: a hash table gives them in another order whenever the program runs, and the
		 * same game would be saved as other bytes.
		 */
		private void sortEnums(final int from, final int step) {
			final int to = this.referenceCount;
			for (int i = from; i < to; i += step) {
				final Object key = this.references[i];
				if (!(key instanceof Enum)) {
					// others in it, if any, are where their hashes put them
					return;
				}
			}
			for (int i = from + step; i < to; i += step) {
				for (int k = i; (k > from) && isAfter(this.references[k - step], this.references[k]); k -= step) {
					for (int n = k; n < (k + step); n++) {
						final Object object = this.references[n];
						final int hash = this.hashes[n];
						this.references[n] = this.references[n - step];
						this.hashes[n] = this.hashes[n - step];
						this.references[n - step] = object;
						this.hashes[n - step] = hash;
					}
				}
			}
		}

		private static boolean isAfter(final Object first, final Object second) {
			final Class<?> firstType = ((Enum<?>) first).getDeclaringClass();
			final Class<?> secondType = ((Enum<?>) second).getDeclaringClass();
			return firstType == secondType ? ((Enum<?>) first).ordinal() > ((Enum<?>) second).ordinal()
					: firstType.getName().compareTo(secondType.getName()) > 0;
		}

		private int roomForElements(final int count) {
			final int needed = (count + 1) << 2;
			room(needed);
			this.size += needed;
			return count;
		}

		private void reference(final Object value) {
			if (this.referenceCount == this.references.length) {
				this.references = Arrays.copyOf(this.references, this.referenceCount << 1);
				this.hashes = Arrays.copyOf(this.hashes, this.referenceCount << 1);
			}
			this.references[this.referenceCount] = value;
			this.hashes[this.referenceCount++] = value == null ? 0 : IdentityIds.hash(value);
		}

		private void room(final int needed) {
			if ((this.size + needed) > this.bytes.length) {
				this.bytes = Arrays.copyOf(this.bytes, Math.max(this.bytes.length << 1, this.size + needed));
			}
		}

		private void readFields(final Object object, final FieldPlan plan) throws IllegalAccessException {
			room(plan.size);
			final Field[] fields = plan.fields;
			final byte[] kinds = plan.kinds;
			final byte[] b = this.bytes;
			int c = this.size;
			for (int i = 0; i < fields.length; i++) {
				final Field field = fields[i];
				switch (kinds[i]) {
				case 'I':
					Bytes.set4(b, c, field.getInt(object));
					c += 4;
					break;
				case 'F':
					Bytes.set4(b, c, Float.floatToIntBits(field.getFloat(object)));
					c += 4;
					break;
				case 'Z':
					b[c++] = (byte) (field.getBoolean(object) ? 1 : 0);
					break;
				case 'J':
					Bytes.set8(b, c, field.getLong(object));
					c += 8;
					break;
				case 'D':
					Bytes.set8(b, c, Double.doubleToLongBits(field.getDouble(object)));
					c += 8;
					break;
				case 'S':
					Bytes.set2(b, c, field.getShort(object));
					c += 2;
					break;
				case 'B':
					b[c++] = field.getByte(object);
					break;
				case 'C':
					Bytes.set2(b, c, field.getChar(object));
					c += 2;
					break;
				default:
					// its number is put here when the batch is written
					Bytes.set4(b, c, 0);
					c += 4;
					reference(field.get(object));
					break;
				}
			}
			this.size = c;
		}

		private void readValues(final Object array) {
			final int length = Array.getLength(array);
			final int width = array instanceof long[] || array instanceof double[] ? 8
					: array instanceof int[] || array instanceof float[] ? 4
							: array instanceof short[] || array instanceof char[] ? 2 : 1;
			room(length * width);
			final byte[] b = this.bytes;
			int c = this.size;
			if (array instanceof int[]) {
				for (final int value : (int[]) array) {
					Bytes.set4(b, c, value);
					c += 4;
				}
			}
			else if (array instanceof float[]) {
				for (final float value : (float[]) array) {
					Bytes.set4(b, c, Float.floatToIntBits(value));
					c += 4;
				}
			}
			else if (array instanceof boolean[]) {
				for (final boolean value : (boolean[]) array) {
					b[c++] = (byte) (value ? 1 : 0);
				}
			}
			else if (array instanceof byte[]) {
				System.arraycopy(array, 0, b, c, length);
			}
			else if (array instanceof short[]) {
				for (final short value : (short[]) array) {
					Bytes.set2(b, c, value);
					c += 2;
				}
			}
			else if (array instanceof char[]) {
				for (final char value : (char[]) array) {
					Bytes.set2(b, c, value);
					c += 2;
				}
			}
			else if (array instanceof long[]) {
				for (final long value : (long[]) array) {
					Bytes.set8(b, c, value);
					c += 8;
				}
			}
			else {
				for (final double value : (double[]) array) {
					Bytes.set8(b, c, Double.doubleToLongBits(value));
					c += 8;
				}
			}
			this.size += length * width;
		}
	}

	/** Threads that read batches while a save is made, and end with it. */
	private static final class Readers {
		private static final int MOST = 3;
		private final AtomicReferenceArray<Batch> batches = new AtomicReferenceArray<>(BATCHES_AHEAD);
		private final Thread[] threads;
		private volatile int given;
		private volatile boolean over;

		private Readers(final int count) {
			this.threads = new Thread[count];
			for (int i = 0; i < count; i++) {
				this.threads[i] = new Thread(this::run, "Save reader");
				this.threads[i].setDaemon(true);
				this.threads[i].start();
			}
		}

		/** Null where the thread that writes has no other processor beside it. */
		static Readers start() {
			final int count = Math.min(MOST, Runtime.getRuntime().availableProcessors() - 1);
			return count < 1 ? null : new Readers(count);
		}

		void read(final Batch batch) {
			final int at = this.given;
			this.batches.set(at & (BATCHES_AHEAD - 1), batch);
			this.given = at + 1;
		}

		void stop() {
			this.over = true;
		}

		/** Looks for work without a pause: it lasts as long as the game stands still, and waking up would take longer. */
		private void run() {
			int next = 0;
			while (!this.over) {
				final int given = this.given;
				if (next == given) {
					Thread.yield();
					continue;
				}
				// the ones before are over
				next = Math.max(next, given - BATCHES_AHEAD);
				this.batches.get(next & (BATCHES_AHEAD - 1)).readOnce();
				next++;
			}
		}
	}

	/** The objects whose bodies are to be written, first in, first out, each with what is known of its class. */
	private static final class Waiting {
		private Object[] objects = new Object[1 << 12];
		private WrittenClass[] classes = new WrittenClass[1 << 12];
		private int first;
		private int count;

		boolean isEmpty() {
			return this.count == 0;
		}

		void addLast(final Object object, final WrittenClass written) {
			if (this.count == this.objects.length) {
				grow();
			}
			final int at = (this.first + this.count++) & (this.objects.length - 1);
			this.objects[at] = object;
			this.classes[at] = written;
		}

		WrittenClass firstClass() {
			return this.classes[this.first];
		}

		Object removeFirst() {
			final Object object = this.objects[this.first];
			this.objects[this.first] = null;
			this.first = (this.first + 1) & (this.objects.length - 1);
			this.count--;
			return object;
		}

		private void grow() {
			final int length = this.objects.length;
			final Object[] objects = new Object[length << 1];
			final WrittenClass[] classes = new WrittenClass[length << 1];
			System.arraycopy(this.objects, this.first, objects, 0, length - this.first);
			System.arraycopy(this.objects, 0, objects, length - this.first, this.first);
			System.arraycopy(this.classes, this.first, classes, 0, length - this.first);
			System.arraycopy(this.classes, 0, classes, length - this.first, this.first);
			this.objects = objects;
			this.classes = classes;
			this.first = 0;
		}
	}

	/** Object to id (ids start at 1; 0 is absent) by identity, without boxing the ids. */
	private static final class IdentityIds {
		private Object[] keys;
		private int[] values;
		private int mask;
		private int size;

		IdentityIds(final int expected) {
			int capacity = 1024;
			while (room(capacity) < expected) {
				capacity <<= 1;
			}
			this.keys = new Object[capacity];
			this.values = new int[capacity];
			this.mask = capacity - 1;
		}

		/** How many objects a table of this size takes: three quarters, as a larger one doubles in megabytes. */
		private static int room(final int capacity) {
			return capacity - (capacity >> 2);
		}

		static int hash(final Object key) {
			final int hash = System.identityHashCode(key);
			return hash ^ (hash >>> 15);
		}

		int get(final Object key, final int hash) {
			int slot = hash & this.mask;
			while (true) {
				final Object found = this.keys[slot];
				if (found == key) {
					return this.values[slot];
				}
				if (found == null) {
					return 0;
				}
				slot = (slot + 1) & this.mask;
			}
		}

		void put(final Object key, final int hash, final int value) {
			if (this.size >= room(this.keys.length)) {
				grow();
			}
			insert(key, hash, value);
			this.size++;
		}

		private void insert(final Object key, final int hash, final int value) {
			int slot = hash & this.mask;
			while (this.keys[slot] != null) {
				slot = (slot + 1) & this.mask;
			}
			this.keys[slot] = key;
			this.values[slot] = value;
		}

		private void grow() {
			final Object[] oldKeys = this.keys;
			final int[] oldValues = this.values;
			this.keys = new Object[oldKeys.length << 1];
			this.values = new int[oldKeys.length << 1];
			this.mask = this.keys.length - 1;
			for (int i = 0; i < oldKeys.length; i++) {
				if (oldKeys[i] != null) {
					insert(oldKeys[i], hash(oldKeys[i]), oldValues[i]);
				}
			}
		}
	}

	/**
	 * Compresses the chunks of a {@link Bytes} on a thread of its own while they are still being written, so that the
	 * save never holds more of what it writes than the chunks it may have. Chunks are handed back and forth; more of
	 * them when the heap has the room, as the game stands still while the writer waits for an empty one. Compressing
	 * begins when no more chunks may be made, or at the end: until then it would take a processor from the writer.
	 * With the writer waiting for it, it is the quickest kind, a fourth of the time for a tenth more of a file.
	 */
	public static final class GzipPipe implements Bytes.Sink {
		private static final int CHUNK = 1 << 18;
		private static final int LEAST_CHUNKS = 5;
		private static final int MOST_CHUNKS = 128;
		/** The part of the free heap the chunks may take. */
		private static final int HEAP_SHARE = 16;
		private static final Chunk END = new Chunk(null, 0);

		private static final class Chunk {
			private final byte[] data;
			private final int length;

			private Chunk(final byte[] data, final int length) {
				this.data = data;
				this.length = length;
			}
		}

		private static final class LevelledOutput extends GZIPOutputStream {
			private LevelledOutput(final Bytes out) throws IOException {
				super(out, 1 << 16);
			}

			/** Before the first byte, as not every zlib changes it well later. */
			private void quickest() {
				this.def.setLevel(Deflater.BEST_SPEED);
			}
		}

		private final Bytes compressed = new Bytes(1 << 16);
		private final BlockingQueue<Chunk> full = new LinkedBlockingQueue<>();
		private final BlockingQueue<byte[]> free = new LinkedBlockingQueue<>();
		private final CountDownLatch begin = new CountDownLatch(1);
		private final Thread worker = new Thread(this::compress, "Save compression");
		private volatile Throwable failure;
		private final int allowed;
		private volatile boolean hurried;
		private int created;
		private boolean over;

		public GzipPipe() {
			this(chunksFor(freeHeap()));
		}

		GzipPipe(final int chunks) {
			this.allowed = chunks;
			this.worker.setDaemon(true);
			this.worker.start();
		}

		private static long freeHeap() {
			final Runtime runtime = Runtime.getRuntime();
			return runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory());
		}

		static int chunksFor(final long freeHeap) {
			return (int) Math.max(LEAST_CHUNKS, Math.min(MOST_CHUNKS, freeHeap / HEAP_SHARE / CHUNK));
		}

		private void compress() {
			try (LevelledOutput out = new LevelledOutput(this.compressed)) {
				this.begin.await();
				if (this.hurried) {
					out.quickest();
				}
				while (true) {
					final Chunk chunk = this.full.take();
					if (chunk == END) {
						break;
					}
					out.write(chunk.data, 0, chunk.length);
					this.free.add(chunk.data);
				}
			}
			catch (final Throwable t) {
				this.failure = t;
			}
		}

		private void check() throws IOException {
			final Throwable t = this.failure;
			if (t != null) {
				throw new IOException("Compressing the save failed", t);
			}
		}

		@Override
		public byte[] next(final byte[] chunk, final int length) throws IOException {
			if (chunk != null) {
				this.full.add(new Chunk(chunk, length));
			}
			byte[] empty = this.free.poll();
			if (empty != null) {
				return empty;
			}
			if (this.created < this.allowed) {
				this.created++;
				return new byte[CHUNK];
			}
			if (this.begin.getCount() != 0) {
				this.hurried = true;
				this.begin.countDown();
			}
			try {
				while ((empty = this.free.poll(50, TimeUnit.MILLISECONDS)) == null) {
					check();
				}
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IOException("Interrupted while saving", e);
			}
			return empty;
		}

		@Override
		public void last(final byte[] chunk, final int length) throws IOException {
			this.full.add(new Chunk(chunk, length));
			this.full.add(END);
			this.begin.countDown();
		}

		/** The compressed bytes, once everything written has been taken in; any thread may wait for them. */
		public Bytes finish() throws IOException {
			try {
				this.worker.join();
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IOException("Interrupted while saving", e);
			}
			check();
			this.over = true;
			return this.compressed;
		}

		/** Stops the thread when the save is given up halfway; harmless after {@link #finish()}. */
		public void abort() {
			if (!this.over) {
				this.worker.interrupt();
			}
		}
	}

	/**
	 * Data output over {@link Bytes} that stores each value straight into its array; the bytes are those of
	 * {@link DataOutputStream}, without a call per byte.
	 */
	public static final class BytesData implements DataOutput, java.io.Closeable {
		private final Bytes target;

		public BytesData(final Bytes target) {
			this.target = target;
		}

		@Override
		public void write(final int b) {
			this.target.put1(b);
		}

		@Override
		public void write(final byte[] b) {
			this.target.write(b, 0, b.length);
		}

		@Override
		public void write(final byte[] b, final int off, final int len) {
			this.target.write(b, off, len);
		}

		@Override
		public void writeBoolean(final boolean v) {
			this.target.put1(v ? 1 : 0);
		}

		@Override
		public void writeByte(final int v) {
			this.target.put1(v);
		}

		@Override
		public void writeShort(final int v) {
			this.target.put2(v);
		}

		@Override
		public void writeChar(final int v) {
			this.target.put2(v);
		}

		@Override
		public void writeInt(final int v) {
			this.target.put4(v);
		}

		void writeInts(final int[] values) {
			this.target.putInts(values, null, values.length);
		}

		void writeFloats(final float[] values) {
			this.target.putInts(null, values, values.length);
		}

		@Override
		public void writeLong(final long v) {
			this.target.put4((int) (v >>> 32));
			this.target.put4((int) v);
		}

		@Override
		public void writeFloat(final float v) {
			this.target.put4(Float.floatToIntBits(v));
		}

		@Override
		public void writeDouble(final double v) {
			writeLong(Double.doubleToLongBits(v));
		}

		@Override
		public void writeBytes(final String s) {
			for (int i = 0; i < s.length(); i++) {
				this.target.put1(s.charAt(i));
			}
		}

		@Override
		public void writeChars(final String s) {
			for (int i = 0; i < s.length(); i++) {
				this.target.put2(s.charAt(i));
			}
		}

		@Override
		public void writeUTF(final String s) throws IOException {
			final int length = s.length();
			if (this.target.putPlainUtf(s, length)) {
				return;
			}
			final ByteArrayOutputStream encoded = new ByteArrayOutputStream();
			new DataOutputStream(encoded).writeUTF(s);
			this.target.write(encoded.toByteArray(), 0, encoded.size());
		}

		@Override
		public void close() {
		}
	}

	/**
	 * A byte buffer without the locking of {@link ByteArrayOutputStream}, which costs more than the copy itself when
	 * a save writes millions of single values into it from one thread. The bytes are kept in chunks: a buffer that
	 * doubles in one array needs the old and the new array at once, which on a phone with a large map is more than
	 * the heap has left.
	 */
	public static final class Bytes extends ByteArrayOutputStream {
		private static final int MAX_CHUNK = 1 << 20;
		private byte[][] chunks = new byte[8][];
		// How much of each chunk is used: a value is never split between chunks, so a chunk can end short.
		private int[] used = new int[8];
		private int chunkCount;
		private byte[] current;
		private int position;
		private int total;
		private int nextSize;
		private Sink sink;

		/** Takes the chunks of a {@link Bytes} that does not keep them; see {@link Bytes#streamTo}. */
		public interface Sink {
			/** Takes a full chunk (null at the start) and gives the next empty one. */
			byte[] next(byte[] full, int length) throws IOException;

			void last(byte[] full, int length) throws IOException;
		}

		public Bytes(final int size) {
			super(1);
			this.nextSize = Math.max(16, Math.min(size, MAX_CHUNK));
		}

		/**
		 * From now on a chunk goes to the sink when it is full instead of being kept; the sink is also what hands out
		 * the chunks, and a value written never needs more than a few hundred bytes of one. Only for an empty buffer.
		 */
		void streamTo(final Sink sink) {
			if (this.total != 0) {
				throw new IllegalStateException("Streaming starts with an empty buffer");
			}
			this.sink = sink;
		}

		void finishStream() throws IOException {
			if ((this.sink != null) && (this.current != null)) {
				this.sink.last(this.current, this.position);
				this.current = null;
			}
		}

		private void grow(final int needed) {
			if ((this.current != null) && ((this.position + needed) <= this.current.length)) {
				return;
			}
			if (this.sink != null) {
				try {
					this.current = this.sink.next(this.current, this.position);
				}
				catch (final IOException e) {
					throw new UncheckedIOException(e);
				}
				this.position = 0;
				return;
			}
			if (this.current != null) {
				this.used[this.chunkCount - 1] = this.position;
			}
			if (this.chunkCount == this.chunks.length) {
				this.chunks = Arrays.copyOf(this.chunks, this.chunkCount << 1);
				this.used = Arrays.copyOf(this.used, this.chunkCount << 1);
			}
			this.current = new byte[Math.max(this.nextSize, needed)];
			this.nextSize = Math.min(this.nextSize << 1, MAX_CHUNK);
			this.chunks[this.chunkCount++] = this.current;
			this.position = 0;
		}

		static void set2(final byte[] b, final int at, final int v) {
			b[at] = (byte) (v >>> 8);
			b[at + 1] = (byte) v;
		}

		static void set4(final byte[] b, final int at, final int v) {
			b[at] = (byte) (v >>> 24);
			b[at + 1] = (byte) (v >>> 16);
			b[at + 2] = (byte) (v >>> 8);
			b[at + 3] = (byte) v;
		}

		static void set8(final byte[] b, final int at, final long v) {
			set4(b, at, (int) (v >>> 32));
			set4(b, at + 4, (int) v);
		}

		void put1(final int v) {
			grow(1);
			this.current[this.position++] = (byte) v;
			this.total++;
		}

		void put2(final int v) {
			grow(2);
			final byte[] b = this.current;
			int c = this.position;
			b[c++] = (byte) (v >>> 8);
			b[c++] = (byte) v;
			this.position = c;
			this.total += 2;
		}

		/** As many put4 calls, one for each int, or for the bits of each float. */
		void putInts(final int[] ints, final float[] floats, final int length) {
			int at = 0;
			while (at < length) {
				grow(4);
				final byte[] b = this.current;
				final int start = this.position;
				final int end = Math.min(length, at + ((b.length - start) >> 2));
				int c = start;
				while (at < end) {
					final int v = ints != null ? ints[at] : Float.floatToIntBits(floats[at]);
					at++;
					b[c++] = (byte) (v >>> 24);
					b[c++] = (byte) (v >>> 16);
					b[c++] = (byte) (v >>> 8);
					b[c++] = (byte) v;
				}
				this.position = c;
				this.total += c - start;
			}
		}

		/** As {@link DataOutputStream#writeUTF}, for a short text of plain letters; else puts nothing. */
		boolean putPlainUtf(final String text, final int length) {
			if (length > 200) {
				return false;
			}
			grow(2 + length);
			final byte[] b = this.current;
			int c = this.position;
			b[c++] = 0;
			b[c++] = (byte) length;
			for (int i = 0; i < length; i++) {
				final char letter = text.charAt(i);
				if ((letter == 0) || (letter >= 0x80)) {
					return false;
				}
				b[c++] = (byte) letter;
			}
			this.position = c;
			this.total += 2 + length;
			return true;
		}

		void put4(final int v) {
			grow(4);
			final byte[] b = this.current;
			int c = this.position;
			b[c++] = (byte) (v >>> 24);
			b[c++] = (byte) (v >>> 16);
			b[c++] = (byte) (v >>> 8);
			b[c++] = (byte) v;
			this.position = c;
			this.total += 4;
		}

		@Override
		public void write(final int b) {
			put1(b);
		}

		@Override
		public void write(final byte[] b, final int off, final int len) {
			int from = off;
			int left = len;
			while (left > 0) {
				if ((this.current == null) || (this.position == this.current.length)) {
					grow(1);
				}
				final int count = Math.min(left, this.current.length - this.position);
				System.arraycopy(b, from, this.current, this.position, count);
				this.position += count;
				from += count;
				left -= count;
			}
			this.total += len;
		}

		@Override
		public int size() {
			return this.total;
		}

		@Override
		public void reset() {
			this.chunks = new byte[8][];
			this.used = new int[8];
			this.chunkCount = 0;
			this.current = null;
			this.position = 0;
			this.total = 0;
		}

		@Override
		public void writeTo(final java.io.OutputStream out) throws IOException {
			for (int i = 0; i < this.chunkCount; i++) {
				out.write(this.chunks[i], 0, i == (this.chunkCount - 1) ? this.position : this.used[i]);
			}
		}

		/** Moves the contents of the other buffer to the end of this one, which leaves it empty. */
		void take(final Bytes other) {
			if (this.current != null) {
				this.used[this.chunkCount - 1] = this.position;
			}
			if (other.current != null) {
				other.used[other.chunkCount - 1] = other.position;
			}
			for (int i = 0; i < other.chunkCount; i++) {
				if (this.chunkCount == this.chunks.length) {
					this.chunks = Arrays.copyOf(this.chunks, this.chunkCount << 1);
					this.used = Arrays.copyOf(this.used, this.chunkCount << 1);
				}
				this.chunks[this.chunkCount] = other.chunks[i];
				this.used[this.chunkCount] = other.used[i];
				this.chunkCount++;
			}
			this.total += other.total;
			// Nothing is written into the last chunk taken, but it is read up to its used part.
			this.current = null;
			this.position = this.chunkCount == 0 ? 0 : this.used[this.chunkCount - 1];
			other.reset();
		}

		/**
		 * Writes the contents like {@link #writeTo}, and lets go of each chunk once it is written, so that a buffer
		 * being compressed does not stay whole while the compressed bytes grow. The buffer is empty afterwards.
		 */
		void writeToAndRelease(final java.io.OutputStream out) throws IOException {
			for (int i = 0; i < this.chunkCount; i++) {
				out.write(this.chunks[i], 0, i == (this.chunkCount - 1) ? this.position : this.used[i]);
				this.chunks[i] = null;
			}
			reset();
		}

		@Override
		public byte[] toByteArray() {
			final byte[] all = new byte[this.total];
			int at = 0;
			for (int i = 0; i < this.chunkCount; i++) {
				final int length = i == (this.chunkCount - 1) ? this.position : this.used[i];
				System.arraycopy(this.chunks[i], 0, all, at, length);
				at += length;
			}
			return all;
		}

		@Override
		public String toString() {
			return new String(toByteArray(), java.nio.charset.StandardCharsets.ISO_8859_1);
		}
	}

	private static void writeLongUtf(final DataOutput out, final String text, final byte kind)
			throws IOException {
		out.writeByte(kind);
		// Texts of scripts may hold a byte of a cut character.
		final byte[] bytes = JassStrings.toBytes(text);
		out.writeInt(bytes.length);
		out.write(bytes);
	}

	private static byte[] javaSerialize(final Object object) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
			out.writeObject(object);
		}
		return bytes.toByteArray();
	}

	private static Object javaDeserialize(final byte[] bytes) throws IOException {
		try (ObjectInputStream in = new SavedClassNames.Stream(new ByteArrayInputStream(bytes))) {
			return in.readObject();
		}
		catch (final ClassNotFoundException exc) {
			throw new IOException(exc);
		}
	}

	private static boolean isListType(final Class<?> type) {
		Boolean known = LIST_TYPES.get(type);
		if (known == null) {
			known = isListTypeByName(type);
			LIST_TYPES.put(type, known);
		}
		return known;
	}

	private static boolean isListTypeByName(final Class<?> type) {
		return (type == ArrayList.class) || (type == LinkedList.class) || (type == ArrayDeque.class)
				|| type.getName().startsWith("java.util.Collections$") && Collection.class.isAssignableFrom(type)
						&& !Set.class.isAssignableFrom(type)
				|| type.getName().equals("java.util.Arrays$ArrayList")
				|| type.getName().startsWith("java.util.ImmutableCollections$List");
	}

	private static String listName(final Class<?> type) {
		return (type == LinkedList.class) || (type == ArrayDeque.class) ? type.getName() : ArrayList.class.getName();
	}

	private static boolean isHashCollection(final Class<?> type) {
		Boolean known = HASH_COLLECTIONS.get(type);
		if (known == null) {
			known = isHashCollectionByName(type);
			HASH_COLLECTIONS.put(type, known);
		}
		return known;
	}

	private static boolean isHashCollectionByName(final Class<?> type) {
		return (type == HashSet.class) || (type == LinkedHashSet.class) || (type == TreeSet.class)
				|| type.getName().startsWith("java.util.Collections$") && Set.class.isAssignableFrom(type);
	}

	private static boolean isMapType(final Class<?> type) {
		Boolean known = MAP_TYPES.get(type);
		if (known == null) {
			known = isMapTypeByName(type);
			MAP_TYPES.put(type, known);
		}
		return known;
	}

	private static boolean isMapTypeByName(final Class<?> type) {
		return (type == HashMap.class) || (type == LinkedHashMap.class) || (type == TreeMap.class) || (type == LinkedTreeMap.class)
				|| (type == IdentityHashMap.class)
				|| type.getName().startsWith("java.util.Collections$") && Map.class.isAssignableFrom(type);
	}

	/** The map class rebuilt on loading; an identity map stays one, its keys need not compare equal. */
	private static String mapName(final Class<?> type) {
		return (type == LinkedHashMap.class) || (type == TreeMap.class) || (type == LinkedTreeMap.class)
				|| (type == IdentityHashMap.class) ? type.getName() : HashMap.class.getName();
	}

	/**
	 * Fails when the saved classes cannot be read into this engine's, by the rules above. Changes nothing.
	 */
	public static void checkClassesMatch(final byte[] tableBytes) throws IOException {
		checkClassesMatch(tableBytes, NEWEST_FORMAT);
	}

	/** The same for a save of the given file format, whose anonymous classes may have been numbered differently. */
	public static void checkClassesMatch(final byte[] tableBytes, final int formatVersion) throws IOException {
		new Table(new SavedInput(tableBytes), formatVersion).checkClassesMatch();
	}

	/** The same from the start of a table, of which only the classes are read. */
	static void checkClassesMatch(final DataInputStream in, final int formatVersion) throws IOException {
		new Table(new SavedInput(in), formatVersion).checkClassesMatch();
	}

	/**
	 * The whole of a table read without making anything of it: whether this engine has every constant, class and shared
	 * object the save names. What the game data has is only known to the game being loaded.
	 */
	static void checkObjectsKnown(final DataInputStream in, final int formatVersion) throws IOException {
		final Table table = new Table(new SavedInput(in), formatVersion);
		table.checkClassesMatch();
		table.checkObjectsKnown();
	}

	/** The start of a save's table: how many objects there are and their classes. What the objects are follows it. */
	static final class Table {
		private final SavedInput in;
		private final int objectCount;
		private final ClassInfo[] classes;

		Table(final byte[] tableBytes, final int formatVersion) throws IOException {
			// every object has a byte in it at least, but for the null that is the first
			this(new SavedInput(tableBytes), formatVersion, Math.min(MAX_OBJECTS, tableBytes.length + 1));
		}

		private Table(final SavedInput in, final int formatVersion) throws IOException {
			this(in, formatVersion, MAX_OBJECTS);
		}

		private Table(final SavedInput in, final int formatVersion, final int maxObjects) throws IOException {
			this.in = in;
			this.objectCount = boundedCount(in.readInt(), maxObjects);
			final int classCount = boundedCount(in.readInt(), MAX_CLASSES);
			final List<ClassInfo> classes = new ArrayList<>();
			for (int i = 0; i < classCount; i++) {
				final String name = in.readUTF();
				final int fieldCount = boundedCount(in.readInt(), MAX_FIELDS);
				final List<String> fieldKeys = new ArrayList<>();
				for (int j = 0; j < fieldCount; j++) {
					fieldKeys.add(in.readUTF());
				}
				classes.add(newClassInfo(name, fieldKeys.toArray(new String[0]), formatVersion));
			}
			this.classes = classes.toArray(new ClassInfo[0]);
		}

		/** Fails as {@link SavedObjectGraph#checkClassesMatch(byte[])} does. */
		void checkClassesMatch() throws IOException {
			for (final ClassInfo info : this.classes) {
				info.fields();
			}
		}

		private void checkObjectsKnown() throws IOException {
			final Set<String> checked = new HashSet<>();
			for (int id = 1; id < this.objectCount; id++) {
				final byte kind = this.in.readByte();
				switch (kind) {
				case KIND_EXTERNAL: {
					final String name = this.in.readUTF();
					if (name.startsWith("static:") && checked.add(name)) {
						checkStatic(name);
					}
					break;
				}
				case KIND_STRING:
				case KIND_SERIALIZED:
					readBytes(this.in);
					break;
				case KIND_BOX:
					Reader.readBox(this.in);
					break;
				case KIND_ENUM:
					Reader.enumValue(this.classes[this.in.readInt()].type(), this.in.readUTF());
					break;
				case KIND_CLASS:
				case KIND_LIST:
				case KIND_HASH_COLLECTION:
				case KIND_MAP: {
					final String name = this.in.readUTF();
					if (checked.add(name)) {
						classForName(name);
					}
					break;
				}
				case KIND_ARRAY:
					this.classes[this.in.readInt()].type();
					boundedCount(this.in.readInt(), MAX_ARRAY);
					break;
				case KIND_ARRAY_OF_RUNS:
					this.classes[this.in.readInt()].type();
					boundedCount(this.in.readInt(), MAX_ARRAY);
					readBytes(this.in);
					break;
				case KIND_ENUM_MAP:
				case KIND_ENUM_SET:
					if (this.in.readBoolean()) {
						classForName(this.in.readUTF());
					}
					else {
						readBytes(this.in);
					}
					break;
				case KIND_BYTE_BUFFER:
					this.in.readBoolean();
					this.in.readBoolean();
					final int capacity = boundedCount(this.in.readInt(), MAX_ARRAY);
					this.in.readInt();
					this.in.readInt();
					readBytes(this.in, capacity);
					break;
				case KIND_OBJECT: {
					final ClassInfo info = this.classes[this.in.readInt()];
					if (!info.isRetired()) {
						info.type();
					}
					break;
				}
				default:
					throw new IOException("Unknown object kind " + kind);
				}
			}
		}

		private static void checkStatic(final String name) throws IOException {
			final int hash = name.indexOf('#');
			if (hash < 0) {
				throw new IOException("Bad name of a shared object " + name);
			}
			try {
				Class.forName(name.substring(7, hash), false, SavedObjectGraph.class.getClassLoader())
						.getDeclaredField(name.substring(hash + 1));
			}
			catch (final ReflectiveOperationException exc) {
				throw new IOException("This engine has no " + name, exc);
			}
		}
	}

	private static ClassInfo newClassInfo(final String name, final String[] fieldKeys, final int formatVersion) {
		for (int i = 0; i < fieldKeys.length; i++) {
			final int end = fieldKeys[i].indexOf('#');
			if (end > 0) {
				fieldKeys[i] = classNameInFormat(fieldKeys[i].substring(0, end), formatVersion)
						+ fieldKeys[i].substring(end);
			}
		}
		return new ClassInfo(classNameInFormat(name, formatVersion), fieldKeys);
	}

	public static final class Reader {
		private final Rules rules;
		private final SavedInput bodies;
		private Object[] objects;
		private byte[] kinds;
		private ClassInfo[] classes;
		private int[] classOfObject;
		private final List<Runnable> deferred = new ArrayList<>();
		private final List<Runnable> addedFieldHooks = new ArrayList<>();
		/** Objects of retired classes: read to move past them, then left out of everything that held them. */
		private final java.util.BitSet retiredObjects = new java.util.BitSet();

		public Reader(final Rules rules, final byte[] tableBytes, final DataInputStream bodies) throws IOException {
			this(rules, tableBytes, bodies, NEWEST_FORMAT);
		}

		public Reader(final Rules rules, final byte[] tableBytes, final DataInputStream bodies,
				final int formatVersion) throws IOException {
			this(rules, new Table(tableBytes, formatVersion), bodies, Long.MAX_VALUE, false);
		}

		/**
		 * A reader that reads nothing of the objects yet: {@link #advance} does it in slices, a loading screen can
		 * draw between.
		 *
		 * @param bodySize how many bytes there are of the objects: no array or collection of theirs has more elements
		 *                 than fit in them
		 */
		static Reader incremental(final Rules rules, final Table table, final InputStream bodies, final long bodySize)
				throws IOException {
			return new Reader(rules, table, bodies, bodySize, true);
		}

		private final SavedInput tableIn;
		private final Map<String, Constructor<?>> containerConstructors = new HashMap<>();
		private final Map<ByteBuffer, Object> emptyEnumContainers = new HashMap<>();
		private final Map<Class<?>, ClassInfo> infoOfClass = new HashMap<>();
		/** What the arrays not made yet, and the collections not read yet, can have of the objects' bytes. */
		private long arrayBytesLeft;
		private long listBytesLeft;
		private int nextAllocated = 1;
		private int nextBody = 1;
		private int rootId;
		private boolean finishing;
		private boolean rootRead;

		private Reader(final Rules rules, final Table table, final InputStream bodies, final long bodySize,
				final boolean sliced) throws IOException {
			this.arrayBytesLeft = bodySize;
			this.listBytesLeft = bodySize;
			this.rules = rules;
			this.bodies = new SavedInput(bodies);
			this.tableIn = table.in;
			this.classes = table.classes;
			this.objects = new Object[table.objectCount];
			this.kinds = new byte[table.objectCount];
			this.classOfObject = new int[table.objectCount];
			if (!sliced) {
				allocateSome(Long.MAX_VALUE);
			}
		}

		private boolean allocateSome(final long end) throws IOException {
			while (this.nextAllocated < this.objects.length) {
				final int id = this.nextAllocated++;
				final byte kind = this.tableIn.readByte();
				this.kinds[id] = kind;
				this.objects[id] = allocate(id, kind, this.tableIn);
				if (((id & 31) == 0) && (System.nanoTime() >= end)) {
					return false;
				}
			}
			return true;
		}

		/**
		 * Allocates the objects of the table, reads their bodies, in the order {@link #readRoot} does, for about
		 * the time given, and when they are all read their deferred fills.
		 *
		 * @return whether the root is read
		 */
		public boolean advance(final long budgetNanos) throws IOException {
			final long end = budgetNanos == Long.MAX_VALUE ? Long.MAX_VALUE : System.nanoTime() + budgetNanos;
			if (!allocateSome(end)) {
				return false;
			}
			if (this.nextBody == 1) {
				this.rootId = this.bodies.readInt();
			}
			while (this.nextBody < this.objects.length) {
				final int id = this.nextBody++;
				readBody(id);
				if (((id & 31) == 0) && (System.nanoTime() >= end)) {
					return false;
				}
			}
			if (!this.finishing) {
				// What the bodies deferred is a slice of its own: its size is not known.
				this.finishing = true;
				if (budgetNanos != Long.MAX_VALUE) {
					return false;
				}
			}
			for (final Runnable fill : this.deferred) {
				fill.run();
			}
			for (final Runnable hook : this.addedFieldHooks) {
				hook.run();
			}
			this.rootRead = true;
			return true;
		}

		/** The part of the objects made and read: making one is about a third of it. */
		float getRatio() {
			return (this.nextAllocated + (2f * this.nextBody)) / (3f * this.objects.length);
		}

		/** The root of the objects {@link #advance} has read. */
		public Object root() {
			if (!this.rootRead) {
				throw new IllegalStateException("The objects are not read");
			}
			return this.objects[this.rootId];
		}

		private Object allocate(final int id, final byte kind, final SavedInput in) throws IOException {
			try {
				switch (kind) {
				case KIND_EXTERNAL:
					final Object external = this.rules.resolveExternal(in.readUTF());
					return external;
				case KIND_STRING:
					final byte[] text = readBytes(in);
					return JassStrings.fromBytes(text, 0, text.length);
				case KIND_BOX:
					return readBox(in);
				case KIND_ENUM: {
					final Class<?> enumType = this.classes[in.readInt()].type();
					return enumValue(enumType, in.readUTF());
				}
				case KIND_CLASS:
					return classForName(in.readUTF());
				case KIND_ARRAY: {
					final int classId = in.readInt();
					this.classOfObject[id] = classId;
					final Class<?> componentType = this.classes[classId].type().getComponentType();
					final int length = boundedCount(in.readInt(), MAX_ARRAY);
					this.arrayBytesLeft -= (long) length * savedSize(componentType);
					if (this.arrayBytesLeft < 0) {
						throw new IOException("Damaged save: an array of " + length + " has no room in it");
					}
					return Array.newInstance(componentType, length);
				}
				case KIND_ARRAY_OF_RUNS: {
					final Class<?> componentType = this.classes[in.readInt()].type().getComponentType();
					final int length = boundedCount(in.readInt(), MAX_ARRAY);
					return SavedRuns.toArray(readBytes(in), componentType, length);
				}
				case KIND_LIST:
				case KIND_HASH_COLLECTION:
				case KIND_MAP:
					return containerConstructor(in.readUTF()).newInstance();
				case KIND_ENUM_MAP:
					return readEnumContainer(in, true);
				case KIND_ENUM_SET:
					return readEnumContainer(in, false);
				case KIND_BYTE_BUFFER: {
					final boolean direct = in.readBoolean();
					final boolean littleEndian = in.readBoolean();
					final int capacity = boundedCount(in.readInt(), MAX_ARRAY);
					final int position = in.readInt();
					final int limit = in.readInt();
					final byte[] bytes = readBytes(in, capacity);
					final ByteBuffer buffer = direct ? ByteBuffer.allocateDirect(capacity) : ByteBuffer.allocate(capacity);
					buffer.order(littleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
					buffer.put(bytes);
					buffer.limit(limit);
					buffer.position(position);
					return buffer;
				}
				case KIND_SERIALIZED: {
					return javaDeserialize(readBytes(in));
				}
				case KIND_OBJECT: {
					final int classId = in.readInt();
					this.classOfObject[id] = classId;
					if (this.classes[classId].isRetired()) {
						this.retiredObjects.set(id);
						return null;
					}
					return ObjectAllocator.allocate(this.classes[classId].type());
				}
				default:
					throw new IOException("Unknown object kind " + kind);
				}
			}
			catch (final ReflectiveOperationException exc) {
				throw new IOException(exc);
			}
		}

		@SuppressWarnings({ "unchecked", "rawtypes" })
		private Object readEnumContainer(final SavedInput in, final boolean map)
				throws IOException, ClassNotFoundException {
			if (in.readBoolean()) {
				final Class keyType = classForName(in.readUTF());
				return map ? new EnumMap(keyType) : EnumSet.noneOf(keyType);
			}
			// An empty one, of which every unit has a few of the same.
			final byte[] bytes = readBytes(in);
			final ByteBuffer key = ByteBuffer.wrap(bytes);
			Object first = this.emptyEnumContainers.get(key);
			if (first == null) {
				first = javaDeserialize(bytes);
				this.emptyEnumContainers.put(key, first);
			}
			return map ? ((EnumMap) first).clone() : ((EnumSet) first).clone();
		}

		private Constructor<?> containerConstructor(final String name) throws IOException, NoSuchMethodException {
			Constructor<?> constructor = this.containerConstructors.get(name);
			if (constructor == null) {
				constructor = classForName(name).getDeclaredConstructor();
				this.containerConstructors.put(name, constructor);
			}
			return constructor;
		}

		@SuppressWarnings({ "unchecked", "rawtypes" })
		private static Object enumValue(final Class<?> type, final String name) {
			return Enum.valueOf((Class) type, name);
		}

		private static Object readBox(final SavedInput in) throws IOException {
			final byte type = in.readByte();
			switch (type) {
			case 'I':
				return in.readInt();
			case 'F':
				return in.readFloat();
			case 'D':
				return in.readDouble();
			case 'J':
				return in.readLong();
			case 'S':
				return in.readShort();
			case 'B':
				return in.readByte();
			case 'Z':
				return in.readBoolean();
			case 'C':
				return in.readChar();
			default:
				throw new IOException("Unknown box " + type);
			}
		}

		public Object readRoot() throws IOException {
			while (!advance(Long.MAX_VALUE)) {
			}
			return root();
		}

		/** The objects of a type the save itself held (not the loading game's own, found by name). */
		public <T> List<T> objectsOf(final Class<T> type) {
			final List<T> found = new ArrayList<>();
			// Of the classes first: the objects are many times more.
			final boolean[] wanted = new boolean[this.classes.length];
			for (int i = 0; i < wanted.length; i++) {
				final Class<?> saved = this.classes[i].type;
				wanted[i] = (saved != null) && type.isAssignableFrom(saved);
			}
			for (int id = 1; id < this.objects.length; id++) {
				if ((this.kinds[id] == KIND_OBJECT) && wanted[this.classOfObject[id]]) {
					found.add(type.cast(this.objects[id]));
				}
			}
			return found;
		}

		@SuppressWarnings({ "unchecked", "rawtypes" })
		private void readBody(final int id) throws IOException {
			final Object object = this.objects[id];
			switch (this.kinds[id]) {
			case KIND_EXTERNAL:
				if (this.bodies.readBoolean()) {
					final ClassInfo info = classInfoOf(object);
					readFields(object, info);
					if (!info.addedFieldNames().isEmpty()) {
						this.rules.inPlaceFieldsMissing(object, Collections.unmodifiableSet(info.addedFieldNames));
						if (object instanceof SavedAddedFields) {
							// An object read in place keeps the loading game's value of a field the save lacks, which
							// need not fit the fields the save did bring.
							this.addedFieldHooks.add(() -> ((SavedAddedFields) object)
									.initAddedFields(Collections.unmodifiableSet(info.addedFieldNames)));
						}
					}
				}
				break;
			case KIND_ARRAY:
				readArrayBody(object, object.getClass().getComponentType());
				break;
			case KIND_LIST: {
				final Collection list = (Collection) object;
				final int size = boundedCount(this.bodies.readInt(), MAX_ARRAY);
				for (int i = 0; i < size; i++) {
					final int element = this.bodies.readInt();
					if (!this.retiredObjects.get(element)) {
						list.add(this.objects[element]);
					}
				}
				break;
			}
			case KIND_HASH_COLLECTION:
			case KIND_ENUM_SET:
				readCollectionContents((Collection) object);
				break;
			case KIND_MAP:
			case KIND_ENUM_MAP:
				readMapContents((Map) object);
				break;
			case KIND_OBJECT: {
				final ClassInfo info = this.classes[this.classOfObject[id]];
				readFields(object, info);
				if (info.isRetired()) {
					break;
				}
				// Collections and maps were built by their constructor, so their own fields have its values already.
				if (!(object instanceof Collection) && !(object instanceof Map)) {
					info.applyAddedFieldDefaults(object);
					if ((object instanceof SavedAddedFields) && !info.addedFieldNames().isEmpty()) {
						this.addedFieldHooks.add(() -> ((SavedAddedFields) object).initAddedFields(
								java.util.Collections.unmodifiableSet(info.addedFieldNames)));
					}
				}
				if (object instanceof Collection) {
					readCollectionContents((Collection) object);
				}
				else if (object instanceof Map) {
					readMapContents((Map) object);
				}
				break;
			}
			default:
				break;
			}
		}

		private int contentCount(final int elementBytes) throws IOException {
			final int count = boundedCount(this.bodies.readInt(), MAX_ARRAY);
			this.listBytesLeft -= (long) count * elementBytes;
			if (this.listBytesLeft < 0) {
				throw new IOException("Damaged save: a collection of " + count + " has no room in it");
			}
			return count;
		}

		private void readCollectionContents(final Collection collection) throws IOException {
			final int[] elements = new int[contentCount(4)];
			for (int i = 0; i < elements.length; i++) {
				elements[i] = this.bodies.readInt();
			}
			this.deferred.add(() -> {
				final UnitGroup group = collection instanceof UnitGroup ? (UnitGroup) collection : null;
				for (final int element : elements) {
					if (this.retiredObjects.get(element)) {
						continue;
					}
					if (group != null) {
						group.addSaved((CUnit) this.objects[element]);
					}
					else {
						collection.add(this.objects[element]);
					}
				}
			});
		}

		private void readMapContents(final Map map) throws IOException {
			final int[] entries = new int[contentCount(8) * 2];
			for (int i = 0; i < entries.length; i++) {
				entries[i] = this.bodies.readInt();
			}
			this.deferred.add(() -> {
				for (int i = 0; i < entries.length; i += 2) {
					if (!this.retiredObjects.get(entries[i]) && !this.retiredObjects.get(entries[i + 1])) {
						map.put(this.objects[entries[i]], this.objects[entries[i + 1]]);
					}
				}
			});
		}

		private ClassInfo classInfoOf(final Object object) throws IOException {
			final ClassInfo known = this.infoOfClass.get(object.getClass());
			if (known != null) {
				return known;
			}
			final String name = object.getClass().getName();
			for (final ClassInfo info : this.classes) {
				if (currentClassName(info.name).equals(name)) {
					this.infoOfClass.put(object.getClass(), info);
					return info;
				}
			}
			throw new IOException("No fields stored for " + name);
		}

		private void readFields(final Object holder, final ClassInfo info) throws IOException {
			final Field[] fields = info.fields();
			final Class<?>[] storedTypes = info.storedTypes();
			final Field[] components = info.components;
			try {
				for (int i = 0; i < fields.length; i++) {
					final Field field = fields[i];
					final Class<?> type = storedTypes[i];
					final Object object = components[i] == null ? holder : component(holder, components[i]);
					if (type == int.class) {
						final int value = this.bodies.readInt();
						if ((field != null) && (field.getType() == int.class)) {
							field.setInt(object, value);
						}
						else if (field != null) {
							setIntegral(field, object, value);
						}
					}
					else if (type == float.class) {
						final float value = this.bodies.readFloat();
						if (field != null) {
							field.setFloat(object, value);
						}
					}
					else if (type == boolean.class) {
						final boolean value = this.bodies.readBoolean();
						if (field != null) {
							field.setBoolean(object, value);
						}
					}
					else if (type == long.class) {
						final long value = this.bodies.readLong();
						if ((field != null) && (field.getType() == long.class)) {
							field.setLong(object, value);
						}
						else if (field != null) {
							setIntegral(field, object, value);
						}
					}
					else if (type == double.class) {
						final double value = this.bodies.readDouble();
						if (field != null) {
							field.setDouble(object, value);
						}
					}
					else if (type == short.class) {
						final short value = this.bodies.readShort();
						if ((field != null) && (field.getType() == short.class)) {
							field.setShort(object, value);
						}
						else if (field != null) {
							setIntegral(field, object, value);
						}
					}
					else if (type == byte.class) {
						final byte value = this.bodies.readByte();
						if ((field != null) && (field.getType() == byte.class)) {
							field.setByte(object, value);
						}
						else if (field != null) {
							setIntegral(field, object, value);
						}
					}
					else if (type == char.class) {
						final char value = this.bodies.readChar();
						if ((field != null) && (field.getType() == char.class)) {
							field.setChar(object, value);
						}
						else if (field != null) {
							setIntegral(field, object, value);
						}
					}
					else {
						final int id = this.bodies.readInt();
						if ((id != DROPPED) && (field != null)) {
							final Object value = this.objects[id];
							if ((value != null) && field.getType().isArray()
									&& field.getType().getComponentType().isPrimitive()
									&& (value.getClass() != field.getType())) {
								// The array's values may be read after this field; it is copied once they are in.
								this.deferred.add(0, () -> setConvertedArray(field, object, value));
							}
							else {
								field.set(object, value);
							}
						}
					}
				}
			}
			catch (final IllegalAccessException | IllegalArgumentException exc) {
				throw new IOException("Reading " + info.name, exc);
			}
		}

		private static void setConvertedArray(final Field field, final Object holder, final Object saved) {
			final Object converted = convertIntegralArray(saved, field.getType());
			if (converted == null) {
				throw new IllegalStateException(field + " cannot hold the saved values");
			}
			try {
				field.set(holder, converted);
			}
			catch (final IllegalAccessException exc) {
				throw new IllegalStateException(exc);
			}
		}

		/** The holder's part, made with the defaults of an added field when the save is from before the split. */
		private static Object component(final Object holder, final Field field) throws IOException {
			try {
				Object component = field.get(holder);
				if (component == null) {
					component = ObjectAllocator.allocate(field.getType());
					for (final Field partField : fieldsOf(field.getType())) {
						final Object value = defaultValue(partField);
						if (value != null) {
							partField.set(component, value);
						}
					}
					field.set(holder, component);
				}
				return component;
			}
			catch (final ReflectiveOperationException | IllegalArgumentException exc) {
				throw new IOException("Making " + field, exc);
			}
		}

		private void readArrayBody(final Object array, final Class<?> componentType) throws IOException {
			if (componentType == int.class) {
				final int[] values = (int[]) array;
				for (int i = 0; i < values.length; i++) {
					values[i] = this.bodies.readInt();
				}
			}
			else if (componentType == float.class) {
				final float[] values = (float[]) array;
				for (int i = 0; i < values.length; i++) {
					values[i] = this.bodies.readFloat();
				}
			}
			else if (componentType == boolean.class) {
				final boolean[] values = (boolean[]) array;
				for (int i = 0; i < values.length; i++) {
					values[i] = this.bodies.readBoolean();
				}
			}
			else if (componentType == byte.class) {
				this.bodies.readFully((byte[]) array);
			}
			else if (componentType == short.class) {
				final short[] values = (short[]) array;
				for (int i = 0; i < values.length; i++) {
					values[i] = this.bodies.readShort();
				}
			}
			else if (componentType == long.class) {
				final long[] values = (long[]) array;
				for (int i = 0; i < values.length; i++) {
					values[i] = this.bodies.readLong();
				}
			}
			else if (componentType == double.class) {
				final double[] values = (double[]) array;
				for (int i = 0; i < values.length; i++) {
					values[i] = this.bodies.readDouble();
				}
			}
			else if (componentType == char.class) {
				final char[] values = (char[]) array;
				for (int i = 0; i < values.length; i++) {
					values[i] = this.bodies.readChar();
				}
			}
			else {
				final Object[] values = (Object[]) array;
				for (int i = 0; i < values.length; i++) {
					values[i] = this.objects[this.bodies.readInt()];
				}
			}
		}
	}

	/** The bytes an element of an array has in a save. */
	private static int savedSize(final Class<?> componentType) {
		if ((componentType == boolean.class) || (componentType == byte.class)) {
			return 1;
		}
		if ((componentType == short.class) || (componentType == char.class)) {
			return 2;
		}
		return (componentType == long.class) || (componentType == double.class) ? 8 : 4;
	}

	private static int boundedCount(final int count, final int max) throws IOException {
		if ((count < 0) || (count > max)) {
			throw new IOException("A saved count of " + count + " is out of range");
		}
		return count;
	}

	private static byte[] readBytes(final SavedInput in) throws IOException {
		return readBytes(in, boundedCount(in.readInt(), Integer.MAX_VALUE - 8));
	}

	/** Reads a counted block in pieces, so a count the file cannot back runs out of data before it takes the memory. */
	private static byte[] readBytes(final SavedInput in, final int length) throws IOException {
		if (length <= READ_CHUNK) {
			final byte[] bytes = new byte[length];
			in.readFully(bytes);
			return bytes;
		}
		final ByteArrayOutputStream out = new ByteArrayOutputStream(READ_CHUNK);
		final byte[] piece = new byte[READ_CHUNK];
		for (int left = length; left > 0;) {
			final int size = Math.min(left, READ_CHUNK);
			in.readFully(piece, 0, size);
			out.write(piece, 0, size);
			left -= size;
		}
		return out.toByteArray();
	}

	private static Class<?> classForName(final String name) throws IOException {
		final String current = currentClassName(name);
		SavedClassNames.require(current);
		try {
			return Class.forName(current, false, SavedObjectGraph.class.getClassLoader());
		}
		catch (final ClassNotFoundException exc) {
			throw new IOException("This engine has no class " + name, exc);
		}
	}

	private static final class ClassInfo {
		private final String name;
		private final String[] fieldKeys;
		private Class<?> type;
		private Field[] fields;
		private Class<?>[] storedTypes;
		/** For a saved field that now belongs to a {@link SavedComponent}, the holder's field of that part. */
		private Field[] components;
		/** Fields of this engine's class that the save does not have. */
		private Field[] addedFields;
		private Set<String> addedFieldNames;
		private boolean addedFieldsReported;
		private Boolean retired;

		private ClassInfo(final String name, final String[] fieldKeys) {
			this.name = name;
			this.fieldKeys = fieldKeys;
		}

		/** A class this engine dropped on purpose: its saved objects are read and ignored instead of refusing the save. */
		private boolean isRetired() {
			if (this.retired == null) {
				boolean gone = false;
				if (RETIRED_CLASSES.contains(currentClassName(this.name))) {
					try {
						Class.forName(currentClassName(this.name), false, SavedObjectGraph.class.getClassLoader());
					}
					catch (final ClassNotFoundException exc) {
						gone = true;
					}
				}
				this.retired = gone;
			}
			return this.retired;
		}

		private Class<?> type() throws IOException {
			if (this.type == null) {
				this.type = classForName(this.name);
			}
			return this.type;
		}

		/**
		 * Matches the saved fields to this engine's by declaring class and name (earlier names count too). A saved field
		 * the class no longer has is read and dropped; a field the save lacks gets a default after reading. A field
		 * whose type changed so that the saved value cannot go in is refused, and so is any difference in an anonymous
		 * class, whose name says nothing about which class it is.
		 */
		private Field[] fields() throws IOException {
			if (this.fields == null && isRetired()) {
				final Class<?>[] storedTypes = new Class<?>[this.fieldKeys.length];
				for (int i = 0; i < storedTypes.length; i++) {
					final String[] parts = this.fieldKeys[i].split("#", 3);
					if (parts.length != 3) {
						throw new IOException("Bad field key " + this.fieldKeys[i]);
					}
					final Class<?> primitive = PRIMITIVES.get(parts[2]);
					storedTypes[i] = primitive != null ? primitive : Object.class;
				}
				this.storedTypes = storedTypes;
				this.components = new Field[storedTypes.length];
				this.addedFields = new Field[0];
				this.addedFieldNames = new HashSet<>();
				this.fields = new Field[storedTypes.length];
			}
			if (this.fields == null) {
				final Class<?> type = type();
				final Map<String, Field> current = new LinkedHashMap<>();
				final Map<String, Field> byFormerName = new HashMap<>();
				for (final Field field : fieldsOf(type)) {
					final String declaringClass = field.getDeclaringClass().getName();
					current.put(declaringClass + "#" + field.getName(), field);
					final SavedFormerly formerly = field.getAnnotation(SavedFormerly.class);
					final String[] formerNames = formerly != null ? formerly.value()
							: FORMER_FIELD_NAMES.get(declaringClass + "#" + field.getName());
					if (formerNames != null) {
						for (final String formerName : formerNames) {
							byFormerName.put(declaringClass + "#" + formerName, field);
						}
					}
				}
				final Field[] fields = new Field[this.fieldKeys.length];
				final Class<?>[] storedTypes = new Class<?>[this.fieldKeys.length];
				final Field[] components = new Field[this.fieldKeys.length];
				final Set<Field> movedIntoComponents = new HashSet<>();
				boolean removedOwn = false;
				for (int i = 0; i < this.fieldKeys.length; i++) {
					final String[] parts = this.fieldKeys[i].split("#", 3);
					if (parts.length != 3) {
						throw new IOException("Bad field key " + this.fieldKeys[i]);
					}
					final String nameKey = currentClassName(parts[0]) + "#" + parts[1];
					Field field = current.remove(nameKey);
					if (field == null) {
						field = byFormerName.get(nameKey);
						if (field == null) {
							field = movedUp(type, currentClassName(parts[0]), parts[1], current);
						}
						if (field == null) {
							components[i] = componentHolding(type, currentClassName(parts[0]), parts[1]);
							if (components[i] != null) {
								field = fieldNamed(components[i].getType(), parts[1]);
								if (!movedIntoComponents.add(field)) {
									throw new IOException("Two saved fields fill " + field);
								}
							}
						}
						else if (current.remove(field.getDeclaringClass().getName() + "#" + field.getName()) == null) {
							throw new IOException("Two saved fields fill " + field);
						}
					}
					final Class<?> primitive = PRIMITIVES.get(parts[2]);
					if (field == null) {
						removedOwn |= !declaredAbove(type, currentClassName(parts[0]));
						storedTypes[i] = primitive != null ? primitive : Object.class;
						continue;
					}
					checkTypeFits(field, parts[2], primitive);
					fields[i] = field;
					storedTypes[i] = primitive != null ? primitive : field.getType();
				}
				if (type.isArray() || type.isEnum()) {
					current.clear();
				}
				// The fields of its superclasses are matched as any class's; only a difference in what the anonymous
				// class itself holds can mean that its number now names another class.
				if (isAnonymous(type) && (removedOwn || declaresAny(type, current.values()))) {
					throw new IOException("The anonymous class " + this.name + " changed since the save");
				}
				this.addedFields = current.values().toArray(new Field[0]);
				this.addedFieldNames = new HashSet<>();
				for (final Field added : this.addedFields) {
					this.addedFieldNames.add(added.getName());
					// Checked here so that a default that cannot be made refuses the save before anything is read.
					defaultValue(added);
				}
				this.storedTypes = storedTypes;
				this.components = components;
				this.fields = fields;
			}
			return this.fields;
		}

		private Class<?>[] storedTypes() throws IOException {
			fields();
			return this.storedTypes;
		}

		private Set<String> addedFieldNames() throws IOException {
			fields();
			return this.addedFieldNames;
		}

		/**
		 * Gives the fields the save lacked what a constructor most likely gave them: the declared default, a new empty
		 * collection or map for a final one, or else the type's zero.
		 */
		private void applyAddedFieldDefaults(final Object object) throws IOException {
			if (addedFieldNames().isEmpty()) {
				return;
			}
			if (!this.addedFieldsReported) {
				this.addedFieldsReported = true;
				Log.warn("Saved game: " + this.name + " gets defaults for " + this.addedFieldNames);
			}
			try {
				for (final Field field : this.addedFields) {
					final Object value = defaultValue(field);
					if (value != null) {
						field.set(object, value);
					}
				}
			}
			catch (final IllegalAccessException | IllegalArgumentException exc) {
				throw new IOException("Defaults for " + this.name, exc);
			}
		}
	}

	private static final Map<String, Class<?>> INTEGRAL_ARRAYS = new HashMap<>();
	static {
		for (final Class<?> array : new Class<?>[] { int[].class, long[].class, short[].class, byte[].class,
				char[].class }) {
			INTEGRAL_ARRAYS.put(array.getName(), array);
		}
	}

	private static boolean isIntegral(final Class<?> type) {
		return (type == int.class) || (type == long.class) || (type == short.class) || (type == byte.class)
				|| (type == char.class);
	}

	/** Whether the whole number fits the primitive type. */
	private static boolean fits(final Class<?> type, final long value) {
		return (type == long.class) || ((type == int.class) && (value == (int) value))
				|| ((type == short.class) && (value == (short) value))
				|| ((type == byte.class) && (value == (byte) value))
				|| ((type == char.class) && (value == (char) value));
	}

	private static Object boxed(final Class<?> type, final long value) {
		if (type == long.class) {
			return value;
		}
		if (type == int.class) {
			return (int) value;
		}
		if (type == short.class) {
			return (short) value;
		}
		if (type == byte.class) {
			return (byte) value;
		}
		return (char) value;
	}

	/** A saved whole number put into a field of another width, or into one that holds fractions now. */
	static void setIntegral(final Field field, final Object object, final long value)
			throws IllegalAccessException, IOException {
		if (field.getType() == float.class) {
			field.setFloat(object, value);
			return;
		}
		if (!fits(field.getType(), value)) {
			throw new IOException(field + " cannot hold the saved " + value);
		}
		field.set(object, boxed(field.getType(), value));
	}

	/** A saved array of whole numbers copied into one of the field's width; null when a value does not fit. */
	static Object convertIntegralArray(final Object saved, final Class<?> type) {
		final Class<?> component = type.getComponentType();
		final int length = java.lang.reflect.Array.getLength(saved);
		final Object converted = java.lang.reflect.Array.newInstance(component, length);
		for (int i = 0; i < length; i++) {
			final Object element = java.lang.reflect.Array.get(saved, i);
			final long value = element instanceof Character ? (Character) element : ((Number) element).longValue();
			if (!fits(component, value)) {
				return null;
			}
			java.lang.reflect.Array.set(converted, i, boxed(component, value));
		}
		return converted;
	}

	private static final Map<String, Class<?>> PRIMITIVES = new HashMap<>();
	static {
		for (final Class<?> primitive : new Class<?>[] { int.class, float.class, boolean.class, long.class, double.class,
				short.class, byte.class, char.class }) {
			PRIMITIVES.put(primitive.getName(), primitive);
		}
	}

	/**
	 * Classes that were saved under another name. Anonymous classes are numbered by their place in the file, so the ones
	 * that games save were given names; saves from before keep loading through this.
	 */
	private static final Map<String, String> FORMER_CLASS_NAMES = new HashMap<>();
	static {
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment$7",
				"com.etheller.warsmash.parsers.jass.TriggerNatives$TimerEventRegistration");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.parsers.jass.CampaignNatives$1",
				"com.etheller.warsmash.parsers.jass.CampaignNatives$CooldownReset");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.util.SubscriberSetNotifier$1",
				"com.etheller.warsmash.util.SubscriberSetNotifier$SubscriberSet");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer$1",
				"com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer$IdleFogTimer");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer$2",
				"com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer$FogGpuUpdateTimer");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation$1",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation$FogUpdateTimer");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation$2",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation$TimeOfDayEventRegistration");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData$1",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData$SlkCliffTypes");
		FORMER_CLASS_NAMES.put(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage.CAbilityBlizzard$1",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage.CAbilityBlizzard$LateWave");
		FORMER_CLASS_NAMES.put(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.mountainking.CAbilityThunderBolt$1",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.mountainking.CAbilityThunderBolt$BoltHit");
		FORMER_CLASS_NAMES.put(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin.CAbilityConsecration$1",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin.CAbilityConsecration$Pulses");
		FORMER_CLASS_NAMES.put(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.projectile.ABActionCreateUnitTargetedBouncingProjectile$1",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.projectile.ABActionCreateUnitTargetedBouncingProjectile$FirstMissile");
		FORMER_CLASS_NAMES.put(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.projectile.ABActionCreateUnitTargetedBouncingProjectile$2",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.projectile.ABActionCreateUnitTargetedBouncingProjectile$Jump");
		FORMER_CLASS_NAMES.put(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.projectile.ABActionCreateUnitTargetedBouncingProjectile$4",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.projectile.ABActionCreateUnitTargetedBouncingProjectile$NextMissile");
		FORMER_CLASS_NAMES.put(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.structural.ABActionChainEffect$2",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.structural.ABActionChainEffect$Jump");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.test.CAbilityChannelTest",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel.CAbilityChannel");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.test.CBehaviorChannelTest",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.channel.CBehaviorChannel");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.test.CAbilityCarrionSwarmDummy",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.dreadlord.CAbilityCarrionSwarmDummy");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.test.CBehaviorCarrionSwarmDummy",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.undead.dreadlord.CBehaviorCarrionSwarmDummy");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion$1",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion$EnterRegistration");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion$2",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion$LeaveRegistration");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog$1",
				"com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog$EventRegistration");
		FORMER_CLASS_NAMES.put("com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton$1",
				"com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton$EventRegistration");
		FORMER_CLASS_NAMES.put("com.etheller.interpreter.ast.scope.GlobalScope$1",
				"com.etheller.interpreter.ast.scope.GlobalScope$ScriptVariableRegistration");
		FORMER_CLASS_NAMES.put("com.etheller.interpreter.ast.scope.GlobalScope$2",
				"com.etheller.interpreter.ast.scope.GlobalScope$GlobalVariableRegistration");
		FORMER_CLASS_NAMES.put("com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent$1",
				"com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent$DoNothing");
		FORMER_CLASS_NAMES.put(
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityEntangleGoldMine$1",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityEntangleGoldMine$MineDeath");
		// The function value of the JASS instructions was the one class CodeJassValue before code of other languages.
		FORMER_CLASS_NAMES.put("com.etheller.interpreter.ast.value.CodeJassValue",
				"com.etheller.interpreter.ast.value.InstructionCodeJassValue");
	}

	/** Classes that no longer exist and whose saved objects (timers) carry nothing the game needs any more. */
	private static final Set<String> RETIRED_CLASSES = new HashSet<>();
	static {
		RETIRED_CLASSES.add("com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer$FogGpuUpdateTimer");
		// Quadtree's scratch visitors, made on every split and merge; they kept nothing between calls.
		RETIRED_CLASSES.add("com.etheller.warsmash.util.Quadtree$NodeAdder");
		RETIRED_CLASSES.add("com.etheller.warsmash.util.Quadtree$UniqueNodeAdder");
	}

	/**
	 * Earlier names of the fields of classes outside this module, which cannot carry {@link SavedFormerly}: the
	 * captured values of the anonymous classes they were.
	 */
	private static final Map<String, String[]> FORMER_FIELD_NAMES = new HashMap<>();
	static {
		final String scriptVariable = "com.etheller.interpreter.ast.scope.GlobalScope$ScriptVariableRegistration#";
		FORMER_FIELD_NAMES.put(scriptVariable + "named", new String[] { "val$named" });
		FORMER_FIELD_NAMES.put(scriptVariable + "variableEvent", new String[] { "val$variableEvent" });
		final String globalVariable = "com.etheller.interpreter.ast.scope.GlobalScope$GlobalVariableRegistration#";
		FORMER_FIELD_NAMES.put(globalVariable + "assignableGlobal", new String[] { "val$assignableGlobal" });
		FORMER_FIELD_NAMES.put(globalVariable + "variableEvent", new String[] { "val$variableEvent" });
	}

	/** For tables that carry no format, as the saves this engine writes. */
	private static final int NEWEST_FORMAT = Integer.MAX_VALUE;
	/** The first save format whose engines had named the timer expire event, which renumbered the classes after it. */
	private static final int FORMAT_TIMER_EVENT_NAMED = 4;
	private static final String COMMON_ENVIRONMENT = "com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment$";
	/**
	 * Anonymous classes of Jass2's CommonEnvironment whose numbers meant other classes in older saves, by the first
	 * save format of each meaning.
	 */
	private static final Map<String, String> FORMER_CLASS_NAMES_BEFORE_NAMED_TIMER_EVENT = new HashMap<>();
	private static final Map<String, String> FORMER_CLASS_NAMES_SINCE_NAMED_TIMER_EVENT = new HashMap<>();
	static {
		final String observerTimer = "com.etheller.warsmash.parsers.jass.PlayerNatives$ObserverTimer";
		final String tickEvent = "com.etheller.warsmash.parsers.jass.TriggerNatives$TickEventRegistration";
		final String unitTickEvent = "com.etheller.warsmash.parsers.jass.TriggerNatives$UnitTickEventRegistration";
		FORMER_CLASS_NAMES_BEFORE_NAMED_TIMER_EVENT.put(COMMON_ENVIRONMENT + "8",
				"com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerExpireTriggerEvent");
		FORMER_CLASS_NAMES_BEFORE_NAMED_TIMER_EVENT.put(COMMON_ENVIRONMENT + "9", observerTimer);
		FORMER_CLASS_NAMES_BEFORE_NAMED_TIMER_EVENT.put(COMMON_ENVIRONMENT + "14", tickEvent);
		FORMER_CLASS_NAMES_BEFORE_NAMED_TIMER_EVENT.put(COMMON_ENVIRONMENT + "15", unitTickEvent);
		FORMER_CLASS_NAMES_SINCE_NAMED_TIMER_EVENT.put(COMMON_ENVIRONMENT + "8", observerTimer);
		FORMER_CLASS_NAMES_SINCE_NAMED_TIMER_EVENT.put(COMMON_ENVIRONMENT + "13", tickEvent);
		FORMER_CLASS_NAMES_SINCE_NAMED_TIMER_EVENT.put(COMMON_ENVIRONMENT + "14", unitTickEvent);
	}

	/** A saved class name as the engines of that save format meant it; others are left as they are. */
	static String classNameInFormat(final String savedName, final int formatVersion) {
		final String current = (formatVersion < FORMAT_TIMER_EVENT_NAMED ? FORMER_CLASS_NAMES_BEFORE_NAMED_TIMER_EVENT
				: FORMER_CLASS_NAMES_SINCE_NAMED_TIMER_EVENT).get(savedName);
		return current != null ? current : savedName;
	}

	/** The class a name of this engine's own saves is read as. */
	static String loadedClassName(final String savedName) {
		return currentClassName(classNameInFormat(savedName, NEWEST_FORMAT));
	}

	private static String currentClassName(final String savedName) {
		final String current = FORMER_CLASS_NAMES.get(savedName);
		return current != null ? current : savedName;
	}

	private static boolean isAnonymous(final Class<?> type) {
		return ANONYMOUS_NAME.matcher(type.getName()).matches();
	}

	/** Whether the saved field's class is one of the type's superclasses, not the type itself or a class it lost. */
	private static boolean declaredAbove(final Class<?> type, final String declaringClass) {
		for (Class<?> above = type.getSuperclass(); above != null; above = above.getSuperclass()) {
			if (above.getName().equals(declaringClass)) {
				return true;
			}
		}
		return false;
	}

	private static boolean declaresAny(final Class<?> type, final Collection<Field> fields) {
		for (final Field field : fields) {
			if (field.getDeclaringClass() == type) {
				return true;
			}
		}
		return false;
	}

	private static final java.util.regex.Pattern ANONYMOUS_NAME = java.util.regex.Pattern.compile(".*\\$\\d+(\\$.*)?");

	/** A field that moved from the saved class up into one of its superclasses, still unfilled; else null. */
	private static Field movedUp(final Class<?> type, final String savedClass, final String name,
			final Map<String, Field> current) {
		boolean above = false;
		for (Class<?> declaring = type; declaring != null; declaring = declaring.getSuperclass()) {
			if (above) {
				final Field field = current.get(declaring.getName() + "#" + name);
				if (field != null) {
					return field;
				}
			}
			else if (declaring.getName().equals(savedClass)) {
				above = true;
			}
		}
		return null;
	}

	/** The {@link SavedComponent} field of the saved class whose part now has a field of this name; else null. */
	private static Field componentHolding(final Class<?> type, final String savedClass, final String name) {
		for (final Field field : fieldsOf(type)) {
			if ((field.getAnnotation(SavedComponent.class) != null)
					&& field.getDeclaringClass().getName().equals(savedClass)
					&& (fieldNamed(field.getType(), name) != null)) {
				return field;
			}
		}
		return null;
	}

	private static Field fieldNamed(final Class<?> type, final String name) {
		for (final Field field : fieldsOf(type)) {
			if (field.getName().equals(name)) {
				return field;
			}
		}
		return null;
	}

	/** A primitive must stay the same primitive; a reference must still take what the old type held. */
	private static void checkTypeFits(final Field field, final String savedTypeName, final Class<?> savedPrimitive)
			throws IOException {
		final Class<?> type = field.getType();
		if (type.getName().equals(savedTypeName)) {
			return;
		}
		// Whole numbers whose width changed are read as saved and narrowed on the way in, refused if one does not fit;
		// a number that was whole and may have a fraction now is read as saved too.
		if (INTEGRAL_ARRAYS.containsKey(savedTypeName) ? INTEGRAL_ARRAYS.containsValue(type)
				: ((isIntegral(savedPrimitive) && isIntegral(type))
						|| ((savedPrimitive == int.class) && (type == float.class)))) {
			return;
		}
		// R8 merged libGDX's iterator classes in release builds and gave the shared field the type Object.
		if ("java.lang.Object".equals(savedTypeName) && field.getDeclaringClass().getName().startsWith("com.badlogic.gdx.")
				&& !type.isPrimitive()) {
			return;
		}
		if ((savedPrimitive == null) && !type.isPrimitive()) {
			final Class<?> savedType;
			try {
				final String currentName = currentClassName(savedTypeName);
				SavedClassNames.require(currentName);
				savedType = Class.forName(currentName, false, SavedObjectGraph.class.getClassLoader());
			}
			catch (final ClassNotFoundException exc) {
				throw new IOException("The saved type " + savedTypeName + " of " + field + " is gone", exc);
			}
			if (type.isAssignableFrom(savedType)) {
				return;
			}
		}
		throw new IOException(field + " was saved as " + savedTypeName);
	}

	/** What {@link ClassInfo#applyAddedFieldDefaults} puts in; null leaves the type's zero. */
	static Object defaultValue(final Field field) throws IOException {
		final Class<?> type = field.getType();
		final SavedDefault declared = field.getAnnotation(SavedDefault.class);
		if (declared != null) {
			return parseDefault(field, type, declared.value());
		}
		if (Modifier.isFinal(field.getModifiers())
				&& (Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type))) {
			return emptyContainer(field, type);
		}
		return null;
	}

	private static Object emptyContainer(final Field field, final Class<?> type) throws IOException {
		if (!type.isInterface() && !Modifier.isAbstract(type.getModifiers())) {
			try {
				final java.lang.reflect.Constructor<?> constructor = type.getDeclaredConstructor();
				constructor.setAccessible(true);
				return constructor.newInstance();
			}
			catch (final ReflectiveOperationException exc) {
				throw new IOException("No empty " + type.getName() + " for " + field + "; implement SavedAddedFields",
						exc);
			}
		}
		if (type.isAssignableFrom(ArrayList.class)) {
			return new ArrayList<>();
		}
		if (type.isAssignableFrom(HashSet.class)) {
			return new HashSet<>();
		}
		if (type.isAssignableFrom(ArrayDeque.class)) {
			return new ArrayDeque<>();
		}
		if (type.isAssignableFrom(HashMap.class)) {
			return new HashMap<>();
		}
		if (type.isAssignableFrom(TreeSet.class)) {
			return new TreeSet<>();
		}
		if (type.isAssignableFrom(TreeMap.class)) {
			return new TreeMap<>();
		}
		throw new IOException("No empty " + type.getName() + " for " + field + "; implement SavedAddedFields");
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static Object parseDefault(final Field field, final Class<?> type, final String text) throws IOException {
		if (!type.isPrimitive() && "null".equals(text)) {
			return null;
		}
		try {
			if ((type == int.class) || (type == Integer.class)) {
				return Integer.valueOf(text);
			}
			if ((type == float.class) || (type == Float.class)) {
				return Float.valueOf(text);
			}
			if ((type == boolean.class) || (type == Boolean.class)) {
				return Boolean.valueOf(text);
			}
			if ((type == long.class) || (type == Long.class)) {
				return Long.valueOf(text);
			}
			if ((type == double.class) || (type == Double.class)) {
				return Double.valueOf(text);
			}
			if ((type == short.class) || (type == Short.class)) {
				return Short.valueOf(text);
			}
			if ((type == byte.class) || (type == Byte.class)) {
				return Byte.valueOf(text);
			}
			if (((type == char.class) || (type == Character.class)) && (text.length() == 1)) {
				return text.charAt(0);
			}
			if (type == String.class) {
				return text;
			}
			if (type.isEnum()) {
				return Enum.valueOf((Class) type, text);
			}
		}
		catch (final IllegalArgumentException exc) {
			throw new IOException("Bad SavedDefault \"" + text + "\" on " + field, exc);
		}
		throw new IOException("SavedDefault does not fit " + field);
	}

	/**
	 * Saved objects come back without running constructors, which on both desktop and Android is available through
	 * the Unsafe class of the platform.
	 */
	private static final class ObjectAllocator {
		private static final Object UNSAFE;
		private static final java.lang.reflect.Method ALLOCATE;
		static {
			try {
				final Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
				final Field theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
				theUnsafe.setAccessible(true);
				UNSAFE = theUnsafe.get(null);
				ALLOCATE = unsafeClass.getMethod("allocateInstance", Class.class);
			}
			catch (final ReflectiveOperationException exc) {
				throw new ExceptionInInitializerError(exc);
			}
		}

		private static Object allocate(final Class<?> type) throws ReflectiveOperationException {
			if (Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type)) {
				return construct(type);
			}
			return ALLOCATE.invoke(UNSAFE, type);
		}

		/** The JDK collection underneath needs its own constructor; the subclass's fields are read over it after. */
		private static Object construct(final Class<?> type) throws ReflectiveOperationException {
			// They come in no order, and one that copies from its argument fails on the null it gets here.
			java.lang.reflect.Constructor<?> constructor = null;
			for (final java.lang.reflect.Constructor<?> declared : type.getDeclaredConstructors()) {
				if ((constructor == null) || (declared.getParameterCount() < constructor.getParameterCount())) {
					constructor = declared;
				}
			}
			constructor.setAccessible(true);
			final Class<?>[] parameters = constructor.getParameterTypes();
			final Object[] arguments = new Object[parameters.length];
			for (int i = 0; i < parameters.length; i++) {
				if (parameters[i].isPrimitive()) {
					arguments[i] = Array.get(Array.newInstance(parameters[i], 1), 0);
				}
			}
			return constructor.newInstance(arguments);
		}
	}
}
