package com.etheller.warsmash.viewer5.handlers.w3x.ui.replay;

import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.datasources.AssetPathFallback;
import com.etheller.warsmash.fdfparser.FrameDefinitionVisitor;
import com.etheller.warsmash.parsers.fdf.DataSourceFDFParserBuilder;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StatusBarSpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.FrameTextFit;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeChat;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MultiSelectionIcon;

/**
 * The watcher's panels of a replay, one line for every player: Statistics and Production from the game's own frame
 * files, and the heroes in the lines of the Production panel. One is open at a time, at the top left of the world view.
 * They only read the game, and only while one of them is open.
 */
final class WatcherPanels {
	static final int STATISTICS = 0;
	static final int PRODUCTION = 1;
	static final int HEROES = 2;
	static final int KINDS = 3;
	private static final int NONE = -1;

	private static final String FOLDER = "UI\\FrameDef\\UI\\";
	private static final String STATISTICS_PANEL = "PlayerStatisticsPanelFrame";
	private static final String STATISTICS_ROW = "PlayerStatisticsRowFrame";
	private static final String PRODUCTION_PANEL = "ProductionPanelFrame";
	private static final String PRODUCTION_ROW = "ProductionPanelRowFrame";
	private static final String PRODUCTION_UNIT = "ProductionPanelUnitFrame";
	/** What a frame file without a size gets. */
	private static final float ROW_WIDTH = 0.42f;
	private static final float ROW_HEIGHT = 0.026f;
	private static final float UNIT_SIZE = 0.026f;
	private static final float NAME_WIDTH = 0.1f;
	private static final float HERO_SIZE = 0.024f;
	private static final float HERO_ROW = 0.036f;
	private static final float HERO_PITCH = 0.03f;
	private static final float TEXT_SIZE = 0.01f;
	private static final float MARGIN = 0.004f;
	/** The minimap and the buttons over the replay controls end below this. */
	private static final float FLOOR = 0.18f;
	private static final float READ_INTERVAL = 0.25f;
	private static final float DEAD_LIGHT = 0.35f;
	/** The most entries of a line, which keeps the frames of one line apart from those of the next. */
	private static final int MOST_PLACES = 64;
	private static final int HERO_CONTEXT = 1000;

	private final GameUI rootFrame;
	private final Viewport uiViewport;
	private final War3MapViewer viewer;
	private final WatcherStatsReader reader;
	private final Runnable read;
	private final SimpleFrame holder;
	private final Panel[] panels = new Panel[KINDS];
	private final boolean[] available = new boolean[KINDS];
	private int open = NONE;
	private boolean shown = true;
	private boolean readNow;
	private float sinceRead;
	private boolean placed;
	private float placedLeft;
	private float placedTop;
	private float placedWidth;
	private float placedHeight;

	WatcherPanels(final GameUI rootFrame, final Viewport uiViewport, final War3MapViewer viewer,
			final WatcherActions actions) {
		this.reader = new WatcherStatsReader(actions);
		this.rootFrame = rootFrame;
		this.uiViewport = uiViewport;
		this.viewer = viewer;
		this.read = () -> this.reader.refresh(this.viewer.simulation, true);
		this.available[STATISTICS] = has(STATISTICS_PANEL, "PlayerStatisticsPanel.fdf")
				&& has(STATISTICS_ROW, "PlayerStatisticsRow.fdf");
		final boolean row = has(PRODUCTION_ROW, "ProductionPanelRow.fdf");
		this.available[PRODUCTION] = row && has(PRODUCTION_PANEL, "ProductionPanel.fdf")
				&& has(PRODUCTION_UNIT, "ProductionPanelUnit.fdf");
		this.available[HEROES] = row;
		this.holder = new SimpleFrame("SmashWatcherPanels", rootFrame);
		this.holder.setVisible(false);
		if (this.available[STATISTICS] || row) {
			rootFrame.add(this.holder);
		}
	}

