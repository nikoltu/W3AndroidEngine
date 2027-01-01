package mpq;

import java.util.Arrays;
import java.util.BitSet;
import java.util.HashSet;
import java.util.Set;
import java.util.function.IntPredicate;

import mpq.data.HashTableEntry;

public class HashTable {
	public static final int BLOCK_EMPTY_ALWAYS = 0xFFFFFFFF;
	public static final int BLOCK_EMPTY_NOW = 0xFFFFFFFE;
	/** A lookup that has to look at more entries than this has the table indexed. */
	private static final int LONG_CHAIN = 64;
	/** Arrays instead of an object for each entry: protected maps have tables of hundreds of thousands. */
	private final long[] hashes;
	private final short[] locales;
	private final int[] blocks;
	private volatile Index index;
	
	/**
	 * Protectors fill the free entries of a large table, so that no probe chain ends and every name that is not there
	 * takes a look at the whole table. This finds the entries of a hash at once.
	 */
	private static final class Index {
		/** The first entry of the hashes with the same low bits, and for each entry the next of them; -1 for none. */
		private final int[] heads;
		private final int[] next;
		/** How many entries a chain has that begins here. */
		private final int[] chainLengths;
		
		private Index(long[] hashes, int[] blocks){
			int mask = blocks.length-1;
			heads = new int[blocks.length];
			next = new int[blocks.length];
			chainLengths = new int[blocks.length];
			Arrays.fill(heads, -1);
			for(int i = mask ; i >= 0 ; i-= 1){
				int head = (int) hashes[i] & mask;
				next[i] = heads[head];
				heads[head] = i;
			}
			// twice around, for the chains that go on at the start of the table
			int length = blocks.length;
			for(int i = 2 * mask + 1 ; i >= 0 ; i-= 1){
				length = blocks[i & mask] == BLOCK_EMPTY_ALWAYS ? 0 : Math.min(length + 1, blocks.length);
				chainLengths[i & mask] = length;
			}
		}
	}
	
	// raw constructor, assumes every entry is not null and the array is a power of 2
	public HashTable(Entry[] entries){
		this(entries.length);
		for(int i = 0 ; i < entries.length ; i+= 1) set(i, entries[i].hash, entries[i].locale, entries[i].blockIndex);
	}
	
	/** A table of a power of two of entries, each of which has to be set before the first lookup. */
	HashTable(int size){
		hashes = new long[size];
		locales = new short[size];
		blocks = new int[size];
	}
	
	void set(int position, long hash, short locale, int block){
		hashes[position] = hash;
		locales[position] = locale;
		blocks[position] = block;
	}
	
	public int lookupBlock(HashLookup what) throws MPQException{
		return lookupBlock(what, Integer.MAX_VALUE, 0, block -> true);
	}
	
	/**
	 * Looks a name up the way Warcraft III's Storm does: every entry of the probe chain with the name's hash is
	 * considered, not the first. Entries of deleted files and entries pointing past the block table are skipped, as are
	 * those whose block the archive does not take as a file; protectors fill the table with such decoys ahead of the
	 * real entry. Among the usable ones, the entry of the wanted locale is chosen, else the neutral one, else the first.
	 */
	public int lookupBlock(HashLookup what, int blockCount, int preferredLocale, IntPredicate usableBlock) throws MPQException{
		int mask = blocks.length-1;
		int index = what.index & mask;
		int neutral = -1;
		int first = -1;
		if(this.index != null) return lookupIndexed(this.index, what, blockCount, preferredLocale, usableBlock);
		int looked = 0;
		for(int pos = index ; ; ){
			int block = blocks[pos];
			if(block == BLOCK_EMPTY_ALWAYS) break;
			if(hashes[pos] == what.hash && block != BLOCK_EMPTY_NOW
					&& Integer.compareUnsigned(block, blockCount) < 0 && usableBlock.test(block)){
				int locale = locales[pos] & 0xFFFF;
				if(locale == preferredLocale) return block;
				if(locale == 0 && neutral < 0) neutral = block;
				if(first < 0) first = block;
			}
			pos = ( pos + 1 ) & mask;
			if(pos == index) break;
			if(++looked > LONG_CHAIN){
				Index made = new Index(hashes, blocks);
				this.index = made;
				return lookupIndexed(made, what, blockCount, preferredLocale, usableBlock);
			}
		}
		if(neutral >= 0) return neutral;
		if(first >= 0) return first;
		throw MPQException.LOOKUP_NOT_FOUND;
	}
	
