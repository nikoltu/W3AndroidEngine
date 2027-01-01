package com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup;

import com.badlogic.gdx.graphics.Texture;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.util.ImageUtils;

/** The picture that stands for a map before its game: the preview made for it, else that of its minimap. */
public final class MapPreview {
	private static final String PREVIEW = "war3mapPreview.blp";
	private static final String MINIMAP = "war3mapMap.blp";

	private MapPreview() {
	}

	public static Texture of(final War3Map map) {
		return of(map.getInternalContentsDataSource(), map);
	}

	/**
	 * @param own the files of the map alone: the game data has a preview of its own, which stands for a map that has no
	 *            picture and must not hide the minimap of one that has
	 * @return null when no picture reads
	 */
	static Texture of(final DataSource own, final DataSource all) {
		final Texture preview = read(own, PREVIEW);
		if (preview != null) {
			return preview;
		}
		final Texture minimap = read(own, MINIMAP);
		return minimap == null ? read(all, PREVIEW) : minimap;
	}

	private static Texture read(final DataSource files, final String path) {
		return ImageUtils.findPicture(files, path) == null ? null : ImageUtils.getAnyExtensionTexture(files, path);
	}
}
