package com.etheller.warsmash.parsers.lua;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ObjIntConsumer;

import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;

/**
 * What each number names that {@link LuaHandles} gave, from 1 on. A script may still hold the number of a destroyed
 * object and ask for the id the object had, so no number is ever forgotten, and a long game destroys hundreds of
 * thousands: once all of a page are destroyed, one or two bytes are kept of each.
 */
final class LuaHandleNumbers {
	/** Saved games have their numbers in pages of this size. */
	private static final int PAGE_BITS = 6;
	private static final int PAGE_SIZE = 1 << PAGE_BITS;

	private static final class Page {
		/** Null for a packed page. */
		private HandleJassValue[] values = new HandleJassValue[PAGE_SIZE];
		/** The handle id each destroyed object had; null while there is none, and for a packed page. */
		private int[] ids;
		private byte[] packed;
		private int destroyed;
	}

	private Page[] pages = new Page[4];
	private int count;
	/** One null handle per type stands for the objects of that type that were destroyed; packed pages name its place. */
	private final List<HandleJassValue> nullHandles = new ArrayList<>();
	private final Map<HandleJassType, Integer> typePlaces = new IdentityHashMap<>();

	int size() {
		return this.count;
	}

	int add(final HandleJassValue handle) {
		final int index = this.count++;
		final int place = index >> PAGE_BITS;
		if (place == this.pages.length) {
			this.pages = Arrays.copyOf(this.pages, place * 2);
		}
		if (this.pages[place] == null) {
			this.pages[place] = new Page();
		}
		this.pages[place].values[index & (PAGE_SIZE - 1)] = handle;
		return this.count;
	}

	private boolean isGiven(final long number) {
		return (number >= 1) && (number <= this.count);
	}

	/** The handle of an object that is not destroyed, or null. */
	HandleJassValue held(final long number) {
		if (!isGiven(number)) {
			return null;
		}
		final int index = (int) number - 1;
		final HandleJassValue[] values = this.pages[index >> PAGE_BITS].values;
		final HandleJassValue handle = values == null ? null : values[index & (PAGE_SIZE - 1)];
		return (handle == null) || (handle.getJavaValue() == null) ? null : handle;
	}

	/** As {@link #held}, but a null handle of its type for a destroyed object; null for a number that was not given. */
	HandleJassValue handleOf(final long number) {
		if (!isGiven(number)) {
			return null;
		}
		final int index = (int) number - 1;
		final Page page = this.pages[index >> PAGE_BITS];
		return page.values != null ? page.values[index & (PAGE_SIZE - 1)]
				: this.nullHandles.get((int) unpacked(page.packed, index & (PAGE_SIZE - 1)));
	}

	/** The handle id the destroyed object of the number had, 0 if it had none or is not destroyed. */
	int destroyedId(final long number) {
		if (!isGiven(number)) {
			return 0;
		}
		final int index = (int) number - 1;
		final Page page = this.pages[index >> PAGE_BITS];
		if (page.packed != null) {
			return (int) (unpacked(page.packed, index & (PAGE_SIZE - 1)) >> 32);
		}
		return page.ids == null ? 0 : page.ids[index & (PAGE_SIZE - 1)];
	}

	/** The last number of a destroyed object with the handle id, 0 for none. Looks through all. */
	int lastDestroyedWith(final int handleId) {
		for (int place = (this.count - 1) >> PAGE_BITS; place >= 0; place--) {
			final Page page = this.pages[place];
			final int[] ids = page.packed != null ? open(page.packed, null) : page.ids;
			for (int i = PAGE_SIZE - 1; (ids != null) && (i >= 0); i--) {
				if (ids[i] == handleId) {
					return (place << PAGE_BITS) + i + 1;
				}
			}
		}
		return 0;
	}

	/** Another handle for a number whose object is not destroyed. */
	void set(final int number, final HandleJassValue handle) {
		this.pages[(number - 1) >> PAGE_BITS].values[(number - 1) & (PAGE_SIZE - 1)] = handle;
	}