	/** The same choice; the entries of the hash come in the order of the table, so the way to each from the start counts. */
	private int lookupIndexed(Index table, HashLookup what, int blockCount, int preferredLocale, IntPredicate usableBlock) throws MPQException{
		int mask = blocks.length-1;
		int start = what.index & mask;
		int best = -1;
		int bestRank = 3;
		int bestWay = 0;
		for(int pos = table.heads[(int) what.hash & mask] ; pos >= 0 ; pos = table.next[pos]){
			int block = blocks[pos];
			int way = (pos - start) & mask;
			if(hashes[pos] != what.hash || way >= table.chainLengths[start] || block == BLOCK_EMPTY_NOW
					|| Integer.compareUnsigned(block, blockCount) >= 0) continue;
			int locale = locales[pos] & 0xFFFF;
			int rank = locale == preferredLocale ? 0 : locale == 0 ? 1 : 2;
			if((rank < bestRank || rank == bestRank && way < bestWay) && usableBlock.test(block)){
				best = block;
				bestRank = rank;
				bestWay = way;
			}
		}
		if(best >= 0) return best;
		throw MPQException.LOOKUP_NOT_FOUND;
	}
	
	/** Whether an entry leads to a usable block. */
	public boolean hasBlock(int blockCount, IntPredicate usableBlock){
		for(int block : blocks)
			if(Integer.compareUnsigned(block, blockCount) < 0 && usableBlock.test(block)) return true;
		return false;
	}
	
	/** How many names have an entry a lookup can find: not empty, within the block table and of a usable block. */
	public int countNames(int blockCount, IntPredicate usableBlock){
		Set<Long> names = new HashSet<>();
		for(int i = 0 ; i < blocks.length ; i+= 1)
			if(blocks[i] != BLOCK_EMPTY_ALWAYS && blocks[i] != BLOCK_EMPTY_NOW
					&& Integer.compareUnsigned(blocks[i], blockCount) < 0 && usableBlock.test(blocks[i]))
				names.add(hashes[i]);
		return names.size();
	}
	
	/** The usable blocks an entry leads to, whatever its name. */
	public BitSet blocks(int blockCount, IntPredicate usableBlock){
		BitSet found = new BitSet();
		for(int block : blocks)
			if(block != BLOCK_EMPTY_ALWAYS && block != BLOCK_EMPTY_NOW
					&& Integer.compareUnsigned(block, blockCount) < 0 && usableBlock.test(block))
				found.set(block);
		return found;
	}
	
	/*public static int lookupBlock(Entry[] hashtable, byte[] file) throws FileNotFoundException{
		int mask = hashtable.length-1;
		int index = Cryption.HashString(file, Cryption.MPQ_HASH_TABLE_OFFSET) & mask;
		long hash = Cryption.HashString(file, Cryption.MPQ_HASH_NAME_A) & 0xFFFFFFFFL | (long)Cryption.HashString(file, Cryption.MPQ_HASH_NAME_B)<<32;
		for(int pos = index ; ; ){
			Entry temp = hashtable[pos];
			if(temp.getBlockIndex() == BLOCK_EMPTY_ALWAYS) break;
			if(temp.getHash() == hash) return temp.getBlockIndex();
			pos = ( pos + 1 ) & mask;
			if(pos == index) break;
		}
		throw new FileNotFoundException("hash not in hashtable");
	}*/
	
	/*public static int lookupBlock(Entry[] hashtable, String file) throws FileNotFoundException{
		return  lookupBlock(hashtable, Cryption.stringToHashable(file));
	}*/
		
	// entry is an internal data type and as such performs no safety checks
	public static class Entry{
		public long hash;
		public short locale;
		public short platform;
		public int blockIndex;
		
		// raw constructor
		public Entry(){
		}
		
		public Entry(HashTableEntry source){
			hash = source.getHash();
			locale = source.getLocale();
			platform = source.getPlatform();
			blockIndex = source.getBlockIndex();
		}

		public long getHash() {
			return hash;
		}

		public short getLocale() {
			return locale;
		}

		public short getPlatform() {
			return platform;
		}

		public int getBlockIndex() {
			return blockIndex;
		}

		
	}
}
