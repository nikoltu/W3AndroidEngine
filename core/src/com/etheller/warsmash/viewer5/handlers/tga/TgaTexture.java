package com.etheller.warsmash.viewer5.handlers.tga;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import com.etheller.warsmash.datasources.IndependentStream;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.StreamBytes;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.RawOpenGLTextureResource;
import com.etheller.warsmash.viewer5.handlers.ResourceHandler;
import com.etheller.warsmash.viewer5.handlers.blp.MipLevels;

public class TgaTexture extends RawOpenGLTextureResource {

	public TgaTexture(final ModelViewer viewer, final ResourceHandler handler, final String extension,
			final PathSolver pathSolver, final String fetchUrl) {
		super(viewer, extension, pathSolver, fetchUrl, handler);
	}

	@Override
	protected void lateLoad() {

	}

	/** What the helper thread left for {@link #finishLoad}: the picture as it is drawn, or the error that stopped it. */
	private MipLevels preparedLevels;
	private Exception prepareError;

	@Override
	protected void load(final InputStream src, final Object options) {
		if (isShadowTexture()) {
			// read back by the terrain, so it stays whole
			update(decode(src), false);
			return;
		}
		final int sizeRule = this.viewer.getTextureSizeRule();
		final InputStream file;
		try {
			file = src instanceof IndependentStream ? src : readHere(src);
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		if (this.viewer.deferTextureLoad(() -> prepare(file, sizeRule), this::finishLoad, this::dropPrepared)) {
			setPending(true);
			return;
		}
		update(MipLevels.ofPicture(decode(file), sizeRule), false);
	}

	/** The helper thread may not read from the stream of a data source that is not made for it. */
	private static InputStream readHere(final InputStream src) throws IOException {
		try (InputStream stream = src) {
			return new ByteArrayInputStream(StreamBytes.readAll(stream));
		}
	}

	private ArgbImage decode(final InputStream src) {
		try (InputStream stream = src) {
			return TgaFile.readTGAPixels(this.fetchUrl, stream);
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
	}

	private long prepare(final InputStream file, final int sizeRule) {
		try {
			this.preparedLevels = MipLevels.ofPicture(decode(file), sizeRule);
			return this.preparedLevels.byteCount();
		}
		catch (final RuntimeException e) {
			this.prepareError = e;
		}
		catch (final OutOfMemoryError e) {
			// the helper thread dies otherwise, and the texture would stay unfinished
			this.prepareError = new RuntimeException("Out of memory preparing " + this.fetchUrl, e);
		}
		return 0;
	}

	private void dropPrepared() {
		if (this.preparedLevels != null) {
			this.preparedLevels.free();
			this.preparedLevels = null;
		}
	}

	private boolean finishLoad() {
		final Exception failure = this.prepareError;
		this.prepareError = null;
		setPending(false);
		if (isDisposed()) {
			dropPrepared();
			return true;
		}
		if (failure != null) {
			error(failure);
			return true;
		}
		final MipLevels levels = this.preparedLevels;
		this.preparedLevels = null;
		try {
			update(levels, false);
		}
		catch (final RuntimeException e) {
			error(e);
		}
		return true;
	}

}