	/** Whether the game data has the frame; its file is read when the interface's own list leaves it out. */
	private boolean has(final String frame, final String file) {
		if (this.rootFrame.getTemplates().getFrame(frame) != null) {
			return true;
		}
		final String path = AssetPathFallback.findExact(this.viewer.dataSource, FOLDER + file);
		if (path == null) {
			return false;
		}
		new FrameDefinitionVisitor(this.rootFrame.getTemplates(), new DataSourceFDFParserBuilder(this.viewer.dataSource))
				.readFile(path);
		return this.rootFrame.getTemplates().getFrame(frame) != null;
	}

	boolean isAvailable(final int kind) {
		return this.available[kind];
	}

	boolean isOpen(final int kind) {
		return this.open == kind;
	}

	boolean isVisibleOnScreen() {
		return (this.open != NONE) && this.holder.isVisibleOnScreen();
	}

	/** Opens the panel in place of the one that is open, or closes it. */
	void toggle(final int kind) {
		if (this.open == kind) {
			close();
			return;
		}
		close();
		if (this.panels[kind] == null) {
			this.panels[kind] = kind == STATISTICS ? new StatisticsPanel()
					: kind == PRODUCTION ? new ProductionPanel() : new HeroPanel();
		}
		this.open = kind;
		this.placed = false;
		readAgain();
	}

	/** @return whether one was open */
	boolean close() {
		if (this.open == NONE) {
			return false;
		}
		this.panels[this.open].frame.setVisible(false);
		this.holder.setVisible(false);
		this.open = NONE;
		return true;
	}

	/** The game went on to another place: what is shown is not waited out. */
	void readAgain() {
		this.readNow = true;
	}

	void setVisible(final boolean visible) {
		this.shown = visible;
		if (!visible) {
			this.holder.setVisible(false);
		}
		else {
			readAgain();
		}
	}

	/** @param top how far under the top of the interface the panel may begin, in the interface's units */
	void update(final float deltaTime, final float top) {
		if ((this.open == NONE) || !this.shown) {
			return;
		}
		this.sinceRead += deltaTime;
		if ((this.readNow || (this.sinceRead >= READ_INTERVAL)) && this.viewer.tryWhileSimulationHeld(this.read)) {
			this.readNow = false;
			this.sinceRead = 0;
			show(this.reader.current());
		}
		if (this.holder.isVisible() && (!this.placed || (top != this.placedTop) || (uiWidth() != this.placedWidth)
				|| (uiHeight() != this.placedHeight) || (besideHeroBar() != this.placedLeft))) {
			place(top);
		}
	}

	void show(final WatcherStats stats) {
		final Panel panel = this.panels[this.open];
		panel.show(stats);
		panel.frame.setVisible(true);
		this.holder.setVisible(true);
	}

	private void place(final float top) {
		this.placed = true;
		this.placedTop = top;
		this.placedWidth = uiWidth();
		this.placedHeight = uiHeight();
		final Panel panel = this.panels[this.open];
		this.placedLeft = besideHeroBar();
		final float left = this.placedLeft + x(MARGIN);
		final float width = panel.rowWidth;
		final float height = Math.max(1, panel.rowCount) * panel.rowHeight;
		this.holder.clearFramePointAssignments();
		this.holder.addAnchor(new AnchorDefinition(FramePoint.TOPLEFT, left, -top));
		this.holder.setWidth(width);
		this.holder.setHeight(height);
		this.holder.setRenderScale(scale(width, height, this.placedWidth - left - x(MARGIN),
				this.placedHeight - top - y(FLOOR)));
		this.holder.positionBounds(this.rootFrame, this.uiViewport);
	}

	/** The right edge of the hero buttons at the left side of the screen, which stay in reach. */
	private float besideHeroBar() {
		float right = 0;
		final UIFrame heroBar = this.rootFrame.getFrameByName("SmashHeroBar", 0);
		if ((heroBar instanceof AbstractUIFrame) && heroBar.isVisible()) {
			final List<UIFrame> buttons = ((AbstractUIFrame) heroBar).getChildFrames();
			for (int i = 0; i < buttons.size(); i++) {
				final UIFrame child = buttons.get(i);
				final Rectangle bounds = ((AbstractRenderableFrame) child).getRenderBounds();
				if (child.isVisible() && (bounds.x < (this.placedWidth / 4))) {
					right = Math.max(right, bounds.x + bounds.width);
				}
			}
		}
		return right;
	}

