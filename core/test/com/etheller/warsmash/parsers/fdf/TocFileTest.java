package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;

/**
 * A TOC file names one interface file per line; a file it names that is not there is passed over and the rest are
 * read.
 */
class TocFileTest {
	static FrameTemplateEnvironment read(final String text) throws IOException {
		final Files files = new Files();
		files.put("Test.toc", "A.fdf");
		files.put("A.fdf", text);
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		GameUI.readTOCFile(files, templates, "Test.toc");
		return templates;
	}

	@Test
	void missingFilesArePassedOver() throws IOException {
		final Files files = new Files();
		files.put("Test.toc", "A.fdf\r\nMissing.fdf\r\n\r\nB.fdf\r\nC.fdf");
		files.put("A.fdf", "Frame \"FRAME\" \"AFrame\" {\n}\n");
		files.put("B.fdf", "Frame \"FRAME\" \"BFrame\" {\n}\n");
		files.put("C.fdf", "Frame \"FRAME\" \"CFrame\" {\n}\n");
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		GameUI.readTOCFile(files, templates, "Test.toc");
		assertNotNull(templates.getFrame("AFrame"));
		assertNotNull(templates.getFrame("BFrame"));
		assertNotNull(templates.getFrame("CFrame"));
		assertNull(templates.getFrame("Missing"));
	}

	/** An editor may save the list and the files as UTF-8 with a byte order mark. */
	@Test
	void aByteOrderMarkBelongsToNoName() throws IOException {
		final Files files = new Files();
		files.put("Test.toc", "\ufeffA.fdf\r\nB.fdf");
		files.put("A.fdf", "\ufeffFrame \"FRAME\" \"AFrame\" { }\n");
		files.put("B.fdf", "Frame \"FRAME\" \"BFrame\" { }\n");
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		GameUI.readTOCFile(files, templates, "Test.toc");
		assertNotNull(templates.getFrame("AFrame"));
		assertNotNull(templates.getFrame("BFrame"));
	}

	/** A file that ends in the middle is given up there; what stands before it and the other files are read. */
	@Test
	void aDamagedFileDoesNotStopTheOthers() throws IOException {
		final String[] damaged = { "Frame \"FRAME\"", "StringList {\n A", "Frame \"FRAME\" \"X\" {\n SetPoint TOP",
				"IncludeFile", "Frame \"FRAME\" \"X\" {\n SetPoint NOWHERE, \"Y\", TOP, 0.0, 0.0,\n}\n" };
		for (final String text : damaged) {
			final Files files = new Files();
			files.put("Test.toc", "A.fdf\r\nB.fdf");
			files.put("A.fdf", "Frame \"FRAME\" \"Before\" {\n}\n" + text);
			files.put("B.fdf", "Frame \"FRAME\" \"BFrame\" {\n}\n");
			final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
			GameUI.readTOCFile(files, templates, "Test.toc");
			assertNotNull(templates.getFrame("Before"), text);
			assertNotNull(templates.getFrame("BFrame"), text);
		}
	}

	/** Files that include each other, or one that is not there, end neither the reading nor the file. */
	@Test
	void anIncludeThatCannotBeReadIsPassedOver() throws IOException {
		final Files files = new Files();
		files.put("Test.toc", "A.fdf");
		files.put("A.fdf", "IncludeFile \"b.FDF\",\nIncludeFile \"Missing.fdf\",\nFrame \"FRAME\" \"AFrame\" {\n}\n");
		files.put("b.FDF", "IncludeFile \"A.fdf\",\nFrame \"FRAME\" \"BFrame\" {\n}\n");
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		GameUI.readTOCFile(files, templates, "Test.toc");
		assertNotNull(templates.getFrame("AFrame"));
		assertNotNull(templates.getFrame("BFrame"));
	}

