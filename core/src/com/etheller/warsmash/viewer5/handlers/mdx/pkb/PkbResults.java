package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.zip.CRC32;

import com.etheller.warsmash.util.AtomicFileWrite;

/** What was found out about effect files, kept from run to run in the engine's cache, by the bytes of the files. */
final class PkbResults {
	/**
	 * To be raised with every change of what is found out or of how it is written, or older results are still used.
	 * PkbResultsTest tells when that may be due.
	 */
	static final int VERSION = 23;
	private static final int MAGIC = 0x504B4452;
	private static final String FOLDER = "effects";
	/** Of the longest text of the format. */
	private static final int LONGEST_NOTE = 10000;

	/** What the engine makes of one file. */
	static final class Result {
		/** Empty when the engine cannot show it. */
		final List<PkbDrawn> drawn;
		/** For the log: what is not shown, or empty. */
		final String note;

		Result(final List<PkbDrawn> drawn, final String note) {
			this.drawn = drawn;
			this.note = note.length() <= LONGEST_NOTE ? note : note.substring(0, LONGEST_NOTE);
		}
	}

	private PkbResults() {
	}

	/** Where the result for a file of these bytes belongs; null without a folder. */
	static File fileFor(final ByteBuffer source, final File folder) {
		if (folder == null) {
			return null;
		}
		try {
			final MessageDigest digest = MessageDigest.getInstance("SHA-1");
			digest.update(source.duplicate());
			final StringBuilder name = new StringBuilder();
			for (final byte b : digest.digest()) {
				name.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
			}
			return new File(new File(folder, FOLDER), name + ".fx");
		}
		catch (final NoSuchAlgorithmException e) {
			return null;
		}
	}

	/** Null when there is none that this build wrote, or it is damaged. */
	static Result read(final File file) {
		if ((file == null) || !file.isFile()) {
			return null;
		}
		try {
			final byte[] bytes = Files.readAllBytes(file.toPath());
			final DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
			if ((in.readInt() != MAGIC) || (in.readInt() != VERSION) || (in.readInt() != checksum(bytes))) {
				return null;
			}
			final String note = in.readUTF();
			final Result result = new Result(PkbDrawn.read(in), note);
			file.setLastModified(System.currentTimeMillis());
			return result;
		}
		catch (final IOException | RuntimeException e) {
			// it is found out again, and written over
			return null;
		}
	}

	private static int checksum(final byte[] bytes) {
		final CRC32 crc = new CRC32();
		final int headerLength = 12;
		crc.update(bytes, headerLength, Math.max(bytes.length - headerLength, 0));
		return (int) crc.getValue();
	}

	static void write(final File file, final Result result) {
		if (file == null) {
			return;
		}
		try {
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final DataOutputStream out = new DataOutputStream(bytes);
			out.writeInt(MAGIC);
			out.writeInt(VERSION);
			out.writeInt(0);
			out.writeUTF(result.note);
			PkbDrawn.write(result.drawn, out);
			final byte[] written = bytes.toByteArray();
			ByteBuffer.wrap(written).putInt(8, checksum(written));
			file.getParentFile().mkdirs();
			AtomicFileWrite.write(file, written);
		}
		catch (final IOException e) {
			// Only the next start is slower without it.
		}
	}
}
