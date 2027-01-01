package com.etheller.warsmash.viewer5;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.gl.TargetMemory;
import com.etheller.warsmash.viewer5.gl.WebGL;

/**
 * Draws the world into a render target smaller than the screen and stretches the result over the world's rectangle,
 * for devices that cannot fill every pixel of their screen at full speed. The interface is drawn afterwards on the
 * screen itself, so it stays sharp; the world camera keeps the full rectangle, so a click maps to the same place.
 * <p>
 * The target can also hold the world in half floats, which {@link HdrResolve} turns into the screen picture (exposure,
 * tone curve, bloom) instead of a plain copy. That target is drawn at the render scale like any other.
 * <p>
 * Below the full size the stretched picture can be sharpened in the pass that stretches it ({@link SharpenPass}, or
 * the last pass of {@link HdrResolve}), so the sharpen costs no pass of its own.
 * <p>
 * For the {@link AmbientOcclusionPass} and the {@link DepthOfFieldPass} the depth is a texture instead of a buffer.
 */
public final class RenderScaler {
	/** The framebuffer the world is drawn into now, for code that must come back to it from another one. */
	private static int currentTarget;

	/** The GL the targets were made with, which leaves deletes alone once its context is lost. */
	private GL30 gl;
	private int framebuffer;
	private int colorBuffer;
	private int depthBuffer;
	private int width;
	private int height;
	/**
	 * Targets of so many pixels or more are not tried again: 0 when the device cannot make any, else the size the memory
	 * did not do for, as a smaller scale may be set later.
	 */
	private long failedFrom = Long.MAX_VALUE;
	private long hdrFailedFrom = Long.MAX_VALUE;
	private boolean hdr;
	/** The 8 bit colour is a texture the sharpen reads, rather than a buffer the stretch copies. */
	private boolean sharpenTarget;
	private boolean sharpenFailed;
	/** The depth is a texture, and {@link #colorFramebuffer} is there to draw on the colour while it is read. */
	private boolean depthTexture;
	private boolean depthTextureFailed;
	private boolean occlusionWanted;
	private boolean occlusionFailed;
	private boolean focusFailed;
	private int colorFramebuffer;
	private final IntBuffer depthAttachment = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
			.asIntBuffer().put(0, GL20.GL_DEPTH_ATTACHMENT);
	private float sharpen;
	private boolean active;
	private HdrResolve resolve;
	private SharpenPass sharpenPass;
	private EdgeSmoothPass edgeSmoothPass;
	private boolean edgesFailed;
	private AmbientOcclusionPass occlusionPass;
	private DepthOfFieldPass focusPass;
	private SceneDepth sceneDepth;

	public static int currentTarget() {
		return currentTarget;
	}

	/**
	 * Before the world is drawn: a frame that was never ended, of whatever map, leaves its target named here, and the
	 * shadows of a world drawn on the screen would go on in that.
	 */
	public static void forgetUnendedFrame() {
		if (currentTarget != 0) {
			currentTarget = 0;
			Gdx.gl30.glBindFramebuffer(GL20.GL_FRAMEBUFFER, 0);
		}
	}

	/**
	 * Starts drawing into a target of the given part of the full size.
	 *
	 * @return false when the device cannot make the target, which leaves the drawing on the screen
	 */
	public boolean begin(final int fullWidth, final int fullHeight, final float scale) {
		return begin(fullWidth, fullHeight, scale, false);
	}

	/** The strength of the sharpen of a picture drawn below the full size, from 0 (none) to 1. */
	public void setSharpen(final float sharpen) {
		this.sharpen = Math.max(0f, Math.min(1f, sharpen));
	}

	/** Whether the world is drawn into the target now, between {@link #begin} and {@link #end}. */
	public boolean isActive() {
		return this.active;
	}

	/** Whether the target holds half floats, which {@link #end} turns into the screen picture. */
	public boolean isHdr() {
		return this.hdr;
	}

