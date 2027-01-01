package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.math.Quaternion;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3iFlags;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

public class WaveBuilder {
	/** Depth of the water, in terrain units, from which on a corner counts as under water for the waves. */
	static final float WAVES_DEPTH = 25f / 128f;

	private final int[] mapSize;
	private final DataTable waterTable;
	private final War3MapViewer viewer;
	private final RenderCorners corners;
	private final float[] centerOffset;
	private final float waterHeightOffset;
	private float[] locations;
	private int nextRow;

	private final Map<String, MdxModel> models;
	private final List<MdxComplexInstance> waves = new ArrayList<>();
	private final char tileset;
	private boolean inFog;
	private final War3MapW3i w3iFile;

	public WaveBuilder(final int[] mapSize, final DataTable waterTable, final War3MapViewer viewer,
			final RenderCorners corners, final float[] centerOffset, final float waterHeightOffset,
			final War3MapW3e w3eFile, final War3MapW3i w3iFile) {
		this.mapSize = mapSize;
		this.waterTable = waterTable;
		this.viewer = viewer;
		this.corners = corners;
		this.centerOffset = centerOffset;
		this.waterHeightOffset = waterHeightOffset;
		this.tileset = w3eFile.getTileset();
		this.w3iFile = w3iFile;
		this.models = new HashMap<>();
	}

	/**
	 * Makes the waves of the next rows of the map, for about so long.
	 *
	 * @return whether all are made
	 */
	public boolean createWaves(final long nanos) {
		final long end = System.nanoTime() + nanos;
		final int columns = this.mapSize[0];
		final int rows = this.mapSize[1];
		final Element waterRow = this.waterTable.get(this.tileset + "Sha");
		if (waterRow == null) {
			return true;
		}

		final long wavesCliff = (this.w3iFile.getFlags() & War3MapW3iFlags.SHOW_WATER_WAVES_ON_CLIFF_SHORES);
		final long wavesRolling = (this.w3iFile.getFlags() & War3MapW3iFlags.SHOW_WATER_WAVES_ON_ROLLING_SHORES);

		final String shoreline = waterRow.getField("shoreDir") + "\\" + waterRow.getField("shoreSFile") + "\\"
				+ waterRow.getField("shoreSFile") + "0.mdx";
		final String outsideCorner = waterRow.getField("shoreDir") + "\\" + waterRow.getField("shoreOCFile") + "\\"
				+ waterRow.getField("shoreOCFile") + "0.mdx";
		final String insideCorner = waterRow.getField("shoreDir") + "\\" + waterRow.getField("shoreICFile") + "\\"
				+ waterRow.getField("shoreICFile") + "0.mdx";

		// Outland's waves show in the fog as well
		this.inFog = waterRow.getFieldValue("shoreInFog") != 0;
		this.locations = new float[3];

		while (this.nextRow < (rows - 1)) {
			final int y = this.nextRow++;
			for (int x = 0; x < (columns - 1); ++x) {
				if (this.corners.hasWater(x, y) || this.corners.hasWater(x + 1, y)
						|| this.corners.hasWater(x + 1, y + 1) || this.corners.hasWater(x, y + 1)) {
					final int layer = this.corners.getLayerHeight(x, y);
					final boolean isCliff = (layer != this.corners.getLayerHeight(x + 1, y))
							|| (layer != this.corners.getLayerHeight(x + 1, y + 1))
							|| (layer != this.corners.getLayerHeight(x, y + 1));
					if (isCliff && (wavesCliff == 0)) {
						continue;
					}
					if (!isCliff && (wavesRolling == 0)) {
						continue;
					}
					final int ad = this.corners.isDeep(x, y) ? 1 : 0;
					final int bd = this.corners.isDeep(x + 1, y) ? 1 : 0;
					final int cd = this.corners.isDeep(x + 1, y + 1) ? 1 : 0;
					final int dd = this.corners.isDeep(x, y + 1) ? 1 : 0;
					final int count = ad + bd + cd + dd;
					this.locations[0] = (x * 128.0f) + this.centerOffset[0] + 64.0f;
					this.locations[1] = (y * 128.0f) + this.centerOffset[1] + 64.0f;
					this.locations[2] = ((((this.corners.getWaterHeight(x, y) + this.corners.getWaterHeight(x + 1, y)
							+ this.corners.getWaterHeight(x + 1, y + 1) + this.corners.getWaterHeight(x, y + 1)) / 4f) + this.waterHeightOffset) * 128.0f) + 1.0f;
					if (count == 1) {
						addModelInstance(insideCorner, rotation(ad, bd, cd/* , dd */) - ((3 * Math.PI) / 4));
					}
					else if (count == 2) {
						final double rot = rotation2(ad, bd, cd, dd);
						if (!Double.isNaN(rot)) {
							addModelInstance(shoreline, rot);
						}
					}
					else if (count == 3) {
						addModelInstance(outsideCorner,
								rotation(1 ^ ad, 1 ^ bd, 1 ^ cd/* , 1 ^ dd */) + ((5 * Math.PI) / 4));
					}
				}
			}
			if (System.nanoTime() >= end) {
				break;
			}
		}
		return this.nextRow >= (rows - 1);
	}

