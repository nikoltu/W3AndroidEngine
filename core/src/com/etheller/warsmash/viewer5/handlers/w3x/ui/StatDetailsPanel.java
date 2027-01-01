package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.function.LongSupplier;

import com.etheller.warsmash.datasources.AssetPathFallback;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.fdfparser.FrameDefinitionVisitor;
import com.etheller.warsmash.launcher.LauncherNumbers;
import com.etheller.warsmash.parsers.fdf.DataSourceFDFParserBuilder;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.StatDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHeroStatistic;

/**
 * The statistics of the selected hero beside the info panel, in the frames of the game's own file. Game data without
 * that file has no panel.
 */
final class StatDetailsPanel {
	private static final String FILE = "UI\\FrameDef\\UI\\StatDetailsPanel.fdf";
	private static final String PANEL = "SimpleStatDetailsPanel";
	private static final float LABEL_GAP = 0.004f;
	private static final long REFRESH_NANOS = 250_000_000L;

	private final MeleeUI ui;
	private AbstractUIFrame panel;
	private final AbstractRenderableFrame[] rows = new AbstractRenderableFrame[CHeroStatistic.count()];
	private final StringFrame[] labels = new StringFrame[this.rows.length];
	private final String[] words = new String[this.rows.length];
	/** What the value of each row leaves for its words. */
	private final float[] labelRooms = new float[this.rows.length];
	private final StringFrame[] valueTexts = new StringFrame[this.rows.length];
	private final float[] shownValues = new float[this.rows.length];
	private LongSupplier clock = System::nanoTime;
	private long refreshed;
	/** The hero the open panel shows, 0 while it is closed. */
	private int shownUnit;
	private int shownRows;

	StatDetailsPanel(final MeleeUI ui) {
		this.ui = ui;
	}

