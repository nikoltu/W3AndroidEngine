package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.List;

public class Material {
	public final MdxModel model;
	public final String shader;
	public final List<Layer> layers;

	public Material(final MdxModel model, final String shader, final List<Layer> layers) {
		this.model = model;
		this.shader = shader;
		this.layers = layers;
	}

	/** The material with the maps of one of its HD layers alone; itself when it has no more. */
	Material hdLayer(final int start, final int count) {
		return (start == 0) && (count == this.layers.size()) ? this
				: new Material(this.model, this.shader, this.layers.subList(start, start + count));
	}

}
