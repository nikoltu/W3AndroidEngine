package mpq;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SeekableByteChannel;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import mpq.compression.Compression;
import mpq.data.BlockTableEntry;
import mpq.data.FileHeader;
import mpq.data.HashTableEntry;
import mpq.data.ArchiveHeader;
import mpq.data.RawArrays;
import mpq.data.UserDataHeader;
import mpq.util.Cryption;

import com.etheller.warsmash.util.Log;

public class MPQArchive {	
	private long archiveOffset;
	private short blockShift;
	private HashTable hashTable;
	private BlockTable blockTable;
	private short version;
	private long archiveSize;
	private boolean packedTables;
	private boolean sectorChecksumsTold;
	
	/** The locale a file is read in when an archive holds it for several; Storm is told the language of the game. */
	private static volatile int preferredLocale = 0x409;
	
	public static void setPreferredLocale(int locale){
		preferredLocale = locale & 0xFFFF;
	}
	
	public static int getPreferredLocale(){
		return preferredLocale;
	}
	
	// bytes of an archive header read at once: past the 8 of the identifier and size, enough for every format version
	private static final int HEADER_READ = 256;
	private static final int MAX_TABLE_ENTRIES = 1 << 22;
	// the size a header of the fourth format version says of itself
	private static final int WHOLE_HEADER_SIZE = 208;
	// how many headers are tried after one that leads to no file; a file made of headers would be tried for ever
	private static final int MOST_HEADERS = 16;
	// the most read at once while the header is looked for, a multiple of the 512 bytes it is aligned to
	private static final int MAX_SEARCH_WINDOW = 1 << 16;
	// how far into a channel headers are looked for: archives start theirs in the first blocks, with little junk ahead,
	// and a file of 300 MB that is none would take a slow card half a minute
	private static final int MAX_SEARCH = 1 << 24;
	
	// how much of a header has to be right, see readHeaderAt
	private static final int WHOLE_TABLES = 0;
	private static final int ANY_BLOCK_COUNT = 1;
	private static final int ANY_TABLES = 2;
	private static final int OFF_THE_GRID = 3;
	
	private static boolean readFully(SeekableByteChannel in, long position, ByteBuffer buffer) throws IOException{
		in.position(position);
		while( buffer.hasRemaining() )
			if( in.read(buffer) == -1 )
				return false;
		return true;
	}
	
	/**
	 * Reads the archive header at an offset, or null when the bytes there are not one. Storm takes any 512 byte aligned
	 * "MPQ" without asking more of it, and protectors place bogus ones ahead of the real one; so the table
	 * positions and sizes of a candidate have to fit in the channel. A block count that does not is only taken when no
	 * other header is found: a protector raises it in the real one, too.
	 */
	private ArchiveHeader readHeaderAt(SeekableByteChannel in, long offset, long size, int check) throws IOException{
		ByteBuffer id = ByteBuffer.allocate(FileHeader.STRUCT_SIZE);
		FileHeader header = new FileHeader(id);
		if( !readFully(in, offset, id) ) return null;
		if( header.getIdentifierInt() != FileHeader.ARCHIVE_IDENTIFIER_INT ) return null;
		
		// the size field is not trusted: protectors set it to 2 MB or to garbage, and Storm reads a fixed structure
		ByteBuffer buffer = ByteBuffer.allocate(HEADER_READ);
		ArchiveHeader archiveheader = new ArchiveHeader(buffer);
		in.position(offset + FileHeader.STRUCT_SIZE);
		while( buffer.hasRemaining() )
			if( in.read(buffer) == -1 )
				break;
		if( buffer.position() < ArchiveHeader.STRUCT_SIZE_V1 ) return null;
		
		if( check != ANY_TABLES ){
			long hashPosition = (long) archiveheader.getHashTablePosition() & 0xFFFFFFFFL;
			long blockPosition = (long) archiveheader.getBlockTablePosition() & 0xFFFFFFFFL;
			int hashCount = archiveheader.getHashTableSize();
			int blockCount = archiveheader.getBlockTableSize();
			if( hashCount <= 0 || hashCount > MAX_TABLE_ENTRIES || (hashCount & hashCount - 1) != 0 ) return null;
			if( offset + hashPosition + (long) hashCount * HashTableEntry.STRUCT_SIZE > size ) return null;
			if( check == ANY_BLOCK_COUNT && offset + blockPosition >= size ) return null;
			if( check == WHOLE_TABLES && (blockCount < 0 || blockCount > MAX_TABLE_ENTRIES) ) return null;
			if( check == WHOLE_TABLES && offset + blockPosition + (long) blockCount * BlockTableEntry.STRUCT_SIZE > size ) return null;
		}
		packedTables = header.getHeaderSize() == WHOLE_HEADER_SIZE;
		return archiveheader;
	}
	