	/**
	 * Starts drawing into a target of the given part of the full size, in half floats when the caller wants the
	 * Reforged picture and the device can draw into such a target (otherwise the plain 8 bit target, or none at full
	 * size).
	 *
	 * @return false when the device cannot make the target, which leaves the drawing on the screen
	 */
	public boolean begin(final int fullWidth, final int fullHeight, final float scale, final boolean wantHdr) {
		return begin(fullWidth, fullHeight, scale, wantHdr, false);
	}

	public boolean begin(final int fullWidth, final int fullHeight, final float scale, final boolean wantHdr,
			final boolean wantOcclusion) {
		return begin(fullWidth, fullHeight, scale, wantHdr, wantOcclusion, false);
	}

	/**
	 * The same, with a target that {@link #occlude} and {@link #focus} can work on when the caller wants that and the
	 * device can; what one that is not wanted holds is let go.
	 */
	public boolean begin(final int fullWidth, final int fullHeight, final float scale, final boolean wantHdr,
			final boolean wantOcclusion, final boolean wantFocus) {
		this.occlusionWanted = wantOcclusion;
		if (!wantOcclusion) {
			releaseOcclusion();
		}
		if (!wantFocus) {
			releaseFocus();
		}
		final int wantedWidth = Math.max(1, (int) Math.ceil(fullWidth * scale));
		final int wantedHeight = Math.max(1, (int) Math.ceil(fullHeight * scale));
		final long pixels = (long) wantedWidth * wantedHeight;
		if (pixels >= this.failedFrom) {
			dispose();
			return false;
		}
		final boolean useHdr = wantHdr && (pixels < this.hdrFailedFrom) && hdrDrawable();
		final boolean useSharpenTarget = !useHdr && !this.sharpenFailed && (this.sharpen > 0) && (scale < 1f);
		final boolean useDepthTexture = (wantOcclusion && canOcclude()) || (wantFocus && canFocus());
		if (((this.hdr != useHdr) || (this.sharpenTarget != useSharpenTarget)
				|| (this.depthTexture != useDepthTexture)) && (this.framebuffer != 0)) {
			dispose();
		}
		final GL30 gl = Gdx.gl30;
		if ((this.framebuffer == 0) || (wantedWidth != this.width) || (wantedHeight != this.height)) {
			dispose();
			this.gl = gl;
			TargetMemory.begin(gl);
			this.framebuffer = gl.glGenFramebuffer();
			if (useHdr || useSharpenTarget) {
				this.colorBuffer = gl.glGenTexture();
				gl.glBindTexture(GL20.GL_TEXTURE_2D, this.colorBuffer);
				if (useHdr) {
					gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, wantedWidth, wantedHeight, 0, GL20.GL_RGBA,
							GL30.GL_HALF_FLOAT, null);
				}
				else {
					gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_RGBA8, wantedWidth, wantedHeight, 0, GL20.GL_RGBA,
							GL20.GL_UNSIGNED_BYTE, null);
				}
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR);
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
			}
			else {
				this.colorBuffer = gl.glGenRenderbuffer();
				gl.glBindRenderbuffer(GL20.GL_RENDERBUFFER, this.colorBuffer);
				gl.glRenderbufferStorage(GL20.GL_RENDERBUFFER, GL30.GL_RGBA8, wantedWidth, wantedHeight);
			}
			if (useDepthTexture) {
				this.depthBuffer = gl.glGenTexture();
				gl.glBindTexture(GL20.GL_TEXTURE_2D, this.depthBuffer);
				gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT24, wantedWidth, wantedHeight, 0,
						GL20.GL_DEPTH_COMPONENT, GL20.GL_UNSIGNED_INT, null);
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_NEAREST);
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_NEAREST);
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
				gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
				gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
				this.colorFramebuffer = gl.glGenFramebuffer();
				gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.colorFramebuffer);
				attachColor(gl, useHdr || useSharpenTarget);
			}
			else {
				this.depthBuffer = gl.glGenRenderbuffer();
				gl.glBindRenderbuffer(GL20.GL_RENDERBUFFER, this.depthBuffer);
				gl.glRenderbufferStorage(GL20.GL_RENDERBUFFER, GL30.GL_DEPTH_COMPONENT24, wantedWidth, wantedHeight);
			}
			gl.glBindRenderbuffer(GL20.GL_RENDERBUFFER, 0);
			gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.framebuffer);
			attachColor(gl, useHdr || useSharpenTarget);
			if (useDepthTexture) {
				gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_DEPTH_ATTACHMENT, GL20.GL_TEXTURE_2D,
						this.depthBuffer, 0);
			}
			else {
				gl.glFramebufferRenderbuffer(GL20.GL_FRAMEBUFFER, GL20.GL_DEPTH_ATTACHMENT, GL20.GL_RENDERBUFFER,
						this.depthBuffer);
			}
			final int status = gl.glCheckFramebufferStatus(GL20.GL_FRAMEBUFFER);
			final boolean outOfMemory = TargetMemory.ranOut(gl);
			if (outOfMemory || (status != GL20.GL_FRAMEBUFFER_COMPLETE)) {
				final String cause = outOfMemory ? "has no memory" : "is incomplete (" + status + ")";
				gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, 0);
				this.hdr = useHdr;
				this.sharpenTarget = useSharpenTarget;
				this.depthTexture = useDepthTexture;
				dispose();
				if (useDepthTexture) {
					this.depthTextureFailed = true;
					final boolean made = ((scale < 1f) || wantHdr) && begin(fullWidth, fullHeight, scale, wantHdr, false);
					if ((useHdr && !this.hdr) || (useSharpenTarget && this.sharpenFailed)) {
						// The picture itself could not be made: the depth may do with the plain one.
						this.depthTextureFailed = false;
						return begin(fullWidth, fullHeight, scale, wantHdr, wantOcclusion, wantFocus);
					}
					Log.error("The world target with a depth texture " + cause
							+ "; drawing without ambient occlusion and depth of field");
					return made;
				}
				if (useHdr) {
					Log.error("The half float world target " + cause + "; drawing without it");
					this.hdrFailedFrom = outOfMemory ? pixels : 0;
					return begin(fullWidth, fullHeight, scale, false);
				}
				if (useSharpenTarget) {
					Log.error("The sharpened render scale target " + cause + "; drawing without sharpen");
					this.sharpenFailed = true;
					return begin(fullWidth, fullHeight, scale, false);
				}
				Log.error("The render scale target " + cause + "; drawing at full size");
				this.failedFrom = outOfMemory ? pixels : 0;
				return false;
			}
			this.width = wantedWidth;
			this.height = wantedHeight;
			this.hdr = useHdr;
			this.sharpenTarget = useSharpenTarget;
			this.depthTexture = useDepthTexture;
		}
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.framebuffer);
		// All of it and not only the world's part: the bloom reads the rest, and a phone's chip fetches the last picture
		// from the memory for a target that is not cleared as a whole.
		gl.glDisable(GL20.GL_SCISSOR_TEST);
		gl.glDepthMask(true);
		gl.glClearColor(0, 0, 0, 1);
		gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
		gl.glEnable(GL20.GL_SCISSOR_TEST);
		currentTarget = this.framebuffer;
		this.active = true;
		return true;
	}

	/** Attaches the picture to the bound framebuffer. */
	private void attachColor(final GL30 gl, final boolean texture) {
		if (texture) {
			gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, GL20.GL_TEXTURE_2D,
					this.colorBuffer, 0);
		}
		else {
			gl.glFramebufferRenderbuffer(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, GL20.GL_RENDERBUFFER,
					this.colorBuffer);
		}
	}

	/** Whether the device has not failed to make what {@link #occlude} needs. */
	public boolean canOcclude() {
		return !this.occlusionFailed && !this.depthTextureFailed;
	}

	/**
	 * Darkens the corners of the solid world drawn so far, in a target begun for it; drawing goes on in the target.
	 *
	 * @param camera the world camera
	 * @param fog    the fog the world was drawn in
	 * @param scale  the scale the scenes drew with, see {@link Scene#scaled}
	 */
	public void occlude(final WebGL webGL, final Camera camera, final FogSettings fog, final float scale) {
		if (this.active && this.depthTexture && this.occlusionWanted && canOcclude() && readyToOcclude(webGL)
				&& !occlusionPass().draw(webGL, camera, fog, scale, this.framebuffer, this.colorFramebuffer, this.depthBuffer)) {
			Log.error("The target of the ambient occlusion cannot be made; drawing without it");
			this.occlusionFailed = true;
		}
	}

	/**
	 * The depth of the solid world, once that is drawn, for the see-through things that follow.
	 *
	 * @param camera the world camera
	 * @return null when this frame does not have it for nothing
	 */
	public SceneDepth sceneDepth(final Camera camera) {
		final boolean texture = this.active && this.depthTexture;
		if (this.sceneDepth == null) {
			this.sceneDepth = new SceneDepth();
		}
		if (!this.sceneDepth.isThere(texture)) {
			return null;
		}
		this.sceneDepth.begin(camera, this.framebuffer, this.colorFramebuffer, texture ? this.depthBuffer : 0, this.width,
				this.height);
		return this.sceneDepth;
	}

	/**
	 * Compiles what draws with {@link #sceneDepth}, if there are going to be frames that have it.
	 *
	 * @param texture whether something is on that keeps the depth
	 */
	public void prepareSceneDepth(final WebGL webGL, final boolean texture) {
		if (this.sceneDepth == null) {
			this.sceneDepth = new SceneDepth();
		}
		if (this.sceneDepth.isThere(texture && !this.depthTextureFailed)) {
			this.sceneDepth.isReady(webGL);
		}
	}

	/** Whether the device has not failed to make what {@link #focus} needs. */
	public boolean canFocus() {
		return !this.focusFailed && !this.depthTextureFailed;
	}

	/**
	 * Blurs what is out of the camera's focus, once the whole world is drawn in a target begun for it and before
	 * {@link #end}.
	 *
	 * @param camera   the world camera
	 * @param scale    the scale the scenes drew with, see {@link Scene#scaled}
	 * @param distance the distance from the camera that is sharp
	 * @param blur     how much the blur grows away from there
	 */
	public void focus(final WebGL webGL, final Camera camera, final float scale, final float distance,
			final float blur) {
		if (this.active && this.depthTexture && canFocus() && readyToFocus(webGL) && !focusPass().draw(webGL, camera, scale,
				this.colorFramebuffer, this.depthBuffer, this.hdr, this.height, distance, blur, this.edgeSmoothPass)) {
			Log.error("The picture's copy for the depth of field cannot be made; drawing without it");
			this.focusFailed = true;
		}
	}

	/** Compiles what {@link #focus} draws with. */
	public void prepareFocus(final WebGL webGL) {
		if (canFocus()) {
			readyToFocus(webGL);
		}
	}

	private boolean readyToFocus(final WebGL webGL) {
		if (focusPass().isPrepared()
				|| webGL.compileOptional("The depth of field", () -> focusPass().prepare(webGL))) {
			return true;
		}
		this.focusFailed = true;
		releaseFocus();
		return false;
	}

	private DepthOfFieldPass focusPass() {
		if (this.focusPass == null) {
			this.focusPass = new DepthOfFieldPass();
		}
		return this.focusPass;
	}

	private void releaseFocus() {
		if (this.focusPass != null) {
			this.focusPass.dispose();
			this.focusPass = null;
		}
	}

	private void releaseOcclusion() {
		if (this.occlusionPass != null) {
			this.occlusionPass.dispose();
			this.occlusionPass = null;
		}
	}

	/** Compiles what {@link #occlude} draws with. */
	public void prepareOcclusion(final WebGL webGL) {
		if (canOcclude()) {
			readyToOcclude(webGL);
		}
	}

	private boolean readyToOcclude(final WebGL webGL) {
		if (occlusionPass().isPrepared()
				|| webGL.compileOptional("The ambient occlusion", () -> occlusionPass().prepare(webGL))) {
			return true;
		}
		this.occlusionFailed = true;
		releaseOcclusion();
		return false;
	}

	private AmbientOcclusionPass occlusionPass() {
		if (this.occlusionPass == null) {
			this.occlusionPass = new AmbientOcclusionPass();
		}
		return this.occlusionPass;
	}

	/**
	 * Compiles what {@link #end} draws a picture begun with these values with: done with the first picture, it held up
	 * the first frame of the game.
	 */
	public void prepare(final WebGL webGL, final float scale, final boolean wantHdr) {
		final boolean sharpened = (scale < 1f) && (this.sharpen > 0);
		if (wantHdr && (this.hdrFailedFrom > 0) && hdrDrawable()) {
			if (resolve().prepare(webGL, sharpened)) {
				return;
			}
			this.hdrFailedFrom = 0;
		}
		if (sharpened && !this.sharpenFailed) {
			readyToSharpen(webGL);
		}
	}

	private boolean readyToSharpen(final WebGL webGL) {
		if (sharpenPass().isPrepared()
				|| webGL.compileOptional("The sharpening of the picture", () -> sharpenPass().prepare(webGL))) {
			return true;
		}
		this.sharpenFailed = true;
		return false;
	}

	private HdrResolve resolve() {
		if (this.resolve == null) {
			this.resolve = new HdrResolve();
		}
		return this.resolve;
	}

	private SharpenPass sharpenPass() {
		if (this.sharpenPass == null) {
			this.sharpenPass = new SharpenPass();
		}
		return this.sharpenPass;
	}

	/** Half float colour needs the float colour buffer extension on a phone; a desktop driver always draws to it. */
	private static boolean hdrDrawable() {
		if (Gdx.graphics.getGLVersion().getType() != com.badlogic.gdx.graphics.glutils.GLVersion.Type.GLES) {
			return true;
		}
		return Gdx.graphics.supportsExtension("GL_EXT_color_buffer_float")
				|| Gdx.graphics.supportsExtension("GL_EXT_color_buffer_half_float");
	}

	/** Goes back to the screen without the picture drawn so far. */
	public void abandonFrame() {
		if (this.active) {
			currentTarget = 0;
			this.active = false;
			Gdx.gl30.glBindFramebuffer(GL20.GL_FRAMEBUFFER, 0);
		}
	}

	/** Goes back to the screen, for {@link #end} to bring the picture there. */
	public void leave() {
		final GL30 gl = Gdx.gl30;
		if (Gdx.graphics.getGLVersion().getType() == GLVersion.Type.GLES) {
			// the next frame clears it, and a phone's chip would write it to the memory for nothing
			gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.framebuffer);
			gl.glInvalidateFramebuffer(GL20.GL_FRAMEBUFFER, 1, this.depthAttachment);
		}
		currentTarget = 0;
		this.active = false;
		gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, 0);
	}

	/**
	 * Stretches the drawn part, once the target is left, into the world's rectangle.
	 *
	 * @param world the world camera's rectangle
	 * @param scale the scale the scenes drew with, see {@link Scene#scaled}
	 */
	public void end(final WebGL webGL, final Rectangle world, final float scale) {
		final GL30 gl = Gdx.gl30;
		if (this.hdr) {
			if (resolve().draw(webGL, this.colorBuffer, this.width, this.height, world, scale,
					scale < 1f ? this.sharpen : 0f)) {
				return;
			}
			// this one picture goes to the screen as it is
			this.hdrFailedFrom = 0;
		}
		if (this.sharpenTarget && !this.sharpenFailed && readyToSharpen(webGL)) {
			sharpenPass().draw(webGL, this.colorBuffer, this.width, this.height, world, scale, this.sharpen);
			return;
		}
		final int sourceX = Scene.scaled(world.x, scale);
		final int sourceY = Scene.scaled(world.y, scale);
		final int sourceWidth = Math.max(1, Scene.scaled(world.width, scale));
		final int sourceHeight = Math.max(1, Scene.scaled(world.height, scale));
		final int x = (int) world.x;
		final int y = (int) world.y;
		gl.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.framebuffer);
		gl.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
		gl.glDisable(GL20.GL_SCISSOR_TEST);
		gl.glColorMask(true, true, true, true);
		gl.glBlitFramebuffer(sourceX, sourceY, sourceX + sourceWidth, sourceY + sourceHeight, x, y,
				x + (int) world.width, y + (int) world.height, GL20.GL_COLOR_BUFFER_BIT, GL20.GL_LINEAR);
		gl.glEnable(GL20.GL_SCISSOR_TEST);
		gl.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
	}

	/**
	 * Smooths the edges of the world on the screen, once {@link #end} has brought it there; what the smoothing holds is
	 * let go as soon as it is not wanted.
	 *
	 * @param world the world camera's rectangle
	 */
	public void smoothEdges(final WebGL webGL, final Rectangle world, final boolean wanted) {
		if (wanted && !this.edgesFailed && readyToSmoothEdges(webGL)) {
			edgeSmoothPass().draw(webGL, world);
		}
		else if (this.edgeSmoothPass != null) {
			this.edgeSmoothPass.dispose();
			this.edgeSmoothPass = null;
		}
	}

	/** Whether the edges can be smoothed, as far as it has been tried. */
	public boolean canSmoothEdges() {
		return !this.edgesFailed;
	}

	/** Compiles what {@link #smoothEdges} draws with. */
	public void prepareEdgeSmoothing(final WebGL webGL) {
		if (!this.edgesFailed) {
			readyToSmoothEdges(webGL);
		}
	}

	private boolean readyToSmoothEdges(final WebGL webGL) {
		if (edgeSmoothPass().isPrepared()
				|| webGL.compileOptional("The smoothing of edges", () -> edgeSmoothPass().prepare(webGL))) {
			return true;
		}
		this.edgesFailed = true;
		return false;
	}

	private EdgeSmoothPass edgeSmoothPass() {
		if (this.edgeSmoothPass == null) {
			this.edgeSmoothPass = new EdgeSmoothPass();
		}
		return this.edgeSmoothPass;
	}

	public void dispose() {
		if (currentTarget == this.framebuffer) {
			currentTarget = 0;
		}
		this.active = false;
		if (this.framebuffer != 0) {
			this.gl.glDeleteFramebuffer(this.framebuffer);
			if (this.hdr || this.sharpenTarget) {
				this.gl.glDeleteTexture(this.colorBuffer);
			}
			else {
				this.gl.glDeleteRenderbuffer(this.colorBuffer);
			}
			if (this.depthTexture) {
				this.gl.glDeleteTexture(this.depthBuffer);
				this.gl.glDeleteFramebuffer(this.colorFramebuffer);
			}
			else {
				this.gl.glDeleteRenderbuffer(this.depthBuffer);
			}
		}
		releaseOcclusion();
		releaseFocus();
		if (this.sceneDepth != null) {
			this.sceneDepth.releaseCopy();
		}
		if (this.resolve != null) {
			this.resolve.disposeBloom();
		}
		this.hdr = false;
		this.sharpenTarget = false;
		this.depthTexture = false;
		this.framebuffer = 0;
		this.colorFramebuffer = 0;
		this.colorBuffer = 0;
		this.depthBuffer = 0;
		this.width = 0;
		this.height = 0;
	}

	/** Frees the picture's own targets as well; the viewer calls it when the game ends. */
	public void disposeAll() {
		dispose();
		if (this.sceneDepth != null) {
			this.sceneDepth.dispose();
			this.sceneDepth = null;
		}
		if (this.resolve != null) {
			this.resolve.dispose();
			this.resolve = null;
		}
		if (this.sharpenPass != null) {
			this.sharpenPass.dispose();
			this.sharpenPass = null;
		}
		if (this.edgeSmoothPass != null) {
			this.edgeSmoothPass.dispose();
			this.edgeSmoothPass = null;
		}
	}
}