	void destroy(final int number, final int handleId) {
		final Page page = this.pages[(number - 1) >> PAGE_BITS];
		final int index = (number - 1) & (PAGE_SIZE - 1);
		page.values[index] = this.nullHandles.get(placeOf(page.values[index].getType()));
		if (page.ids == null) {
			page.ids = new int[PAGE_SIZE];
		}
		page.ids[index] = handleId;
		if (++page.destroyed == PAGE_SIZE) {
			pack(page);
		}
	}

	/** The number names an object again. */
	void revive(final int number, final HandleJassValue handle) {
		final Page page = this.pages[(number - 1) >> PAGE_BITS];
		if (page.packed != null) {
			page.values = new HandleJassValue[PAGE_SIZE];
			page.ids = open(page.packed, page.values);
			page.packed = null;
		}
		page.values[(number - 1) & (PAGE_SIZE - 1)] = handle;
		page.ids[(number - 1) & (PAGE_SIZE - 1)] = 0;
		page.destroyed--;
	}

	/** Every object that is not destroyed with its number, in the order of the numbers. */
	void forEachHeld(final ObjIntConsumer<HandleJassValue> action) {
		for (int place = 0; (place << PAGE_BITS) < this.count; place++) {
			final HandleJassValue[] values = this.pages[place].values;
			for (int i = 0; (values != null) && (i < PAGE_SIZE); i++) {
				if ((values[i] != null) && (values[i].getJavaValue() != null)) {
					action.accept(values[i], (place << PAGE_BITS) + i + 1);
				}
			}
		}
	}

	interface DestroyedNumber {
		void accept(int number, int handleId);
	}

	/** Every number of a destroyed object with the handle id it had, in the order of the numbers. */
	void forEachDestroyed(final DestroyedNumber action) {
		for (int place = 0; (place << PAGE_BITS) < this.count; place++) {
			final Page page = this.pages[place];
			final int[] ids = page.packed != null ? open(page.packed, null) : page.ids;
			for (int i = 0; (ids != null) && (i < PAGE_SIZE) && ((place << PAGE_BITS) + i < this.count); i++) {
				if ((page.packed != null) || (page.values[i].getJavaValue() == null)) {
					action.accept((place << PAGE_BITS) + i + 1, ids[i]);
				}
			}
		}
	}

	private int placeOf(final HandleJassType type) {
		Integer place = this.typePlaces.get(type);
		if (place == null) {
			place = this.nullHandles.size();
			this.nullHandles.add(new HandleJassValue(type, null));
			this.typePlaces.put(type, place);
		}
		return place;
	}

	/** Of each number the place of its type, and how far its id is from the one before unless it is the next. */
	private void pack(final Page page) {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream(PAGE_SIZE * 2);
		int last = 0;
		for (int i = 0; i < PAGE_SIZE; i++) {
			final int step = page.ids[i] - last;
			last = page.ids[i];
			write(bytes, (placeOf(page.values[i].getType()) << 1) | (step == 1 ? 0 : 1));
			if (step != 1) {
				write(bytes, (step << 1) ^ (step >> 31));
			}
		}
		page.packed = bytes.toByteArray();
		page.values = null;
		page.ids = null;
	}

	private static void write(final ByteArrayOutputStream bytes, final int value) {
		int rest = value;
		while ((rest & ~0x7F) != 0) {
			bytes.write((rest & 0x7F) | 0x80);
			rest >>>= 7;
		}
		bytes.write(rest);
	}

	/** The id in the upper half, the place of the type in the lower one. */
	private static long unpacked(final byte[] packed, final int index) {
		int at = 0;
		int id = 0;
		int type = 0;
		for (int i = 0; i <= index; i++) {
			type = read(packed, at);
			at = after(packed, at);
			if ((type & 1) == 0) {
				id++;
			}
			else {
				final int step = read(packed, at);
				at = after(packed, at);
				id += (step >>> 1) ^ -(step & 1);
			}
		}
		return ((long) id << 32) | (type >>> 1);
	}

