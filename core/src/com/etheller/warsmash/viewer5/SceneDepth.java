package com.etheller.warsmash.viewer5;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.TargetMemory;
import com.etheller.warsmash.viewer5.gl.VertexArrays;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxShaders;

/**
 * How far away the world is that is drawn already, for particles that fade where they come near to it. It is only there
 * in a frame that has it anyway: another feature keeps the depth as a texture, or the chip reads the depth of the pixel
 * it draws. A phone that cannot do the latter goes without: to read the texture it would have to put the picture away
 * and fetch it again for each run of such particles.
 */
public final class SceneDepth {
	/** Not one of those that the particles' own textures are on. */
	private static final int UNIT = 1;
	private static final String CHIP_READS = "GL_ARM_shader_framebuffer_fetch_depth_stencil";

	/** Whether the chip reads the depth itself, or else whether a texture of it may be read. */
	private final boolean chipReads = isPhone() && Gdx.graphics.supportsExtension(CHIP_READS);
	private final boolean textureReads = !isPhone();
	private ShaderProgram program;
	private boolean refused;
	private final VertexArrays arrays = new VertexArrays(Gdx.gl30);

	private int framebuffer;
	private int colorFramebuffer;
	private int texture;
	private float texelX;
	private float texelY;
	private float linearX;
	private float linearY;
	private boolean reading;
	private boolean bound;

	/** The most copies of the depth in a frame: past that, going to the picture without the depth costs less. */
	private static final int MOST_COPIES = 4;
	/** The GL the copy was made with, which leaves deletes alone once its context is lost. */
	private GL30 gl;
	private int copy;
	private int copyWidth;
	private int copyHeight;
	private int copies;
	private boolean copyFailed;
	private boolean copyCurrent;
	private boolean readingCopy;
	/** What the unit is said to hold while that is the copy. */
	private final Object copyBound = new Object();
	private int width;
	private int height;

	private static boolean isPhone() {
		return Gdx.graphics.getGLVersion().getType() == GLVersion.Type.GLES;
	}

	/** @param texture whether the depth of the frame is kept as a texture */
	boolean isThere(final boolean texture) {
		return this.chipReads || (texture && this.textureReads);
	}

	/**
	 * Begins a frame.
	 *
	 * @param framebuffer      what the world is drawn into
	 * @param colorFramebuffer the same picture without the depth
	 * @param texture          the depth, which is left alone when the chip reads it
	 */
	void begin(final Camera camera, final int framebuffer, final int colorFramebuffer, final int texture,
			final int width, final int height) {
		final float[] projection = camera.projection().val;
		this.linearX = (1f + projection[Matrix4.M22]) / projection[Matrix4.M23];
		this.linearY = 2f / projection[Matrix4.M23];
		this.framebuffer = framebuffer;
		this.colorFramebuffer = colorFramebuffer;
		this.texture = this.chipReads ? 0 : texture;
		this.texelX = 1f / Math.max(1, width);
		this.texelY = 1f / Math.max(1, height);
		this.width = width;
		this.height = height;
		this.copies = 0;
		this.copyCurrent = false;
	}

	/** Whether particles can be drawn with {@link #getProgram}; the first time it is compiled, if it was not before. */
	public boolean isReady(final WebGL webGL) {
		if ((this.program == null) && !this.refused) {
			this.refused = !webGL.compileOptional("The soft particles", () -> this.program = webGL.createShaderProgram(
					MdxShaders.SOFT + MdxShaders.vsParticles(),
					(this.chipReads ? MdxShaders.CHIP_READS_DEPTH : "") + MdxShaders.SOFT + MdxShaders.fsParticles));
		}
		return this.program != null;
	}

	/** Draws like the one of the other particles, and has the uniforms of {@link #read} besides. */
	public ShaderProgram getProgram() {
		return this.program;
	}

	/** For the program alone. */
	public VertexArrays getArrays() {
		return this.arrays;
	}