	private void addModelInstance(final String path, final double rotation) {
		if (!this.models.containsKey(path)) {
			this.models.put(path,
					(MdxModel) this.viewer.load(path, this.viewer.wc3PathSolver, this.viewer.solverParams));
		}
		final MdxModel model = this.models.get(path);
		final MdxComplexInstance instance = (MdxComplexInstance) model.addInstance();
		instance.setLocation(this.locations);
		instance.setLocalRotation(new Quaternion().setFromAxisRad(RenderMathUtils.VEC3_UNIT_Z, (float) rotation));
		instance.setScene(this.viewer.worldScene);
		this.viewer.standOnRepeat(instance);
		if (!this.inFog) {
			this.waves.add(instance);
		}
	}

	/**
	 * Measured on 1.29: a shore out of sight has no waves, one in sight has them in full light, also where the ground is
	 * dark past the playable area.
	 *
	 * @param states the cells of the fog of war, rows of fogWidth
	 * @param stateByCell the fog state each cell value stands for
	 */
	public void updateFog(final byte[] states, final int fogWidth, final PathingGrid pathingGrid,
			final CFogState[] stateByCell) {
		for (int i = 0; i < this.waves.size(); i++) {
			final MdxComplexInstance wave = this.waves.get(i);
			final int index = (pathingGrid.getFogOfWarIndexY(wave.localLocation.y) * fogWidth)
					+ pathingGrid.getFogOfWarIndexX(wave.localLocation.x);
			wave.emittersSuppressed = isOutOfSight(states, index, stateByCell);
		}
	}

	static boolean isOutOfSight(final byte[] states, final int index, final CFogState[] stateByCell) {
		return (index >= 0) && (index < states.length)
				&& !CFogState.VISIBLE.equals(stateByCell[states[index] & 0xFF]);
	}

	private static double rotation(final int a, final int b, final int c) {
		if (a != 0) {
			return (-3 * Math.PI) / 4;
		}
		if (b != 0) {
			return -Math.PI / 4;
		}
		if (c != 0) {
			return Math.PI / 4;
		}
		return (3 * Math.PI) / 4;
	}

	private static double rotation2(final int a, final int b, final int c, final int d) {
		if ((a != 0) && (b != 0)) {
			return -Math.PI / 2;
		}
		if ((b != 0) && (c != 0)) {
			return 0;
		}
		if ((c != 0) && (d != 0)) {
			return Math.PI / 2;
		}
		if ((a != 0) && (d != 0)) {
			return Math.PI;
		}
		return Double.NaN;
	}
}
