package com.etheller.warsmash.viewer5.handlers.w3x.ui.replay;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.CommandCardIcon;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandCardCommandListener;

/**
 * The buttons of the watcher's panels, one for each panel the game data has the frames of, and the panels: beside the
 * controls of a replay, or by themselves over the command card of who watches a network game. They open and close the
 * panels and give the game nothing.
 */
public final class WatcherBar implements CommandCardCommandListener {
	private static final float BUTTON = 0.032f;
	private static final float PITCH = 0.0347f;
	/** How far the buttons stand over the card, clear of the console's edge. */
	private static final float RISE = 0.012f;
	/** The panels begin under the top bar. */
	static final float PANEL_TOP = 0.034f;

	private final GameUI rootFrame;
	private final Viewport uiViewport;
	private final War3MapViewer viewer;
	private final SimpleFrame holder;
	private final WatcherPanels panels;
	private final CommandCardIcon[] buttons;
	private final TextureFrame[] pictures = new TextureFrame[WatcherPanels.KINDS];

	/** For who watches a game that is played; nothing shows before {@link #update(float, boolean)} is told so. */
	public static WatcherBar overCommandCard(final GameUI rootFrame, final Viewport uiViewport,
			final War3MapViewer viewer, final UIFrame cardTopLeft) {
		final SimpleFrame holder = new SimpleFrame("SmashWatcherBar", rootFrame);
		rootFrame.add(holder);
		holder.setVisible(false);
		final WatcherBar bar = new WatcherBar(rootFrame, uiViewport, viewer, holder, WatcherActions.ofPlayedGame());
		bar.resize(BUTTON);
		bar.placeOver(cardTopLeft);
		return bar;
	}

	/** @param holder the frame the buttons are in */
	WatcherBar(final GameUI rootFrame, final Viewport uiViewport, final War3MapViewer viewer, final SimpleFrame holder,
			final WatcherActions actions) {
		this.rootFrame = rootFrame;
		this.uiViewport = uiViewport;
		this.viewer = viewer;
		this.holder = holder;
		this.panels = new WatcherPanels(rootFrame, uiViewport, viewer, actions);
		final String[] icons = { "BTNChestOfGold", "BTNPeasant", "BTNHeroArchMage" };
		final String[] tips = { LauncherText.inGame("replay_statistics"), LauncherText.inGame("replay_production"),
			LauncherText.inGame("replay_heroes") };
		final List<CommandCardIcon> made = new ArrayList<>();
		for (int kind = 0; kind < WatcherPanels.KINDS; kind++) {
			if (this.panels.isAvailable(kind)) {
				made.add(button(made.size(), kind, icons[kind], tips[kind]));
			}
		}
		this.buttons = made.toArray(new CommandCardIcon[0]);
	}

	private CommandCardIcon button(final int index, final int kind, final String art, final String tip) {
		final String name = "SmashWatcherButton_" + kind;
		final CommandCardIcon button = new CommandCardIcon(name, this.holder, this);
		this.holder.add(button);
		final TextureFrame icon = new TextureFrame(name + "_Icon", this.rootFrame, false, null);
		icon.addSetPoint(new SetPoint(FramePoint.CENTER, button, FramePoint.CENTER, 0, 0));
		this.pictures[index] = icon;
		final SpriteFrame cooldown = (SpriteFrame) this.rootFrame.createFrameByType("SPRITE", name + "_Cooldown",
				this.rootFrame, "", 0);
		button.set(icon, null, cooldown, null, null, null);
		button.clear();
		// an order of 0 is none
		button.setCommandButtonData(picture("ReplaceableTextures\\CommandButtons\\" + art + ".blp"), 0, kind + 1, 0, false,
				false, false, tip, "", '\0', 0, 0, 0, 0, false, 0, 0, -1);
		return button;
	}

	private Texture picture(final String path) {
		Texture texture = null;
		try {
			texture = ImageUtils.getAnyExtensionTexture(this.viewer.dataSource, path);
		}
		catch (final RuntimeException e) {
			Log.warn("The picture of a watcher's button cannot be read: " + path + ": " + e.getMessage());
		}
		return texture != null ? texture
				: ImageUtils.getAnyExtensionTexture(this.viewer.dataSource, ImageUtils.DEFAULT_ICON_PATH);
	}

	int size() {
		return this.buttons.length;
	}

	CommandCardIcon button(final int index) {
		return this.buttons[index];
	}

	/** The buttons at this size, in FrameDef units, and without a place. */
	void resize(final float size) {
		final float side = GameUI.convertY(this.uiViewport, size);
		for (int i = 0; i < this.buttons.length; i++) {
			this.buttons[i].clearFramePointAssignments();
			this.buttons[i].setWidth(side);
			this.buttons[i].setHeight(side);
			this.pictures[i].setWidth(side);
			this.pictures[i].setHeight(side);
		}
	}

	/** In a row over the card, from its left edge on: the card itself has no free place. */
	void placeOver(final UIFrame card) {
		for (int i = 0; i < this.buttons.length; i++) {
			this.buttons[i].addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, card, FramePoint.TOPLEFT,
					GameUI.convertX(this.uiViewport, PITCH * i), GameUI.convertY(this.uiViewport, RISE)));
		}
	}

	void setButtonsVisible(final boolean visible) {
		for (final CommandCardIcon button : this.buttons) {
			button.setVisible(visible);
		}
	}

	void setPanelsVisible(final boolean visible) {
		this.panels.setVisible(visible);
	}

	void readAgain() {
		this.panels.readAgain();
	}

	/** @param panelTop how far under the top of the interface a panel may begin, in the interface's units */
	void update(final float deltaTime, final float panelTop) {
		this.panels.update(deltaTime, panelTop);
	}

	/** @param shown whether this player only watches, and nothing covers the game */
	public void update(final float deltaTime, final boolean shown) {
		if (shown != this.holder.isVisible()) {
			this.holder.setVisible(shown);
			setPanelsVisible(shown);
		}
		if (shown) {
			update(deltaTime, GameUI.convertY(this.uiViewport, PANEL_TOP));
		}
	}

	public boolean isPanelVisibleOnScreen() {
		return this.panels.isVisibleOnScreen();
	}

	/** Escape closes an open panel. */
	public boolean keyDown(final int keycode) {
		return (keycode == Input.Keys.ESCAPE) && this.holder.isVisible() && this.panels.close();
	}

	@Override
	public void onClick(final int abilityHandleId, final int orderId, final boolean rightClick) {
		if (!rightClick) {
			this.panels.toggle(orderId - 1);
		}
	}

	@Override
	public void openMenu(final int orderId) {
	}
}
