package mpq;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import java.util.function.IntPredicate;

import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.junit.jupiter.api.Test;

import com.sun.management.ThreadMXBean;

/** Tables whose free entries a protector has filled, so that no chain of entries ends. */
class FilledHashTableTest {
	private static HashTable.Entry entry(final long hash, final int locale, final int block) {
		final HashTable.Entry entry = new HashTable.Entry();
		entry.hash = hash;
		entry.locale = (short) locale;
		entry.blockIndex = block;
		return entry;
	}

	private static int found(final HashTable table, final HashLookup name, final int blocks, final int locale,
			final IntPredicate usable) {
		try {
			return table.lookupBlock(name, blocks, locale, usable);
		}
		catch (final MPQException e) {
			return -1;
		}
	}

	/** The rule written down plainly: every entry from the place of the name to the first one never used. */
	private static int expected(final HashTable.Entry[] entries, final HashLookup name, final int blocks,
			final int locale, final IntPredicate usable) {
		int neutral = -1;
		int first = -1;
		for (int i = 0; i < entries.length; i++) {
			final HashTable.Entry entry = entries[(name.index + i) & (entries.length - 1)];
			if (entry.blockIndex == HashTable.BLOCK_EMPTY_ALWAYS) {
				break;
			}
			if ((entry.hash == name.hash) && (entry.blockIndex >= 0) && (entry.blockIndex < blocks)
					&& usable.test(entry.blockIndex)) {
				if ((entry.locale & 0xFFFF) == locale) {
					return entry.blockIndex;
				}
				neutral = (entry.locale == 0) && (neutral < 0) ? entry.blockIndex : neutral;
				first = first < 0 ? entry.blockIndex : first;
			}
		}
		return neutral >= 0 ? neutral : first;
	}

	@Test
	void theSameEntryIsFoundInALongChainAsInAShortOne() {
		final Random random = new Random(7);
		final HashLookup[] names = new HashLookup[40];
		for (int i = 0; i < names.length; i++) {
			names[i] = new HashLookup("file" + i);
		}
		final int[] locales = { 0, 0x407, 0x409, 0xFFFF };
		final IntPredicate usable = block -> (block % 7) != 0;
		int hits = 0;
		for (int round = 0; round < 300; round++) {
			final HashTable.Entry[] entries = new HashTable.Entry[256];
			final int free = round % 4;
			for (int i = 0; i < entries.length; i++) {
				final int kind = random.nextInt(100);
				entries[i] = entry(names[random.nextInt(names.length)].hash, locales[random.nextInt(locales.length)],
						kind < free ? HashTable.BLOCK_EMPTY_ALWAYS : kind < 10 ? HashTable.BLOCK_EMPTY_NOW
								: random.nextInt(300));
			}
			final HashTable table = new HashTable(entries);
			for (int again = 0; again < 2; again++) {
				for (final HashLookup name : names) {
					final int expected = expected(entries, name, 200, 0x409, usable);
					assertEquals(expected, found(table, name, 200, 0x409, usable));
					hits += expected >= 0 ? 1 : 0;
				}
			}
		}
		assertTrue(hits > 1000, "found " + hits);
	}

	/** Protected maps have tables of up to millions of entries, and the list of maps opens every map. */
	@Test
	void aLargeTableTakesNoMoreThanItsBytesTwice() throws Exception {
		final int entries = 1 << 20;
		final ByteBuffer archive = ByteBuffer.allocate(32 + (entries * 16) + 16).order(ByteOrder.LITTLE_ENDIAN);
		archive.put(new byte[] { 'M', 'P', 'Q', 0x1a }).putInt(32).putInt(archive.capacity()).putShort((short) 0)
				.putShort((short) 3).putInt(32).putInt(32 + (entries * 16)).putInt(entries).putInt(1);
		final SeekableInMemoryByteChannel channel = new SeekableInMemoryByteChannel(archive.array());
		final ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		final long before = threads.getThreadAllocatedBytes(thread);
		new MPQArchive(channel);
		final long taken = threads.getThreadAllocatedBytes(thread) - before;
		// an archive without a file, as this one, is loaded twice
		assertTrue(taken < (2 * entries * 34L), taken + " bytes");
	}

	@Test
	void aNameThatIsNotThereIsNotLookedForInTheWholeTable() {
		final Random random = new Random(3);
		final HashTable.Entry[] entries = new HashTable.Entry[1 << 16];
		for (int i = 0; i < entries.length; i++) {
			entries[i] = entry(random.nextLong(), 0, random.nextInt(5000));
		}
		final HashTable table = new HashTable(entries);
		final long before = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
		for (int i = 0; i < 20000; i++) {
			assertEquals(-1, found(table, new HashLookup("none" + i), 5000, 0x409, block -> true));
		}
		final long time = ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() - before;
		// a walk through the table for each takes some seconds
		assertTrue(time < 500_000_000L, "takes " + time + " ns");
	}
}
