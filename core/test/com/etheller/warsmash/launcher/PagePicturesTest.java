package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class PagePicturesTest {
	private int read;

	private String draw(final PagePictures<String> page, final String name) {
		if (!page.has(name)) {
			this.read++;
			page.put(name, name.startsWith("no") ? null : "picture of " + name);
		}
		return page.get(name);
	}

	@Test
	void aPageReadsOnlyWhatThePageBeforeItHadNot() {
		final PagePictures<String> home = new PagePictures<>(null);
		draw(home, "rail");
		draw(home, "logo");
		draw(home, "rail");
		assertEquals(2, this.read);
		final PagePictures<String> load = new PagePictures<>(home);
		assertEquals("picture of rail", draw(load, "rail"));
		assertEquals("picture of list", draw(load, "list"));
		assertEquals(3, this.read);
		load.stands();
		assertEquals("picture of rail", draw(load, "rail"));
		// The logo went with Home.
		assertFalse(load.has("logo"));
		assertEquals(Set.of("rail", "list"), new HashSet<>(load.drawn()));
		assertFalse(new PagePictures<>(load).has("logo"));
	}

	@Test
	void aPictureThatIsNotThereIsAskedForOnceOnAPage() {
		final PagePictures<String> home = new PagePictures<>(null);
		assertNull(draw(home, "none"));
		assertNull(draw(home, "none"));
		assertEquals(1, this.read);
		final PagePictures<String> load = new PagePictures<>(home);
		assertNull(draw(load, "none"));
		assertEquals(2, this.read);
		assertTrue(load.has("none"));
	}
}
