package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameClass;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameDefinition;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.FadingSpriteBatch;
import com.etheller.warsmash.parsers.fdf.frames.FieldSpace;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.ScreenlessGameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.Node;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;

/**
 * What a map hangs on a frame with a model is drawn after the models, under the dialogs, as if its frame had drawn it.
 */
class ScriptModelChildrenTest {
	private final GameUI root = new ScreenlessGameUI(new HashMap<>()).gameUI;
	private final MeleeUI ui = MadeInterface.ui();
	private final FadingSpriteBatch batch = TestObjects.allocate(FadingSpriteBatch.class);
	private final GlyphLayout glyphLayout = new GlyphLayout();
	/** What was drawn, in order. */
	private final List<String> drawn = new ArrayList<>();
	private float x;
	private float width;
	private float alpha;

	/** Tells when it is drawn, and how. */
	private final class Shown extends SimpleFrame {
		private Shown(final String name, final UIFrame parent) {
			super(name, parent);
		}

		@Override
		protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont,
				final GlyphLayout glyphLayout) {
			ScriptModelChildrenTest.this.drawn.add(getName());
			final Matrix4 matrix = batch.getTransformMatrix();
			ScriptModelChildrenTest.this.x = matrix.val[Matrix4.M03];
			ScriptModelChildrenTest.this.width = matrix.val[Matrix4.M00];
			ScriptModelChildrenTest.this.alpha = ((FadingSpriteBatch) batch).getAlphaScale();
			super.internalRender(batch, baseFont, glyphLayout);
		}
	}

	/** Stands for the model of a frame; the scene that draws it is not there. */
	private static final class StillModel extends MdxComplexInstance {
		private StillModel() {
			super(null);
		}

		@Override
		public Node setLocation(final float x, final float y, final float z) {
			return this;
		}

		@Override
		public Node setUniformScale(final float scale) {
			return this;
		}

		@Override
		public MdxComplexInstance setVertexAlpha(final float alpha) {
			return this;
		}

		@Override
		public void show() {
		}

		@Override
		public void hide() {
		}
	}

	@BeforeEach
	void makeInterface() {
		TestObjects.set(this.batch, "transformMatrix", new Matrix4());
		TestObjects.set(this.batch, "color", new Color(1, 1, 1, 1));
		this.batch.setAlphaScale(1f);
		this.root.setRenderedChildren(0, Integer.MAX_VALUE);
		TestObjects.set(this.ui, "rootFrame", this.root);
		TestObjects.set(this.ui, "modalFrames", new UIFrame[] { new Shown("own dialog", this.root) });
		TestObjects.set(this.ui, "modalFramesShown", new boolean[1]);
		final MeleeUIInput input = TestObjects.allocate(MeleeUIInput.class);
		TestObjects.set(input, "typedLine", TestObjects.allocate(TypedLineView.class));
		TestObjects.set(this.ui, "input", input);
	}

	private Shown shown(final String name, final UIFrame parent) {
		final Shown frame = new Shown(name, parent);
		((AbstractUIFrame) parent).add(frame);
		return frame;
	}

	private SpriteFrame scriptSprite(final String type, final String name, final UIFrame parent) {
		final SpriteFrame frame = (SpriteFrame) this.root.createScriptFrameByType(type, name, parent, "", 0);
		TestObjects.set(frame, "instance", TestObjects.allocate(StillModel.class));
		return frame;
	}

	/** The passes of a picture as the screen draws them, the models between the last two. */
	private List<String> picture() {
		this.drawn.clear();
		this.root.startUnderModels();
		this.root.render(this.batch, null, this.glyphLayout);
		this.drawn.add("models");
		this.ui.renderModal(this.batch, this.glyphLayout);
		assertEquals(1f, this.batch.getAlphaScale());
		assertEquals(1f, this.batch.getTransformMatrix().val[Matrix4.M00]);
		return new ArrayList<>(this.drawn);
	}

	@Test
	void theSecondsAreDrawnOverTheSweepAndUnderTheDialogs() {
		final Shown icon = shown("icon", this.root);
		final SpriteFrame sweep = scriptSprite("STATUSBAR", "Sweep", icon);
		shown("287", sweep);
		assertEquals(Arrays.asList("icon", "models", "287", "own dialog"), picture());
		assertEquals(1f, this.alpha);
		assertEquals(Arrays.asList("icon", "models", "287", "own dialog"), picture(), "in the next picture too");

		sweep.setVisible(false);
		assertEquals(Arrays.asList("icon", "models", "own dialog"), picture());
		sweep.setVisible(true);
		icon.setVisible(false);
		assertEquals(Arrays.asList("models", "own dialog"), picture());
	}

	@Test
	void theyHaveTheScaleAndOpacityOfTheFramesAboveThem() {
		final Shown icon = shown("icon", this.root);
		icon.getRenderBounds().set(100, 100, 40, 40);
		icon.setRenderScale(2f);
		icon.setRenderAlpha(0.5f);
		final SpriteFrame sweep = scriptSprite("SPRITE", "Sweep", icon);
		sweep.setRenderAlpha(0.5f);
		shown("287", shown("holder", sweep));
		assertEquals(Arrays.asList("icon", "models", "holder", "287", "own dialog"), picture());
		final UIFrame dialog = ((UIFrame[]) TestObjects.get(this.ui, "modalFrames"))[0];
		dialog.setVisible(false);
		picture();
		assertEquals(2f, this.width);
		assertEquals(0.25f, this.alpha);
		final float held = this.x;
		// the same as when it is drawn at once
		this.root.render(this.batch, null, this.glyphLayout);
		assertEquals(held, this.x);
		assertEquals(2f, this.width);
		assertEquals(0.25f, this.alpha);
	}

	/** With a larger interface a script's frames keep the usual size, which the batch is told for each of them. */
	@Test
	void atALargerInterfaceTheyStandWhereTheyWouldBeDrawnAtOnce() {
		final HudViewport viewport = new HudViewport(1600, 1200, new OrthographicCamera());
		TestObjects.set(viewport, "fieldZoom", 1.6f);
		TestObjects.set(this.root, "fieldSpace", new FieldSpace(viewport));
		final SpriteFrame sweep = scriptSprite("STATUSBAR", "Sweep", this.root);
		sweep.setScriptMade();
		shown("287", sweep).setScriptMade();
		((UIFrame[]) TestObjects.get(this.ui, "modalFrames"))[0].setVisible(false);
		assertEquals(Arrays.asList("models", "287"), picture());
		assertEquals(1 / 1.6f, this.width, 0.0001f);
		final float held = this.x;
		this.root.render(this.batch, null, this.glyphLayout);
		assertEquals(1 / 1.6f, this.width, 0.0001f);
		assertEquals(held, this.x);
	}

	@Test
	void aModelUnderAModelDrawsItsChildrenOnce() {
		final SpriteFrame outer = scriptSprite("SPRITE", "Outer", this.root);
		shown("first", outer);
		shown("second", scriptSprite("STATUSBAR", "Inner", outer));
		assertEquals(Arrays.asList("models", "first", "second", "own dialog"), picture());
	}

	@Test
	void theDialogOfAScriptAndWhatIsOnItComeAfterThem() {
		final SpriteFrame sweep = scriptSprite("STATUSBAR", "Sweep", this.root);
		shown("287", sweep);
		final Shown dialog = shown("dialog", this.root);
		shown("on dialog", scriptSprite("SPRITE", "Late", dialog));
		this.root.setFrontFrame(dialog);
		final int front = this.root.getFrontIndex();
		this.drawn.clear();
		this.root.startUnderModels();
		this.root.setRenderedChildren(0, front);
		this.root.render(this.batch, null, this.glyphLayout);
		this.root.setRenderedChildren(0, Integer.MAX_VALUE);
		this.root.renderOverModels(this.batch, this.glyphLayout);
		this.root.setRenderedChildren(front, Integer.MAX_VALUE);
		this.root.render(this.batch, null, this.glyphLayout);
		assertEquals(Arrays.asList("287", "dialog", "on dialog"), this.drawn);
	}

	@Test
	void oneMadeAsASimpleFrameIsAScriptsOnlyWhenAScriptMadeIt() {
		this.root.getTemplates().put("Sweep", new FrameDefinition(FrameClass.Frame, "STATUSBAR", "Sweep"));
		final UIFrame sweep = this.root.createScriptSimpleFrame("Sweep", this.root, 0);
		TestObjects.set(sweep, "instance", TestObjects.allocate(StillModel.class));
		shown("287", sweep);
		shown("own", this.root.createSimpleFrame("Sweep", this.root, 0));
		assertEquals(Arrays.asList("own", "models", "287", "own dialog"), picture());
	}

	/** Stands for the portrait's own scene, and tells when it is drawn. */
	private final class PortraitScene extends SimpleScene {
		private PortraitScene() {
			super(null, null);
		}

		@Override
		public void update(final float dt) {
			ScriptModelChildrenTest.this.drawn.add("portrait");
		}
	}

	private void watch(final UIFrame portrait) {
		final PortraitScene scene = TestObjects.allocate(PortraitScene.class);
		TestObjects.set(scene, "this$0", this);
		TestObjects.set(scene, "camera", new Camera());
		TestObjects.set(portrait, "scene", scene);
	}

	@Test
	void whatAScriptPutsOnAPortraitIsDrawnRightAfterIt() {
		final Graphics before = Gdx.graphics;
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
				new Class<?>[] { Graphics.class }, (proxy, method, arguments) -> 0f);
		try {
			final UIFrame portrait = this.root.createScriptFrameByType("SPRITE", "MapPortrait", this.root, "", 0);
			watch(portrait);
			shown("name", portrait);
			assertEquals(Arrays.asList("portrait", "name", "models", "own dialog"), picture());
			portrait.setVisible(false);
			final UIFrame own = this.root.createFrameByType("SPRITE", "OwnPortrait", this.root, "", 0);
			watch(own);
			shown("own", own);
			assertEquals(Arrays.asList("own", "portrait", "models", "own dialog"), picture());
		}
		finally {
			Gdx.graphics = before;
		}
	}

	@Test
	void theEnginesOwnSweepsAndModelsWithoutChildrenAreAsBefore() {
		scriptSprite("SPRITE", "Alone", this.root);
		final SpriteFrame own = (SpriteFrame) this.root.createFrameByType("SPRITE", "Own", this.root, "", 0);
		final Shown child = shown("child", own);
		assertEquals(Arrays.asList("child", "models", "own dialog"), picture());
		assertSame(child, own.getChildFrames().get(0));
		own.setVisible(false);
		assertEquals(Collections.singletonList("own dialog"), picture().subList(1, 2));
	}

	@Test
	void aFrameWithoutAModelDrawsItsChildrenInItsPlace() {
		final UIFrame container = this.root.createScriptFrameByType("SPRITE", "Container", this.root, "", 0);
		shown("inside", container);
		shown("later board", this.root);
		assertEquals(Arrays.asList("inside", "later board", "models", "own dialog"), picture());
	}
}
