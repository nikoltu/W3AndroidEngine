package com.etheller.warsmash.viewer5;

import com.badlogic.gdx.graphics.Texture;

public interface ViewerTextureRenderable {
	// TODO bind method makes more sense here

	int getGlTarget();

	int getGlHandle();

	/** Whether the picture is still on its way, so that nothing can be drawn with it. */
	default boolean isPending() {
		return false;
	}

	class GdxViewerTextureRenderable implements ViewerTextureRenderable {
		private final com.badlogic.gdx.graphics.Texture gdxTexture;

		public GdxViewerTextureRenderable(final Texture texture) {
			this.gdxTexture = texture;
		}

		@Override
		public int getGlTarget() {
			return this.gdxTexture.glTarget;
		}

		@Override
		public int getGlHandle() {
			return this.gdxTexture.getTextureObjectHandle();
		}
	}
}