	/** Lets go of the copy with the picture it is one of. */
	void releaseCopy() {
		if (this.copy != 0) {
			this.gl.glDeleteTexture(this.copy);
			this.copy = 0;
		}
		this.copyFailed = false;
	}

	void dispose() {
		releaseCopy();
		this.arrays.dispose();
	}

	/**
	 * Lets the program, which is in use, read the depth. Until {@link #endReading} nothing is tested against the depth
	 * where that is read from a texture: the program leaves out what is hidden itself.
	 *
	 * @param softness the distance over which the particles fade
	 */
	public void read(final GL20 gl, final int atDepth, final int atTexel, final int atLinear, final int atSoftness,
			final float softness) {
		if (this.texture != 0) {
			if (!this.reading) {
				this.reading = true;
				this.readingCopy = copyDepth();
				if (!this.readingCopy) {
					gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.colorFramebuffer);
				}
			}
			final Object read = this.readingCopy ? this.copyBound : this;
			if (!DrawState.holdsTexture(UNIT, read)) {
				DrawState.activateUnit(gl, UNIT);
				gl.glBindTexture(GL20.GL_TEXTURE_2D, this.readingCopy ? this.copy : this.texture);
				DrawState.textureBound(UNIT, read);
				this.bound = true;
			}
			if (this.readingCopy) {
				DrawState.depthTest(gl, false);
			}
			this.program.setUniformi(atDepth, UNIT);
			this.program.setUniformf(atTexel, this.texelX, this.texelY);
		}
		this.program.setUniformf(atLinear, this.linearX, this.linearY);
		this.program.setUniformf(atSoftness, 1f / softness);
	}

	/**
	 * Has the copy hold the depth of all that is drawn so far.
	 *
	 * @return false when there is none to read
	 */
	private boolean copyDepth() {
		if (this.copyCurrent) {
			return true;
		}
		if (this.copyFailed || (this.copies == MOST_COPIES)) {
			return false;
		}
		final GL30 gl = Gdx.gl30;
		DrawState.activateUnit(gl, UNIT);
		if ((this.copy != 0) && ((this.copyWidth != this.width) || (this.copyHeight != this.height))) {
			releaseCopy();
		}
		final boolean made = this.copy == 0;
		if (made) {
			this.gl = gl;
			TargetMemory.begin(gl);
			this.copy = gl.glGenTexture();
		}
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.copy);
		DrawState.textureBound(UNIT, this.copyBound);
		this.bound = true;
		if (made) {
			this.copyWidth = this.width;
			this.copyHeight = this.height;
			gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT24, this.width, this.height, 0,
					GL20.GL_DEPTH_COMPONENT, GL20.GL_UNSIGNED_INT, null);
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_NEAREST);
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_NEAREST);
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
			gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
		}
		gl.glCopyTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, 0, 0, this.width, this.height);
		if (made && TargetMemory.ranOut(gl)) {
			releaseCopy();
			DrawState.textureBound(UNIT, null);
			this.copyFailed = true;
			return false;
		}
		this.copies++;
		this.copyCurrent = true;
		return true;
	}

	/** Something was drawn that has a depth of its own. */
	public void depthDrawn() {
		this.copyCurrent = false;
	}

	/** The picture is tested against its depth again, for what else is drawn. */
	public void endReading(final GL20 gl) {
		if (this.reading) {
			this.reading = false;
			if (this.readingCopy) {
				DrawState.depthTest(gl, true);
			}
			else {
				gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, this.framebuffer);
			}
		}
	}

	/** Nothing reads the depth any more until the next frame. */
	public void end() {
		if (this.bound) {
			this.bound = false;
			final GL30 gl = Gdx.gl30;
			gl.glActiveTexture(GL20.GL_TEXTURE0 + UNIT);
			gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
			gl.glActiveTexture(GL20.GL_TEXTURE0);
		}
	}
}
