package com.etheller.warsmash.android;

import java.util.function.BooleanSupplier;

import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.CheckBox;
import android.widget.RadioButton;
import android.widget.Spinner;

/**
 * What a screen reader is told of a view of the launcher that is drawn as a control but is none of Android's own: the
 * kind of control, and whether it is on or chosen, asked each time it is read.
 */
final class Spoken extends View.AccessibilityDelegate {
	private final Class<?> kind;
	private final BooleanSupplier on;
	private final boolean enabled;
	private final CharSequence caption;

	private Spoken(final Class<?> kind, final BooleanSupplier on, final boolean enabled, final CharSequence caption) {
		this.kind = kind;
		this.on = on;
		this.enabled = enabled;
		this.caption = caption;
	}

	static void check(final View view, final BooleanSupplier on, final boolean enabled) {
		view.setAccessibilityDelegate(new Spoken(CheckBox.class, on, enabled, null));
	}

	static void radio(final View view, final BooleanSupplier on, final boolean enabled) {
		view.setAccessibilityDelegate(new Spoken(RadioButton.class, on, enabled, null));
	}

	/** A row or tile of which one is chosen. */
	static void choice(final View view, final BooleanSupplier chosen) {
		view.setAccessibilityDelegate(new Spoken(null, chosen, true, null));
	}

	/** @param caption what the menu chooses, which its own text does not tell; null when nothing tells it */
	static void menu(final View view, final CharSequence caption) {
		view.setAccessibilityDelegate(new Spoken(Spinner.class, null, true, caption));
	}

	/**
	 * A view without a name of its own that takes the taps for what is drawn around it says all of that; the pieces, the
	 * children of the parent from this one on, say nothing more.
	 */
	static void over(final ViewGroup parent, final int from, final View hit, final CharSequence... parts) {
		for (int i = from; i < parent.getChildCount(); i++) {
			if (parent.getChildAt(i) != hit) {
				silent(parent.getChildAt(i));
			}
		}
		hit.setContentDescription(words(parts));
	}

	/** The parts as one sentence, without those that are empty or the dash of a missing value. */
	static String words(final CharSequence... parts) {
		final StringBuilder words = new StringBuilder();
		for (final CharSequence part : parts) {
			if ((part != null) && (part.length() > 0) && !"–".contentEquals(part)) {
				words.append(words.length() > 0 ? ", " : "").append(part);
			}
		}
		return words.toString();
	}

	/** For what another view says already; nothing for null. */
	static void silent(final View... views) {
		for (final View view : views) {
			if (view != null) {
				view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
			}
		}
	}

	@Override
	public void onInitializeAccessibilityNodeInfo(final View host, final AccessibilityNodeInfo info) {
		super.onInitializeAccessibilityNodeInfo(host, info);
		if (this.kind != null) {
			info.setClassName(this.kind.getName());
		}
		if (this.on != null) {
			if (this.kind != null) {
				info.setCheckable(true);
				info.setChecked(this.on.getAsBoolean());
			}
			else {
				info.setSelected(this.on.getAsBoolean());
			}
		}
		if (!this.enabled) {
			info.setEnabled(false);
		}
		if (this.caption != null) {
			info.setContentDescription(this.caption + ", " + host.getContentDescription());
		}
	}
}