	// no identifier stands here or after: half a download is searched to its end once and not for every kind of header
	private long noIdentifierFrom = Long.MAX_VALUE;
	
	// the first offset at which an identifier of either kind stands, or -1 when there is none
	private long firstIdentifier(SeekableByteChannel in, long start, long size) throws IOException{
		// most archives start with theirs: the window is small at first
		int length = 512;
		ByteBuffer window = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
		for( long offset = start ; offset < noIdentifierFrom && offset < MAX_SEARCH && offset + FileHeader.STRUCT_SIZE <= size ; offset+= length ){
			if( offset > start && length < MAX_SEARCH_WINDOW ){
				length = MAX_SEARCH_WINDOW;
				window = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
			}
			window.clear();
			readFully(in, offset, window);
			for( int at = 0 ; at + FileHeader.STRUCT_SIZE <= window.position() ; at+= 512 ){
				int identifier = window.getInt(at);
				if( identifier == FileHeader.ARCHIVE_IDENTIFIER_INT || identifier == FileHeader.USERDATA_IDENTIFIER_INT ) return offset + at;
			}
		}
		noIdentifierFrom = Math.min(noIdentifierFrom, start);
		return -1;
	}
	
	// locates the archive header from within a SeekableByteChannel
	private ArchiveHeader locateArchive(SeekableByteChannel in) throws IOException, MPQException{
		long size = in.size();
		long start = firstIdentifier(in, in.position() & ~(512 - 1), size);
		if( start < 0 ) throw new MPQException("channel does not contain a MPQ archive");
		ArchiveHeader archiveheader = locateArchive(in, start, size, WHOLE_TABLES);
		if( archiveheader == null ) archiveheader = locateArchive(in, start, size, ANY_BLOCK_COUNT);
		if( archiveheader == null ) archiveheader = locateArchive(in, start, size, OFF_THE_GRID);
		// no candidate passed: use the first identifier as before, and let loading its tables report what is wrong
		if( archiveheader == null ) archiveheader = locateArchive(in, start, size, ANY_TABLES);
		if( archiveheader == null ) throw new MPQException("channel does not contain a MPQ archive");
		return archiveheader;
	}
	
	private ArchiveHeader locateArchive(SeekableByteChannel in, long start, long size, int check) throws IOException{
		ByteBuffer id = ByteBuffer.allocate(FileHeader.STRUCT_SIZE);
		FileHeader header = new FileHeader(id);
		
		// look for a header at every 512 bytes: the first that holds a plausible archive is the one
		for( long offset = start ; offset >= 0 ; offset = firstIdentifier(in, offset + 512, size) ){
			id.clear();
			if( !readFully(in, offset, id) ) break;
			int identifier = header.getIdentifierInt();
			if( identifier == FileHeader.ARCHIVE_IDENTIFIER_INT ){
				ArchiveHeader archiveheader = readHeaderAt(in, offset, size, check == OFF_THE_GRID ? ANY_BLOCK_COUNT : check);
				if( archiveheader != null ){
					archiveOffset = offset;
					return archiveheader;
				}
			// a user data header names where the archive header is, but a decoy one names something else
			}else if( check != ANY_TABLES && identifier == FileHeader.USERDATA_IDENTIFIER_INT ){
				ByteBuffer pointer = ByteBuffer.allocate(UserDataHeader.STRUCT_SIZE).order(ByteOrder.LITTLE_ENDIAN);
				if( !readFully(in, offset + FileHeader.STRUCT_SIZE, pointer) ) continue;
				long target = offset + ((long) pointer.getInt(0) & 0xFFFFFFFFL);
				if( target <= offset || target + FileHeader.STRUCT_SIZE > size ) continue;
				// Storm looks at every 512 bytes only: a header elsewhere is a decoy while there is one where it looks
				if( (target & 512 - 1) != 0 && check != OFF_THE_GRID ) continue;
				ArchiveHeader archiveheader = readHeaderAt(in, target, size, check == OFF_THE_GRID ? ANY_BLOCK_COUNT : check);
				if( archiveheader != null ){
					archiveOffset = target;
					return archiveheader;
				}
			}
		}
		return null;
	}
	
