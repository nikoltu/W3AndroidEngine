package com.etheller.warsmash.parsers.fdf.frames;

/** A dialog of the data, which names the buttons that accept and cancel it. */
public class DialogFrame extends SimpleFrame {
	private final String okButtonName;
	private final String cancelButtonName;

	public DialogFrame(final String name, final UIFrame parent, final String okButtonName,
			final String cancelButtonName) {
		super(name, parent);
		this.okButtonName = okButtonName;
		this.cancelButtonName = cancelButtonName;
	}

	public boolean isOkButton(final UIFrame frame) {
		return (this.okButtonName != null) && this.okButtonName.equals(frame.getName());
	}

	public boolean isCancelButton(final UIFrame frame) {
		return (this.cancelButtonName != null) && this.cancelButtonName.equals(frame.getName());
	}
}
