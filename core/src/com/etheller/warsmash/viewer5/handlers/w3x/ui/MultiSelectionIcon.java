package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.LayeredFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableActionFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.MultiSelectionIconListener;

public class MultiSelectionIcon extends AbstractRenderableFrame implements ClickableActionFrame, LayeredFrame {
	private static final int LAYER_ICON = 0;
	private static final int LAYER_BAR_BORDERS = 1;
	private static final int LAYER_LIFE = 2;
	private static final int LAYER_MANA = 3;
	/** The layers of this icon; what a kind of it draws more comes after them. */
	static final int ICON_LAYERS = 4;

	public static final float HP_BAR_HEIGHT_RATIO = 0.175f;
	public static final float HP_BAR_SPACING_RATIO = 0.02f;
	private TextureFrame iconFrame;
	private final MultiSelectionIconListener clickListener;
	private float defaultWidth;
	private float defaultHeight;
	private final int queueIconIndexId;

	/** An icon outside the active subgroup is 0.021875 high, one of it 0.028. */
	static final float REST_RATIO = 0.78125f;

	/** The handle of the unit shown, and of the one that was shown when the icon was pressed. */
	private int shown;
	private int pressed;

	private String toolTip;
	private String uberTip;
	private String infoTip;
	private boolean focused;
	/** The size the icon is drawn at, as a part of its full size, once a script has sized it. */
	private float shownRatio;
	private boolean sizedByScript;
	private SimpleStatusBarFrame hpBarFrame;
	private SimpleStatusBarFrame manaBarFrame;
	private int drawnLayer = ALL_LAYERS;
	private final Rectangle drawnBounds = new Rectangle();

	public MultiSelectionIcon(final String name, final UIFrame parent, final MultiSelectionIconListener clickListener,
			final int queueIconIndexId) {
		super(name, parent);
		this.clickListener = clickListener;
		this.queueIconIndexId = queueIconIndexId;
		this.shownRatio = restRatio();
	}

	public TextureFrame getIconFrame() {
		return this.iconFrame;
	}

	public SimpleStatusBarFrame getHpBarFrame() {
		return this.hpBarFrame;
	}

	public SimpleStatusBarFrame getManaBarFrame() {
		return this.manaBarFrame;
	}

	public void set(final TextureFrame iconFrame, final SimpleStatusBarFrame hpBarFrame,
			final SimpleStatusBarFrame manaBarFrame) {
		this.iconFrame = iconFrame;
		this.hpBarFrame = hpBarFrame;
		this.manaBarFrame = manaBarFrame;
		setVisible(true);
	}

	void setShown(final int shown) {
		this.shown = shown;
	}

	int getShown() {
		return this.shown;
	}

	boolean isPressedShown() {
		return this.shown == this.pressed;
	}

	public void clear() {
		setVisible(false);
	}

	public void setTexture(final Texture texture) {
		this.iconFrame.setTexture(texture);
	}

	public void setIconColor(final float r, final float g, final float b, final float a) {
		this.iconFrame.setColor(r, g, b, a);
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		if (this.sizedByScript) {
			innerSetDimensions(this.renderBounds.width * this.shownRatio, this.renderBounds.height * this.shownRatio);
		}
		this.iconFrame.positionBounds(gameUI, viewport);
		this.hpBarFrame.positionBounds(gameUI, viewport);
		this.manaBarFrame.positionBounds(gameUI, viewport);
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		if (draws(LAYER_ICON)) {
			this.iconFrame.render(batch, baseFont, glyphLayout);
		}
		if ((this.drawnLayer == ALL_LAYERS) || barsOverlap()) {
			if (draws(LAYER_BAR_BORDERS)) {
				this.hpBarFrame.render(batch, baseFont, glyphLayout);
				this.manaBarFrame.render(batch, baseFont, glyphLayout);
			}
		}
		else if (this.drawnLayer == LAYER_BAR_BORDERS) {
			renderBar(this.hpBarFrame, 0, batch, baseFont, glyphLayout);
			renderBar(this.manaBarFrame, 0, batch, baseFont, glyphLayout);
		}
		else if (this.drawnLayer == LAYER_LIFE) {
			renderBar(this.hpBarFrame, 1, batch, baseFont, glyphLayout);
		}
		else if (this.drawnLayer == LAYER_MANA) {
			renderBar(this.manaBarFrame, 1, batch, baseFont, glyphLayout);
		}
	}