	// the bytes a table is stored in; a size that is none is junk of a protector in a field the game does not know
	private static int storedSize(long named, int size){
		return named > 0 && named < size ? (int) named : size;
	}
	
	private static ByteBuffer unpackTable(ByteBuffer stored, int size) throws MPQException{
		ByteBuffer table = new Compression().blockDecompress2(stored, -size);
		if( table.remaining() != size ) throw new MPQException("table unpacks to " + table.remaining() + " bytes instead of " + size);
		return table;
	}
	
	// 
	private void deserializeHashTable(SeekableByteChannel in, ArchiveHeader archiveheader) throws IOException, MPQException{
		// *** deserialize header
		// version 1
		long htoffset = (long) archiveheader.getHashTablePosition() & 0xFFFFFFFFL;
		int htsize = archiveheader.getHashTableSize();
		int rsize = htsize * HashTableEntry.STRUCT_SIZE;
		// version 2; the high bits only matter in a channel that is larger than 32 bits reach, protectors fill them with junk
		if( version >= 1 && in.size() > 0xFFFFFFFFL ){
			htoffset|= ((long) archiveheader.getHashTablePositionHigh() & 0xFFFFL) << 32;
		}
		// version 3
		int csize;
		if( version >= 3 && packedTables ){
			csize = storedSize(archiveheader.getHashTableSizeCompressed(), rsize);
		}else{
			csize = rsize;
		}
		
		// *** validate hashtable
		// no hashtable to load
		if( htoffset == 0 ){
			hashTable = null;
			return;
		// hashtable size not power of 2
		}else if( htsize <= 0 || htsize > MAX_TABLE_ENTRIES || (htsize & htsize - 1) != 0 )
			throw new MPQException("hashtable size must be a power of two from 1 to " + MAX_TABLE_ENTRIES + " ( was " + htsize + " )");
		else if( csize > in.size() || rsize / Compression.HIGHEST_RATIO > csize )
			throw new MPQException("hashtable of " + htsize + " entries is larger than the file");
		
		// *** read MPQ archive hashtable
		ByteBuffer buffer = ByteBuffer.allocate(rsize);
		buffer.limit(csize);
		in.position(htoffset + archiveOffset);
		while( buffer.hasRemaining() )
			if( in.read(buffer) == -1 )
				break;
		buffer.rewind();
		
		// *** decrypt hashtable
		Cryption.decryptData(buffer, buffer, Cryption.KEY_HASH_TABLE);
		
		// *** decompress hashtable
		if( csize < rsize ) buffer = unpackTable(buffer, rsize);
		
		// *** deserialize hashtable
		HashTable table = new HashTable(htsize);
		// a view of a HashTableEntry for each entry took more memory than the table
		buffer.order(ByteOrder.LITTLE_ENDIAN);
		for( int i = 0, at = buffer.position() ; i < htsize ; i+= 1, at+= HashTableEntry.STRUCT_SIZE )
			table.set(i, buffer.getLong(at), buffer.getShort(at + 8), buffer.getInt(at + 12));
		hashTable = table;
	}
	