	private static int read(final byte[] packed, final int from) {
		int value = 0;
		int at = from;
		int shift = 0;
		while (packed[at] < 0) {
			value |= (packed[at++] & 0x7F) << shift;
			shift += 7;
		}
		return value | (packed[at] << shift);
	}

	private static int after(final byte[] packed, final int from) {
		int at = from;
		while (packed[at] < 0) {
			at++;
		}
		return at + 1;
	}

	/** The ids of a packed page; its null handles go into the list, if there is one. */
	private int[] open(final byte[] packed, final HandleJassValue[] values) {
		final int[] ids = new int[PAGE_SIZE];
		for (int i = 0; i < PAGE_SIZE; i++) {
			final long both = unpacked(packed, i);
			ids[i] = (int) (both >> 32);
			if (values != null) {
				values[i] = this.nullHandles.get((int) both);
			}
		}
		return ids;
	}

	/** Of the pages that are not packed: the handle of each number, a null handle of its type for a destroyed object. */
	List<HandleJassValue> openHandles() {
		final List<HandleJassValue> handles = new ArrayList<>();
		for (int i = 0; i < this.count; i++) {
			final Page page = this.pages[i >> PAGE_BITS];
			if (page.packed == null) {
				handles.add(page.values[i & (PAGE_SIZE - 1)]);
			}
		}
		return handles;
	}

	/** The handle ids of the destroyed objects that {@link #openHandles} has the types of, at the same places. */
	int[] openIds() {
		final int[] ids = new int[this.count];
		int found = 0;
		for (int i = 0; i < this.count; i++) {
			final Page page = this.pages[i >> PAGE_BITS];
			if (page.packed == null) {
				ids[found++] = page.ids == null ? 0 : page.ids[i & (PAGE_SIZE - 1)];
			}
		}
		return Arrays.copyOf(ids, found);
	}

	/** The packed pages, null where a page is not packed. */
	byte[][] packedPages() {
		final byte[][] packed = new byte[(this.count + PAGE_SIZE - 1) >> PAGE_BITS][];
		for (int i = 0; i < packed.length; i++) {
			packed[i] = this.pages[i].packed;
		}
		return packed;
	}

	/** The types packed pages name by their place. */
	List<HandleJassType> types() {
		final List<HandleJassType> types = new ArrayList<>();
		this.nullHandles.forEach(handle -> types.add(handle.getType()));
		return types;
	}

	/** @param packed null in saves from before pages were packed, which name the handles of all numbers */
	void restore(final List<HandleJassValue> handles, final int[] ids, final byte[][] packed,
			final List<HandleJassType> types) {
		this.pages = new Page[4];
		this.count = 0;
		this.nullHandles.clear();
		this.typePlaces.clear();
		if (types != null) {
			types.forEach(this::placeOf);
		}
		int next = 0;
		for (int place = 0; (next < handles.size()) || ((packed != null) && (place < packed.length)); place++) {
			if ((packed != null) && (place < packed.length) && (packed[place] != null)) {
				if (place == this.pages.length) {
					this.pages = Arrays.copyOf(this.pages, place * 2);
				}
				final Page page = new Page();
				page.values = null;
				page.packed = packed[place];
				page.destroyed = PAGE_SIZE;
				this.pages[place] = page;
				this.count += PAGE_SIZE;
				continue;
			}
			final int first = next;
			for (int i = 0; (i < PAGE_SIZE) && (next < handles.size()); i++, next++) {
				add(handles.get(next));
			}
			final int start = place << PAGE_BITS;
			for (int i = first; i < next; i++) {
				if (handles.get(i).getJavaValue() == null) {
					destroy(start + (i - first) + 1, (ids != null) && (i < ids.length) ? ids[i] : 0);
				}
			}
		}
	}
}