	private static void renderBar(final SimpleStatusBarFrame bar, final int layer, final SpriteBatch batch,
			final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		bar.setDrawnLayer(layer);
		bar.render(batch, baseFont, glyphLayout);
		bar.setDrawnLayer(ALL_LAYERS);
	}

	private boolean barsOverlap() {
		return this.hpBarFrame.isVisible() && this.manaBarFrame.isVisible()
				&& this.hpBarFrame.getRenderBounds().overlaps(this.manaBarFrame.getRenderBounds());
	}

	boolean draws(final int layer) {
		return (this.drawnLayer == ALL_LAYERS) || (this.drawnLayer == layer);
	}

	@Override
	public int getLayerCount() {
		return ICON_LAYERS;
	}

	@Override
	public void setDrawnLayer(final int layer) {
		this.drawnLayer = layer;
	}

	@Override
	public Rectangle getDrawnBounds() {
		this.drawnBounds.set(this.renderBounds).merge(this.iconFrame.getRenderBounds());
		if (this.hpBarFrame.isVisible()) {
			this.drawnBounds.merge(this.hpBarFrame.getRenderBounds());
		}
		if (this.manaBarFrame.isVisible()) {
			this.drawnBounds.merge(this.manaBarFrame.getRenderBounds());
		}
		return this.drawnBounds;
	}

	@Override
	public UIFrame touchDown(final float screenX, final float screenY, final int button) {
		if (isVisible() && this.renderBounds.contains(screenX, screenY)) {
			return this;
		}
		return super.touchDown(screenX, screenY, button);
	}

	@Override
	public UIFrame touchUp(final float screenX, final float screenY, final int button) {
		if (isVisible() && this.renderBounds.contains(screenX, screenY)) {
			return this;
		}
		return super.touchUp(screenX, screenY, button);
	}

	@Override
	public void onClick(final int button) {
		this.clickListener.multiSelectIconClicked(this.queueIconIndexId);
	}

	@Override
	public void mouseDragged(final GameUI rootFrame, final Viewport uiViewport, final float x, final float y) {

	}

	@Override
	public void setWidth(final float width) {
		this.defaultWidth = width;
		super.setWidth(width);
	}

	@Override
	public void setHeight(final float height) {
		this.defaultHeight = height;
		super.setHeight(height);
	}

	@Override
	public void sizedByScript() {
		this.sizedByScript = true;
	}

	boolean isSizedByScript() {
		return this.sizedByScript;
	}

	protected void innerSetDimensions(final float newWidth, final float newHeight) {
		this.iconFrame.setWidth(newWidth);
		this.iconFrame.setHeight(newHeight);
		this.hpBarFrame.setWidth(newWidth * 1.05f);
		this.hpBarFrame.setHeight(Math.max(7, newHeight * HP_BAR_HEIGHT_RATIO));
		this.manaBarFrame.setWidth(newWidth * 1.05f);
		this.manaBarFrame.setHeight(Math.max(7, newHeight * HP_BAR_HEIGHT_RATIO));
	}

	/** The size of the icon at rest, as a part of its full size, while it is not focused. */
	protected float restRatio() {
		return REST_RATIO;
	}

	private float pressedRestRatio(final float pressedRatio) {
		return restRatio() >= 1f ? 0.95f : pressedRatio;
	}