	private void deserializeBlockTable(SeekableByteChannel in, ArchiveHeader archiveheader) throws IOException, MPQException{
		// *** deserialize header
		// version 1
		long btoffset = (long) archiveheader.getBlockTablePosition() & 0xFFFFFFFFL;
		int btsize = archiveheader.getBlockTableSize();
		int rsize = btsize * BlockTableEntry.STRUCT_SIZE;
		// version 2
		long hbtoffset;
		int rhsize;
		if( version >= 1 && in.size() > 0xFFFFFFFFL ){
			hbtoffset = archiveheader.getHighBlockTablePosition();
			rhsize = btsize * 2;
			btoffset|= ((long) archiveheader.getBlockTablePositionHigh() & 0xFFFFL) << 32;
		}else{
			hbtoffset = 0;
			rhsize = 0;
		}
		// version 4
		int csize;
		int chsize;
		if( version >= 3 && packedTables ){
			csize = storedSize(archiveheader.getBlockTableSizeCompressed(), rsize);
			chsize = storedSize(archiveheader.getHighBlockTableSizeCompressed(), rhsize);
		}else{
			csize = rsize;
			chsize = rhsize;
		}
		
		// *** validate blocktable
		// no blocktable to load
		if( btoffset == 0 ){
			blockTable = null;
			return;
		// blocktable size clamp
		}else if( btsize > 1 << 20 || btsize < 0 ){
			Log.warn("blocktable is stupidly large ( " + btsize + " ) so was clamped to " + (1 << 20));
			btsize = 1 << 20;
			rsize = btsize * BlockTableEntry.STRUCT_SIZE;
			rhsize = rhsize == 0 ? 0 : btsize * 2;
			csize = rsize;
			chsize = rhsize;
		}
		
		// a table the file has no room for: protectors claim more blocks than there are
		if( csize == rsize ){
			long room = Math.max(0, in.size() - (btoffset + archiveOffset)) / BlockTableEntry.STRUCT_SIZE;
			if( btsize > room ){
				btsize = (int) room;
				rsize = btsize * BlockTableEntry.STRUCT_SIZE;
				csize = rsize;
				rhsize = rhsize == 0 ? 0 : btsize * 2;
				chsize = rhsize;
			}
		}else if( rsize / Compression.HIGHEST_RATIO > csize )
			throw new MPQException("blocktable of " + btsize + " entries is larger than its bytes unpack to");
		
		// *** read MPQ archive blocktable
		ByteBuffer buffer = ByteBuffer.allocate(rsize);
		buffer.limit(csize);
		in.position(btoffset + archiveOffset);
		while( buffer.hasRemaining() )
			if( in.read(buffer) == -1 )
				break;
		buffer.rewind();
		
		// *** decrypt blocktable
		Cryption.decryptData(buffer, buffer, Cryption.KEY_BLOCK_TABLE);
		
		// *** decompress blocktable
		if( csize < rsize ) buffer = unpackTable(buffer, rsize);
		
		// *** deserialize blocktable
		BlockTable.Entry[] entries = new BlockTable.Entry[btsize];
		BlockTableEntry btentry = new BlockTableEntry();
		for( int i = 0 ; i < btsize ; i+= 1 ){
			btentry.move(buffer);
			BlockTable.Entry tempentry = new BlockTable.Entry();
			tempentry.filePosition = (long) btentry.getFilePosition() & 0xFFFFFFFFL;
			tempentry.compressedSize = btentry.getCompressedSize();
			tempentry.fileSize = btentry.getFileSize();
			tempentry.flags = btentry.getFlags();
			entries[i] = tempentry;
			buffer.position(buffer.position() + BlockTableEntry.STRUCT_SIZE);
		}
		
		// *** add high blocktable
		if( hbtoffset > 0 ){
			// read MPQ archive high blocktable
			buffer = ByteBuffer.allocate(rhsize);
			buffer.limit(chsize);
			in.position(hbtoffset + archiveOffset);
			while( buffer.hasRemaining() )
				if( in.read(buffer) == -1 )
					break;
			buffer.rewind();
			
			// decompress high blocktable
			if( chsize < rhsize ) buffer = unpackTable(buffer, rhsize);
			
			// deserialize high blocktable
			short[] highposarray = RawArrays.getShortArray(buffer);
			for( int i = 0 ; i < btsize ; i+= 1 ){
				entries[i].filePosition|= ((long) highposarray[i] & 0xFFFFL) << 32;
			}
		}
		blockTable = new BlockTable(entries);
	}
	
	public void loadArchive(SeekableByteChannel in, boolean fold) throws IOException, MPQException{
		// *** find archive header
		ArchiveHeader archiveheader = locateArchive(in);
		load(in, archiveheader, fold);
		if( hasFile() ) return;
		
		// A copy of the true header ahead of it says where tables would be, and there are none. An archive that has no
		// file at all stays the one that was found.
		long emptyOffset = archiveOffset;
		boolean emptyPacked = packedTables;
		long size = in.size();
		long next = firstIdentifier(in, emptyOffset + 512, size);
		for( int tried = 0 ; next >= 0 && tried < MOST_HEADERS ; tried+= 1 ){
			ArchiveHeader other = locateArchive(in, next, size, ANY_BLOCK_COUNT);
			if( other == null ) break;
			try{
				load(in, other, fold);
				if( hasFile() ) return;
			}catch( MPQException e ){
				// a false header, too
			}
			next = firstIdentifier(in, archiveOffset + 512, size);
		}
		archiveOffset = emptyOffset;
		packedTables = emptyPacked;
		load(in, archiveheader, fold);
	}
	