	/** How much smaller than its files have it a panel is drawn for all of it to fit. */
	static float scale(final float width, final float height, final float roomX, final float roomY) {
		return Math.max(0.1f, Math.min(1, Math.min(roomX / width, roomY / height)));
	}

	/** How many entries of one width stand side by side. */
	static int fitting(final float room, final float entryWidth) {
		return Math.max(1, (int) ((room / entryWidth) + 0.001f));
	}

	/** How many of the entries are shown; when that is not all, the last place tells how many are left. */
	static int shownEntries(final int entries, final int places) {
		return entries <= places ? entries : places - 1;
	}

	/** The top of a line under the top of its panel. */
	static float rowTop(final int row, final float rowHeight) {
		return -row * rowHeight;
	}

	private float x(final float fdfX) {
		return GameUI.convertX(this.uiViewport, fdfX);
	}

	private float y(final float fdfY) {
		return GameUI.convertY(this.uiViewport, fdfY);
	}

	private float uiWidth() {
		return this.uiViewport instanceof ExtendViewport ? ((ExtendViewport) this.uiViewport).getMinWorldWidth()
				: this.uiViewport.getWorldWidth();
	}

	private float uiHeight() {
		return this.uiViewport instanceof ExtendViewport
				? Math.min(((ExtendViewport) this.uiViewport).getMinWorldHeight(), this.uiViewport.getWorldHeight())
				: this.uiViewport.getWorldHeight();
	}

	private StringFrame ownText(final String name, final AbstractUIFrame parent, final TextJustify justifyH) {
		final StringFrame text = new StringFrame(name, parent, Color.WHITE, justifyH, TextJustify.MIDDLE,
				this.rootFrame.generateFont(TEXT_SIZE), "", null, null);
		parent.add(text);
		return text;
	}

	private static void hang(final UIFrame frame, final UIFrame on, final float left, final float top) {
		((AbstractRenderableFrame) frame).clearFramePointAssignments();
		frame.addSetPoint(new SetPoint(FramePoint.TOPLEFT, on, FramePoint.TOPLEFT, left, top));
	}

	private static void picture(final UIFrame frame, final Texture texture) {
		if (frame instanceof TextureFrame) {
			((TextureFrame) frame).setTexture(texture);
		}
		else if (frame instanceof BackdropFrame) {
			((BackdropFrame) frame).setBackground(texture);
		}
	}

	private static void fill(final UIFrame bar, final float value) {
		if (bar instanceof SimpleStatusBarFrame) {
			((SimpleStatusBarFrame) bar).setValue(value);
		}
		else if (bar instanceof StatusBarSpriteFrame) {
			((StatusBarSpriteFrame) bar).setValue(value);
		}
	}