	/** A frame whose parent template is in no loaded file is built from its own fields; the files after it are read. */
	@Test
	void aMissingParentTemplateLeavesTheFrameWithoutInheritance() throws IOException {
		final Files files = new Files();
		files.put("Test.toc", "A.fdf\r\nB.fdf");
		files.put("A.fdf", "Frame \"BUTTON\" \"Lone\" INHERITS \"NoSuchTemplate\" {\n  Width 0.25,\n}\n"
				+ "Frame \"BUTTON\" \"LoneWithChildren\" INHERITS WITHCHILDREN \"NoSuchTemplate\" {\n  Width 0.5,\n}\n");
		files.put("B.fdf", "Frame \"FRAME\" \"After\" {\n}\n");
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		GameUI.readTOCFile(files, templates, "Test.toc");
		assertEquals(Float.valueOf(0.25f), templates.getFrame("Lone").getFloat("Width"));
		assertEquals(Float.valueOf(0.5f), templates.getFrame("LoneWithChildren").getFloat("Width"));
		assertNotNull(templates.getFrame("After"));
	}

	/** A field of a frame that does not read costs its own line; the fields and the frames after it are read. */
	@Test
	void aFieldThatDoesNotReadCostsItsOwnLine() throws IOException {
		final String[] fields = { "SetPoint top, \"X\", bottom, 0.0, 0.0,", "SetPoint TOP, \"X\", BOTTOM, 0.0,",
				"SetPoint TOP \"X\" BOTTOM 0.0 0.0,", "Anchor TOP, 0.1 0.2,", "MenuItem \"One\",", "MenuItem \"One\"",
				"FontColor 1.0, 0.8, 0.2,", "Frame \"TEXT\" { }", "Frame \"TEXT\", \"Y\" { Last 9.0, }",
				"frame \"TEXT\" \"Y\" { Last 9.0, }", "FontJustificationH JUSTIFYNOWHERE,", "Width 1 2 3 4 5 6," };
		for (final String field : fields) {
			final FrameTemplateEnvironment templates = read("Frame \"FRAME\" \"A\" {\n First 1.0,\n " + field
					+ "\n Last 2.0,\n Frame \"TEXT\" \"Child\" { }\n}\nFrame \"FRAME\" \"After\" { Width 0.5, }\n");
			assertEquals(Float.valueOf(1f), templates.getFrame("A").getFloat("First"), field);
			assertEquals(Float.valueOf(2f), templates.getFrame("A").getFloat("Last"), field);
			assertEquals(1, templates.getFrame("A").getInnerFrames().size(), field);
			assertEquals(Float.valueOf(0.5f), templates.getFrame("After").getFloat("Width"), field);
		}
	}

	@Test
	void anEntryOfAStringListThatDoesNotReadLeavesTheOthersTheirTexts() throws IOException {
		for (final String entry : new String[] { "B 5,", "\"x\",", "B,", "5 \"x\"," }) {
			final FrameTemplateEnvironment templates = read("StringList {\n A \"a\",\n " + entry
					+ "\n C \"c\",\n}\nFrame \"FRAME\" \"After\" { }\n");
			assertEquals("a", templates.getDecoratedString("A"), entry);
			assertEquals("c", templates.getDecoratedString("C"), entry);
			assertNotNull(templates.getFrame("After"), entry);
		}
	}

	/** A colour of three numbers is one whether they are parted by commas or not. */
	@Test
	void threeNumbersMayBePartedByCommas() throws IOException {
		final FrameTemplateEnvironment templates = read(
				"Frame \"TEXT\" \"A\" {\n Spaces 1.0 0.5 0.25,\n Commas 1.0, 0.5, 0.25,\n}\n");
		assertEquals(0.25f, templates.getFrame("A").getVector4("Commas").getZ());
		assertEquals(0.25f, templates.getFrame("A").getVector4("Spaces").getZ());
	}

	/** What begins no definition costs itself alone, with the braces it opens, and not the rest of its file. */
	@Test
	void whatIsNoDefinitionIsPassedOver() throws IOException {
		final String[] strays = { "}", "{ }", "{ {", "junk", "5.0", "\"text\"", ",",
				"frame \"FRAME\" \"Q\" { Frame \"FRAME\" \"After\" { Width 9.0, } }", "Frame \"FRAME\" \"Q\" { } }",
				"\"FRAME\" \"Q\" { Width 0.1, }", "} } junk {" };
		for (final String stray : strays) {
			final Files files = new Files();
			files.put("Test.toc", "A.fdf");
			files.put("A.fdf", "Frame \"FRAME\" \"Before\" { }\n" + stray + "\n"
					+ "Frame \"FRAME\" \"After\" { Width 0.5, }\nStringList { KEY \"after\", }\n");
			final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
			GameUI.readTOCFile(files, templates, "Test.toc");
			assertNotNull(templates.getFrame("Before"), stray);
			if (!stray.endsWith("{")) {
				assertNotNull(templates.getFrame("After"), stray);
				assertEquals(Float.valueOf(0.5f), templates.getFrame("After").getFloat("Width"), stray);
				assertEquals("after", templates.getDecoratedString("KEY"), stray);
			}
		}
	}

