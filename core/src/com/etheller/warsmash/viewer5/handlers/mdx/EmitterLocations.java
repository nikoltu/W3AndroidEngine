package com.etheller.warsmash.viewer5.handlers.mdx;

import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.viewer5.gl.CachedShaderProgram;

/**
 * Uniform and attribute locations of the particle shader, found once per program like {@link MdxLocations} does for
 * the model shaders. A location that the program does not have is -1.
 */
final class EmitterLocations {
	final int mvp;
	final int texture;
	final int emitter;
	final int filterMode;
	final int lifeSpan;
	final int timeMiddle;
	final int columns;
	final int rows;
	final int teamColored;
	final int unshaded;
	final int unfogged;
	final int tailKeepsWidth;
	final int headAxes;
	final int fogColor;
	final int fogParams;
	final int fogHeight;
	final int fogOrigin;
	final int lightTexture;
	final int lightCount;
	final int lightTextureHeight;
	final int[] intervals = new int[4];
	final int[] colors = new int[3];
	final int scaling;
	final int[] vertices = new int[4];
	final int cameraZ;
	final int intervalTimes;
	/** Of the program of soft particles alone, see {@link com.etheller.warsmash.viewer5.SceneDepth}. */
	final int sceneDepth;
	final int sceneTexel;
	final int sceneLinear;
	final int softness;
	final int cut;

	final int position;
	/** The four places of a particle, one after another in three attributes. */
	final int places0;
	final int places1;
	final int places2;
	final int health;
	final int color;
	final int tailAndCell;

	/** The pass over the scene whose fog, lights and camera the program has. */
	int pass;
	/** The kind of particles whose values the program has since that pass began, null when others were set. */
	ParticleEmitter2Object particles;

	private final int links;

	private EmitterLocations(final ShaderProgram shader, final int links) {
		this.links = links;
		this.mvp = uniform(shader, "u_mvp");
		this.texture = uniform(shader, "u_texture");
		this.emitter = uniform(shader, "u_emitter");
		this.filterMode = uniform(shader, "u_filterMode");
		this.lifeSpan = uniform(shader, "u_lifeSpan");
		this.timeMiddle = uniform(shader, "u_timeMiddle");
		this.columns = uniform(shader, "u_columns");
		this.rows = uniform(shader, "u_rows");
		this.teamColored = uniform(shader, "u_teamColored");
		this.unshaded = uniform(shader, "u_unshaded");
		this.unfogged = uniform(shader, "u_unfogged");
		this.tailKeepsWidth = uniform(shader, "u_tailKeepsWidth");
		this.headAxes = uniform(shader, "u_headAxes");
		this.fogColor = uniform(shader, "u_fogColor");
		this.fogParams = uniform(shader, "u_fogParams");
		this.fogHeight = uniform(shader, "u_fogHeight");
		this.fogOrigin = uniform(shader, "u_fogOrigin");
		this.lightTexture = uniform(shader, "u_lightTexture");
		this.lightCount = uniform(shader, "u_lightCount");
		this.lightTextureHeight = uniform(shader, "u_lightTextureHeight");
		for (int i = 0; i < this.intervals.length; i++) {
			this.intervals[i] = uniform(shader, "u_intervals[" + i + "]");
		}
		for (int i = 0; i < this.colors.length; i++) {
			this.colors[i] = uniform(shader, "u_colors[" + i + "]");
		}
		this.scaling = uniform(shader, "u_scaling");
		for (int i = 0; i < this.vertices.length; i++) {
			this.vertices[i] = uniform(shader, "u_vertices[" + i + "]");
		}
		this.cameraZ = uniform(shader, "u_cameraZ");
		this.intervalTimes = uniform(shader, "u_intervalTimes");
		this.sceneDepth = uniform(shader, "u_sceneDepth");
		this.sceneTexel = uniform(shader, "u_sceneTexel");
		this.sceneLinear = uniform(shader, "u_sceneLinear");
		this.softness = uniform(shader, "u_softness");
		this.cut = uniform(shader, "u_cut");
		this.position = shader.getAttributeLocation("a_position");
		this.places0 = shader.getAttributeLocation("a_places0");
		this.places1 = shader.getAttributeLocation("a_places1");
		this.places2 = shader.getAttributeLocation("a_places2");
		this.health = shader.getAttributeLocation("a_health");
		this.color = shader.getAttributeLocation("a_color");
		this.tailAndCell = shader.getAttributeLocation("a_tailAndCell");
	}

	private static int uniform(final ShaderProgram shader, final String name) {
		return shader.fetchUniformLocation(name, false);
	}

	/** The locations of the shader the caller has just made current; made again when the program was relinked. */
	static EmitterLocations of(final ShaderProgram shader) {
		if (shader instanceof CachedShaderProgram) {
			final CachedShaderProgram cached = (CachedShaderProgram) shader;
			final Object held = cached.getHolder();
			if ((held instanceof EmitterLocations) && (((EmitterLocations) held).links == cached.getLinks())) {
				return (EmitterLocations) held;
			}
			final EmitterLocations made = new EmitterLocations(shader, cached.getLinks());
			cached.setHolder(made);
			return made;
		}
		return new EmitterLocations(shader, 0);
	}
}