	// whether a lookup can find anything
	public boolean hasFile(){
		return hashTable != null && blockTable != null && hashTable.hasBlock(blockTable.size(), this::isFileBlock);
	}
	
	private void load(SeekableByteChannel in, ArchiveHeader archiveheader, boolean fold) throws IOException, MPQException{
		// *** deserialize archive globals
		archiveSize = (long) archiveheader.getArchiveSize() & 0xFFFFFFFFL;
		// force old allows support for Warcraft III archives with corrupted version field (not 0)
		if( fold ) version = 0;
		else version = archiveheader.getFormatVersion();
		blockShift = archiveheader.getBlockSize();
		if( version >= 2 ) archiveSize = archiveheader.getArchiveSizeLong();
		
		// *** deserialize archive components
		deserializeHashTable(in, archiveheader);
		deserializeBlockTable(in, archiveheader);
		if( version >= 2 ) Log.warn("het and bet tables not supported");
	}
	
	/** Told once for an archive: a map may have them on each of its files. */
	void sectorChecksumsNotRead(){
		if( !sectorChecksumsTold ){
			sectorChecksumsTold = true;
			Log.warn("block sector CRC reading currently not supported");
		}
	}
	
	public MPQArchive(SeekableByteChannel in) throws MPQException, IOException{
		loadArchive(in, false);
	}
	
	public MPQArchive(){
	}
	
	public long getArchiveOffset() {
		return archiveOffset;
	}

	public short getBlockShift() {
		return blockShift;
	}

	public short getVersion() {
		return version;
	}

	public boolean isOffsetInArchive(long offset){
		return offset >= 0 && offset <= archiveSize;
	}
	
	public boolean isPositionInArchive(long position){
		return isOffsetInArchive(position - archiveOffset);
	}
	
	// a block is a file when it exists and is not a deletion marker; Storm opens nothing else
	private boolean isFileBlock(int block){
		int flags = blockTable.lookupEntry(block).flags;
		return (flags & BlockTable.FLAG_EXISTS) != 0 && (flags & BlockTable.FLAG_DELETE_MARKER) == 0;
	}
	
	/** How many files the archive has, one in several locales counted once. */
	public int countFiles(){
		if( hashTable == null || blockTable == null ) return 0;
		return hashTable.countNames(blockTable.size(), this::isFileBlock);
	}
	
	/** The files that read without their names, which only the key of an encrypted one is made of. */
	public List<ArchivedFile> filesWithoutNames(){
		List<ArchivedFile> files = new ArrayList<>();
		if( hashTable == null || blockTable == null ) return files;
		BitSet blocks = hashTable.blocks(blockTable.size(), this::isFileBlock);
		for( int block = blocks.nextSetBit(0) ; block >= 0 ; block = blocks.nextSetBit(block + 1) ){
			BlockTable.Entry entry = blockTable.lookupEntry(block);
			if( entry.hasFlag(BlockTable.FLAG_ENCRYPTED) ) continue;
			try{
				files.add(new ArchivedFile(this, null, entry));
			}catch( MPQException e ){
				// a protector's decoy, which the game never asks for
			}
		}
		return files;
	}
	
	private int lookupBlock(HashLookup hash) throws MPQException{
		if( hashTable == null || blockTable == null ) throw MPQException.LOOKUP_NOT_FOUND;
		return hashTable.lookupBlock(hash, blockTable.size(), preferredLocale, this::isFileBlock);
	}
	
	public int lookupPath(String path) throws MPQException{
		return lookupBlock(new HashLookup(path));
	}
	
	public BlockTable.Entry lookupHash(HashLookup hash) throws MPQException{
		return blockTable.lookupEntry(lookupBlock(hash));
	}
	
	public ArchivedFile lookupHash2(HashLookup hash) throws MPQException{
		return new ArchivedFile(this, hash, blockTable.lookupEntry(lookupBlock(hash)));
	}
}