	/** The text a frame of the game's files shows a number with: the frame itself, its button's text or one in it. */
	private static StringFrame textIn(final UIFrame frame) {
		if (frame instanceof StringFrame) {
			return (StringFrame) frame;
		}
		if (frame instanceof GlueTextButtonFrame) {
			return textIn(((GlueTextButtonFrame) frame).getButtonText());
		}
		if (frame instanceof SimpleButtonFrame) {
			return textIn(((SimpleButtonFrame) frame).getButtonText());
		}
		if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) frame).getChildFrames()) {
				final StringFrame text = textIn(child);
				if (text != null) {
					return text;
				}
			}
		}
		return null;
	}

	private Texture unitIcon(final int typeId) {
		return icon(this.viewer.getAbilityDataUI().getUnitUI(new War3ID(typeId)));
	}

	private static Texture icon(final IconUI ui) {
		return ui == null ? null : ui.getIcon();
	}

	/** A number shown in a text, which is laid out again only when the number is another one. */
	private final class NumberText {
		private final StringFrame text;
		private boolean set;
		private int value;
		private int secondValue;

		private NumberText(final UIFrame text) {
			this.text = textIn(text);
		}

		private boolean changes(final int value, final int secondValue) {
			if ((this.text == null) || (this.set && (value == this.value) && (secondValue == this.secondValue))) {
				return false;
			}
			this.set = true;
			this.value = value;
			this.secondValue = secondValue;
			return true;
		}

		private void show(final int value) {
			if (changes(value, 0)) {
				WatcherPanels.this.rootFrame.setText(this.text, Integer.toString(value));
			}
		}

		/** A dash for a number nobody knows, which is negative. */
		private void showOrDash(final int value) {
			if (changes(value, 0)) {
				WatcherPanels.this.rootFrame.setText(this.text, value < 0 ? "-" : Integer.toString(value));
			}
		}

		private void showShare(final int value, final int of) {
			if (changes(value, of)) {
				WatcherPanels.this.rootFrame.setText(this.text, value + "/" + of);
			}
		}

		/** Nothing for a number that says nothing, as a count of one. */
		private void showFrom(final int least, final String before, final int value) {
			if (changes(value, 0)) {
				WatcherPanels.this.rootFrame.setText(this.text, value < least ? "" : before + value);
			}
		}
	}

	/** One line: whose it is. */
	private abstract class Row {
		protected final AbstractRenderableFrame frame;
		private final StringFrame name;
		private final UIFrame colorPicture;
		private final float nameWidth;
		protected final float width;
		protected float height;
		private String shownName;
		private int shownColor = -1;

		private Row(final AbstractUIFrame panel, final String template, final int context, final String nameFrame,
				final String colorFrame, final float nameWidth) {
			this.frame = (AbstractRenderableFrame) WatcherPanels.this.rootFrame.createSimpleFrame(template, panel, context);
			this.name = textIn(named(nameFrame, context));
			this.colorPicture = named(colorFrame, context);
			this.nameWidth = nameWidth;
			this.width = this.frame.getAssignedWidth() > 0 ? this.frame.getAssignedWidth() : x(ROW_WIDTH);
			this.height = this.frame.getAssignedHeight() > 0 ? this.frame.getAssignedHeight() : y(ROW_HEIGHT);
		}

		protected final UIFrame named(final String child, final int context) {
			return WatcherPanels.this.rootFrame.getFrameByNameInContext(child, context);
		}

		private void showPlayer(final WatcherStats.PlayerRow player) {
			final boolean otherColor = player.color != this.shownColor;
			if (otherColor) {
				picture(this.colorPicture, WatcherPanels.this.rootFrame.loadTeamColorTexture(player.color));
			}
			if ((this.name != null) && (otherColor || (player.name != this.shownName))) {
				// the computer's slot has no name in a replay and goes by its number, as in the vision menu
				final String text = player.computer
						? WatcherPanels.this.rootFrame.getTemplates().getDecoratedString("PLAYER") + " "
								+ (player.playerIndex + 1)
						: player.name;
				final String colored = "|cff" + MeleeChat.playerTextHex(player.color) + text + "|r";
				FrameTextFit.lines(WatcherPanels.this.rootFrame, this.name, colored, this.nameWidth, 0);
			}
			this.shownColor = player.color;
			this.shownName = player.name;
			showValues(player);
		}

		protected abstract void showValues(WatcherStats.PlayerRow player);
	}

	private abstract class Panel {
		private final SimpleFrame frame;
		protected final SimpleFrame lines;
		private Row[] rows = new Row[0];
		private int rowCount;
		private float rowWidth;
		private float rowHeight;

		private Panel(final String template, final int kind) {
			this.frame = layer("SmashWatcherPanel" + kind, WatcherPanels.this.holder);
			this.frame.setVisible(false);
			if (template != null) {
				final AbstractRenderableFrame ground = (AbstractRenderableFrame) WatcherPanels.this.rootFrame
						.createSimpleFrame(template, this.frame, 0);
				ground.clearFramePointAssignments();
				ground.setWidth(0);
				ground.setHeight(0);
				ground.setSetAllPoints(true);
			}
			this.lines = layer("SmashWatcherLines" + kind, this.frame);
			// over the lines, so that a tap anywhere on the panel closes it
			final GlueButtonFrame tap = new GlueButtonFrame("SmashWatcherTap" + kind, this.frame);
			tap.setSetAllPoints(true);
			tap.setOnClick(WatcherPanels.this::close);
			this.frame.add(tap);
		}

		private SimpleFrame layer(final String name, final SimpleFrame on) {
			final SimpleFrame layer = new SimpleFrame(name, on);
			layer.setSetAllPoints(true);
			on.add(layer);
			return layer;
		}

		private void show(final WatcherStats stats) {
			if (stats.playerCount > this.rows.length) {
				addRows(stats.playerCount);
			}
			if (stats.playerCount != this.rowCount) {
				this.rowCount = stats.playerCount;
				for (int i = 0; i < this.rows.length; i++) {
					this.rows[i].frame.setVisible(i < this.rowCount);
				}
				WatcherPanels.this.placed = false;
			}
			for (int i = 0; i < this.rowCount; i++) {
				this.rows[i].showPlayer(stats.players[i]);
			}
		}

		private void addRows(final int count) {
			final int before = this.rows.length;
			this.rows = Arrays.copyOf(this.rows, count);
			for (int i = before; i < count; i++) {
				final Row row = createRow(i);
				this.rows[i] = row;
				this.rowWidth = row.width;
				this.rowHeight = row.height;
				row.frame.setWidth(row.width);
				row.frame.setHeight(row.height);
				hang(row.frame, this.lines, 0, rowTop(i, row.height));
			}
		}

		protected abstract Row createRow(int index);
	}

	private final class StatisticsPanel extends Panel {
		private StatisticsPanel() {
			super(STATISTICS_PANEL, STATISTICS);
		}

		@Override
		protected Row createRow(final int index) {
			return new StatisticsRow(this.lines, index);
		}
	}

	private final class StatisticsRow extends Row {
		private final NumberText team;
		private final NumberText gold;
		private final NumberText lumber;
		private final NumberText supply;
		private final NumberText actions;
		private final UIFrame upkeep;
		private int shownUpkeep = -1;

		private StatisticsRow(final AbstractUIFrame panel, final int index) {
			super(panel, STATISTICS_ROW, index, "PlayerNameText", "PlayerColourBackdrop", x(NAME_WIDTH));
			this.team = new NumberText(named("TeamNumberText", index));
			this.gold = new NumberText(named("GoldText", index));
			this.lumber = new NumberText(named("LumberText", index));
			this.supply = new NumberText(named("SupplyText", index));
			this.upkeep = named("UpkeepIcon", index);
			this.actions = new NumberText(named("APMText", index));
			final UIFrame race = named("PlayerRaceBanner", index);
			if (race != null) {
				race.setVisible(false);
			}
		}

		@Override
		protected void showValues(final WatcherStats.PlayerRow player) {
			this.team.show(player.team + 1);
			this.gold.show(player.gold);
			this.lumber.show(player.lumber);
			this.supply.showShare(player.foodUsed, player.foodCap);
			this.actions.showOrDash(player.actionsPerMinute);
			if (player.upkeepLevel != this.shownUpkeep) {
				this.shownUpkeep = player.upkeepLevel;
				if (this.upkeep instanceof TextureFrame) {
					// the resource bar's colors
					((TextureFrame) this.upkeep).setColor(player.upkeepLevel == 0 ? 0 : 1, player.upkeepLevel >= 2 ? 0 : 1,
							0, 1);
				}
			}
		}
	}

	/** The entries of a line that stand side by side after the player's name, and how many had no room. */
	private abstract class EntryRow extends Row {
		private final int context;
		private float pitch;
		protected int places;
		private NumberText more;
		private int shownCount;

		private EntryRow(final AbstractUIFrame panel, final int context) {
			super(panel, PRODUCTION_ROW, context, "ProductionPanelRowPlayerNameText", "ProductionRowPlayerColourIcon",
					x(NAME_WIDTH) * 0.75f);
			this.context = context;
		}

		protected final void arrange(final float pitch, final float height) {
			this.pitch = pitch;
			this.places = fitting(this.width - placeOf(0), pitch);
			final StringFrame text = ownText("SmashWatcherMore" + this.context, (AbstractUIFrame) this.frame,
					TextJustify.LEFT);
			text.setHeight(height);
			hang(text, this.frame, placeOf(this.places - 1), 0);
			this.more = new NumberText(text);
		}

		protected final float placeOf(final int index) {
			return x(NAME_WIDTH) + (index * this.pitch);
		}

		@Override
		protected final void showValues(final WatcherStats.PlayerRow player) {
			final int entries = entries(player);
			final int shown = shownEntries(entries, this.places);
			for (int i = 0; i < shown; i++) {
				showEntry(player, i);
			}
			for (int i = shown; i < this.shownCount; i++) {
				hideEntry(i);
			}
			this.shownCount = shown;
			this.more.showFrom(1, "+", entries - shown);
		}

		protected abstract int entries(WatcherStats.PlayerRow player);

		protected abstract void showEntry(WatcherStats.PlayerRow player, int index);

		protected abstract void hideEntry(int index);
	}

	private final class ProductionPanel extends Panel {
		private ProductionPanel() {
			super(PRODUCTION_PANEL, PRODUCTION);
		}

		@Override
		protected Row createRow(final int index) {
			return new ProductionRow(this.lines, index);
		}
	}

	private final class ProductionRow extends EntryRow {
		private final int firstContext;
		private final ProductionUnit[] units;

		private ProductionRow(final AbstractUIFrame panel, final int index) {
			super(panel, index);
			this.firstContext = index * MOST_PLACES;
			final ProductionUnit first = new ProductionUnit(this.frame, this.firstContext);
			final float unitHeight = first.size(first.frame.getAssignedHeight());
			this.height = Math.max(this.height, unitHeight);
			arrange(first.size(first.frame.getAssignedWidth()), this.height);
			this.places = Math.min(this.places, MOST_PLACES);
			this.units = new ProductionUnit[this.places];
			this.units[0] = first;
			hangUnit(0);
		}

		private void hangUnit(final int index) {
			hang(this.units[index].frame, this.frame, placeOf(index), 0);
		}

		@Override
		protected int entries(final WatcherStats.PlayerRow player) {
			return player.productionCount;
		}

		@Override
		protected void showEntry(final WatcherStats.PlayerRow player, final int index) {
			if (this.units[index] == null) {
				this.units[index] = new ProductionUnit(this.frame, this.firstContext + index);
				hangUnit(index);
				WatcherPanels.this.placed = false;
			}
			this.units[index].show(player.production[index]);
		}

		@Override
		protected void hideEntry(final int index) {
			this.units[index].frame.setVisible(false);
		}
	}

	private final class ProductionUnit {
		private final AbstractRenderableFrame frame;
		private final UIFrame icon;
		private final UIFrame progress;
		private final NumberText count;
		private boolean research;
		private int level;
		private int typeId;

		private ProductionUnit(final UIFrame row, final int context) {
			this.frame = (AbstractRenderableFrame) WatcherPanels.this.rootFrame.createSimpleFrame(PRODUCTION_UNIT, row,
					context);
			this.frame.setVisible(false);
			this.icon = WatcherPanels.this.rootFrame.getFrameByNameInContext("ProductionPanelUnitTexture", context);
			this.progress = WatcherPanels.this.rootFrame.getFrameByNameInContext("ProductionPanelUnitProgressBar",
					context);
			StringFrame number = textIn(this.frame);
			if (number == null) {
				number = ownText("SmashWatcherCount" + context, (AbstractUIFrame) this.frame, TextJustify.RIGHT);
				number.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, this.frame, FramePoint.BOTTOMRIGHT, 0, 0));
			}
			this.count = new NumberText(number);
		}

		private float size(final float ofFile) {
			return ofFile > 0 ? ofFile : y(UNIT_SIZE);
		}

		private void show(final WatcherStats.ProductionEntry entry) {
			final boolean research = entry.kind == WatcherStats.ProductionEntry.RESEARCH;
			final int level = research ? entry.level : 0;
			if ((entry.typeId != this.typeId) || (research != this.research) || (level != this.level)) {
				this.typeId = entry.typeId;
				this.level = level;
				this.research = research;
				final AbilityDataUI icons = WatcherPanels.this.viewer.getAbilityDataUI();
				picture(this.icon, research ? icon(icons.getUpgradeUI(new War3ID(entry.typeId), level)) : unitIcon(entry.typeId));
			}
			this.count.showFrom(2, "", entry.count);
			fill(this.progress, entry.progress);
			this.frame.setVisible(true);
		}
	}

	private final class HeroPanel extends Panel {
		private HeroPanel() {
			super(null, HEROES);
		}

		@Override
		protected Row createRow(final int index) {
			return new HeroesRow(this.lines, index);
		}
	}

	private final class HeroesRow extends EntryRow {
		private final Hero[] heroes;

		private HeroesRow(final AbstractUIFrame panel, final int index) {
			// apart from the contexts of the Production panel's lines, which are made from the same frame
			super(panel, HERO_CONTEXT + index);
			this.height = Math.max(this.height, y(HERO_ROW));
			arrange(x(HERO_PITCH), this.height);
			this.heroes = new Hero[this.places];
		}

		@Override
		protected int entries(final WatcherStats.PlayerRow player) {
			return player.heroCount;
		}

		@Override
		protected void showEntry(final WatcherStats.PlayerRow player, final int index) {
			if (this.heroes[index] == null) {
				this.heroes[index] = new Hero((AbstractUIFrame) this.frame, placeOf(index));
				WatcherPanels.this.placed = false;
			}
			this.heroes[index].show(player.heroes[index]);
		}

		@Override
		protected void hideEntry(final int index) {
			this.heroes[index].frame.setVisible(false);
		}
	}

	private final class Hero {
		private final SimpleFrame frame;
		private final TextureFrame icon;
		private final NumberText level;
		private final SimpleStatusBarFrame life;
		private final SimpleStatusBarFrame mana;
		private int typeId;

		private Hero(final AbstractUIFrame row, final float left) {
			final float size = y(HERO_SIZE);
			this.frame = new SimpleFrame("SmashWatcherHero", row);
			row.add(this.frame);
			this.frame.setWidth(size);
			this.frame.setHeight(y(HERO_ROW));
			hang(this.frame, row, left, 0);
			this.icon = new TextureFrame("SmashWatcherHeroIcon", this.frame, false, null);
			this.icon.setWidth(size);
			this.icon.setHeight(size);
			hang(this.icon, this.frame, 0, 0);
			this.frame.add(this.icon);
			final StringFrame number = ownText("SmashWatcherHeroLevel", this.frame, TextJustify.RIGHT);
			number.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, this.icon, FramePoint.BOTTOMRIGHT, 0, 0));
			this.level = new NumberText(number);
			this.life = bar("SimpleHpBarConsole", this.icon, size);
			this.mana = bar("SimpleManaBarConsole", this.life, size);
			this.mana.getBarFrame().setColor(0, 0, 1, 1);
		}

		/** As the bars under the hero buttons. */
		private SimpleStatusBarFrame bar(final String texture, final UIFrame under, final float size) {
			final SimpleStatusBarFrame bar = new SimpleStatusBarFrame("SmashWatcherHeroBar", this.frame, true, true, 3);
			bar.getBarFrame().setTexture(texture, WatcherPanels.this.rootFrame);
			bar.getBorderFrame().setTexture("Textures\\Black32.blp", WatcherPanels.this.rootFrame);
			bar.setWidth(size);
			bar.setHeight(size * MultiSelectionIcon.HP_BAR_HEIGHT_RATIO);
			bar.addSetPoint(new SetPoint(FramePoint.TOP, under, FramePoint.BOTTOM, 0,
					-size * MultiSelectionIcon.HP_BAR_SPACING_RATIO));
			this.frame.add(bar);
			return bar;
		}

		private void show(final WatcherStats.HeroRow hero) {
			if (hero.typeId != this.typeId) {
				this.typeId = hero.typeId;
				this.icon.setTexture(unitIcon(hero.typeId));
			}
			this.level.show(hero.level);
			final float light = hero.dead ? DEAD_LIGHT : 1;
			this.icon.setColor(light, light, light, 1);
			// a fallen hero's life bar fills up as it is brought back
			this.life.setValue(hero.reviving ? hero.reviveProgress : hero.dead ? 0 : hero.life);
			this.life.getBarFrame().setColor(hero.dead ? 1 : 0, 1, 0, 1);
			this.mana.setValue(hero.dead ? 0 : hero.mana);
			this.frame.setVisible(true);
		}
	}
}