	void create(final DataSource gameData) {
		final GameUI root = this.ui.rootFrame;
		if (root.getTemplates().getFrame(PANEL) == null) {
			if (AssetPathFallback.findExact(gameData, FILE) == null) {
				return;
			}
			new FrameDefinitionVisitor(root.getTemplates(), new DataSourceFDFParserBuilder(gameData)).readFile(FILE);
			if (root.getTemplates().getFrame(PANEL) == null) {
				return;
			}
		}
		this.panel = (AbstractUIFrame) root.createSimpleFrame(PANEL, this.ui.smashSimpleInfoPanel, 0);
		for (int i = 0; i < this.rows.length; i++) {
			final CHeroStatistic statistic = CHeroStatistic.at(i);
			final String name = "SimpleStatDetails" + statistic.getFrameName();
			UIFrame row = find(this.panel, name);
			if ((row == null) && (root.getTemplates().getFrame(name) != null)) {
				// The texts of all rows have the same names.
				row = root.createSimpleFrame(name, this.panel, i);
			}
			if (row == null) {
				continue;
			}
			this.rows[i] = (AbstractRenderableFrame) row;
			this.valueTexts[i] = (StringFrame) find(row, "SimpleStatDetailsItemValue");
			final UIFrame label = find(row, "SimpleStatDetailsItemLabel");
			if (label != null) {
				this.labels[i] = (StringFrame) label;
				this.words[i] = labelOf(statistic);
				root.setText(this.labels[i], this.words[i]);
			}
		}
		this.panel.clearFramePointAssignments();
		this.panel.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, this.ui.smashSimpleInfoPanel,
				FramePoint.BOTTOMLEFT, 0, 0));
		this.panel.setVisible(false);
	}

	private String labelOf(final CHeroStatistic statistic) {
		final String key = statistic.getCode() + "_LABEL";
		final String label = this.ui.rootFrame.getTemplates().getDecoratedString(key);
		return label.equals(key) || label.isEmpty() ? statistic.getEnglishName() : label;
	}

	private static UIFrame find(final UIFrame in, final String name) {
		if (name.equals(in.getName())) {
			return in;
		}
		if (in instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) in).getChildFrames()) {
				final UIFrame found = find(child, name);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}

	boolean isVisible() {
		return this.shownUnit != 0;
	}

	/** Whether it is open and the console it belongs to is shown. */
	boolean isVisibleOnScreen() {
		return isVisible() && this.panel.isVisibleOnScreen();
	}

	/** Opens the panel for the selected hero, or closes it. */
	void toggle() {
		if (isVisible()) {
			close();
			return;
		}
		final StatDetailsModel model = model();
		if ((this.panel == null) || (model.listed == 0) || (model.unit == 0)
				|| (model.unit != this.ui.shownHandle())) {
			return;
		}
		this.shownUnit = model.unit;
		layOut(model.listed);
		show(model, true);
		this.panel.setVisible(true);
		place();
	}

	void close() {
		if (isVisible()) {
			this.shownUnit = 0;
			this.panel.setVisible(false);
		}
	}

	/** Every frame drawn. */
	void update() {
		if (!isVisible()) {
			return;
		}
		final StatDetailsModel model = model();
		if ((model.unit != this.shownUnit) || (this.ui.shownHandle() != this.shownUnit)) {
			close();
			return;
		}
		if ((this.clock.getAsLong() - this.refreshed) < REFRESH_NANOS) {
			return;
		}
		if (model.listed != this.shownRows) {
			layOut(model.listed);
			show(model, true);
		}
		else {
			show(model, false);
		}
		place();
	}

	private StatDetailsModel model() {
		return this.ui.commands.frameState(false).statDetails;
	}

	private void layOut(final int listed) {
		this.shownRows = listed;
		float height = 0;
		UIFrame above = null;
		for (int i = 0; i < this.rows.length; i++) {
			final AbstractRenderableFrame row = this.rows[i];
			if (row == null) {
				continue;
			}
			final boolean shown = (listed & (1 << i)) != 0;
			row.setVisible(shown);
			if (shown) {
				row.clearFramePointAssignments();
				row.addSetPoint(new SetPoint(FramePoint.TOPLEFT, above == null ? this.panel : above,
						above == null ? FramePoint.TOPLEFT : FramePoint.BOTTOMLEFT, 0, 0));
				height += row.getAssignedHeight();
				above = row;
				if (this.panel.getAssignedWidth() < row.getAssignedWidth()) {
					this.panel.setWidth(row.getAssignedWidth());
				}
			}
		}
		this.panel.setHeight(height);
	}

	private void show(final StatDetailsModel model, final boolean all) {
		this.refreshed = this.clock.getAsLong();
		for (int i = 0; i < this.rows.length; i++) {
			if (((model.listed & (1 << i)) == 0) || (this.valueTexts[i] == null)
					|| (!all && (this.shownValues[i] == model.values[i]))) {
				continue;
			}
			this.shownValues[i] = model.values[i];
			this.ui.rootFrame.setText(this.valueTexts[i], CHeroStatistic.at(i).isAmount()
					? LauncherNumbers.decimals(model.values[i], 2, GameLanguage.inGame())
					: LauncherNumbers.decimals(model.values[i], 0, GameLanguage.inGame()) + "%");
			fitLabel(i);
		}
	}

	/** The words of a row are at its left end and the value at its right end; long words end before the value. */
	private void fitLabel(final int row) {
		final float width = this.rows[row].getAssignedWidth();
		if ((this.labels[row] == null) || (width == 0)) {
			return;
		}
		final float room = width - this.valueTexts[row].getPredictedViewportWidth()
				- GameUI.convertX(this.ui.uiViewport, LABEL_GAP);
		if (room != this.labelRooms[row]) {
			this.labelRooms[row] = room;
			FrameTextFit.line(this.ui.rootFrame, this.labels[row], this.words[row], room);
		}
	}

	private void place() {
		this.panel.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
	}
}