	public void showUnFocused(final GameUI gameUI, final Viewport uiViewport) {
		this.shownRatio = restRatio();
		final float newWidth = this.defaultWidth * restRatio();
		final float newHeight = this.defaultHeight * restRatio();
		innerSetDimensions(newWidth, newHeight);
		positionBounds(gameUI, uiViewport);
		this.focused = false;
	}

	public void showFocused(final GameUI gameUI, final Viewport uiViewport) {
		this.shownRatio = 1f;
		innerSetDimensions(this.defaultWidth, this.defaultHeight);
		positionBounds(gameUI, uiViewport);
		this.focused = true;
	}

	public void showMousePressed(final GameUI gameUI, final Viewport uiViewport) {
		final float ratio = this.focused ? 0.95f : pressedRestRatio(0.70f);
		this.shownRatio = ratio;
		final float newWidth = this.defaultWidth * ratio;
		final float newHeight = this.defaultHeight * ratio;
		innerSetDimensions(newWidth, newHeight);
		positionBounds(gameUI, uiViewport);
	}

	@Override
	public void mouseDown(final GameUI gameUI, final Viewport uiViewport) {
		this.pressed = this.shown;
		this.clickListener.multiSelectIconPress(this.queueIconIndexId);
		showMousePressed(gameUI, uiViewport);
	}

	public void showMouseReleased(final GameUI gameUI, final Viewport uiViewport) {
		final float ratio = this.focused ? 1.00f : restRatio();
		this.shownRatio = ratio;
		final float newWidth = this.defaultWidth * ratio;
		final float newHeight = this.defaultHeight * ratio;
		innerSetDimensions(newWidth, newHeight);
		positionBounds(gameUI, uiViewport);
	}

	@Override
	public void mouseUp(final GameUI gameUI, final Viewport uiViewport) {
		this.clickListener.multiSelectIconRelease(this.queueIconIndexId);
		showMouseReleased(gameUI, uiViewport);
	}

	@Override
	public void mouseEnter(final GameUI gameUI, final Viewport uiViewport) {
	}

	@Override
	public void mouseExit(final GameUI gameUI, final Viewport uiViewport) {
	}

	@Override
	public UIFrame getFrameChildUnderMouse(final float screenX, final float screenY) {
		if (isVisible() && this.renderBounds.contains(screenX, screenY)) {
			return this;
		}
		return null;
	}

	public void setToolTip(final String toolTip) {
		this.toolTip = toolTip;
	}

	public void setUberTip(final String uberTip) {
		this.uberTip = uberTip;
	}

	@Override
	public String getToolTip() {
		return this.toolTip;
	}

	@Override
	public String getUberTip() {
		return this.uberTip;
	}

	public void setInfoTip(final String infoTip) {
		this.infoTip = infoTip;
	}

	@Override
	public String getInfoTip() {
		return this.infoTip;
	}

	@Override
	public int getToolTipFoodCost() {
		return 0;
	}

	@Override
	public int getToolTipGoldCost() {
		return 0;
	}

	@Override
	public int getToolTipLumberCost() {
		return 0;
	}

	@Override
	public int getToolTipManaCost() {
		return 0;
	}

	public void setLifeRatioRemaining(final float lifeRatioRemaining) {
		this.hpBarFrame.getBarFrame().setColor(Math.min(1.0f, 2.0f - lifeRatioRemaining * 2),
				Math.min(1.0f, lifeRatioRemaining * 2), 0, 1.0f);
		this.hpBarFrame.setValue(lifeRatioRemaining);
	}

	public void setManaRatioRemaining(final float lifeRatioRemaining) {
		this.manaBarFrame.setValue(lifeRatioRemaining);
	}

	public void setLifeBarVisible(final boolean visible) {
		this.hpBarFrame.setVisible(visible);
	}

	public void setManaBarVisible(final boolean visible) {
		this.manaBarFrame.setVisible(visible);
	}

	@Override
	public String getSoundKey() {
		return SOUND_KEY_SUB_GROUP_SELECTION_CHANGE;
	}
}