	/** Frames in frames and files in files without end cost that file; none ends the stack of the thread. */
	@Test
	void whatIsNestedWithoutEndIsNotRead() throws IOException {
		final Files files = new Files();
		files.put("Test.toc", "Deep.fdf\r\nAllowed.fdf\r\nF0.fdf\r\nB.fdf");
		files.put("Deep.fdf", nested("Deep", 20000));
		files.put("Allowed.fdf", nested("Allowed", 100));
		for (int i = 0; i < 20000; i++) {
			files.put("F" + i + ".fdf", "IncludeFile \"F" + (i + 1) + ".fdf\",\nFrame \"FRAME\" \"F" + i + "\" { }\n");
		}
		files.put("B.fdf", "Frame \"FRAME\" \"BFrame\" { }\n");
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		GameUI.readTOCFile(files, templates, "Test.toc");
		assertNull(templates.getFrame("Deep"));
		assertNotNull(templates.getFrame("Allowed"));
		assertNotNull(templates.getFrame("F0"));
		assertNotNull(templates.getFrame("F99"));
		assertNotNull(templates.getFrame("BFrame"));
	}

	private static String nested(final String name, final int depth) {
		final StringBuilder text = new StringBuilder();
		for (int i = 0; i < depth; i++) {
			text.append("Frame \"FRAME\" \"").append(name).append("\" {\n");
		}
		for (int i = 0; i < depth; i++) {
			text.append("}\n");
		}
		return text.toString();
	}

	/** Cut or changed at any place, a list and a definition file cost what does not read and nothing else. */
	@Test
	void aFileDamagedAnywhereEndsInWhatReads() throws IOException {
		final String toc = "A.fdf\r\nB.fdf\r\n";
		final String fdf = "StringList {\n KEY \"text\",\n}\nFrame \"FRAME\" \"AFrame\" INHERITS \"Other\" {\n Width 0.25,\n"
				+ " SetPoint TOP, \"BFrame\", BOTTOM, 0.0, -0.1,\n Texture \"T\" { File \"a.blp\", }\n}\n";
		for (int at = 0; at < fdf.length(); at++) {
			for (final String other : new String[] { null, "", "\"", "{", "}", "\0", "99999999999999999999" }) {
				final Files files = new Files();
				files.put("Test.toc", damage(toc, at % toc.length(), other));
				files.put("Whole.toc", toc);
				files.put("A.fdf", damage(fdf, at, other));
				files.put("B.fdf", "Frame \"FRAME\" \"BFrame\" {\n}\n");
				final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
				GameUI.readTOCFile(files, templates, "Test.toc");
				GameUI.readTOCFile(files, templates, "Whole.toc");
				assertNotNull(templates.getFrame("BFrame"), at + ": " + other);
			}
		}
	}

	private static String damage(final String text, final int at, final String other) {
		return other == null ? text.substring(0, at) : text.substring(0, at) + other + text.substring(at + 1);
	}

	private static final class Files implements DataSource {
		private final Map<String, byte[]> files = new HashMap<>();

		private void put(final String path, final String text) {
			this.files.put(path, text.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public InputStream getResourceAsStream(final String filepath) {
			final byte[] bytes = this.files.get(filepath);
			return bytes == null ? null : new ByteArrayInputStream(bytes);
		}

		@Override
		public File getFile(final String filepath) {
			return null;
		}

		@Override
		public File getDirectory(final String filepath) {
			return null;
		}

		@Override
		public ByteBuffer read(final String path) {
			final byte[] bytes = this.files.get(path);
			return bytes == null ? null : ByteBuffer.wrap(bytes);
		}

		@Override
		public boolean has(final String filepath) {
			return this.files.containsKey(filepath);
		}

		@Override
		public Collection<String> getListfile() {
			return this.files.keySet();
		}

		@Override
		public void close() {
		}
	}
}
