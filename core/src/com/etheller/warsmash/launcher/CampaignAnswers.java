package com.etheller.warsmash.launcher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.StreamBytes;

/**
 * What the campaign list asked a campaign file for and what it was told, so that the same questions are answered in the
 * next run without the file. A question that is not among them ends in {@link NotKept}: the file is opened then.
 */
final class CampaignAnswers implements DataSource {
	/** More than the texts of a campaign; what goes beyond it is read from the file at every start. */
	private static final int MOST_BYTES = 256 * 1024;

	/** The file itself is to be asked. */
	static final class NotKept extends RuntimeException {
		private static final long serialVersionUID = 1L;

		NotKept(final String question) {
			super(question);
		}
	}

	/** The open campaign file, or null while the answers of an earlier run are given. */
	private final DataSource contents;
	private final Map<String, Boolean> there = new LinkedHashMap<>();
	/** The files read; null for one the campaign has not. */
	private final Map<String, byte[]> read = new LinkedHashMap<>();
	/** Whether a question was asked whose answer is not kept, also when whoever asked went on without one. */
	private boolean incomplete;

	CampaignAnswers(final DataSource contents) {
		this.contents = contents;
	}

	CampaignAnswers(final DataInputStream kept) throws IOException {
		this.contents = null;
		for (int left = kept.readInt(); left > 0; left--) {
			this.there.put(kept.readUTF(), kept.readBoolean());
		}
		for (int left = kept.readInt(); left > 0; left--) {
			final String path = kept.readUTF();
			final int length = kept.readInt();
			final byte[] bytes = length < 0 ? null : new byte[length];
			if (bytes != null) {
				kept.readFully(bytes);
			}
			this.read.put(path, bytes);
		}
	}

	boolean isComplete() {
		return !this.incomplete;
	}

	/** The answers for {@link FactsCache}, or null when they are not to be kept. */
	byte[] toBytes() throws IOException {
		if (this.incomplete) {
			return null;
		}
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(this.there.size());
		for (final Map.Entry<String, Boolean> answer : this.there.entrySet()) {
			out.writeUTF(answer.getKey());
			out.writeBoolean(answer.getValue());
		}
		out.writeInt(this.read.size());
		for (final Map.Entry<String, byte[]> answer : this.read.entrySet()) {
			out.writeUTF(answer.getKey());
			out.writeInt(answer.getValue() == null ? -1 : answer.getValue().length);
			if (answer.getValue() != null) {
				out.write(answer.getValue());
			}
		}
		return bytes.size() > MOST_BYTES ? null : bytes.toByteArray();
	}

	private static String keyOf(final String path) {
		return path.replace('/', '\\').toLowerCase(Locale.ROOT);
	}

	@Override
	public boolean has(final String filepath) {
		final String key = keyOf(filepath);
		Boolean answer = this.there.get(key);
		if (answer == null) {
			answer = file(filepath).has(filepath);
			this.there.put(key, answer);
		}
		return answer;
	}

	@Override
	public InputStream getResourceAsStream(final String filepath) throws IOException {
		final String key = keyOf(filepath);
		if (!this.read.containsKey(key)) {
			try (InputStream in = file(filepath).getResourceAsStream(filepath)) {
				this.read.put(key, in == null ? null : StreamBytes.readAll(in));
			}
		}
		final byte[] bytes = this.read.get(key);
		return bytes == null ? null : new ByteArrayInputStream(bytes);
	}

	private DataSource file(final String question) {
		if (this.contents == null) {
			this.incomplete = true;
			throw new NotKept(question);
		}
		return this.contents;
	}

	/** The file for a question whose answer is not kept. */
	private DataSource unkept(final String question) {
		this.incomplete = true;
		return file(question);
	}

	@Override
	public File getFile(final String filepath) throws IOException {
		return unkept(filepath).getFile(filepath);
	}

	@Override
	public File getDirectory(final String filepath) throws IOException {
		return unkept(filepath).getDirectory(filepath);
	}

	@Override
	public ByteBuffer read(final String path) throws IOException {
		return unkept(path).read(path);
	}

	@Override
	public Collection<String> getListfile() {
		return unkept("the list of files").getListfile();
	}

	/** The campaign closes its file itself. */
	@Override
	public void close() {
	}
}
