package com.etheller.warsmash.util;

import java.util.LinkedHashMap;
import java.util.Map;

/** The last exception of each kind that was logged with its stack. */
final class KeptStacks {
	private static final int KINDS = 16;

	private final Map<Class<?>, Throwable> kept = new LinkedHashMap<>();
	private final Map<Class<?>, Throwable> told = new LinkedHashMap<>();

	synchronized void keep(final Throwable throwable) {
		if (throwable.getStackTrace().length == 0) {
			return;
		}
		this.kept.remove(throwable.getClass());
		this.kept.put(throwable.getClass(), throwable);
		drop(this.kept);
	}

	synchronized Throwable like(final Throwable bare) {
		return this.kept.get(bare.getClass());
	}

	/** Whether the throwable has no stack and the one kept for its kind was not told for that yet. */
	synchronized boolean isNews(final Throwable throwable) {
		if (throwable.getStackTrace().length > 0) {
			return false;
		}
		final Throwable like = this.kept.get(throwable.getClass());
		if ((like == null) || (this.told.put(throwable.getClass(), like) == like)) {
			return false;
		}
		drop(this.told);
		return true;
	}

	private static void drop(final Map<Class<?>, Throwable> most) {
		if (most.size() > KINDS) {
			most.remove(most.keySet().iterator().next());
		}
	}
}
