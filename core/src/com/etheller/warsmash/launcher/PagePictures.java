package com.etheller.warsmash.launcher;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * The pictures a page is drawn with. A page takes those it needs from the page before it instead of reading them
 * again; what it has not taken is let go of once it stands, so that never more than two pages' pictures are held.
 */
public final class PagePictures<T> {
	private final Map<String, T> own = new HashMap<>();
	private Map<String, T> before;

	/** @param last the pictures of the page shown now, null for none that can be used */
	public PagePictures(final PagePictures<T> last) {
		this.before = last == null ? null : last.own;
	}

	/** Whether the picture is known, also as one that is not there. */
	public boolean has(final String name) {
		if (this.own.containsKey(name)) {
			return true;
		}
		// One that was not there is looked for again on each page.
		final T taken = this.before == null ? null : this.before.get(name);
		if (taken == null) {
			return false;
		}
		this.own.put(name, taken);
		return true;
	}

	/** The picture, null for one that is not known or not there. */
	public T get(final String name) {
		return has(name) ? this.own.get(name) : null;
	}

	public void put(final String name, final T picture) {
		this.own.put(name, picture);
	}

	/** What the page has been drawn with so far. */
	public Collection<String> drawn() {
		return new ArrayList<>(this.own.keySet());
	}

	/** The page stands: the pictures only the page before it used are let go of. */
	public void stands() {
		this.before = null;
	}
}
