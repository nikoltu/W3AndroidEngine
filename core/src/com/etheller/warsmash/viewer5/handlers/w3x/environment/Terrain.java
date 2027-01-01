package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import com.badlogic.gdx.utils.IntIntMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;

import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.StreamBytes;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.Ray;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.FixedIntersector;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.OffHeapBlock;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.ImageUtils.RgbaImage;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WorldEditStrings;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.RawOpenGLTextureResource;
import com.etheller.warsmash.viewer5.Shaders;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.mdx.GroundFog;
import com.etheller.warsmash.viewer5.handlers.mdx.GroundShading;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxShadowCaster;
import com.etheller.warsmash.viewer5.handlers.w3x.DynamicShadowManager;
import com.etheller.warsmash.viewer5.handlers.w3x.PointShadowManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.TerrainTables;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;
import com.etheller.warsmash.viewer5.handlers.w3x.MarkView;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;
import com.etheller.warsmash.viewer5.handlers.w3x.Variations;
import com.etheller.warsmash.viewer5.handlers.w3x.W3xSceneLightManager;
import com.etheller.warsmash.viewer5.handlers.w3x.W3xShaders;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CCliffLayout;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CFogMaskSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

public class Terrain implements GroundShading, GroundFog {
	public static final float CELL_SIZE = 128f;
	private static final String[] colorTags = { "R", "G", "B", "A" };
	private static final float[] sizeHeap = new float[2];
	private static final float[] fourComponentHeap = new float[4];
	private static final Matrix4 tempMatrix = new Matrix4();
	public static boolean WIREFRAME_TERRAIN = false;
	public ShaderProgram groundShader;
	public ShaderProgram waterShader;
	public ShaderProgram cliffShader;
	public float waterIndex;
	public float waterIncreasePerFrame;
	public float waterHeightOffset;
	private MarkView markView;
	private final int[] shownTiles = new int[4];
	/** What the ground and the water reached to since there is a mark view. */
	private float lowest;
	private float highest;

	//
	public List<GroundTexture> groundTextures = new ArrayList<>();
	private final GroundBanks groundBanks = new GroundBanks();
	/** How many banks the samplers of the ground shader were set for. */
	private int groundShaderBanks;
	private PointShaders pointShaders;
	/** Null while the setting is off. */
	private GrassRenderer grass;
	private boolean grassRefused;
	/** The GPU gets water without its detail, whatever the setting. */
	private boolean waterPlain;
	private final int[] groundSlots = new int[GroundBanks.MAX_SLOTS];
	public List<UnloadedTexture> cliffTextures = new ArrayList<>();
	/** The texture file of each of the map's cliff types, without its extension, by cliff type index. */
	private final List<String> cliffTextureFiles = new ArrayList<>();
	public RenderCorners corners;
	public int columns;
	public int rows;
	public int blightTextureIndex = -1;
	// Blight as the viewer last saw it, per corner: a change shows only once the viewer sees the place (measured on
	// 1.29: blight spread under the black mask or in the fog is not drawn until seen).
	private boolean[] shownBlight;
	private int shownBlightChanges;
	private String blightTexturePath;
	private boolean[] blightPending;
	// Corners blight turned into the blight ground type, drawn as such once the viewer sees them.
	private boolean[] blightGroundPending;
	/** The tile type blight turns the ground into, 0 for none. */
	private int blightGroundTile;
	private int[] pendingBlight = new int[64];
	private int pendingBlightCount;
	public float[] maxDeepColor = new float[4];
	public float[] minDeepColor = new float[4];
	public float[] maxShallowColor = new float[4];
	public float[] minShallowColor = new float[4];
	public float[] maxDeepColorApplied = new float[4];
	private float[] waterBaseColor;
	/** Null while the water has the colors of the tileset. */
	private int[] hdWater;
	/** The same settings whether or not the map turns them on: the waves go by them on the tileset's water too. */
	private int[] waterSettings = WaterDetail.settingsOfNoMap();
	private final WaterDetail waterDetail = new WaterDetail();
	public float[] minDeepColorApplied = new float[4];
	public float[] maxShallowColorApplied = new float[4];
	public float[] minShallowColorApplied = new float[4];

	private final DataTable terrainTable;
	private final DataTable cliffTable;
	private final DataTable waterTable;
	private final int waterTextureCount;
	private int cliffTexturesSize;
	private long waterPictureBytes;
	private final List<CliffMesh> cliffMeshes = new ArrayList<>();
	private final Map<String, Integer> pathToCliff = new HashMap<>();
	/** The mesh of a cliff by its type, variation and the levels of its corners, null for one that needs none. */
	private final Map<Integer, Integer> cliffMeshIndices = new HashMap<>();
	/** Which of {@link #placedCliffs} is the last mesh at a cell. */
	private final IntIntMap cliffOfCell = new IntIntMap();
	private CCliffLayout.Cells cliffLayoutCells;
	/** The mesh each cell of the layout placed, or null; {@link #cliffs} are those there are at its end. */
	private IVec3[] placedCliffs;
	private final Map<String, Integer> groundTextureToId = new HashMap<>();
	/** The tile type of each ground texture, in the order the corners index them. */
	private final List<Integer> groundTileIds = new ArrayList<>();
	/** The ground images the banks hold, the blight tile among them. */
	private static final int MAX_GROUND_TEXTURES = GroundBanks.MAX_SLOTS;
	private final List<Integer> cliffToGroundTexture = new ArrayList<>();
	/** The tile type of the flat picture under cliffs of a type the data lacks. */
	private static final Integer NO_TILE = -1;
	private final List<IVec3> cliffs = new ArrayList<>();
	/** Whether the meshes were told of the cliffs they are drawn for. */
	private boolean cliffsQueued;
	private static final int CLIFF_STRIP = 8;
	private final DataSource dataSource;
	private float[] groundHeights;
	private float[] groundCornerHeights;
	private short[] groundTextureList;
	private boolean groundHasHoles;
	private int holeImage;
	private OffHeapBlock groundTextureUploadBuffer;
	private float[] waterHeights;
	private byte[] waterExistsData;
	/** Script terrain deformations per corner, in terrain height units (128 world units). */
	private float[] deformation;
	private OffHeapBlock heightUploadBlock;
	private FloatBuffer heightUploadBuffer;
	/** Built on a helper thread while the map goes on loading, null for a map that is no larger than a corner. */
	private FutureTask<FlyerHeightMap> flyerHeights;
	/** What the surface was built from, null like it. */
	private FlyerGround flyerGround;

	/** The rows of corners a step of the loading takes. */
	private static final int STEP_ROWS = 32;
	private final ArrayDeque<War3MapViewer.LoadMapTask> steps = new ArrayDeque<>();
	private int groundTextureData = -1;
	private int groundHeight;
	private int groundCornerHeight;
	private int groundCornerHeightLinear;
	private int heightsVersion;
	private int cliffTextureArray;
	private int waterHeight;
	private int waterExists;
	private int waterTextureArray;
	private final Camera camera;
	private final War3MapViewer viewer;
	public float[] centerOffset;
	private final WebGL webGL;
	/** The GL of the context the terrain was made in, which leaves deletes alone once that context is lost. */
	private final GL30 gl;
	private ShaderProgram uberSplatShader;
	public final DataTable uberSplatTable;

	private final Map<String, SplatModel> uberSplatModels;
	private final List<SplatModel> uberSplatModelsList;
	private final Set<SplatModel> unitShadowSplatModels = Collections.newSetFromMap(new IdentityHashMap<>());
	/** Those of the unit shadows that lie on water, and so are drawn after it. */
	private final Set<SplatModel> waterShadowSplatModels = Collections.newSetFromMap(new IdentityHashMap<>());
	private int shadowMap;
	private int fogOfWarMap;
	private boolean fogOfWarMapAllocated;
	public final Map<String, Splat> splats = new HashMap<>();
	public final Map<String, List<float[]>> shadows = new HashMap<>();
	public final Map<String, Texture> shadowTextures = new HashMap<>();
	private final int[] mapBounds;
	private final float[] shaderMapBounds;
	private final int[] mapSize;
	public SoftwareGroundMesh softwareGroundMesh;
	public SoftwareWaterAndGroundMesh softwareWaterAndGroundMesh;
	private int quadVertexBuffer;
	private int quadIndexBuffer;
	private int testElementBuffer;
	private boolean initShadowsFinished = false;
	// The shadow map is filled again once a frame at most: the shadows of many buildings can go away together, as
	// when a whole base goes out of sight.
	private int changedShadowsFrom;
	/** The shadow images that lay on the ground before they were decoded; null for none. */
	private List<String> lateShadows;
	/** The row after the last changed one; no more than the first when nothing changed. */
	private int changedShadowsTo;
	/** The shadows baked into the map file, or null when it has none. */
	private byte[] mapShadowData;
	private boolean worldFogBoundary = true;
	private byte[] shadowUploadRows;
	private ByteBuffer shadowDataBuffer;
	private final Map<RawOpenGLTextureResource, boolean[]> shadowMasks = new IdentityHashMap<>();
	private CPlayerFogOfWar fogOfWarData;
	/** Held for as long as visualFogData, whose bytes it frees. */
	private OffHeapBlock visualFogBlock;
	private ByteBuffer visualFogData;
	private byte[] visualFogArray;
	private byte[] fogStateArray;
	private final byte[] fogStateMapping = new byte[256];
	private boolean fogSettled;
	/** No frame has shown this fog of war: the drawn fog takes its shades at once instead of fading from a clear map. */
	private boolean fogUnshown;
	private int settledFogVersion;
	private byte[] lastReloadStates;
	private byte[] lastReloadMapping;
	private int legacyFogVersion;

	/** Reads the corners the steps of the loading need, before the first of them; any thread may do it. */
	public void readCorners(final War3MapW3e w3eFile) {
		this.corners = new RenderCorners(w3eFile.getCorners());
		CCliffLayout.markCliffs(this.corners, this.columns, this.rows);
	}

	/**
	 * Makes what the steps start from; {@link #loadNext()} runs them after {@link #readCorners(War3MapW3e)}, as reading
	 * a large map's terrain in one go would hold up the loading screen for a second on a phone.
	 */
	public Terrain(final War3MapW3e w3eFile, final TerrainTables tables, final War3MapWpm terrainPathing,
			final War3MapW3i w3iFile,
			final WebGL webGL, final DataSource dataSource, final WorldEditStrings worldEditStrings,
			final War3MapViewer viewer, final DataTable worldEditData) throws IOException {
		this.webGL = webGL;
		this.gl = Gdx.gl30;
		this.viewer = viewer;
		this.camera = viewer.worldScene.camera;
		this.dataSource = dataSource;
		final String texturesExt = ".blp";
		final TerrainPictures pictures = pictures(dataSource, w3eFile, tables, worldEditData,
				viewer.getTextureSizeLimit());
		pictures.start();
		final int width = w3eFile.getMapSize()[0];
		final int height = w3eFile.getMapSize()[1];
		this.columns = width;
		this.rows = height;

		this.terrainTable = tables.tiles;
		this.cliffTable = tables.cliffTypes;
		this.waterTable = tables.water;
		this.uberSplatTable = new DataTable(worldEditStrings);
		this.uberSplatTable.readSLK(dataSource, "Splats\\UberSplatData.slk");

		final char tileset = w3eFile.getTileset();
		final Element waterInfo = this.waterTable.get(tileset + "Sha");
		if (waterInfo != null) {
			this.waterHeightOffset = waterInfo.getFieldFloatValue("height");
			this.waterTextureCount = waterTextureCount(waterInfo);
			this.waterIncreasePerFrame = waterInfo.getFieldValue("texRate");
		} else {
			this.waterHeightOffset = 0;
			this.waterTextureCount = 0;
			this.waterIncreasePerFrame = 0;
		}

		loadWaterColor(this.minShallowColor, "Smin", waterInfo);
		loadWaterColor(this.maxShallowColor, "Smax", waterInfo);
		loadWaterColor(this.minDeepColor, "Dmin", waterInfo);
		loadWaterColor(this.maxDeepColor, "Dmax", waterInfo);
		// The original Classic water darkens with depth to the table's Dmax even where that is below Dmin; the
		// Reforged water is kept from getting darker than Dmin.
		if (viewer.isPackageInterface()) {
			raiseToShallower(this.minDeepColor, this.maxDeepColor);
		}
		setWaterBaseColor(1.0f, 1.0f, 1.0f, 1.0f);

		// Cliff Meshes
		this.steps.add(() -> {
			Map<String, Integer> cliffVars = Variations.CLIFF_VARS;
			for (final Map.Entry<String, Integer> cliffVar : cliffVars.entrySet()) {
				final Integer maxVariations = cliffVar.getValue();
				for (int variation = 0; variation <= maxVariations; variation++) {
					final String fileName = "Doodads\\Terrain\\Cliffs\\Cliffs" + cliffVar.getKey() + variation + ".mdx";
					this.cliffMeshes.add(new CliffMesh(fileName, dataSource, Gdx.gl30));
					this.pathToCliff.put("Cliffs" + cliffVar.getKey() + variation, this.cliffMeshes.size() - 1);
				}
			}
			cliffVars = Variations.CITY_CLIFF_VARS;
			for (final Map.Entry<String, Integer> cliffVar : cliffVars.entrySet()) {
				final Integer maxVariations = cliffVar.getValue();
				for (int variation = 0; variation <= maxVariations; variation++) {
					final String fileName = "Doodads\\Terrain\\CityCliffs\\CityCliffs" + cliffVar.getKey() + variation
							+ ".mdx";
					this.cliffMeshes.add(new CliffMesh(fileName, dataSource, Gdx.gl30));
					this.pathToCliff.put("CityCliffs" + cliffVar.getKey() + variation, this.cliffMeshes.size() - 1);
				}
			}
		});
		this.steps.add(() -> {
			// Ground textures
			this.groundBanks.expect(w3eFile.getGroundTiles().size() + 1);
		});
		final int textureSizeLimit = viewer.getTextureSizeLimit();
		for (final War3ID groundTile : w3eFile.getGroundTiles()) {
			this.steps.add(() -> {
				final Element terrainTileInfo = this.terrainTable.get(groundTile.asStringValue());
				if (terrainTileInfo == null) {
					// The corners index the map's list of tiles, so an unknown one keeps its place, as cliff types do.
					DataErrors.report(DataErrors.UNKNOWN_ID, "terrain tile " + groundTile.asStringValue(),
							"Missing terrain tile: " + groundTile.asStringValue());
					this.groundTextures.add(new GroundTexture(TerrainPictures.flat(256), Gdx.gl30, this.groundBanks));
					this.groundTileIds.add(groundTile.getValue());
					return;
				}
				final String dir = terrainTileInfo.getField("dir");
				final String file = terrainTileInfo.getField("file");
				this.groundTextures
						.add(new GroundTexture(dir + "\\" + file + texturesExt, terrainTileInfo, dataSource, Gdx.gl30,
								textureSizeLimit, this.groundBanks, pictures));
				this.groundTextureToId.put(groundTile.asStringValue(), this.groundTextures.size() - 1);
				this.groundTileIds.add(groundTile.getValue());
			});
		}
		this.steps.add(() -> {
			findHoleImage();

			this.blightTextureIndex = this.groundTextures.size();
			this.blightTexturePath = blightTexture(worldEditData, tileset);
			this.groundTextures
					.add(new GroundTexture(this.blightTexturePath, null, dataSource, Gdx.gl30, textureSizeLimit, this.groundBanks, pictures));
		});
		this.steps.add(() -> {
			loadCliffTextures(w3eFile.getCliffTiles(), pictures, textureSizeLimit, Gdx.gl30);
		});
		this.steps.add(() -> {
			updateCliffMeshes();
		});
		this.steps.add(() -> {
			// prepare GPU data
			this.groundHeights = new float[width * height];
			this.groundCornerHeights = new float[width * height];
			this.groundTextureList = new short[(width - 1) * (height - 1) * 4];
			this.waterHeights = this.corners.waterHeights();
			this.waterExistsData = new byte[width * height];

			this.shownBlight = new boolean[width * height];
			this.blightPending = new boolean[width * height];
			this.blightGroundPending = new boolean[width * height];
			this.blightGroundTile = CTerrainData.findBlightGroundTile(this.terrainTable, tileset);
			for (int i = 0; i < width; i++) {
				for (int j = 0; j < height; j++) {
					this.shownBlight[(j * width) + i] = this.corners.isBlighted(i, j);
				}
			}
		});
		for (int row = 0; row < (height - 1); row += STEP_ROWS) {
			final Rectangle band = new Rectangle(0, row, width - 1, Math.min(STEP_ROWS, height - 1 - row));
			this.steps.add(() -> updateGroundTextures(band));
		}
		this.steps.add(() -> {
			for (int i = 0; i < width; i++) {
				for (int j = 0; j < height; j++) {
					this.groundCornerHeights[(j * width) + i] = this.corners.computeFinalGroundHeight(i, j);
					// The 3.0 terrain format keeps the water flag at bit 8, which a plain byte cast drops.
					this.waterExistsData[(j * width) + i] = (byte) (this.corners.hasWater(i, j) ? 0xFF : 0);
					this.groundHeights[(j * width) + i] = this.corners.getGroundHeight(i, j);
				}
			}
		});
		this.steps.add(() -> {
			keepWaterUnderDryGround();
		});
		this.steps.add(() -> {
			final GL30 gl = this.gl;
			// Ground
			this.groundTextureData = gl.glGenTexture();
			gl.glBindTexture(GL30.GL_TEXTURE_2D, this.groundTextureData);
			gl.glTexImage2D(GL30.GL_TEXTURE_2D, 0, GL30.GL_RGBA16UI, width - 1, height - 1, 0, GL30.GL_RGBA_INTEGER,
					GL30.GL_UNSIGNED_SHORT, RenderMathUtils.wrapShort(this.groundTextureList));
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAG_FILTER, GL30.GL_NEAREST);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_NEAREST);

			this.groundHeight = gl.glGenTexture();
			gl.glBindTexture(GL30.GL_TEXTURE_2D, this.groundHeight);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAG_FILTER, GL30.GL_LINEAR);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_LINEAR);

			gl.glTexImage2D(GL30.GL_TEXTURE_2D, 0, GL30.GL_R16F, width, height, 0, GL30.GL_RED, GL30.GL_FLOAT,
					RenderMathUtils.wrap(this.groundHeights));
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);

			this.groundCornerHeight = gl.glGenTexture();
			gl.glBindTexture(GL30.GL_TEXTURE_2D, this.groundCornerHeight);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAG_FILTER, GL30.GL_NEAREST);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_NEAREST);

			gl.glTexImage2D(GL30.GL_TEXTURE_2D, 0, GL30.GL_R16F, width, height, 0, GL30.GL_RED, GL30.GL_FLOAT,
					RenderMathUtils.wrap(this.groundCornerHeights));
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);

			this.groundCornerHeightLinear = gl.glGenTexture();
			gl.glBindTexture(GL30.GL_TEXTURE_2D, this.groundCornerHeightLinear);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAG_FILTER, GL30.GL_LINEAR);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_LINEAR);

			gl.glTexImage2D(GL30.GL_TEXTURE_2D, 0, GL30.GL_R16F, width, height, 0, GL30.GL_RED, GL30.GL_FLOAT,
					RenderMathUtils.wrap(this.groundCornerHeights));
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
		});
		this.steps.add(() -> {
			final GL30 gl = this.gl;
			// Cliff
			this.cliffTextureArray = gl.glGenTexture();
			gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, this.cliffTextureArray);
			gl.glTexImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, GL30.GL_RGBA8, this.cliffTexturesSize, this.cliffTexturesSize,
					this.cliffTextures.size(), 0, GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, null);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_LINEAR_MIPMAP_LINEAR);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL30.GL_TEXTURE_BASE_LEVEL, 0);

			int sub = 0;
			for (final UnloadedTexture i : this.cliffTextures) {
				gl.glTexSubImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, sub, this.cliffTexturesSize, this.cliffTexturesSize, 1,
						GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE,
						CliffPictures.stretched(i.data, i.width, i.height, this.cliffTexturesSize));
				// the list stays for the model directories; on a phone the pixels are heap, 6 MB of them for HD tiles
				i.data = null;
				sub += 1;
			}
			gl.glGenerateMipmap(GL30.GL_TEXTURE_2D_ARRAY);
		});
		this.steps.add(() -> {
			final GL30 gl = this.gl;
			// Water
			this.waterHeight = gl.glGenTexture();
			gl.glBindTexture(GL30.GL_TEXTURE_2D, this.waterHeight);
			gl.glTexImage2D(GL30.GL_TEXTURE_2D, 0, GL30.GL_R16F, width, height, 0, GL30.GL_RED, GL30.GL_FLOAT,
					RenderMathUtils.wrap(this.waterHeights));
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAG_FILTER, GL30.GL_NEAREST);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_NEAREST);

			this.waterExists = gl.glGenTexture();
			gl.glBindTexture(GL30.GL_TEXTURE_2D, this.waterExists);
			gl.glPixelStorei(GL30.GL_UNPACK_ALIGNMENT, 1);
			gl.glTexImage2D(GL30.GL_TEXTURE_2D, 0, GL30.GL_R8, width, height, 0, GL30.GL_RED, GL30.GL_UNSIGNED_BYTE,
					RenderMathUtils.wrap(this.waterExistsData));
			gl.glPixelStorei(GL30.GL_UNPACK_ALIGNMENT, 4);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAG_FILTER, GL30.GL_NEAREST);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_NEAREST);
		});
		this.steps.add(() -> {
			final GL30 gl = this.gl;
			// Water textures
			this.waterTextureArray = gl.glGenTexture();
			gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, this.waterTextureArray);

			if (waterInfo != null) {
				final List<RgbaImage> waterTextures = new ArrayList<>();
				boolean anyWaterTextureNeedsSRGB = false;
				int waterImageDimension = 1;
				for (int i = 0; i < this.waterTextureCount; i++) {
					final RgbaImage image = pictures.getOrFlat(waterTexture(waterInfo, i), "water texture", false, 0);
					if ((image.getWidth() != 128) || (image.getHeight() != 128)) {
						Log.warn(
								"Odd water texture size detected of " + image.getWidth() + " x " + image.getHeight());
					}
					waterImageDimension = Math.max(waterImageDimension, Math.max(image.getWidth(), image.getHeight()));
					anyWaterTextureNeedsSRGB |= image.isNeedsSRGBFix();
					waterTextures.add(image);
				}
				gl.glTexImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0,
						anyWaterTextureNeedsSRGB ? GL30.GL_SRGB8_ALPHA8 : GL30.GL_RGBA8, waterImageDimension,
						waterImageDimension, this.waterTextureCount, 0, GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, null);
				this.waterPictureBytes = pictureBytes(waterImageDimension, this.waterTextureCount);
				gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL30.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
				gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL30.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
				gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL30.GL_TEXTURE_BASE_LEVEL, 0);

				for (int i = 0; i < waterTextures.size(); i++) {
					final RgbaImage image = waterTextures.get(i);
					gl.glTexSubImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, i, waterImageDimension, waterImageDimension, 1,
							GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, CliffPictures.stretched(image.getPixels(),
									image.getWidth(), image.getHeight(), waterImageDimension));
				}
			}

			gl.glGenerateMipmap(GL30.GL_TEXTURE_2D_ARRAY);
		});
		for (int row = 0; row < (height - 1); row += STEP_ROWS) {
			final Rectangle band = new Rectangle(0, row, width - 1, Math.min(STEP_ROWS, height - 1 - row));
			this.steps.add(() -> updateGroundHeights(band));
		}
		this.steps.add(() -> this.groundShader = createGroundShader());
		this.steps.add(() -> this.cliffShader = webGL.createShaderProgram(TerrainShaders.Cliffs.vert(),
				TerrainShaders.Cliffs.frag));
		this.steps.add(this::createWaterShader);
		this.steps.add(() -> this.uberSplatShader = webGL.createShaderProgram(W3xShaders.UberSplat.vert(),
				W3xShaders.UberSplat.frag));

		// TODO collision bodies (?)

		this.centerOffset = w3eFile.getCenterOffset();
		this.uberSplatModels = new LinkedHashMap<>();
		this.uberSplatModelsList = new ArrayList<>();
		this.defaultCameraBounds = w3iFile.getCameraBounds();
		this.mapBounds = w3iFile.getCameraBoundsComplements();
		this.shaderMapBounds = new float[] { (this.mapBounds[0] * 128.0f) + this.centerOffset[0],
				(this.mapBounds[2] * 128.0f) + this.centerOffset[1],
				((this.columns - this.mapBounds[1] - 1) * 128.0f) + this.centerOffset[0],
				((this.rows - this.mapBounds[3] - 1) * 128.0f) + this.centerOffset[1] };
		this.shaderMapBoundsRectangle = new Rectangle(this.shaderMapBounds[0], this.shaderMapBounds[1],
				this.shaderMapBounds[2] - this.shaderMapBounds[0], this.shaderMapBounds[3] - this.shaderMapBounds[1]);
		this.mapSize = w3eFile.getMapSize();
		this.entireMapRectangle = new Rectangle(this.centerOffset[0], this.centerOffset[1],
				(this.mapSize[0] * 128f) - 128, (this.mapSize[1] * 128f) - 128);
		this.steps.add(() -> this.softwareGroundMesh = new SoftwareGroundMesh(this.groundCornerHeights, this.centerOffset, width, height));
		this.steps.add(() -> this.softwareWaterAndGroundMesh = new SoftwareWaterAndGroundMesh(this.waterHeightOffset,
				this.groundCornerHeights, this.waterHeights, this.waterExistsData, width, height,
				this.softwareGroundMesh));

		this.steps.add(() -> {
			final GL30 gl = this.gl;
			this.testElementBuffer = gl.glGenBuffer();
			this.quadVertexBuffer = Shapes.INSTANCE.createQuadVertexBuffer(gl);
			this.quadIndexBuffer = Shapes.INSTANCE.createQuadIndexBuffer(gl);

			this.waveBuilder = new WaveBuilder(this.mapSize, this.waterTable, viewer, this.corners, this.centerOffset,
					this.waterHeightOffset, w3eFile, w3iFile);
			this.pathingGrid = new PathingGrid(terrainPathing, this.centerOffset);
		});
	}

	/** Runs the next step of the loading; returns whether it was the last. */
	public boolean loadNext() throws IOException {
		this.steps.remove().run();
		return this.steps.isEmpty();
	}

	/** The steps {@link #loadNext()} has yet to run. */
	public int getStepsLeft() {
		return this.steps.size();
	}

	// The ground mesh is the one copy of the vertices kept: they go to the GPU through a small buffer, as a whole
	// buffer of them would be a second copy, which on a phone sits in the Java heap beside the array.
	/** @return whether all waves are made; otherwise it is to be called again */
	public boolean createWaves(final long nanos) {
		return this.waveBuilder.createWaves(nanos);
	}

	public void updateWavesFog(final byte[] states, final int fogWidth, final PathingGrid pathingGrid,
			final CFogState[] stateByCell) {
		this.waveBuilder.updateFog(states, fogWidth, pathingGrid, stateByCell);
	}

	private void updateGroundHeights(final Rectangle area) {
		flyerHeights();
		if (this.flyerGround != null) {
			this.flyerGround.keepCorners();
		}
		for (int j = (int) area.y; j < (area.y + area.height); j++) {
			for (int i = (int) area.x; i < (area.x + area.width); i++) {
				final float deformed = this.deformation == null ? 0 : this.deformation[(j * this.columns) + i];
				this.groundHeights[(j * this.columns) + i] = this.corners.getGroundHeight(i, j) + deformed;

				final float rampHeight = CCliffLayout.rampHeight(this.corners, this.columns, this.rows, i, j);

				final float newGroundCornerHeight = this.corners.computeFinalGroundHeight(i, j) + rampHeight + deformed;
				this.groundCornerHeights[(j * this.columns) + i] = newGroundCornerHeight;
				this.corners.setDeep(i, j, this.corners.hasWater(i, j) && (((this.waterHeightOffset
						+ this.corners.getWaterHeight(i, j)) - newGroundCornerHeight) > WaveBuilder.WAVES_DEPTH));
				reaches(newGroundCornerHeight);
			}
		}
		final int firstRow = Math.max(0, (int) area.y);
		final int lastRow = Math.min(this.rows, (int) (area.y + area.height));
		uploadHeightRows(this.groundHeight, this.groundHeights, firstRow, lastRow);
		uploadHeightRows(this.groundCornerHeight, this.groundCornerHeights, firstRow, lastRow);
		this.heightsVersion++;
		uploadHeightRows(this.groundCornerHeightLinear, this.groundCornerHeights, firstRow, lastRow);
		refreshSoftwareMeshes((int) area.x - 1, firstRow - 1, (int) (area.x + area.width), lastRow);
	}

	// Deformations change a few rows every game tick; only those rows go to the GPU, through one reused buffer.
	private void uploadHeightRows(final int texture, final float[] heights, final int firstRow, final int lastRow) {
		if (lastRow <= firstRow) {
			return;
		}
		if (this.heightUploadBuffer == null) {
			this.heightUploadBlock = OffHeapBlock.allocate(this.columns * this.rows * 4);
			this.heightUploadBuffer = this.heightUploadBlock.buffer().asFloatBuffer();
		}
		final FloatBuffer buffer = this.heightUploadBuffer;
		buffer.clear();
		buffer.put(heights, firstRow * this.columns, (lastRow - firstRow) * this.columns);
		buffer.flip();
		Gdx.gl30.glBindTexture(GL30.GL_TEXTURE_2D, texture);
		Gdx.gl30.glTexSubImage2D(GL30.GL_TEXTURE_2D, 0, 0, firstRow, this.columns, lastRow - firstRow, GL30.GL_RED,
				GL30.GL_FLOAT, buffer);
	}

	/** The meshes clicks are picked on follow the corner heights of the tiles in the given corner range. */
	private void refreshSoftwareMeshes(final int fromColumn, final int fromRow, final int toColumn, final int toRow) {
		if ((this.softwareGroundMesh == null) || (this.softwareWaterAndGroundMesh == null)) {
			return;
		}
		final float[][] quadVertices = Shapes.INSTANCE.quadVertices;
		for (int y = Math.max(0, fromRow); y <= Math.min(this.rows - 2, toRow); y++) {
			for (int x = Math.max(0, fromColumn); x <= Math.min(this.columns - 2, toColumn); x++) {
				final int instanceId = (y * (this.columns - 1)) + x;
				for (int vertexId = 0; vertexId < quadVertices.length; vertexId++) {
					final int corner = (int) (((quadVertices[vertexId][1] + y) * this.columns)
							+ (quadVertices[vertexId][0] + x));
					final float ground = this.groundCornerHeights[corner];
					this.softwareGroundMesh.setHeight((instanceId * 4) + vertexId, ground * 128f);
					this.softwareWaterAndGroundMesh.setHeight((instanceId * 4) + vertexId,
							(this.waterExistsData[corner] != 0
									? Math.max(ground, this.waterHeights[corner] + this.waterHeightOffset)
									: ground) * 128f);
				}
			}
		}
	}

	public int[] getCornerCount() {
		return new int[] { this.columns, this.rows };
	}

	/**
	 * Sets the script deformation offsets (world units) of the corners in a rectangle; the drawn ground, splats on it
	 * and GetLocationZ follow them.
	 */
	public void setDeformation(final int column, final int row, final int width, final int height,
			final float[] offsets) {
		if (this.deformation == null) {
			this.deformation = new float[this.columns * this.rows];
		}
		int firstColumn = Integer.MAX_VALUE;
		int firstRow = Integer.MAX_VALUE;
		int lastColumn = -1;
		int lastRow = -1;
		for (int j = row; j < (row + height); j++) {
			for (int i = column; i < (column + width); i++) {
				final int index = (j * this.columns) + i;
				final float offset = offsets[((j - row) * width) + (i - column)] / 128f;
				if (this.deformation[index] != offset) {
					this.deformation[index] = offset;
					firstColumn = Math.min(firstColumn, i);
					firstRow = Math.min(firstRow, j);
					lastColumn = Math.max(lastColumn, i);
					lastRow = j;
				}
			}
		}
		if (lastRow >= 0) {
			updateGroundHeights(tempRect.set(firstColumn, firstRow, (lastColumn - firstColumn) + 1,
					(lastRow - firstRow) + 1));
		}
	}

	/// Places the cliff and ramp meshes of the whole map again
	private void updateCliffMeshes() throws IOException {
		if (this.cliffLayoutCells == null) {
			this.cliffLayoutCells = CCliffLayout.findCells(this.corners, this.columns, this.rows);
			this.placedCliffs = new IVec3[this.cliffLayoutCells.size()];
		}
		CCliffLayout.update(this.corners, this.columns, this.rows, this.cliffLayoutCells, this.cliffTypes,
				this.cliffMeshPlacer);
	}

	/** The pictures of the map's tiles in the order the terrain takes them. */
	private static TerrainPictures pictures(final DataSource dataSource, final War3MapW3e w3eFile,
			final TerrainTables tables, final DataTable worldEditData, final int textureSizeLimit) {
		final TerrainPictures pictures = new TerrainPictures(dataSource);
		for (final War3ID groundTile : w3eFile.getGroundTiles()) {
			final Element tile = tables.tiles.get(groundTile.asStringValue());
			if (tile != null) {
				pictures.add(tile.getField("dir") + "\\" + tile.getField("file") + ".blp", textureSizeLimit, true);
			}
		}
		pictures.add(blightTexture(worldEditData, w3eFile.getTileset()), textureSizeLimit, true);
		for (final War3ID cliffTile : w3eFile.getCliffTiles()) {
			final Element cliff = tables.cliffTypes.get(cliffTile.asStringValue());
			if (cliff != null) {
				pictures.add(cliff.getField("texDir") + "\\" + cliff.getField("texFile") + ".blp", textureSizeLimit,
						true);
			}
		}
		final Element water = tables.water.get(w3eFile.getTileset() + "Sha");
		if (water != null) {
			for (int i = 0; i < waterTextureCount(water); i++) {
				pictures.add(waterTexture(water, i), 0, false);
			}
		}
		return pictures;
	}

	/** Takes the cliff types of the map, each at the place the corners index it by. */
	private void loadCliffTextures(final List<War3ID> cliffTiles, final TerrainPictures pictures,
			final int textureSizeLimit, final GL30 gl) throws IOException {
		Element fallbackCliffInfo = null;
		for (final War3ID cliffTile : cliffTiles) {
			if (fallbackCliffInfo == null) {
				fallbackCliffInfo = this.cliffTable.get(cliffTile.asStringValue());
			}
		}
		for (final War3ID cliffTile : cliffTiles) {
			final Element cliffInfo = this.cliffTable.get(cliffTile.asStringValue());
			if (cliffInfo == null) {
				// Corners index the map's cliff list, so an unknown type (HumanX03Interlude's COdt, absent from
				// 1.29 CliffTypes.slk) must keep its slot or every later type shifts down by one.
				DataErrors.report(DataErrors.UNKNOWN_ID, "cliff type " + cliffTile.asStringValue(),
						"Missing cliff type: " + cliffTile.asStringValue());
				// Whether a ramp has a model shapes the ground too, which the game finds by the first known type.
				addUnknownCliffType(fallbackCliffInfo == null ? null : fallbackCliffInfo.getField("rampModelDir"), gl);
				continue;
			}
			final String texDir = cliffInfo.getField("texDir");
			final String texFile = cliffInfo.getField("texFile");
			final RgbaImage image = pictures.getOrFlat(texDir + "\\" + texFile + ".blp", "cliff texture", true,
					textureSizeLimit);
			this.cliffTextureFiles.add(texDir + "\\" + texFile);
			this.cliffTextures.add(new UnloadedTexture(image.getWidth(), image.getHeight(), image.getPixels(),
					cliffInfo.getField("cliffModelDir"), cliffInfo.getField("rampModelDir"),
					CliffPictures.isInvisible(image)));
			this.cliffTexturesSize = Math.max(this.cliffTexturesSize,
					this.cliffTextures.get(this.cliffTextures.size() - 1).width);
			this.cliffToGroundTexture.add(this.groundTextureToId.get(cliffInfo.getField("groundTile")));
		}
	}

	/** A cliff type the data lacks: no models, and one flat picture for the ground of its corners. */
	private void addUnknownCliffType(final String rampModelDir, final GL30 gl) {
		int ground = this.groundTileIds.indexOf(NO_TILE);
		if (ground < 0) {
			ground = this.blightTextureIndex++;
			this.groundTextures.add(ground, new GroundTexture(TerrainPictures.flat(256), gl, this.groundBanks));
			this.groundTileIds.add(NO_TILE);
		}
		final RgbaImage image = TerrainPictures.flat(4);
		this.cliffTextureFiles.add(null);
		this.cliffTextures.add(new UnloadedTexture(image.getWidth(), image.getHeight(), image.getPixels(), null,
				rampModelDir, false));
		this.cliffTexturesSize = Math.max(this.cliffTexturesSize, image.getWidth());
		this.cliffToGroundTexture.add(ground);
	}

	private static String blightTexture(final DataTable worldEditData, final char tileset) {
		final Element tilesets = worldEditData.get("TileSets");
		String[] nameAndBlight = tilesets.getField(Character.toString(tileset)).split(",");
		if (nameAndBlight.length < 2) {
			DataErrors.report(DataErrors.UNKNOWN_ID, "tileset " + (int) tileset,
					"The terrain has the unknown tileset " + (int) tileset + ", its blight is that of Lordaeron");
			nameAndBlight = tilesets.getField("L").split(",");
		}
		return (nameAndBlight.length < 2 ? "" : nameAndBlight[1]) + ".blp";
	}

	/** The names of the pictures have two digits. */
	private static int waterTextureCount(final Element waterInfo) {
		return Math.max(0, Math.min(100, waterInfo.getFieldValue("numTex")));
	}

	private static String waterTexture(final Element waterInfo, final int frame) {
		return waterInfo.getField("texFile") + (frame < 10 ? "0" : "") + frame + ".blp";
	}

	/**
	 * Lays out the cliffs whose hidden cells waited for the last one, takes the cliffs over and reads their models; what
	 * only laying them out again needs can go.
	 */
	public void endCliffLayout() throws IOException {
		CCliffLayout.updateWaiting(this.corners, this.columns, this.rows, this.cliffLayoutCells, this.cliffTypes,
				this.cliffMeshPlacer);
		this.cliffs.clear();
		this.cliffsQueued = false;
		for (final IVec3 placed : this.placedCliffs) {
			if ((placed != null) && !isInvisibleCliff(drawnCliffType(placed.x, placed.y))) {
				if (this.cliffMeshes.get(placed.z).loadIfWhole()) {
					this.cliffs.add(placed);
				}
			}
		}
		this.placedCliffs = null;
		this.cliffLayoutCells = null;
		this.cliffOfCell.clear(0);
	}

	/** A corner without a cliff type is laid out, and has its ground, as the second type of the map. */
	private int drawnCliffType(final int column, final int row) {
		final int cliffType = this.corners.getCliffTexture(column, row);
		return cliffType == 15 ? 1 : cliffType;
	}

	private boolean isInvisibleCliff(final int cliffType) {
		return (cliffType < this.cliffTextures.size()) && this.cliffTextures.get(cliffType).invisible;
	}

	/** Null for a type without models, and for one that is not in the map's list. */
	private String getCliffModelDir(final int cliffType) {
		return cliffType < this.cliffTextures.size() ? this.cliffTextures.get(cliffType).cliffModelDir : null;
	}

	private final CCliffLayout.CliffTypes cliffTypes = new CCliffLayout.CliffTypes() {
		@Override
		public String getRampModelDir(final int cliffType) {
			return cliffType < Terrain.this.cliffTextures.size() ? Terrain.this.cliffTextures.get(cliffType).rampModelDir
					: null;
		}

		@Override
		public boolean has(final String path) {
			return Terrain.this.dataSource.has(path);
		}
	};

	private final CCliffLayout.Listener cliffMeshPlacer = new CliffMeshPlacer();

	private final class CliffMeshPlacer implements CCliffLayout.Listener {
		@Override
		public void clear(final int index) {
			final IVec3 placed = Terrain.this.placedCliffs[index];
			if (placed != null) {
				Terrain.this.placedCliffs[index] = null;
				Terrain.this.cliffOfCell.remove((placed.x * Terrain.this.rows) + placed.y, -1);
			}
		}

		@Override
		public void ramp(final int index, final String path, final int column, final int row, final int cliffType)
				throws IOException {
			final boolean drawn = getCliffModelDir(cliffType) != null;
			if (drawn && !Terrain.this.pathToCliff.containsKey(path)) {
				Terrain.this.cliffMeshes.add(new CliffMesh(path, Terrain.this.dataSource, Gdx.gl30));
				Terrain.this.pathToCliff.put(path, Terrain.this.cliffMeshes.size() - 1);
			}

			// the ramp's mesh stands in for the cliff's
			final int cell = (column * Terrain.this.rows) + row;
			final int replaced = Terrain.this.cliffOfCell.get(cell, -1);
			if (replaced != -1) {
				Terrain.this.placedCliffs[replaced] = null;
			}
			if (!drawn) {
				return;
			}
			Terrain.this.cliffOfCell.put(cell, index);
			Terrain.this.placedCliffs[index] = new IVec3(column, row, Terrain.this.pathToCliff.get(path));
		}

		@Override
		public void cliff(final int index, final int i, final int j, final int base, final int cliffType) {
			final RenderCorners corners = Terrain.this.corners;
			final int topLeftLevel = corners.getLayerHeight(i, j + 1) - base;
			final int topRightLevel = corners.getLayerHeight(i + 1, j + 1) - base;
			final int bottomRightLevel = corners.getLayerHeight(i + 1, j) - base;
			final int bottomLeftLevel = corners.getLayerHeight(i, j) - base;
			final int variation = corners.getCliffVariation(i, j);
			final Integer key = (cliffType << 24) | (variation << 16) | (topLeftLevel << 12)
					| (topRightLevel << 8) | (bottomRightLevel << 4) | bottomLeftLevel;
			Integer mesh = Terrain.this.cliffMeshIndices.get(key);
			if ((mesh == null) && !Terrain.this.cliffMeshIndices.containsKey(key)) {
				mesh = findCliffMesh("" + (char) ('A' + topLeftLevel) + (char) ('A' + topRightLevel)
						+ (char) ('A' + bottomRightLevel) + (char) ('A' + bottomLeftLevel), cliffType,
						variation);
				Terrain.this.cliffMeshIndices.put(key, mesh);
			}
			if (mesh == null) {
				return;
			}
			Terrain.this.cliffOfCell.put((i * Terrain.this.rows) + j, index);
			Terrain.this.placedCliffs[index] = new IVec3(i, j, mesh);
		}

		private Integer findCliffMesh(final String levels, final int cliffType, final int variation) {
			if ("AAAA".equals(levels)) {
				return null;
			}

			// Clamp to within max variations

			final String cliffModelDir = getCliffModelDir(cliffType);
			if (cliffModelDir == null) {
				return null;
			}
			// every cliff has a first model; there is none for levels too far apart, which only other tools can set
			if (!Terrain.this.pathToCliff.containsKey(cliffModelDir + levels + "0")) {
				DataErrors.report(DataErrors.BAD_ENTRY, "cliff model " + cliffModelDir + levels,
						"No model for the cliff " + cliffModelDir + levels + ", it is not drawn");
				return null;
			}
			return Terrain.this.pathToCliff
					.get(cliffModelDir + levels + Variations.getCliffVariation(cliffModelDir, levels, variation));
		}
	}

	/**
	 * Sets the ground type and variation of corners; {@code cells} holds a column, row, tile type and variation for
	 * each. A type the map does not use yet is loaded, if there is room for its texture.
	 */
	public void setGroundTypes(final int[] cells) {
		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxY = Integer.MIN_VALUE;
		boolean textureAdded = false;
		for (int k = 0; (k + 3) < cells.length; k += 4) {
			final int column = cells[k];
			final int row = cells[k + 1];
			if ((column < 0) || (column >= this.columns) || (row < 0) || (row >= this.rows)) {
				continue;
			}
			final int known = this.groundTextures.size();
			final int index = groundTileIndex(cells[k + 2]);
			if (index < 0) {
				continue;
			}
			textureAdded |= this.groundTextures.size() != known;
			this.corners.setGroundTexture(column, row, index);
			this.corners.setGroundVariation(column, row, cells[k + 3]);
			final int corner = (row * this.columns) + column;
			if (this.blightGroundPending[corner]) {
				// The ground blight gave the corner out of sight is not its last one any more.
				this.blightGroundPending[corner] = false;
				this.blightPending[corner] = true;
			}
			minX = Math.min(minX, column);
			minY = Math.min(minY, row);
			maxX = Math.max(maxX, column);
			maxY = Math.max(maxY, row);
		}
		if (minX > maxX) {
			return;
		}
		if (textureAdded) {
			// The blight tile moved to the next slot, so every cell that shows it changes.
			updateGroundTextures(new Rectangle(0, 0, this.columns - 1, this.rows - 1));
		}
		else {
			updateGroundTextures(new Rectangle(minX, minY, maxX - minX, maxY - minY));
		}
	}

	private int groundTileIndex(final int tileType) {
		final int known = this.groundTileIds.indexOf(tileType);
		if (known >= 0) {
			return known;
		}
		if (this.groundTextures.size() >= MAX_GROUND_TEXTURES) {
			return -1;
		}
		final String id = new War3ID(tileType).asStringValue();
		final Element tileInfo = this.terrainTable.get(id);
		if (tileInfo == null) {
			return -1;
		}
		try {
			final GroundTexture texture = new GroundTexture(tileInfo.getField("dir") + "\\" + tileInfo.getField("file")
					+ ".blp", tileInfo, this.dataSource, Gdx.gl30, this.viewer.getTextureSizeLimit(),
					this.groundBanks, new TerrainPictures(this.dataSource));
			this.groundTextures.add(this.blightTextureIndex, texture);
		}
		catch (final IOException e) {
			return -1;
		}
		final int index = this.blightTextureIndex++;
		this.groundTileIds.add(tileType);
		this.groundTextureToId.put(id, index);
		findHoleImage();
		return index;
	}

	public void updateGroundTextures(final Rectangle area) {
		final Rectangle adjusted = new Rectangle(area.x - 1, area.y - 1, area.width + 2, area.height + 2);
		final Rectangle updateArea = new Rectangle();
		Intersector.intersectRectangles(new Rectangle(0, 0, this.columns - 1, this.rows - 1), adjusted, updateArea);

		for (int j = (int) updateArea.getY(); j <= (int) ((updateArea.getY() + updateArea.getHeight()) - 1); j++) {
			for (int i = (int) updateArea.getX(); i <= (int) ((updateArea.getX() + updateArea.getWidth()) - 1); i++) {
				final int cell = ((j * (this.columns - 1)) + i) * 4;
				// a cell taken out stays out: a terrain doodad stands in its place
				final int hole = this.groundTextureList[cell + 3] & 0b1000000000000000;
				getTextureVariations(i, j, this.groundTextureList, cell);
				this.groundTextureList[cell + 3] |= hole;

				if (this.corners.isCliff(i, j) || this.corners.isRomp(i, j)) {
					if (isCornerRampEntrance(i, j) || this.corners.isOpenCliff(i, j)) {
						continue;
					}
					this.groundTextureList[cell + 3] |= 0b1000000000000000;
				}
			}
		}

		uploadGroundTextureRows((int) updateArea.getY(), (int) updateArea.getHeight());
		if (this.grass != null) {
			this.grass.cornersChanged((int) area.x, (int) area.y, (int) (area.x + area.width),
					(int) (area.y + area.height));
		}
	}

	/**
	 * Uploads only the changed rows, a band at a time from one small reused direct buffer: the whole texture with a new
	 * direct buffer each time stalls phones when blight grows.
	 */
	private void uploadGroundTextureRows(final int firstRow, final int rowCount) {
		if ((this.groundTextureData == -1) || (rowCount <= 0)) {
			return;
		}
		final int rowShorts = (this.columns - 1) * 4;
		final int bandRows = Math.min(this.rows - 1, Math.max(1, UPLOAD_BYTES / (rowShorts * 2)));
		if (this.groundTextureUploadBuffer == null) {
			this.groundTextureUploadBuffer = OffHeapBlock.allocate(bandRows * rowShorts * 2);
		}
		final ByteBuffer buffer = this.groundTextureUploadBuffer.buffer();
		Gdx.gl30.glBindTexture(GL30.GL_TEXTURE_2D, this.groundTextureData);
		for (int row = firstRow, end = firstRow + rowCount; row < end; row += bandRows) {
			final int count = Math.min(bandRows, end - row);
			buffer.clear();
			buffer.asShortBuffer().put(this.groundTextureList, row * rowShorts, count * rowShorts);
			buffer.limit(count * rowShorts * 2);
			Gdx.gl30.glTexSubImage2D(GL30.GL_TEXTURE_2D, 0, 0, row, this.columns - 1, count, GL30.GL_RGBA_INTEGER,
					GL30.GL_UNSIGNED_SHORT, buffer);
		}
	}

	/** The blight of the corner at the point changed; it is drawn once the viewer sees it. */
	public void blightChanged(final float x, final float y) {
		final int cellX = (int) ((x - this.centerOffset[0]) / 128.0f);
		final int cellY = (int) ((y - this.centerOffset[1]) / 128.0f);
		if ((cellX < 0) || (cellX >= this.columns) || (cellY < 0) || (cellY >= this.rows)) {
			return;
		}
		final int index = (cellY * this.columns) + cellX;
		if (!this.blightPending[index]) {
			this.blightPending[index] = true;
			if (!this.blightGroundPending[index]) {
				queueBlightCorner(index);
			}
		}
	}

	/** The ground type blight turns a corner into, 0 for none. */
	public int getBlightGroundTile() {
		return this.blightGroundTile;
	}

	/** Blight turned the ground of the corner at the point into the blight ground type; drawn once the viewer sees it. */
	public void blightGroundChanged(final float x, final float y) {
		final int cellX = (int) ((x - this.centerOffset[0]) / 128.0f);
		final int cellY = (int) ((y - this.centerOffset[1]) / 128.0f);
		if ((this.blightGroundTile == 0) || (cellX < 0) || (cellX >= this.columns) || (cellY < 0)
				|| (cellY >= this.rows)) {
			return;
		}
		final int index = (cellY * this.columns) + cellX;
		if (!this.blightGroundPending[index]) {
			this.blightGroundPending[index] = true;
			if (!this.blightPending[index]) {
				queueBlightCorner(index);
			}
		}
	}

	private void queueBlightCorner(final int index) {
		if (this.pendingBlightCount == this.pendingBlight.length) {
			this.pendingBlight = Arrays.copyOf(this.pendingBlight, this.pendingBlight.length * 2);
		}
		this.pendingBlight[this.pendingBlightCount++] = index;
	}

	/** Grows whenever the blight the viewer sees or remembers changes. */
	public int getShownBlightChanges() {
		return this.shownBlightChanges;
	}

	/** The picture blight is drawn with on the ground. */
	public String getBlightTexturePath() {
		return this.blightTexturePath;
	}

	/** Whether the corner shows blight, as the viewer last saw it. */
	public boolean isBlightShown(final int x, final int y) {
		return (this.shownBlight != null) ? this.shownBlight[(y * this.columns) + x] : this.corners.isBlighted(x, y);
	}

	/** The map gives every corner a water height; away from the water a shadow must not float on it over low ground. */
	private void keepWaterUnderDryGround() {
		for (int y = 0; y < this.rows; y++) {
			for (int x = 0; x < this.columns; x++) {
				if (!isWaterNear(x, y)) {
					final int corner = (y * this.columns) + x;
					this.waterHeights[corner] = Math.min(this.waterHeights[corner],
							this.groundCornerHeights[corner] - this.waterHeightOffset);
				}
			}
		}
	}

	private boolean isWaterNear(final int x, final int y) {
		for (int row = Math.max(0, y - 1); row <= Math.min(this.rows - 1, y + 1); row++) {
			for (int column = Math.max(0, x - 1); column <= Math.min(this.columns - 1, x + 1); column++) {
				if (this.waterExistsData[(row * this.columns) + column] != 0) {
					return true;
				}
			}
		}
		return false;
	}

	/** Whether the water drawn at the corner lies over its ground. */
	public boolean isCornerUnderWater(final int x, final int y) {
		final int corner = (y * this.columns) + x;
		return (this.waterExistsData[corner] != 0)
				&& ((this.waterHeights[corner] + this.waterHeightOffset) > this.groundCornerHeights[corner]);
	}

	/** The blight of every corner (the ground itself, or as the viewer last saw it) as bits in corner order. */
	public byte[] captureBlight(final boolean asSeen) {
		final byte[] bits = new byte[((this.columns * this.rows) + 7) / 8];
		for (int j = 0; j < this.rows; j++) {
			for (int i = 0; i < this.columns; i++) {
				final int index = (j * this.columns) + i;
				if (asSeen ? this.shownBlight[index] : this.corners.isBlighted(i, j)) {
					bits[index >> 3] |= 1 << (index & 7);
				}
			}
		}
		return bits;
	}

	/**
	 * A loaded game starts from the map's own blight: puts back the ground's blight and what the viewer had seen of
	 * it. The corners that differ are drawn once the viewer sees them again.
	 */
	public void restoreBlight(final byte[] ground, final byte[] seen) {
		final int count = this.columns * this.rows;
		if ((ground == null) || (seen == null) || (ground.length * 8 < count) || (seen.length * 8 < count)) {
			return;
		}
		this.shownBlightChanges++;
		Arrays.fill(this.blightPending, false);
		Arrays.fill(this.blightGroundPending, false);
		this.pendingBlightCount = 0;
		for (int j = 0; j < this.rows; j++) {
			for (int i = 0; i < this.columns; i++) {
				final int index = (j * this.columns) + i;
				final boolean blighted = (ground[index >> 3] & (1 << (index & 7))) != 0;
				this.corners.setBlighted(i, j, blighted);
				this.shownBlight[index] = (seen[index >> 3] & (1 << (index & 7))) != 0;
				if (blighted != this.shownBlight[index]) {
					this.blightPending[index] = true;
					if (this.pendingBlightCount == this.pendingBlight.length) {
						this.pendingBlight = Arrays.copyOf(this.pendingBlight, this.pendingBlight.length * 2);
					}
					this.pendingBlight[this.pendingBlightCount++] = index;
				}
			}
		}
		updateGroundTextures(new Rectangle(0, 0, this.columns - 1, this.rows - 1));
	}

	/** Draws the blight changes at the corners the viewer now sees. */
	public void updateShownBlight() {
		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxY = Integer.MIN_VALUE;
		int kept = 0;
		boolean textureAdded = false;
		for (int k = 0; k < this.pendingBlightCount; k++) {
			final int index = this.pendingBlight[k];
			final int x = index % this.columns;
			final int y = index / this.columns;
			final boolean blighted = this.corners.isBlighted(x, y);
			final boolean ground = this.blightGroundPending[index];
			if ((blighted != this.shownBlight[index]) || ground) {
				if (!this.viewer.isPointShownToViewer(this.centerOffset[0] + (x * 128f),
						this.centerOffset[1] + (y * 128f))) {
					this.pendingBlight[kept++] = index;
					continue;
				}
				if (ground) {
					final int known = this.groundTextures.size();
					final int texture = groundTileIndex(this.blightGroundTile);
					if (texture >= 0) {
						textureAdded |= this.groundTextures.size() != known;
						this.corners.setGroundTexture(x, y, texture);
					}
				}
				this.shownBlight[index] = blighted;
				this.shownBlightChanges++;
				minX = Math.min(minX, x);
				minY = Math.min(minY, y);
				maxX = Math.max(maxX, x);
				maxY = Math.max(maxY, y);
			}
			this.blightPending[index] = false;
			this.blightGroundPending[index] = false;
		}
		this.pendingBlightCount = kept;
		if (textureAdded) {
			// The blight tile moved to the next slot, so every cell that shows it changes.
			updateGroundTextures(new Rectangle(0, 0, this.columns - 1, this.rows - 1));
		}
		else if (minX <= maxX) {
			updateGroundTextures(new Rectangle(minX, minY, maxX - minX, maxY - minY));
		}
	}

	public void removeTerrainCellWithoutFlush(final int i, final int j) {
		this.groundTextureList[(((j * (this.columns - 1)) + i) * 4) + 3] |= 0b1000000000000000;
		this.corners.setHideCliff(i, j, true);
		if (this.cliffLayoutCells != null) {
			this.cliffLayoutCells.hidden(i, j, this.corners.isRamp(i, j));
		}
	}

	/**
	 * Lays the cliffs out again, drawn from {@link #endCliffLayout()} on; {@link #uploadGroundTexture()} shows the cells
	 * taken out of the ground.
	 */
	public void flushRemovedTerrainCells() {
		try {
			updateCliffMeshes();
		} catch (final IOException e) {
			throw new RuntimeException(e);
		}
	}

	public void uploadGroundTexture() {
		if (this.groundTextureData != -1) {
			Gdx.gl30.glBindTexture(GL30.GL_TEXTURE_2D, this.groundTextureData);
			Gdx.gl30.glTexSubImage2D(GL30.GL_TEXTURE_2D, 0, 0, 0, this.columns - 1, this.rows - 1, GL30.GL_RGBA_INTEGER,
					GL30.GL_UNSIGNED_SHORT, RenderMathUtils.wrapShort(this.groundTextureList));
		}
	}

	/// The 4 ground textures of the tilepoint. The low bits are which ground image
	/// to use and the bits above them are which subtexture to use
	private void getTextureVariations(final int x, final int y, final short[] out, final int outStartOffset) {
		final int bottomLeft = realTileTexture(x, y);
		final int bottomRight = realTileTexture(x + 1, y);
		final int topLeft = realTileTexture(x, y + 1);
		final int topRight = realTileTexture(x + 1, y + 1);

		Arrays.fill(out, outStartOffset, outStartOffset + 4, (short) GroundBanks.NO_IMAGE);
		final short firstValue = (short) Math.min(Math.min(bottomLeft, bottomRight), Math.min(topLeft, topRight));
		out[outStartOffset] = (short) (firstValue
				+ (getVariation(firstValue, this.corners.getGroundVariation(x, y)) << GroundBanks.ID_BITS));

		int component = outStartOffset + 1;
		int texture = firstValue;
		while (true) {
			// the next higher of the four, each taken once
			int next = Integer.MAX_VALUE;
			next = (bottomLeft > texture) && (bottomLeft < next) ? bottomLeft : next;
			next = (bottomRight > texture) && (bottomRight < next) ? bottomRight : next;
			next = (topLeft > texture) && (topLeft < next) ? topLeft : next;
			next = (topRight > texture) && (topRight < next) ? topRight : next;
			if (next == Integer.MAX_VALUE) {
				return;
			}
			texture = next;
			int index = 0;
			index |= (bottomRight == texture ? 1 : 0) << 0;
			index |= (bottomLeft == texture ? 1 : 0) << 1;
			index |= (topRight == texture ? 1 : 0) << 2;
			index |= (topLeft == texture ? 1 : 0) << 3;

			out[component++] = (short) (texture + (index << GroundBanks.ID_BITS));
		}
	}

	private int realTileTexture(final int x, final int y) {
		ILoop: for (int i = -1; i < 1; i++) {
			for (int j = -1; j < 1; j++) {
				if (((x + i) >= 0) && ((x + i) < this.columns) && ((y + j) >= 0) && ((y + j) < this.rows)) {
					if (this.corners.isCliff(x + i, y + j)) {
						if (((x + i) < (this.columns - 1)) && ((y + j) < (this.rows - 1))) {
							final int column = x + i;
							final int row = y + j;
							if (this.corners.isRamp(column, row) && this.corners.isRamp(column, row + 1)
									&& this.corners.isRamp(column + 1, row) && this.corners.isRamp(column + 1, row + 1)
									&& !this.corners.isRomp(column, row) && !this.corners.isRomp(column + 1, row)
									&& !this.corners.isRomp(column, row + 1)
									&& !this.corners.isRomp(column + 1, row + 1)) {
								break ILoop;
							}
						}
					}
					if (this.corners.isRomp(x + i, y + j) || this.corners.isCliff(x + i, y + j)) {
						int texture = this.corners.getCliffTexture(x + i, y + j);
						// Number 15 seems to be something
						if (texture == 15) {
							texture -= 14;
						}

						// none for a type that is not in the map's list, or whose ground is not in its list of tiles
						final Integer ground = texture < this.cliffToGroundTexture.size()
								? this.cliffToGroundTexture.get(texture)
								: null;
						if (ground != null) {
							return ground;
						}
						break ILoop;
					}
				}
			}
		}

		if ((this.shownBlight != null) ? this.shownBlight[(y * this.columns) + x] : this.corners.isBlighted(x, y)) {
			return this.blightTextureIndex;
		}

		final int texture = this.corners.getGroundTexture(x, y);
		return texture < this.groundTextures.size() ? texture : 0;
	}

	private boolean isCornerRampEntrance(final int x, final int y) {
		return CCliffLayout.isCornerRampEntrance(this.corners, this.columns, this.rows, x, y);
	}

	static void raiseToShallower(final float[] minDeep, final float[] maxDeep) {
		for (int i = 0; i < 3; i++) {
			maxDeep[i] = Math.max(maxDeep[i], minDeep[i]);
		}
	}

	private static void loadWaterColor(final float[] out, final String prefix, final Element waterInfo) {
		for (int i = 0; i < colorTags.length; i++) {
			final String colorTag = colorTags[i];
			out[i] = waterInfo == null ? 0.0f : waterInfo.getFieldFloatValue(prefix + "_" + colorTag) / 255f;
		}
	}

	public short getVariation(final int groundTexture, final int variation) {
		final GroundTexture texture = this.groundTextures.get(groundTexture);

		// Extended ?
		if (texture.extended) {
			if (variation <= 15) {
				return (short) (16 + variation);
			} else if (variation == 16) {
				return 15;
			} else {
				return 0;
			}
		} else {
			if (variation == 0) {
				return 0;
			} else {
				return 15;
			}
		}
	}

	public void update(final float deltaTime) {
		updateShadows();
		this.waterIndex += this.waterIncreasePerFrame * deltaTime;

		if (this.waterIndex >= this.waterTextureCount) {
			this.waterIndex = 0;
		}
		this.waterDetail.update(deltaTime);
	}

	private void updateShadows() {
		if (this.lateShadows != null) {
			layLateShadows();
		}
		if (this.initShadowsFinished && (this.changedShadowsTo > this.changedShadowsFrom)) {
			final int from = this.changedShadowsFrom;
			final int to = this.changedShadowsTo;
			this.changedShadowsFrom = 0;
			this.changedShadowsTo = 0;
			uploadShadowData((this.columns - 1) * 4, from, to);
		}
	}

	private void findHoleImage() {
		this.holeImage = GroundBanks.holeImage(this.groundTextureToId);
		final boolean hadHoles = this.groundHasHoles;
		this.groundHasHoles = this.holeImage != -1;
		if ((this.groundShader != null) && (this.groundHasHoles != hadHoles)) {
			this.groundShader = createGroundShader();
			this.groundShaderBanks = 0;
			this.pointShaders = null;
		}
	}

	/** The programs of the frames in which point lights cast shadows. */
	private static final class PointShaders {
		private final int lights;
		private final ShaderProgram ground;
		private final ShaderProgram cliffs;
		private final ShaderProgram water;
		/** As groundShaderBanks for the ground's program. */
		private int groundBanks;

		private PointShaders(final WebGL webGL, final boolean holes, final boolean waterDetailed, final int lights) {
			this.lights = lights;
			this.ground = create(webGL, TerrainShaders.Terrain.vert(),
					holes ? TerrainShaders.Terrain.fragWithHoles : TerrainShaders.Terrain.frag, lights);
			this.cliffs = create(webGL, TerrainShaders.Cliffs.vert(), TerrainShaders.Cliffs.frag, lights);
			this.water = create(webGL, TerrainShaders.Water.vert(waterDetailed),
					TerrainShaders.Water.frag(waterDetailed), lights);
		}

		private static ShaderProgram create(final WebGL webGL, final String vertex, final String pixel,
				final int lights) {
			return webGL.createShaderProgram(Shaders.pointShadedVertices(vertex, lights),
					Shaders.pointShadedPixels(pixel, lights));
		}
	}

	/** Compiles the programs of the frames in which so many point lights cast shadows. */
	public void preparePointShadowShaders(final int lights) {
		pointShaders(lights);
	}

	private PointShaders pointShaders(final int lights) {
		if ((this.pointShaders == null) || (this.pointShaders.lights != lights)) {
			this.pointShaders = new PointShaders(this.webGL, this.groundHasHoles, !this.waterPlain, lights);
		}
		return this.pointShaders;
	}

	/** Water without its detail for a GPU that has no room for it or refuses it. */
	void createWaterShader() {
		this.waterPlain = !GameOptions.availableHdWaterDetail();
		if (!this.waterPlain) {
			this.waterPlain = !this.webGL.compileOptional("The detail of the water", () -> this.waterShader = this.webGL
					.createShaderProgram(TerrainShaders.Water.vert(), TerrainShaders.Water.frag));
			if (this.waterPlain) {
				GameOptions.get().noteRefused(GameOptions.Feature.WATER_DETAIL);
			}
		}
		else {
			Log.error("Too few texture units for the detail of the water; drawing without it");
		}
		if (this.waterPlain) {
			this.waterShader = this.webGL.createShaderProgram(TerrainShaders.Water.vert(false),
					TerrainShaders.Water.frag(false));
		}
	}

	private ShaderProgram createGroundShader() {
		return this.webGL.createShaderProgram(TerrainShaders.Terrain.vert(),
				this.groundHasHoles ? TerrainShaders.Terrain.fragWithHoles : TerrainShaders.Terrain.frag);
	}

	public void renderGround(final DynamicShadowManager dynamicShadowManager) {
		// Render tiles
		final PointShadowManager pointShadows = ((W3xSceneLightManager) this.viewer.worldScene.getLightManager())
				.getPointShadows();
		final ShaderProgram groundShader = pointShadows == null ? this.groundShader
				: pointShaders(pointShadows.getShaderLights()).ground;

		this.webGL.useShaderProgram(groundShader);

		final GL30 gl = Gdx.gl30;
		gl.glEnable(GL20.GL_CULL_FACE);
		if (this.groundHasHoles) {
			gl.glEnable(GL30.GL_BLEND);
			gl.glBlendEquation(GL30.GL_FUNC_ADD);
		}
		else {
			gl.glDisable(GL30.GL_BLEND);
		}
		gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
		gl.glEnable(GL20.GL_DEPTH_TEST);
		gl.glDepthMask(true);

		if (this.groundHasHoles) {
			groundShader.setUniformi("u_holeImage", this.holeImage);
		}
		groundShader.setUniformMatrix4fv("MVP", this.camera.viewProjectionMatrix.val, 0, 16);
		groundShader.setUniformi("show_pathing_map", this.viewer.renderPathing);
		groundShader.setUniformi("show_lighting", this.viewer.renderLighting);
		groundShader.setUniformf("u_grade", this.viewer.isHdGraphics() ? 1f : 0f);
		groundShader.setUniformi("height_texture", 0);
		groundShader.setUniformi("height_cliff_texture", 1);
		groundShader.setUniformi("terrain_texture_list", 2);
		groundShader.setUniformi("shadowMap", 20);
		groundShader.setUniformf("centerOffsetX", this.centerOffset[0]);
		groundShader.setUniformf("centerOffsetY", this.centerOffset[1]);

		final W3xSceneLightManager lightManager = (W3xSceneLightManager) this.viewer.worldScene.getLightManager();
		final DataTexture unitLightsTexture = lightManager.getTerrainLightsTexture();

		unitLightsTexture.bind(21);
		groundShader.setUniformi("lightTexture", 21);
		groundShader.setUniformf("lightCount", lightManager.getTerrainLightCount());
		groundShader.setUniformf("lightTextureHeight", unitLightsTexture.getHeight());
		this.viewer.worldScene.fogSettings.uploadUniforms(groundShader);

		groundShader.setUniformMatrix4fv("DepthBiasMVP", dynamicShadowManager.getDepthBiasMVP().val, 0, 16);

		groundShader.setUniformi("cliff_textures", 0);
		gl.glActiveTexture(GL30.GL_TEXTURE0);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.groundHeight);

		gl.glActiveTexture(GL30.GL_TEXTURE1);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.groundCornerHeight);

		groundShader.setUniformi("pathing_map_static", 2);
		gl.glActiveTexture(GL30.GL_TEXTURE2);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.groundTextureData);

		groundShader.setUniformi("shadowMap", 20);
		groundShader.setUniformi("fogOfWarMap", 22);
		uploadFogTexel(groundShader);
		// An image id is below the slot count (63 is "no image"); the shader finds its bank and layers from its slot.
		for (int i = 0; i < this.groundSlots.length; i++) {
			this.groundSlots[i] = i < this.groundTextures.size() ? Math.max(0, this.groundTextures.get(i).slot) : 0;
		}
		gl.glUniform1iv(groundShader.fetchUniformLocation("groundSlot", false), this.groundSlots.length,
				this.groundSlots, 0);
		final int banks = Math.max(1, this.groundBanks.bankCount());
		for (int bank = 0; bank < banks; bank++) {
			gl.glActiveTexture(GL30.GL_TEXTURE3 + bank);
			gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, this.groundBanks.bankTexture(gl, bank));
		}
		if ((pointShadows == null ? this.groundShaderBanks : this.pointShaders.groundBanks) != banks) {
			if (pointShadows == null) {
				this.groundShaderBanks = banks;
			}
			else {
				this.pointShaders.groundBanks = banks;
			}
			// the samplers of banks the map does not fill need an array as well: they read the last one with it
			for (int bank = 0; bank < GroundBanks.MAX_BANKS; bank++) {
				groundShader.setUniformi("groundBank" + bank, 3 + Math.min(bank, banks - 1));
			}
		}

//		gl.glActiveTexture(GL30.GL_TEXTURE20, /*pathingMap.getTextureStatic()*/);
//		gl.glActiveTexture(GL30.GL_TEXTURE21, /*pathingMap.getTextureDynamic()*/);

		gl.glActiveTexture(GL30.GL_TEXTURE20);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.shadowMap);

		gl.glActiveTexture(GL30.GL_TEXTURE22);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.fogOfWarMap);

//		gl.glEnableVertexAttribArray(0);
		gl.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.quadVertexBuffer);
		gl.glVertexAttribPointer(groundShader.getAttributeLocation("vPosition"), 2, GL30.GL_FLOAT, false, 0, 0);

		gl.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, this.quadIndexBuffer);
		if (WIREFRAME_TERRAIN) {
			Extensions.wireframeExtension.glPolygonMode(GL20.GL_FRONT_AND_BACK, Extensions.GL_LINE);
		}
		if (pointShadows != null) {
			pointShadows.upload(groundShader);
		}
		drawShownTiles(groundShader);
		if (WIREFRAME_TERRAIN) {
			Extensions.wireframeExtension.glPolygonMode(GL20.GL_FRONT_AND_BACK, Extensions.GL_FILL);
		}

//		gl.glDisableVertexAttribArray(0);

		gl.glEnable(GL30.GL_BLEND);

	}

	public void renderUberSplats(final boolean onTopLayer) {
		renderSplats(onTopLayer, false);
	}

	/** The unit shadows that lie on water, which would cover them if they were drawn with the rest. */
	public void renderWaterShadows() {
		if (!this.waterShadowSplatModels.isEmpty()) {
			renderSplats(false, true);
		}
	}

	private void renderSplats(final boolean onTopLayer, final boolean waterShadows) {
		final GL30 gl = Gdx.gl30;

		gl.glDepthMask(false);
		gl.glEnable(GL30.GL_BLEND);
		gl.glBlendFunc(GL30.GL_SRC_ALPHA, GL30.GL_ONE_MINUS_SRC_ALPHA);
		gl.glBlendEquation(GL30.GL_FUNC_ADD);

		final boolean unitShadows = GameOptions.get().isUnitShadows();
		final MarkView view = markView();
		boolean programReady = false;
		for (int i = 0, n = this.uberSplatModelsList.size(); i < n; i++) {
			final SplatModel splat = this.uberSplatModelsList.get(i);
			if ((splat.isHighPriority() == onTopLayer)
					&& (this.waterShadowSplatModels.contains(splat) == waterShadows)
					&& (unitShadows || !this.unitShadowSplatModels.contains(splat)) && splat.prepare(gl, view)) {
				if (!programReady) {
					useUberSplatProgram(gl);
					programReady = true;
				}
				splat.render(gl, this.uberSplatShader);
			}
		}
	}

	/** What the pictures of the ground, the cliffs and the water take of the graphics memory. */
	public long graphicsBytes() {
		return this.groundBanks.getBytes() + pictureBytes(this.cliffTexturesSize, this.cliffTextures.size())
				+ this.waterPictureBytes;
	}

	/** Square pictures of four bytes a pixel, with their smaller levels. */
	static long pictureBytes(final int size, final int count) {
		return ((long) size * size * 4 * count * 4) / 3;
	}

	/** Makes what the grass and the detail of the water need, if they are on: in a frame of the game it would hold that up. */
	public void prepareGroundDetail() {
		if (GameOptions.get().isGroundGrass()) {
			makeGrass();
		}
		if (!this.waterPlain && this.viewer.isPackageInterface() && GameOptions.get().isHdWaterDetail()) {
			while (!this.waterDetail.goOnPreparing(this.gl)) {
				// behind the loading screen all at once
			}
		}
	}

	private void makeGrass() {
		if ((this.grass == null) && !this.grassRefused) {
			this.grassRefused = !this.webGL.compileOptional("The grass", () -> this.grass = new GrassRenderer(this,
					this.viewer, this.webGL, this.gl, this.groundBanks, this.groundTileIds));
			if (this.grassRefused) {
				GameOptions.get().noteRefused(GameOptions.Feature.GROUND_GRASS);
			}
		}
	}

	/** The tufts on the ground, of which there is nothing at all while the setting is off. */
	public void renderGrass() {
		if (!GameOptions.get().isGroundGrass()) {
			if (this.grass != null) {
				this.grass.dispose();
				this.grass = null;
			}
			return;
		}
		if ((this.grass == null) && !this.grassRefused) {
			makeGrass();
			// making it is enough for one frame; the tufts grow from the next on
			return;
		}
		if (this.grass == null) {
			return;
		}
		final MarkView view = markView();
		this.grass.render(this.camera, view, this.lowest * 128, this.highest * 128, this.groundCornerHeight);
	}

	/** Whether the fog of war as it is drawn leaves the place clear. */
	boolean isDrawnInSight(final float x, final float y) {
		final CPlayerFogOfWar data = this.fogOfWarData;
		if (data == null) {
			return true;
		}
		final int fogX = (int) (((x - this.centerOffset[0]) * (data.getWidth() - 1)) / ((this.columns - 1) * 128f));
		final int fogY = (int) (((y - this.centerOffset[1]) * (data.getHeight() - 1)) / ((this.rows - 1) * 128f));
		return (fogX >= 0) && (fogX < data.getWidth()) && (fogY >= 0) && (fogY < data.getHeight())
				&& (this.visualFogArray[(fogY * data.getWidth()) + fogX] == 0);
	}

	private MarkView markView() {
		if (this.markView == null) {
			this.markView = new MarkView();
			this.lowest = Float.POSITIVE_INFINITY;
			this.highest = Float.NEGATIVE_INFINITY;
			for (int i = 0; i < this.groundCornerHeights.length; i++) {
				reaches(this.groundCornerHeights[i]);
				reaches(this.waterHeights[i] + this.waterHeightOffset);
			}
		}
		return this.markView.set(this.camera.planes, this.lowest * 128, this.highest * 128);
	}

	private void reaches(final float height) {
		this.lowest = Math.min(this.lowest, height);
		this.highest = Math.max(this.highest, height);
	}

	private void useUberSplatProgram(final GL30 gl) {
		final WebGL webGL = this.webGL;
		final ShaderProgram shader = this.uberSplatShader;

		webGL.useShaderProgram(this.uberSplatShader);

		shader.setUniformMatrix("u_mvp", this.camera.viewProjectionMatrix);
		shader.setUniformi("u_heightMap", 0);
		sizeHeap[0] = this.columns - 1;
		sizeHeap[1] = this.rows - 1;
		shader.setUniform2fv("u_size", sizeHeap, 0, 2);
		sizeHeap[0] = 1 / (float) this.columns;
		sizeHeap[1] = 1 / (float) this.rows;
		shader.setUniform2fv("u_pixel", sizeHeap, 0, 2);
		shader.setUniform2fv("u_centerOffset", this.centerOffset, 0, 2);
		shader.setUniformi("u_texture", 1);
		shader.setUniformi("u_shadowMap", 2);
		shader.setUniformi("u_waterHeightsMap", 3);
		shader.setUniformi("u_fogOfWarMap", 4);
		uploadFogTexel(shader);
		shader.setUniformf("u_waterHeightOffset", this.waterHeightOffset);

		gl.glActiveTexture(GL30.GL_TEXTURE0);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.groundCornerHeightLinear);

		gl.glActiveTexture(GL30.GL_TEXTURE2);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.shadowMap);

		gl.glActiveTexture(GL30.GL_TEXTURE3);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.waterHeight);

		gl.glActiveTexture(GL30.GL_TEXTURE4);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.fogOfWarMap);

		final W3xSceneLightManager lightManager = (W3xSceneLightManager) this.viewer.worldScene.getLightManager();
		final DataTexture terrainLightsTexture = lightManager.getTerrainLightsTexture();

		terrainLightsTexture.bind(21);
		shader.setUniformi("u_lightTexture", 21);
		shader.setUniformf("u_lightCount", lightManager.getTerrainLightCount());
		shader.setUniformf("u_lightTextureHeight", terrainLightsTexture.getHeight());
		this.viewer.worldScene.fogSettings.uploadUniforms(shader);
	}

	public void renderWater(final DynamicShadowManager dynamicShadowManager) {
		// Render water
		final PointShadowManager pointShadows = ((W3xSceneLightManager) this.viewer.worldScene.getLightManager())
				.getPointShadows();
		final ShaderProgram waterShader = pointShadows == null ? this.waterShader
				: pointShaders(pointShadows.getShaderLights()).water;
		this.webGL.useShaderProgram(waterShader);

		final GL30 gl = Gdx.gl30;
		gl.glDepthMask(false);
		gl.glEnable(GL30.GL_CULL_FACE);
		gl.glEnable(GL30.GL_BLEND);
		gl.glBlendFunc(GL30.GL_SRC_ALPHA, GL30.GL_ONE_MINUS_SRC_ALPHA);

		waterShader.setUniformMatrix4fv("MVP", this.camera.viewProjectionMatrix.val, 0, 16);
		waterShader.setUniform4fv("shallow_color_min", this.minShallowColorApplied, 0, 4);
		waterShader.setUniform4fv("shallow_color_max", this.maxShallowColorApplied, 0, 4);
		waterShader.setUniform4fv("deep_color_min", this.minDeepColorApplied, 0, 4);
		waterShader.setUniform4fv("deep_color_max", this.maxDeepColorApplied, 0, 4);
		waterShader.setUniformf("u_hdWater", this.hdWater != null ? 1f : 0f);
		waterShader.setUniformf("u_hdWaterReflection", this.hdWater != null ? HdWater.reflection(this.hdWater) : 0f);
		waterShader.setUniformf("u_hdWaterEmission", this.hdWater != null ? HdWater.emission(this.hdWater) : 0f);
		waterShader.setUniformf("u_hdWaterOpacity", this.minShallowColorApplied[3], this.maxDeepColorApplied[3]);
		waterShader.setUniformf("water_offset", this.waterHeightOffset);
		waterShader.setUniformi("current_texture", (int) this.waterIndex);
		waterShader.setUniformf("centerOffsetX", this.centerOffset[0]);
		waterShader.setUniformf("centerOffsetY", this.centerOffset[1]);
		waterShader.setUniform4fv("mapBounds", this.shaderMapBounds, 0, 4);
		waterShader.setUniformf("u_worldFogBoundary", this.worldFogBoundary ? 1f : 0f);

		final W3xSceneLightManager lightManager = (W3xSceneLightManager) this.viewer.worldScene.getLightManager();
		// The Classic water is lit and fogged like the units, not like the ground under it.
		final boolean litAsObject = !this.viewer.isPackageInterface();
		final DataTexture lightsTexture = litAsObject ? lightManager.getUnitLightsTexture()
				: lightManager.getTerrainLightsTexture();

		lightsTexture.bind(3);
		waterShader.setUniformi("lightTexture", 3);
		waterShader.setUniformf("lightCount",
				litAsObject ? lightManager.getUnitLightCount() : lightManager.getTerrainLightCount());
		waterShader.setUniformf("lightTextureHeight", lightsTexture.getHeight());
		waterShader.setUniformf("u_objectFog", litAsObject ? 1f : 0f);
		if (litAsObject) {
			uploadObjectFog(waterShader);
		}
		this.viewer.worldScene.fogSettings.uploadUniforms(waterShader);

		waterShader.setUniformi("water_height_texture", 0);
		waterShader.setUniformi("ground_height_texture", 1);
		waterShader.setUniformi("water_exists_texture", 2);
		waterShader.setUniformi("water_textures", 4);
		waterShader.setUniformi("fogOfWarMap", 5);
		waterShader.setUniformi("u_shadowMask", 6);
		final int shadowMask = this.viewer.isPackageInterface() ? dynamicShadowManager.groundShadowMask() : 0;
		waterShader.setUniformf("u_shadowMaskStrength",
				shadowMask != 0 ? dynamicShadowManager.groundShadowStrength() : 0f);
		uploadFogTexel(waterShader);
		final boolean detailed = !this.waterPlain && !litAsObject && GameOptions.get().isHdWaterDetail();
		final boolean detail = detailed && this.waterDetail.goOnPreparing(gl);
		waterShader.setUniformf("u_waterDetail", detail ? 1f : 0f);
		if (detail) {
			this.waterDetail.upload(waterShader, this.waterSettings, this.camera.location,
					lightManager.getEnvironmentMap(), lightManager.getSky(), dynamicShadowManager.getNight());
		}
		else if (!detailed) {
			this.waterDetail.dispose(gl);
		}
		gl.glActiveTexture(GL30.GL_TEXTURE0);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.waterHeight);
		gl.glActiveTexture(GL30.GL_TEXTURE1);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.groundCornerHeight);
		gl.glActiveTexture(GL30.GL_TEXTURE2);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.waterExists);
		gl.glActiveTexture(GL30.GL_TEXTURE4);
		gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, this.waterTextureArray);
		gl.glActiveTexture(GL30.GL_TEXTURE5);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.fogOfWarMap);
		if (shadowMask != 0) {
			gl.glActiveTexture(GL30.GL_TEXTURE6);
			gl.glBindTexture(GL30.GL_TEXTURE_2D, shadowMask);
		}

		gl.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.quadVertexBuffer);
		gl.glVertexAttribPointer(waterShader.getAttributeLocation("vPosition"), 2, GL30.GL_FLOAT, false, 0, 0);

		gl.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, this.quadIndexBuffer);
		if (pointShadows != null) {
			pointShadows.upload(waterShader);
		}
		drawShownTiles(waterShader);

		gl.glEnable(GL30.GL_BLEND);
	}

	/** The ground and water meshes run a vertex shader for every tile drawn, so only the tiles in view are. */
	private void drawShownTiles(final ShaderProgram shader) {
		final int[] tiles = this.shownTiles;
		markView().tilesInView(this.centerOffset[0], this.centerOffset[1], 128, this.columns - 1, this.rows - 1,
				tiles);
		if (tiles[2] == 0) {
			return;
		}
		Gdx.gl30.glUniform3i(shader.fetchUniformLocation("u_tiles", false), tiles[0], tiles[1], tiles[2]);
		PerfStats.draw();
		Gdx.gl30.glDrawElementsInstanced(GL30.GL_TRIANGLES, Shapes.INSTANCE.quadIndices.length * 3,
				GL30.GL_UNSIGNED_INT, 0, tiles[2] * tiles[3]);
	}

	/** From west to east in strips of a few rows, one strip after the other. */
	private static int cliffOrder(final IVec3 cliff) {
		return ((cliff.y / CLIFF_STRIP) << 16) + cliff.x;
	}

	/** No cliff changes its level or its type while the game goes on, so the meshes are told of them once. */
	private void queueCliffs() {
		this.cliffsQueued = true;
		for (final CliffMesh mesh : this.cliffMeshes) {
			mesh.clearQueue();
		}
		// what lies together is queued together, for each mesh to draw little more than what is in view
		this.cliffs.sort(Comparator.comparingInt(Terrain::cliffOrder));
		for (final IVec3 i : this.cliffs) {
			final float min = Math.min(
					Math.min(this.corners.getLayerHeight(i.x, i.y) - 2, this.corners.getLayerHeight(i.x + 1, i.y) - 2),
					Math.min(this.corners.getLayerHeight(i.x, i.y + 1) - 2,
							this.corners.getLayerHeight(i.x + 1, i.y + 1) - 2));

			fourComponentHeap[0] = i.x;
			fourComponentHeap[1] = i.y;
			fourComponentHeap[2] = min;
			fourComponentHeap[3] = drawnCliffType(i.x, i.y);
			this.cliffMeshes.get(i.z).renderQueue(fourComponentHeap);
		}
	}

	public void renderCliffs() {
		final GL30 gl = Gdx.gl30;
		gl.glDisable(GL30.GL_BLEND);
		if (this.cliffs.isEmpty()) {
			return;
		}
		if (!this.cliffsQueued) {
			queueCliffs();
		}

		final PointShadowManager pointShadows = ((W3xSceneLightManager) this.viewer.worldScene.getLightManager())
				.getPointShadows();
		final ShaderProgram cliffShader = pointShadows == null ? this.cliffShader
				: pointShaders(pointShadows.getShaderLights()).cliffs;
		this.webGL.useProgramWithOwnArrays(cliffShader);

		// WC3 models are 128x too large
		tempMatrix.set(this.camera.viewProjectionMatrix);
		cliffShader.setUniformMatrix4fv("MVP", tempMatrix.val, 0, 16);
		cliffShader.setUniformi("show_lighting", this.viewer.renderLighting);
		cliffShader.setUniformf("u_grade", this.viewer.isHdGraphics() ? 1f : 0f);
		cliffShader.setUniformf("u_tileLips", this.viewer.isPackageInterface() ? 1f : 0f);

		final W3xSceneLightManager lightManager = (W3xSceneLightManager) this.viewer.worldScene.getLightManager();
		final DataTexture unitLightsTexture = lightManager.getTerrainLightsTexture();

		unitLightsTexture.bind(21);
		cliffShader.setUniformi("lightTexture", 21);
		cliffShader.setUniformf("lightCount", lightManager.getTerrainLightCount());
		cliffShader.setUniformf("lightTextureHeight", unitLightsTexture.getHeight());
		this.viewer.worldScene.fogSettings.uploadUniforms(cliffShader);

		cliffShader.setUniformi("shadowMap", 2);
		gl.glActiveTexture(GL30.GL_TEXTURE2);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.shadowMap);

		cliffShader.setUniformi("fogOfWarMap", 3);
		uploadFogTexel(cliffShader);
		gl.glActiveTexture(GL30.GL_TEXTURE3);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.fogOfWarMap);

		cliffShader.setUniformi("cliff_textures", 0);
		gl.glActiveTexture(GL30.GL_TEXTURE0);
		gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, this.cliffTextureArray);
		cliffShader.setUniformi("height_texture", 1);
		gl.glActiveTexture(GL30.GL_TEXTURE1);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.groundHeight);
//		gl.glActiveTexture(GL30.GL_TEXTURE2);
		cliffShader.setUniformf("centerOffsetX", this.centerOffset[0]);
		cliffShader.setUniformf("centerOffsetY", this.centerOffset[1]);
		if (pointShadows != null) {
			pointShadows.upload(cliffShader);
		}
		final int screenVertexArray = this.viewer.screenVertexArray();
		final MarkView view = markView();
		for (final CliffMesh i : this.cliffMeshes) {
			i.renderInView(cliffShader, view, this.centerOffset[0], this.centerOffset[1]);
		}
		gl.glBindVertexArray(screenVertexArray);
	}

	private static final BuildingShadow NO_SHADOW = new BuildingShadow() {
		@Override
		public void remove() {
		}

		@Override
		public void move(final float x, final float y) {
		}
	};

	/** Another number for each change of the heights of {@link #bindShadowHeights}. */
	public int getHeightsVersion() {
		return this.heightsVersion;
	}

	/** Binds the corner heights, filtered, to a texture unit for the model shadows to land on. */
	public void bindShadowHeights(final MdxShadowCaster caster, final int unit) {
		final GL30 gl = Gdx.gl30;
		gl.glActiveTexture(GL30.GL_TEXTURE0 + unit);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.groundCornerHeightLinear);
		caster.setTerrain(this.columns, this.rows, this.centerOffset[0], this.centerOffset[1]);
	}

	public BuildingShadow addShadow(final String file, final float shadowX, final float shadowY) {
		return addShadow(file, shadowX, shadowY, false);
	}

	/**
	 * @param always whether the shadow image is laid even where the buildings and scenery cast shadows in the shape
	 *               of their models, for what does not
	 */
	public BuildingShadow addShadow(final String file, final float shadowX, final float shadowY,
			final boolean always) {
		return addShadow(file, shadowX, shadowY, always, false);
	}

	/** The shadow image of a tree, gate or wall, which lies centred on it and not to the side as a building's does. */
	public BuildingShadow addDestructableShadow(final String file, final float shadowX, final float shadowY,
			final boolean always) {
		return addShadow(file, shadowX, shadowY, always, !this.viewer.isPackageInterface());
	}

	/** Has the shadow image of a building that is about to come read, where such images are laid at all. */
	public void prepareShadow(final String file) {
		if (!this.viewer.getDynamicShadowManager().isSceneShadows()) {
			loadShadow(file);
		}
	}

	private Texture loadShadow(final String file) {
		// Some 2.0 and later tables give the shadow with its extension (ShadowCrates.blp).
		final String lowerFile = file.toLowerCase(Locale.US);
		final boolean hasExtension = lowerFile.endsWith(".blp") || lowerFile.endsWith(".dds")
				|| lowerFile.endsWith(".tga");
		final String path = "ReplaceableTextures\\Shadows\\" + file + (hasExtension ? "" : ".blp");
		return (Texture) this.viewer.load(path, PathSolver.DEFAULT, null);
	}

	private void layLateShadows() {
		for (int i = this.lateShadows.size() - 1; i >= 0; i--) {
			final String file = this.lateShadows.get(i);
			if (!this.shadowTextures.get(file).isPending()) {
				this.lateShadows.remove(i);
				for (final float[] position : this.shadows.get(file)) {
					shadowChanged(file, position);
				}
			}
		}
		if (this.lateShadows.isEmpty()) {
			this.lateShadows = null;
		}
	}

	private BuildingShadow addShadow(final String file, final float shadowX, final float shadowY, final boolean always,
			final boolean centred) {
		if (!always && this.viewer.getDynamicShadowManager().isSceneShadows()) {
			return NO_SHADOW;
		}
		if (!this.shadows.containsKey(file)) {
			this.shadows.put(file, new ArrayList<>());
			final Texture texture = loadShadow(file);
			this.shadowTextures.put(file, texture);
			if (texture.isPending()) {
				if (this.lateShadows == null) {
					this.lateShadows = new ArrayList<>();
				}
				this.lateShadows.add(file);
			}
		}
		final List<float[]> shadowList = this.shadows.get(file);
		final float[] shadowPositionArray = new float[] { shadowX, shadowY, centred ? 1 : 0 };
		shadowList.add(shadowPositionArray);
		if (this.initShadowsFinished) {
			final int height = this.shadowTextures.get(file).getHeight();
			uploadShadowData((this.columns - 1) * 4, firstShadowRow(height, shadowY, centred),
					endShadowRow(height, shadowY, centred));
		}
		return new BuildingShadow() {
			@Override
			public void remove() {
				shadowList.remove(shadowPositionArray);
				shadowChanged(file, shadowPositionArray);
			}

			@Override
			public void move(final float x, final float y) {
				shadowChanged(file, shadowPositionArray);
				shadowPositionArray[0] = x;
				shadowPositionArray[1] = y;
				shadowChanged(file, shadowPositionArray);
			}
		};
	}

	private int firstShadowRow(final int height, final float y, final boolean centred) {
		return Math.max(0, (topShadowRow(height, y, centred) - height) + 1);
	}

	private int endShadowRow(final int height, final float y, final boolean centred) {
		return Math.min((this.rows - 1) * 4, topShadowRow(height, y, centred) + 1);
	}

	private int topShadowRow(final int height, final float y, final boolean centred) {
		return (int) Math.floor((y - this.centerOffset[1]) / 32.0) + shadowAnchorY(height, centred);
	}

	/** The rows the shadow lies on are filled again at the next update. */
	private void shadowChanged(final String file, final float[] position) {
		final int height = this.shadowTextures.get(file).getHeight();
		final boolean centred = position[2] != 0;
		shadowRowsChanged(firstShadowRow(height, position[1], centred), endShadowRow(height, position[1], centred));
	}

	private void shadowRowsChanged(final int from, final int to) {
		if (to <= from) {
			return;
		}
		final boolean first = this.changedShadowsTo <= this.changedShadowsFrom;
		this.changedShadowsFrom = first ? from : Math.min(this.changedShadowsFrom, from);
		this.changedShadowsTo = first ? to : Math.max(this.changedShadowsTo, to);
	}

	/** The image column that lies on the object. */
	static int shadowAnchorX(final int width, final boolean centred) {
		return centred ? width / 2 : (int) Math.round(width * 0.3);
	}

	/** The image row that lies on the object, counted from the north edge. */
	static int shadowAnchorY(final int height, final boolean centred) {
		return centred ? height / 2 : (int) Math.round(height * 0.7);
	}

	public void initShadows() throws IOException {
		final GL30 gl = Gdx.gl30;
		final int columns = (this.columns - 1) * 4;
		final int rows = (this.rows - 1) * 4;

		final int shadowSize = columns * rows;
		// The map's baked shadows are those of its doodads, which cast shadows of their own shape when scene shadows
		// are on: both together drew every shadow twice, the baked one in coarse blocks.
		if (this.viewer.mapMpq.has("war3map.shd") && !this.viewer.getDynamicShadowManager().isSceneShadows()) {
			this.mapShadowData = readMapShadows(this.viewer.mapMpq, shadowSize);
			if (this.mapShadowData != null) {
				softenShadowEdges(this.mapShadowData, columns, rows);
			}
		}

		this.shadowMap = gl.glGenTexture();
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.shadowMap);
		gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAG_FILTER, GL30.GL_LINEAR);
		gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_LINEAR);
		gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
		gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
		gl.glTexImage2D(GL30.GL_TEXTURE_2D, 0, GL30.GL_RG8, columns, rows, 0, GL30.GL_RG, GL30.GL_UNSIGNED_BYTE,
				null);
		uploadShadowData(columns, 0, rows);
		this.initShadowsFinished = true;

		this.fogOfWarMap = gl.glGenTexture();
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.fogOfWarMap);
	}

	/** The baked shadows of the map, without any where their file ends too early; null when it does not read. */
	static byte[] readMapShadows(final DataSource map, final int shadowSize) {
		final byte[] buffer;
		try (final InputStream shadowSource = map.getResourceAsStream("war3map.shd")) {
			if (shadowSource == null) {
				return null;
			}
			buffer = StreamBytes.readAll(shadowSource);
		}
		catch (final IOException e) {
			Log.warn("The shadows of the map are left out: " + e.getMessage());
			return null;
		}
		if (buffer.length < shadowSize) {
			DataErrors.report(DataErrors.BAD_ENTRY, "war3map.shd", "war3map.shd: the file ends at byte " + buffer.length
					+ " of " + shadowSize + ", the terrain after it has no baked shadows");
		}
		final byte[] shadows = buffer.length == shadowSize ? buffer : Arrays.copyOf(buffer, shadowSize);
		for (int i = 0; i < shadowSize; i++) {
			shadows[i] = (byte) ((shadows[i] & 0xFF) >> 1);
		}
		return shadows;
	}

	/**
	 * The baked shadows are hard 0/255 texels, but the game shows them with edges blurred over about two texels; drawn
	 * as stored, a cliff doodad's footprint shadow reads as a sharp grey square.
	 */
	static void softenShadowEdges(final byte[] data, final int columns, final int rows) {
		if (data.length == 0) {
			return;
		}
		for (int y = 0; y < rows; y++) {
			softenAlongRow(data, y * columns, columns);
		}
		// down the columns a row at a time: a step from row to row in the array for every texel is slow on a big map
		final byte[] below = Arrays.copyOf(data, columns);
		for (int y = 0; y < rows; y++) {
			softenAcrossRow(data, y * columns, Math.min(y + 1, rows - 1) * columns, below);
		}
	}

	private static void softenAlongRow(final byte[] data, final int row, final int columns) {
		int left = data[row];
		int middle = left;
		for (int x = 0; x < columns; x++) {
			final int right = x < (columns - 1) ? data[row + x + 1] : middle;
			data[row + x] = (byte) ((left + (2 * middle) + right + 2) >> 2);
			left = middle;
			middle = right;
		}
	}

	/** @param below the row before this one as it was, and then this one as it was: no shadow is above 127 */
	private static void softenAcrossRow(final byte[] data, final int row, final int above, final byte[] below) {
		for (int x = 0; x < below.length; x++) {
			final byte middle = data[row + x];
			data[row + x] = (byte) ((below[x] + (2 * middle) + data[above + x] + 2) >> 2);
			below[x] = middle;
		}
	}

	/**
	 * Measured: a tile is a boundary tile when its point in the map file has either boundary flag, and its texels are
	 * marked together with those around them, without a soft edge. EnableWorldFogBoundary(false) leaves the marks out. The marks
	 * of a band of rows go beside its shadows, in every second byte.
	 */
	private static void markBoundaryTiles(final RenderCorners corners, final int columns, final int rows,
			final int firstRow, final int rowCount, final byte[] band) {
		final int lastRow = (firstRow + rowCount) - 1;
		final int firstTile = Math.max(firstRow - 1, 0) >> 2;
		final int lastTile = Math.min((lastRow + 1) >> 2, (rows >> 2) - 1);
		final int tiles = columns >> 2;
		for (int tileY = firstTile; tileY <= lastTile; tileY++) {
			final int fromY = Math.max((tileY * 4) - 1, firstRow);
			final int toY = Math.min((tileY * 4) + 4, lastRow);
			for (int tileX = 0; tileX < tiles; tileX++) {
				if (!corners.isBoundaryOrEdge(tileX, tileY)) {
					continue;
				}
				final int fromX = Math.max((tileX * 4) - 1, 0);
				while (((tileX + 1) < tiles) && corners.isBoundaryOrEdge(tileX + 1, tileY)) {
					tileX++;
				}
				final int toX = Math.min((tileX * 4) + 5, columns);
				for (int y = fromY; y <= toY; y++) {
					final int row = (y - firstRow) * columns;
					for (int x = fromX; x < toX; x++) {
						band[((row + x) * 2) + 1] = (byte) 255;
					}
				}
			}
		}
	}

	public void setWorldFogBoundary(final boolean enabled) {
		if (this.worldFogBoundary != enabled) {
			this.worldFogBoundary = enabled;
			if (this.initShadowsFinished) {
				shadowRowsChanged(0, (this.rows - 1) * 4);
			}
		}
	}

	/**
	 * The shadows of a band of rows, the map's own with those of the objects over them, in every second byte. They are
	 * put together for each upload and not kept for the whole map, which is several megabytes on a large one.
	 */
	private void drawShadows(final int columns, final int firstRow, final int rowCount, final byte[] band) {
		final byte[] shadows = this.mapShadowData;
		final int first = firstRow * columns;
		for (int i = 0, n = rowCount * columns; i < n; i++) {
			band[i * 2] = shadows == null ? 0 : shadows[first + i];
			band[(i * 2) + 1] = 0;
		}
		for (final Map.Entry<String, Texture> fileAndTexture : this.shadowTextures.entrySet()) {
			final RawOpenGLTextureResource texture = (RawOpenGLTextureResource) fileAndTexture.getValue();
			final int width = texture.getWidth();
			final int height = texture.getHeight();
			final boolean[] mask = getShadowMask(texture, width, height);
			if (mask == null) {
				continue;
			}
			for (final float[] location : this.shadows.get(fileAndTexture.getKey())) {
				final boolean centred = location[2] != 0;
				final int top = (int) Math.floor((location[1] - this.centerOffset[1]) / 32.0)
						+ shadowAnchorY(height, centred);
				final int fromY = Math.max(0, (top - (firstRow + rowCount)) + 1);
				final int toY = Math.min(height, (top - firstRow) + 1);
				if (fromY >= toY) {
					continue;
				}
				final int left = (int) Math.floor((location[0] - this.centerOffset[0]) / 32.0)
						- shadowAnchorX(width, centred);
				final int fromX = Math.max(0, -left);
				final int toX = Math.min(width, columns - left);
				for (int y = fromY; y < toY; y++) {
					final int row = ((top - y - firstRow) * columns) + left;
					for (int x = fromX; x < toX; x++) {
						if (mask[(y * width) + x]) {
							band[(row + x) * 2] = (byte) 128;
						}
					}
				}
			}
		}
	}

	// Reading the texture's direct buffer pixel by pixel was slow on phones, and every shadow is drawn again when one
	// of them goes away.
	private boolean[] getShadowMask(final RawOpenGLTextureResource texture, final int width, final int height) {
		boolean[] mask = this.shadowMasks.get(texture);
		if (mask == null) {
			final ByteBuffer data = texture.getData();
			// A texture that did not load, or whose pixels are gone, shades nothing and is asked again next time.
			if ((data == null) || (data.capacity() < (width * height * 4))) {
				return null;
			}
			mask = new boolean[width * height];
			for (int i = 0; i < mask.length; i++) {
				mask[i] = data.get((i * 4) + 3) != 0;
			}
			this.shadowMasks.put(texture, mask);
		}
		return mask;
	}

	private WaveBuilder waveBuilder;
	public PathingGrid pathingGrid;
	private final Rectangle shaderMapBoundsRectangle;
	private final Rectangle entireMapRectangle;
	private final float[] defaultCameraBounds;

	private static final class UnloadedTexture {
		private final int width;
		private final int height;
		private ByteBuffer data;
		/** Null for a cliff type the data lacks, which has no models. */
		private final String cliffModelDir;
		private final String rampModelDir;
		private final boolean invisible;

		public UnloadedTexture(final int width, final int height, final ByteBuffer data, final String cliffModelDir,
				final String rampModelDir, final boolean invisible) {
			this.width = width;
			this.height = height;
			this.data = data;
			this.cliffModelDir = cliffModelDir;
			this.rampModelDir = rampModelDir;
			this.invisible = invisible;
		}

	}

	/** The texture file of a cliff type of the map, without its extension, or null for no such type. */
	public String getCliffTextureFile(final int cliffType) {
		return (cliffType >= 0) && (cliffType < this.cliffTextureFiles.size()) ? this.cliffTextureFiles.get(cliffType)
				: null;
	}

	/**
	 * The ground height the cliff meshes follow: the corner heights without the cliff levels, interpolated across the
	 * cell, in world units.
	 */
	public float getCliffGroundHeight(final float x, final float y) {
		final float cellSpaceX = (x - this.centerOffset[0]) / 128.0f;
		final float cellSpaceY = (y - this.centerOffset[1]) / 128.0f;
		final int cellX = Math.max(0, Math.min((int) Math.floor(cellSpaceX), this.columns - 2));
		final int cellY = Math.max(0, Math.min((int) Math.floor(cellSpaceY), this.rows - 2));
		final float sqX = Math.max(0, Math.min(cellSpaceX - cellX, 1));
		final float sqY = Math.max(0, Math.min(cellSpaceY - cellY, 1));
		final float bottomLeft = this.groundHeights[(cellY * this.columns) + cellX];
		final float bottomRight = this.groundHeights[(cellY * this.columns) + cellX + 1];
		final float topLeft = this.groundHeights[((cellY + 1) * this.columns) + cellX];
		final float topRight = this.groundHeights[((cellY + 1) * this.columns) + cellX + 1];
		final float bottom = bottomLeft + ((bottomRight - bottomLeft) * sqX);
		final float top = topLeft + ((topRight - topLeft) * sqX);
		return (bottom + ((top - bottom) * sqY)) * 128.0f;
	}

	public float getGroundHeight(final float x, final float y) {
		return getGroundHeight(this.groundCornerHeights, x, y);
	}

	private float getGroundHeight(final float[] cornerHeights, final float x, final float y) {
		final float userCellSpaceX = (x - this.centerOffset[0]) / 128.0f;
		final float userCellSpaceY = (y - this.centerOffset[1]) / 128.0f;
		final int cellX = (int) userCellSpaceX;
		final int cellY = (int) userCellSpaceY;

		if ((cellX >= 0) && (cellX < (this.mapSize[0] - 1)) && (cellY >= 0) && (cellY < (this.mapSize[1] - 1))) {
			final float bottomLeft = cornerHeights[(cellY * this.columns) + cellX];
			final float bottomRight = cornerHeights[(cellY * this.columns) + cellX + 1];
			final float topLeft = cornerHeights[((cellY + 1) * this.columns) + cellX];
			final float topRight = cornerHeights[((cellY + 1) * this.columns) + cellX + 1];
			final float sqX = userCellSpaceX - cellX;
			final float sqY = userCellSpaceY - cellY;
			return meshHeight(bottomLeft, bottomRight, topLeft, topRight, sqX, sqY);
		}

		return 0;
	}

	private static float meshHeight(final float bottomLeft, final float bottomRight, final float topLeft,
			final float topRight, final float sqX, final float sqY) {
		final float height;
		if ((sqX + sqY) < 1) {
			height = bottomLeft + ((bottomRight - bottomLeft) * sqX) + ((topLeft - bottomLeft) * sqY);
		}
		else {
			height = topRight + ((bottomRight - topRight) * (1 - sqY)) + ((topLeft - topRight) * (1 - sqX));
		}
		return height * 128.0f;
	}

	/** The height of the water at a place, or negative infinity where no corner of the tile has any. */
	public float getWaterSurface(final float x, final float y) {
		final int cellX = (int) ((x - this.centerOffset[0]) / 128.0f);
		final int cellY = (int) ((y - this.centerOffset[1]) / 128.0f);
		if ((cellX < 0) || (cellX >= (this.columns - 1)) || (cellY < 0) || (cellY >= (this.rows - 1))) {
			return Float.NEGATIVE_INFINITY;
		}
		final int corner = (cellY * this.columns) + cellX;
		return (this.waterExistsData[corner] | this.waterExistsData[corner + 1] | this.waterExistsData[corner + this.columns]
				| this.waterExistsData[corner + this.columns + 1]) != 0 ? getWaterHeight(x, y) : Float.NEGATIVE_INFINITY;
	}

	/**
	 * Builds the surface fliers keep their height above from the terrain and water as the map starts. Each area is
	 * minX, minY, maxX, maxY and a fly-over height above the ground there (a destructable's path texture and flyH).
	 */
	public void buildFlyerHeights(final int maximizeRadius, final int smoothLevels, final List<float[]> flyOverAreas) {
		if ((this.columns <= 1) || (this.rows <= 1)) {
			this.flyerHeights = null;
			this.flyerGround = null;
			return;
		}
		final FlyerGround ground = new FlyerGround();
		this.flyerGround = ground;
		this.flyerHeights = new FutureTask<>(() -> {
			ground.setAreas(flyOverAreas);
			return FlyerHeightMap.build(ground, (this.columns - 1) * 4, (this.rows - 1) * 4, FlyerGround.CELL_SIZE,
					this.centerOffset[0], this.centerOffset[1], maximizeRadius, smoothLevels);
		});
		final Thread thread = new Thread(this.flyerHeights, "flyer-heights");
		thread.setDaemon(true);
		thread.setPriority(Thread.NORM_PRIORITY - 1);
		thread.start();
	}

	/** The surface, waited for when the helper thread is still at it; nothing the helper reads may change before. */
	private FlyerHeightMap flyerHeights() {
		if (this.flyerHeights == null) {
			return null;
		}
		boolean interrupted = false;
		try {
			while (true) {
				try {
					return this.flyerHeights.get();
				}
				catch (final InterruptedException e) {
					interrupted = true;
				}
				catch (final ExecutionException e) {
					throw new IllegalStateException("The flyer heights were not made", e.getCause());
				}
			}
		}
		finally {
			if (interrupted) {
				Thread.currentThread().interrupt();
			}
		}
	}

	/** The surface under fliers before it is smoothed, of the map as it started. */
	private final class FlyerGround implements FlyerHeightMap.Cells {
		private static final float CELL_SIZE = 32f;

		private float[] cornerHeights = Terrain.this.groundCornerHeights;
		/** The minX, minY, maxX, maxY and fly-over height of each area, one after the other. */
		private float[] areas;

		private void setAreas(final List<float[]> flyOverAreas) {
			this.areas = new float[flyOverAreas.size() * 5];
			int at = 0;
			for (final float[] area : flyOverAreas) {
				System.arraycopy(area, 0, this.areas, at, 5);
				at += 5;
			}
		}

		/** The ground is about to change. */
		private void keepCorners() {
			if (this.cornerHeights == Terrain.this.groundCornerHeights) {
				this.cornerHeights = this.cornerHeights.clone();
			}
		}

		@Override
		public void read(final int column, final int row, final int width, final int height, final float[] cells) {
			final int columns = Terrain.this.columns;
			final int rows = Terrain.this.rows;
			final byte[] waterExists = Terrain.this.waterExistsData;
			final float originX = Terrain.this.centerOffset[0];
			final float originY = Terrain.this.centerOffset[1];
			// the steps of getGroundHeight, those along a row made once
			final int[] cellXs = new int[width];
			final float[] sqXs = new float[width];
			for (int i = 0; i < width; i++) {
				final float userCellSpaceX = ((originX + ((column + i + 0.5f) * CELL_SIZE)) - originX) / 128.0f;
				cellXs[i] = (int) userCellSpaceX;
				sqXs[i] = userCellSpaceX - cellXs[i];
			}
			for (int j = 0; j < height; j++) {
				final float y = originY + ((row + j + 0.5f) * CELL_SIZE);
				final int tileY = (row + j) / 4;
				final float userCellSpaceY = (y - originY) / 128.0f;
				final int cellY = (int) userCellSpaceY;
				final float sqY = userCellSpaceY - cellY;
				for (int i = 0; i < width; i++) {
					final int tileX = (column + i) / 4;
					final int corner = (tileY * columns) + tileX;
					final int cellX = cellXs[i];
					float surface = 0;
					if ((cellX < (columns - 1)) && (cellY < (rows - 1))) {
						final int bottom = (cellY * columns) + cellX;
						surface = meshHeight(this.cornerHeights[bottom], this.cornerHeights[bottom + 1],
								this.cornerHeights[bottom + columns], this.cornerHeights[bottom + columns + 1], sqXs[i],
								sqY);
					}
					if ((waterExists[corner] != 0) || (waterExists[corner + 1] != 0)
							|| (waterExists[corner + columns] != 0) || (waterExists[corner + columns + 1] != 0)) {
						surface = Math.max(surface,
								getWaterHeight(originX + ((column + i + 0.5f) * CELL_SIZE), y));
					}
					cells[(j * width) + i] = surface;
				}
			}
			for (int area = 0; area < this.areas.length; area += 5) {
				final int fromI = Math.max(column, firstCell(this.areas[area], originX));
				final int toI = Math.min((column + width) - 1, lastCell(this.areas[area + 2], originX));
				final int fromJ = Math.max(row, firstCell(this.areas[area + 1], originY));
				final int toJ = Math.min((row + height) - 1, lastCell(this.areas[area + 3], originY));
				for (int j = fromJ; j <= toJ; j++) {
					final float y = originY + ((j + 0.5f) * CELL_SIZE);
					for (int i = fromI; i <= toI; i++) {
						final float top = getGroundHeight(this.cornerHeights, originX + ((i + 0.5f) * CELL_SIZE), y)
								+ this.areas[area + 4];
						final int cell = ((j - row) * width) + (i - column);
						if (top > cells[cell]) {
							cells[cell] = top;
						}
					}
				}
			}
		}

		private int firstCell(final float from, final float origin) {
			return (int) Math.ceil(((from - origin) / CELL_SIZE) - 0.5f);
		}

		private int lastCell(final float to, final float origin) {
			return (int) Math.floor(((to - origin) / CELL_SIZE) - 0.5f);
		}
	}

	/** The height a flying unit's flying height is measured from. */
	public float getFlyerHeight(final float x, final float y) {
		final FlyerHeightMap surface = flyerHeights();
		if (surface == null) {
			return Math.max(getGroundHeight(x, y), getWaterHeight(x, y));
		}
		return surface.getHeight(x, y);
	}

	/** As {@link #getFlyerHeight(float, float)} on the map smoothed that many times, at most as often as it is. */
	public float getFlyerHeight(final float x, final float y, final int smoothings) {
		final FlyerHeightMap surface = flyerHeights();
		if (surface == null) {
			return getFlyerHeight(x, y);
		}
		return surface.getHeight(x, y, smoothings);
	}

	public float getTerrainSpaceX(float x) {
		return (x - this.centerOffset[0]) / 128.0f;
	}

	public int get128CellX(final float x) {
		final float userCellSpaceX = (x - this.centerOffset[0]) / 128.0f;
		final int cellX = (int) userCellSpaceX;
		return cellX;
	}

	public float get128WorldCoordinateFromCellX(final int cellX) {
		return (cellX * 128.0f) + this.centerOffset[0];
	}

	public float getTerrainSpaceY(float y) {
		return (y - this.centerOffset[1]) / 128.0f;
	}

	public int get128CellY(final float y) {
		final float userCellSpaceY = (y - this.centerOffset[1]) / 128.0f;
		final int cellY = (int) userCellSpaceY;
		return cellY;
	}

	public float get128WorldCoordinateFromCellY(final int cellY) {
		return (cellY * 128.0f) + this.centerOffset[1];
	}

	/** Sets the blight of the corner at the lower left of a point; false when the point is not on the map. */
	public boolean setBlight(final float x, final float y, final boolean blighted) {
		final int cellX = (int) ((x - this.centerOffset[0]) / 128.0f);
		final int cellY = (int) ((y - this.centerOffset[1]) / 128.0f);
		if ((cellX >= 0) && (cellX < (this.mapSize[0] - 1)) && (cellY >= 0) && (cellY < (this.mapSize[1] - 1))) {
			this.corners.setBlighted(cellX, cellY, blighted);
			return true;
		}
		return false;
	}

	public float getWaterHeight(final float x, final float y) {
		final float userCellSpaceX = (x - this.centerOffset[0]) / 128.0f;
		final float userCellSpaceY = (y - this.centerOffset[1]) / 128.0f;
		final int cellX = (int) userCellSpaceX;
		final int cellY = (int) userCellSpaceY;

		if ((cellX >= 0) && (cellX < (this.mapSize[0] - 1)) && (cellY >= 0) && (cellY < (this.mapSize[1] - 1))) {
			final float bottomLeft = this.waterHeights[(cellY * this.columns) + cellX];
			final float bottomRight = this.waterHeights[(cellY * this.columns) + cellX + 1];
			final float topLeft = this.waterHeights[((cellY + 1) * this.columns) + cellX];
			final float topRight = this.waterHeights[((cellY + 1) * this.columns) + cellX + 1];
			final float sqX = userCellSpaceX - cellX;
			final float sqY = userCellSpaceY - cellY;
			float height;

			if ((sqX + sqY) < 1) {
				height = bottomLeft + ((bottomRight - bottomLeft) * sqX) + ((topLeft - bottomLeft) * sqY);
			} else {
				height = topRight + ((bottomRight - topRight) * (1 - sqY)) + ((topLeft - topRight) * (1 - sqX));
			}

			return (height + this.waterHeightOffset) * 128.0f;
		}

		return this.waterHeightOffset * 128.0f;
	}

	public static final class Splat {
		public List<float[]> locations = new ArrayList<>();
		public List<Consumer<SplatMover>> unitMapping = new ArrayList<>();
		public float opacity = 1;
		public boolean aboveWater = false;
	}

	public void loadSplats() throws IOException {
		for (final Map.Entry<String, Splat> entry : this.splats.entrySet()) {
			final String path = entry.getKey();
			final Splat splat = entry.getValue();

			final SplatModel splatModel = new SplatModel(Gdx.gl30,
					(Texture) this.viewer.load(path, PathSolver.DEFAULT, null), splat.locations, this.centerOffset,
					splat.unitMapping.isEmpty() ? null : splat.unitMapping, false, false, false, false);
			splatModel.color[3] = splat.opacity;
			addSplatBatchModel(path, splatModel);
		}
	}

	public void removeSplatBatchModel(final String path) {
		this.uberSplatModelsList.remove(this.uberSplatModels.remove(path));
	}

	/** Takes a batch off the ground for good and frees its buffers. */
	public void releaseSplatBatchModel(final String path) {
		final SplatModel model = this.uberSplatModels.remove(path);
		if (model != null) {
			this.uberSplatModelsList.remove(model);
			model.release(this.gl);
		}
	}

	public void addSplatBatchModel(final String path, final SplatModel model) {
		this.uberSplatModels.put(path, model);
		this.uberSplatModelsList.add(model);
		Collections.sort(this.uberSplatModelsList);
	}

	public SplatModel getSplatModel(final String pathKey) {
		return this.uberSplatModels.get(pathKey);
	}

	public SplatMover addUberSplat(final String path, final float x, final float y, final float z, final float scale,
			final boolean unshaded, final boolean noDepthTest, final boolean highPriority, final boolean aboveWater) {
		SplatModel splatModel = this.uberSplatModels.get(path);
		if (splatModel == null) {
			splatModel = new SplatModel(Gdx.gl30,
					(Texture) this.viewer.loadInstanceTexture(path, PathSolver.DEFAULT, null),
					new ArrayList<>(), this.centerOffset, new ArrayList<>(), unshaded, noDepthTest, highPriority,
					aboveWater);
			final SplatMover first = splatModel.add(x - scale, y - scale, x + scale, y + scale, z, this.centerOffset);
			// its place among the others is that of its mark
			addSplatBatchModel(path, splatModel);
			return first;
		}
		return splatModel.add(x - scale, y - scale, x + scale, y + scale, z, this.centerOffset);
	}

	/** A splat with a batch of its own, so that its colour can change alone (script ubersplats). */
	public SplatModel addSingleUberSplat(final String key, final String texturePath, final float x, final float y,
			final float scale) {
		final SplatModel splatModel = new SplatModel(Gdx.gl30,
				(Texture) this.viewer.loadInstanceTexture(texturePath, PathSolver.DEFAULT, null), new ArrayList<>(),
				this.centerOffset, null, false, false, false, false);
		splatModel.add(x - scale, y - scale, x + scale, y + scale, 1, this.centerOffset);
		addSplatBatchModel(key, splatModel);
		return splatModel;
	}

	/**
	 * A script image: a texture over a rectangle of the ground, in a batch of its own (see {@link #getSplatModel}).
	 * Batches are drawn from the lowest zDepthUpward up, so it sets where the image is drawn among the others.
	 *
	 * One laid again under the same key keeps its place among the others.
	 *
	 * @return what moves it
	 */
	public SplatMover addImageSplat(final String key, final String texturePath, final float x, final float y,
			final float x2, final float y2, final boolean aboveWater, final float zDepthUpward) {
		final SplatModel splatModel = new SplatModel(Gdx.gl30,
				(Texture) this.viewer.loadInstanceTexture(texturePath, PathSolver.DEFAULT, null), new ArrayList<>(),
				this.centerOffset, new ArrayList<>(), false, false, false, aboveWater);
		final SplatMover mover = splatModel.add(x, y, x2, y2, zDepthUpward, this.centerOffset);
		final SplatModel before = this.uberSplatModels.get(key);
		if (before == null) {
			addSplatBatchModel(key, splatModel);
		}
		else {
			this.uberSplatModels.put(key, splatModel);
			this.uberSplatModelsList.set(this.uberSplatModelsList.indexOf(before), splatModel);
			before.dispose(this.gl);
		}
		return mover;
	}

	public void removeSingleUberSplat(final String key, final SplatModel model) {
		removeSplatBatchModel(key);
		model.dispose(this.gl);
	}

	public SplatMover addUnitShadowSplat(final String texture, final float x, final float y, final float x2,
			final float y2, final float zDepthUpward, final float[] color, final boolean aboveWater) {
		final String key = aboveWater ? texture + ":water" : texture;
		SplatModel splatModel = this.uberSplatModels.get(key);
		if (splatModel == null) {
			splatModel = new SplatModel(Gdx.gl30,
					(Texture) this.viewer.loadInstanceTexture(texture, PathSolver.DEFAULT, null),
					new ArrayList<>(), this.centerOffset, new ArrayList<>(), false, false, false, aboveWater);
			System.arraycopy(color, 0, splatModel.color, 0, color.length);
			final SplatMover first = splatModel.add(x, y, x2, y2, zDepthUpward, this.centerOffset);
			addSplatBatchModel(key, splatModel);
			this.unitShadowSplatModels.add(splatModel);
			if (aboveWater) {
				this.waterShadowSplatModels.add(splatModel);
			}
			return first;
		}
		return splatModel.add(x, y, x2, y2, zDepthUpward, this.centerOffset);
	}

	/**
	 * The ground's tiles as the triangles clicks are picked on: two to a tile, over the four corners of the tile in the
	 * order of {@link Shapes#quadVertices}. Only the heights are kept, the other coordinates follow from the tile.
	 */
	public static class SoftwareGroundMesh {
		// The height of each corner of each tile, four to a tile, outside the Java heap: a big map has some MB of
		// them, only read when a click is picked. Read a row of tiles at a time, one value at a time through a direct
		// buffer being a native call each on Android.
		private final OffHeapBlock block;
		private final ByteBuffer heights;
		private final FloatBuffer heightFloats;
		private final int heightCount;
		private float[] rowHeights;
		/** The lowest and the highest corner height ever written, which bound where a ray can meet the ground. */
		private float lowest = Float.MAX_VALUE;
		private float highest = -Float.MAX_VALUE;
		private float pickDistance;
		private boolean pickHit;
		private final int tileColumns;
		private final float offsetX;
		private final float offsetY;

		private SoftwareGroundMesh(final float[] groundCornerHeights, final float[] centerOffset, final int columns,
				final int rows) {
			this((columns - 1) * (rows - 1) * Shapes.INSTANCE.quadVertices.length, centerOffset[0], centerOffset[1],
					columns);
			final float[] row = this.rowHeights;
			for (int y = 0; y < (rows - 1); y++) {
				for (int x = 0; x < (columns - 1); x++) {
					for (int vertexId = 0; vertexId < Shapes.INSTANCE.quadVertices.length; vertexId++) {
						final float vPositionX = Shapes.INSTANCE.quadVertices[vertexId][0];
						final float vPositionY = Shapes.INSTANCE.quadVertices[vertexId][1];
						final int groundCornerHeightIndex = (int) (((vPositionY + y) * columns) + (vPositionX + x));
						row[(x * 4) + vertexId] = groundCornerHeights[groundCornerHeightIndex] * 128f;
					}
				}
				writeRow(y, row);
			}
		}

		private SoftwareGroundMesh(final int heightCount, final float offsetX, final float offsetY, final int columns) {
			this.heightCount = heightCount;
			this.block = OffHeapBlock.allocate(Math.max(4, heightCount * 4));
			this.heights = this.block.buffer();
			this.heightFloats = this.heights.asFloatBuffer();
			this.rowHeights = new float[(columns - 1) * 4];
			this.tileColumns = columns - 1;
			this.offsetX = offsetX;
			this.offsetY = offsetY;
		}

		/**
		 * The nearest point where the ray meets the triangles, taken in the order of the tiles and of
		 * {@link Shapes#quadIndices} within a tile.
		 */
		public boolean intersect(final Ray ray, final Vector3 intersection) {
			final int tileRows = (this.heightCount / 4) / this.tileColumns;
			this.pickDistance = Float.MAX_VALUE;
			this.pickHit = false;
			// Only the tiles under the ray's way between the lowest and the highest ground can be met: a map has tens of
			// thousands of tiles, and every click and every pointer move asks for a point on the ground.
			final float dz = ray.direction.z;
			boolean narrowed = false;
			if (Math.abs(dz) > 1e-6f) {
				final float t0 = ((this.lowest - PICK_HEIGHT_MARGIN) - ray.origin.z) / dz;
				final float t1 = ((this.highest + PICK_HEIGHT_MARGIN) - ray.origin.z) / dz;
				final float tIn = Math.max(0, Math.min(t0, t1));
				final float tOut = Math.max(t0, t1);
				if (tOut < tIn) {
					return false;
				}
				narrowed = true;
				final double ua = (ray.origin.x + (ray.direction.x * tIn) - this.offsetX) / 128.0;
				final double va = (ray.origin.y + (ray.direction.y * tIn) - this.offsetY) / 128.0;
				final double ub = (ray.origin.x + (ray.direction.x * tOut) - this.offsetX) / 128.0;
				final double vb = (ray.origin.y + (ray.direction.y * tOut) - this.offsetY) / 128.0;
				final int firstRow = (int) Math.max(0, Math.min(tileRows, Math.floor(Math.min(va, vb)) - 1));
				final int lastRow = (int) Math.min(tileRows - 1, Math.max(-1, Math.floor(Math.max(va, vb)) + 1));
				for (int y = firstRow; y <= lastRow; y++) {
					// the part of the way inside the band of this row and its neighbours
					double from = Math.min(ua, ub);
					double to = Math.max(ua, ub);
					if (Math.abs(vb - va) > 1e-9) {
						final double s1 = ((y - 1) - va) / (vb - va);
						final double s2 = ((y + 2) - va) / (vb - va);
						final double sIn = Math.max(0, Math.min(s1, s2));
						final double sOut = Math.min(1, Math.max(s1, s2));
						if (sIn > sOut) {
							continue;
						}
						final double uIn = ua + ((ub - ua) * sIn);
						final double uOut = ua + ((ub - ua) * sOut);
						from = Math.min(uIn, uOut);
						to = Math.max(uIn, uOut);
					}
					else if ((va < (y - 1)) || (va > (y + 2))) {
						continue;
					}
					final int firstColumn = (int) Math.max(0, Math.min(this.tileColumns, Math.floor(from) - 1));
					final int lastColumn = (int) Math.min(this.tileColumns - 1, Math.max(-1, Math.floor(to) + 1));
					if (firstColumn <= lastColumn) {
						pickTiles(ray, y, firstColumn, lastColumn);
					}
				}
			}
			if (!narrowed) {
				for (int y = 0; y < tileRows; y++) {
					pickTiles(ray, y, 0, this.tileColumns - 1);
				}
			}
			if (this.pickHit && (intersection != null)) {
				intersection.set(PICK_BEST);
			}
			return this.pickHit;
		}

		/** Tries the triangles of the tiles from to last of a row; the tiles come in the order of the whole mesh. */
		private void pickTiles(final Ray ray, final int y, final int from, final int last) {
			final float[][] quadVertices = Shapes.INSTANCE.quadVertices;
			final int[][] quadIndices = Shapes.INSTANCE.quadIndices;
			final float[] row = this.rowHeights;
			readRow(y, row);
			for (int x = from; x <= last; x++) {
				final int first = x * 4;
				for (final int[] triangle : quadIndices) {
					vertex(PICK_A, quadVertices[triangle[0]], x, y, row[first + triangle[0]]);
					vertex(PICK_B, quadVertices[triangle[1]], x, y, row[first + triangle[1]]);
					vertex(PICK_C, quadVertices[triangle[2]], x, y, row[first + triangle[2]]);
					if (FixedIntersector.intersectRayTriangle(ray, PICK_A, PICK_B, PICK_C, PICK_HIT)) {
						final float distance = ray.origin.dst2(PICK_HIT);
						if (distance < this.pickDistance) {
							this.pickDistance = distance;
							PICK_BEST.set(PICK_HIT);
							this.pickHit = true;
						}
					}
				}
			}
		}

		/** The height at an index of {@link #heights}: corner vertexId of tile instanceId at instanceId * 4 + vertexId. */
		public float height(final int index) {
			return this.heights.getFloat(index << 2);
		}

		public void setHeight(final int index, final float height) {
			this.lowest = Math.min(this.lowest, height);
			this.highest = Math.max(this.highest, height);
			this.heights.putFloat(index << 2, height);
		}

		final void readRow(final int y, final float[] row) {
			synchronized (this.heightFloats) {
				this.heightFloats.position(y * row.length);
				this.heightFloats.get(row, 0, row.length);
			}
		}

		final void writeRow(final int y, final float[] row) {
			for (final float height : row) {
				this.lowest = Math.min(this.lowest, height);
				this.highest = Math.max(this.highest, height);
			}
			synchronized (this.heightFloats) {
				this.heightFloats.position(y * row.length);
				this.heightFloats.put(row, 0, row.length);
			}
		}

		private void vertex(final Vector3 out, final float[] quadVertex, final int x, final int y, final float height) {
			out.set(((quadVertex[0] + x) * 128f) + this.offsetX, ((quadVertex[1] + y) * 128f) + this.offsetY, height);
		}
	}

	/** The slack, in map units, round the heights a ray is clipped to. */
	private static final float PICK_HEIGHT_MARGIN = 1f;
	private static final Vector3 PICK_A = new Vector3();
	private static final Vector3 PICK_B = new Vector3();
	private static final Vector3 PICK_C = new Vector3();
	private static final Vector3 PICK_HIT = new Vector3();
	private static final Vector3 PICK_BEST = new Vector3();

	/** The ground mesh with the water level where there is water: the same triangles, only heights apart. */
	public static final class SoftwareWaterAndGroundMesh extends SoftwareGroundMesh {
		private SoftwareWaterAndGroundMesh(final float waterHeightOffset, final float[] groundCornerHeights,
				final float[] waterHeights, final byte[] waterExistsData, final int columns, final int rows,
				final SoftwareGroundMesh groundMesh) {
			super(groundMesh.heightCount, groundMesh.offsetX, groundMesh.offsetY, columns);
			final float[] row = new float[(columns - 1) * 4];
			for (int y = 0; y < (rows - 1); y++) {
				for (int x = 0; x < (columns - 1); x++) {
					for (int vertexId = 0; vertexId < Shapes.INSTANCE.quadVertices.length; vertexId++) {
						final float vPositionX = Shapes.INSTANCE.quadVertices[vertexId][0];
						final float vPositionY = Shapes.INSTANCE.quadVertices[vertexId][1];
						final int groundCornerHeightIndex = (int) (((vPositionY + y) * columns) + (vPositionX + x));
						final float height;
						if (waterExistsData[groundCornerHeightIndex] != 0) {
							height = Math.max(groundCornerHeights[groundCornerHeightIndex],
									waterHeights[groundCornerHeightIndex] + waterHeightOffset);
						} else {
							height = groundCornerHeights[groundCornerHeightIndex];
						}
						row[(x * 4) + vertexId] = height * 128f;
					}
				}
				writeRow(y, row);
			}
		}
	}

	public boolean inPlayableArea(float x, float y) {
		x = (x - this.centerOffset[0]) / 128.0f;
		y = (y - this.centerOffset[1]) / 128.0f;
		if (x < this.mapBounds[0]) {
			return false;
		}
		if (x >= (this.mapSize[0] - this.mapBounds[1] - 1)) {
			return false;
		}
		if (y < this.mapBounds[2]) {
			return false;
		}
		if (y >= (this.mapSize[1] - this.mapBounds[3] - 1)) {
			return false;
		} // TODO why do we use floor if we can use int cast?
		return !this.corners.isBoundary((int) Math.floor(x), (int) Math.floor(y));
	}

	public Rectangle getPlayableMapArea() {
		return this.shaderMapBoundsRectangle;
	}

	public Rectangle getEntireMap() {
		return this.entireMapRectangle;
	}

	// Building shadows change whenever a building appears, moves or goes away; the map stays allocated and is
	// refilled through one small buffer, a band of rows at a time: a buffer of the whole map is several megabytes of
	// the Java heap on Android, where direct buffers live in it.
	private void uploadShadowData(final int columns, final int fromRow, final int toRow) {
		final int bandRows = Math.max(1, UPLOAD_BYTES / (columns * 2));
		final int bandBytes = bandRows * columns * 2;
		if ((this.shadowDataBuffer == null) || (this.shadowDataBuffer.capacity() < bandBytes)) {
			this.shadowDataBuffer = ByteBuffer.allocateDirect(bandBytes).order(ByteOrder.nativeOrder());
			this.shadowUploadRows = new byte[bandBytes];
		}
		final byte[] band = this.shadowUploadRows;
		final GL30 gl = Gdx.gl30;
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.shadowMap);
		for (int row = fromRow; row < toRow; row += bandRows) {
			final int count = Math.min(bandRows, toRow - row);
			drawShadows(columns, row, count, band);
			if (this.worldFogBoundary) {
				markBoundaryTiles(this.corners, columns, (this.rows - 1) * 4, row, count, band);
			}
			this.shadowDataBuffer.clear();
			this.shadowDataBuffer.put(band, 0, count * columns * 2);
			this.shadowDataBuffer.flip();
			gl.glTexSubImage2D(GL30.GL_TEXTURE_2D, 0, 0, row, columns, count, GL30.GL_RG, GL30.GL_UNSIGNED_BYTE,
					this.shadowDataBuffer);
		}
	}

	private static final int UPLOAD_BYTES = 1 << 16;

	public float[] getDefaultCameraBounds() {
		return this.defaultCameraBounds;
	}

	public void setFogOfWarData(CFogMaskSettings fogMaskSettings, final CPlayerFogOfWar fogOfWarData) {
		this.fogOfWarData = fogOfWarData;
		this.groundFogPlacement = null;
		this.visualFogBlock = OffHeapBlock.allocate(fogOfWarData.getFogOfWarBuffer().capacity());
		this.visualFogData = this.visualFogBlock.buffer();
		this.visualFogArray = new byte[this.visualFogData.capacity()];
		this.fogStateArray = new byte[this.visualFogData.capacity()];
		this.fogOfWarMapAllocated = false;
		this.fogSettled = false;
		reloadFogOfWarDataToGPU(fogMaskSettings);
		// The fog may still change before the first frame is drawn with it, so the next upload starts over.
		this.fogSettled = false;
		this.fogUnshown = true;
	}

	/**
	 * Moves the drawn fog one fade step toward the fog of war and sends it to the GPU.
	 *
	 * @return false when the drawn fog already matched, so nothing was sent
	 */
	public boolean reloadFogOfWarDataToGPU(CFogMaskSettings fogMaskSettings) {
		final byte[] mapping = this.fogStateMapping;
		for (int i = 0; i < 256; i++) {
			mapping[i] = this.viewer.getFogShade(fogMaskSettings.getFogStateFromSettings((byte) i));
		}
		final byte[] states = this.fogStateArray;
		final ByteBuffer source = this.fogOfWarData.getFogOfWarBuffer().duplicate();
		source.clear();
		source.get(states, 0, Math.min(states.length, source.remaining()));
		drawOverMapEdge(states, this.fogOfWarData.getWidth());
		if ((this.lastReloadStates == null) || (this.lastReloadStates.length != states.length)
				|| !Arrays.equals(states, this.lastReloadStates) || !Arrays.equals(mapping, this.lastReloadMapping)) {
			this.lastReloadStates = states.clone();
			this.lastReloadMapping = mapping.clone();
			this.legacyFogVersion++;
		}
		return uploadFogOfWar(states, mapping, this.legacyFogVersion, 255, 255);
	}

	/**
	 * The fog of war has a column and a row past the east and north edge of the map, which no unit sees. The ground is
	 * shaded at its corners by the cells around them, so there those two repeat the last ones of the map.
	 */
	public static void drawOverMapEdge(final byte[] states, final int width) {
		if (width < 2) {
			return;
		}
		for (int end = width - 1; end < states.length; end += width) {
			states[end] = states[end - 1];
		}
		if (states.length >= (2 * width)) {
			System.arraycopy(states, states.length - (2 * width), states, states.length - width, width);
		}
	}

	/**
	 * Moves the drawn fog by so many shades toward the given fog of war cells and sends it to the GPU when it changed.
	 *
	 * @param states the cells of the fog of war as the game keeps them
	 * @param shadeByState the shade each cell value is drawn with
	 * @param version changes whenever states or shadeByState do, so that an unchanged fog costs nothing
	 * @param seenStep the shades a cell may move by now between seen and grey, 0 when none is due yet
	 * @param blackStep the same between grey and black
	 * @return false when the drawn fog already matched
	 */
	public boolean uploadFogOfWar(final byte[] states, final byte[] shadeByState, final int version,
			final int seenStep, final int blackStep) {
		final GL30 gl = Gdx.gl30;
		boolean changed = !this.fogOfWarMapAllocated;
		// The fade only depends on the drawn fog, the fog states and their shades: when a pass found nothing to fade
		// and neither input has moved since, the next one cannot either.
		if (this.fogSettled && !changed && (version == this.settledFogVersion)) {
			return false;
		}
		if ((seenStep == 0) && (blackStep == 0) && !changed && !this.fogUnshown) {
			return !this.fogSettled;
		}
		final byte[] visual = this.visualFogArray;
		boolean faded = false;
		boolean waiting = false;
		int firstChanged = Integer.MAX_VALUE;
		int lastChanged = -1;
		for (int i = 0, n = Math.min(visual.length, states.length); i < n; i++) {
			final byte previous = visual[i];
			final byte shade = shadeByState[states[i] & 0xFF];
			final byte next = this.fogUnshown ? shade
					: War3MapViewer.fadeLineOfSightColor(previous, shade, seenStep, blackStep);
			waiting |= next != shade;
			if (next != previous) {
				visual[i] = next;
				faded = true;
				if (firstChanged == Integer.MAX_VALUE) {
					firstChanged = i;
				}
				lastChanged = i;
			}
		}
		changed |= faded;
		this.fogUnshown = false;
		this.fogSettled = !faded && !waiting;
		this.settledFogVersion = version;
		// The fog fades for a moment after each fog of war update and then stays; sending the whole texture every
		// tick anyway cost phones several milliseconds a frame.
		if (!changed) {
			return waiting;
		}
		final int fogWidth = this.fogOfWarData.getWidth();
		this.visualFogData.clear();
		gl.glBindTexture(GL30.GL_TEXTURE_2D, Terrain.this.fogOfWarMap);
		if (this.fogOfWarMapAllocated && faded) {
			// Only the rows the fade touched go to the GPU; a fog update moves the vision of a few units.
			final int firstRow = firstChanged / fogWidth;
			final int rowCount = (lastChanged / fogWidth) - firstRow + 1;
			this.visualFogData.position(firstRow * fogWidth);
			this.visualFogData.put(visual, firstRow * fogWidth, rowCount * fogWidth);
			this.visualFogData.position(firstRow * fogWidth);
			this.visualFogData.limit((firstRow + rowCount) * fogWidth);
			gl.glTexSubImage2D(GL30.GL_TEXTURE_2D, 0, 0, firstRow, fogWidth, rowCount, GL30.GL_RED,
					GL30.GL_UNSIGNED_BYTE, this.visualFogData.slice());
			this.visualFogData.clear();
			return true;
		}
		this.visualFogData.put(visual);
		this.visualFogData.clear();
		if (!this.fogOfWarMapAllocated) {
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAG_FILTER, GL30.GL_LINEAR);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_LINEAR);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
			gl.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
			gl.glTexImage2D(GL30.GL_TEXTURE_2D, 0, GL30.GL_R8, this.fogOfWarData.getWidth(),
					this.fogOfWarData.getHeight(), 0, GL30.GL_RED, GL30.GL_UNSIGNED_BYTE, this.visualFogData);
			this.fogOfWarMapAllocated = true;
		}
		else {
			gl.glTexSubImage2D(GL30.GL_TEXTURE_2D, 0, 0, 0, this.fogOfWarData.getWidth(), this.fogOfWarData.getHeight(),
					GL30.GL_RED, GL30.GL_UNSIGNED_BYTE, this.visualFogData);
		}
		return true;
	}

	/** The [FogOfWar] colours of objects in fog and under the mask, each with its fog map value as the fourth number. */
	private float[] objectFogColors;
	private float[] boundaryObjectColors;

	/** What objects are multiplied with in fog (r, g, b, the ground's shade there) and under the mask (the same). */
	private float[] getObjectFogColors() {
		float[] colors = this.objectFogColors;
		if (colors == null) {
			final Element fog = this.viewer.miscData == null ? null : this.viewer.miscData.get("FogOfWar");
			final boolean dark = this.viewer.isMaskedAreasPartiallyVisible();
			colors = new float[8];
			readObjectFog(colors, 0, fog, "FoggedObject", 64, 64, 96, CFogState.FOGGED);
			readObjectFog(colors, 4, fog, dark ? "DarkMaskedObject" : "BlackMaskedObject", dark ? 32 : 0, dark ? 32 : 0,
					dark ? 48 : 0, CFogState.MASKED);
			this.objectFogColors = colors;
		}
		return colors;
	}

	/** What objects on a boundary tile are multiplied with in sight (r, g, b) and in fog (the same). */
	private float[] getBoundaryObjectColors() {
		float[] colors = this.boundaryObjectColors;
		if (colors == null) {
			final Element fog = this.viewer.miscData == null ? null : this.viewer.miscData.get("FogOfWar");
			colors = new float[6];
			readFogColor(colors, 0, fog, "BoundaryObject", 0, 0, 0);
			readFogColor(colors, 3, fog, "FoggedBoundaryObject", 64, 64, 96);
			this.boundaryObjectColors = colors;
		}
		return colors;
	}

	private void uploadObjectFog(final ShaderProgram shader) {
		final float[] colors = getObjectFogColors();
		shader.setUniform4fv("u_foggedObject", colors, 0, 4);
		shader.setUniform4fv("u_maskedObject", colors, 4, 4);
	}

	@Override
	public int groundFogMode(final float x, final float y) {
		if (this.worldFogBoundary && isOnBoundaryTile(x, y)) {
			return COLOURED_ON_BOUNDARY;
		}
		return COLOURED;
	}

	/** Past the end of the ground it is the last tile that counts, as its cell of the fog map does. */
	private boolean isOnBoundaryTile(final float x, final float y) {
		final int tileX = (int) Math.floor((x - this.centerOffset[0]) / 128f);
		final int tileY = (int) Math.floor((y - this.centerOffset[1]) / 128f);
		return this.corners.isBoundaryOrEdge(Math.max(0, Math.min(tileX, this.columns - 2)),
				Math.max(0, Math.min(tileY, this.rows - 2)));
	}

	/** The {@link #groundFogMode} at a world position, for what takes its colour itself instead of in the shaders. */
	public int objectFogMode(final float x, final float y) {
		return groundFogMode(x, y);
	}

	/** What a model at a world position is multiplied with (r, g, b) under a shade of the fog map, as in the shaders. */
	public void readObjectFogColor(final int fogShade, final float x, final float y, final float[] out) {
		final int mode = objectFogMode(x, y);
		final float[] colors = getObjectFogColors();
		final float[] boundary = mode == COLOURED_ON_BOUNDARY ? getBoundaryObjectColors() : null;
		final float shade = fogShade / 255f;
		for (int i = 0; i < 3; i++) {
			final float seen = boundary != null ? boundary[i] : 1;
			final float fogged = boundary != null ? boundary[3 + i] : colors[i];
			out[i] = shade <= colors[3] ? seen + ((fogged - seen) * (shade / colors[3]))
					: fogged + ((colors[4 + i] - fogged) * ((shade - colors[3]) / (colors[7] - colors[3])));
		}
	}

	private static void readFogColor(final float[] out, final int offset, final Element fog, final String field,
			final int red, final int green, final int blue) {
		final boolean given = (fog != null) && fog.hasField(field);
		out[offset] = (given ? fog.getFieldValue(field, 1) : red) / 255f;
		out[offset + 1] = (given ? fog.getFieldValue(field, 2) : green) / 255f;
		out[offset + 2] = (given ? fog.getFieldValue(field, 3) : blue) / 255f;
	}

	private void readObjectFog(final float[] out, final int offset, final Element fog, final String field,
			final int red, final int green, final int blue, final CFogState state) {
		readFogColor(out, offset, fog, field, red, green, blue);
		out[offset + 3] = (this.viewer.getFogShade(state.getMask()) & 0xFF) / 255f;
	}

	private void uploadFogTexel(final com.badlogic.gdx.graphics.glutils.ShaderProgram shader) {
		final CPlayerFogOfWar data = this.fogOfWarData;
		final float soft = Shaders.FOG_EDGE_SOFTNESS;
		if (data != null) {
			shader.setUniformf("u_fogTexel", soft / data.getWidth(), soft / data.getHeight());
		}
		else {
			shader.setUniformf("u_fogTexel", 0f, 0f);
		}
		shader.setUniformf("u_maskShade", (this.viewer.getFogShade(CFogState.MASKED.getMask()) & 0xFF) / 255f);
		shader.setUniformf("u_fogOverlay", this.viewer.isHdGraphics() ? 1f : 0f);
		shader.setUniformf("u_noMaskTint",
				this.viewer.isPackageInterface() && !this.viewer.isHdGraphics() ? 1f : 0f);
	}

	public int getFogOfWarMap() {
		return this.fogOfWarMap;
	}

	/** The ground fog placement uniforms (see {@link GroundFog#bindGroundFog(int)}) of the fog of war data now. */
	private float[] groundFogPlacement;
	private int groundFogBoundFrame = -1;

	@Override
	public float[] bindGroundFog(final int fogOfWarMapUnit) {
		final CPlayerFogOfWar data = this.fogOfWarData;
		if (data == null) {
			return null;
		}
		float[] placement = this.groundFogPlacement;
		if (placement == null) {
			placement = new float[20];
			placement[0] = this.centerOffset[0];
			placement[1] = this.centerOffset[1];
			placement[2] = 1f / ((this.columns - 1) * 128f);
			placement[3] = 1f / ((this.rows - 1) * 128f);
			placement[4] = Shaders.FOG_EDGE_SOFTNESS / data.getWidth();
			placement[5] = Shaders.FOG_EDGE_SOFTNESS / data.getHeight();
			System.arraycopy(getObjectFogColors(), 0, placement, 6, 8);
			System.arraycopy(getBoundaryObjectColors(), 0, placement, 14, 6);
			this.groundFogPlacement = placement;
		}
		// Only this map is ever bound to the unit, so one binding a frame serves every model drawn in it.
		final int frame = this.viewer.frame;
		if (frame != this.groundFogBoundFrame) {
			final GL30 gl = this.gl;
			DrawState.forgetTextures();
			gl.glActiveTexture(GL30.GL_TEXTURE0 + fogOfWarMapUnit);
			gl.glBindTexture(GL30.GL_TEXTURE_2D, this.fogOfWarMap);
			gl.glActiveTexture(GL30.GL_TEXTURE0);
			this.groundFogBoundFrame = frame;
		}
		return placement;
	}

	@Override
	public void bindGroundShading(final ShaderProgram shader, final int shadowMapUnit, final int fogOfWarMapUnit) {
		final GL30 gl = this.gl;
		shader.setUniformi("u_groundShadowMap", shadowMapUnit);
		DrawState.forgetTextures();
		gl.glActiveTexture(GL30.GL_TEXTURE0 + shadowMapUnit);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.shadowMap);
		shader.setUniformi("u_groundFogOfWarMap", fogOfWarMapUnit);
		gl.glActiveTexture(GL30.GL_TEXTURE0 + fogOfWarMapUnit);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.fogOfWarMap);
		uploadFogTexel(shader);
		shader.setUniformf("u_groundMapping", this.centerOffset[0], this.centerOffset[1],
				1f / ((this.columns - 1) * 128f), 1f / ((this.rows - 1) * 128f));
	}

	/** The water settings of a Reforged map, which only the water of a graphics package follows. */
	public void setHdWater(final int[] water) {
		this.waterSettings = water.clone();
		this.hdWater = this.viewer.isPackageInterface() && HdWater.overrides(water) ? water.clone() : null;
		applyWaterColor();
	}

	public void setWaterBaseColor(float red, float green, float blue, float alpha) {
		this.waterBaseColor = new float[] { red, green, blue, alpha };
		applyWaterColor();
	}

	private void applyWaterColor() {
		if (this.hdWater != null) {
			HdWater.color(this.hdWater, false, this.minShallowColorApplied);
			HdWater.color(this.hdWater, true, this.maxShallowColorApplied);
			HdWater.color(this.hdWater, true, this.minDeepColorApplied);
			HdWater.color(this.hdWater, true, this.maxDeepColorApplied);
			return;
		}
		final float[] rgba = this.waterBaseColor;
		for (int i = 0; i < 4; i++) {
			this.maxDeepColorApplied[i] = this.maxDeepColor[i] * rgba[i];
			this.minDeepColorApplied[i] = this.minDeepColor[i] * rgba[i];
			this.maxShallowColorApplied[i] = this.maxShallowColor[i] * rgba[i];
			this.minShallowColorApplied[i] = this.minShallowColor[i] * rgba[i];
		}
	}

	private static final Rectangle tempRect = new Rectangle();

	public void updateGroundBuffer(float x, float y, float i) {
		int nodeX = get128CellX(x);
		int nodeY = get128CellY(y);
		this.corners.setGroundHeight(nodeX, nodeY, this.corners.getGroundHeight(nodeX, nodeY) + i / 512);
		this.updateGroundHeights(tempRect.set(nodeX, nodeY, 1, 1));
	}

	public int[] getTerrainModBufferSize(float x, float y, float width, float height) {
		return new int[] { Math.min(this.rows - 1, Math.max(0, get128CellX(x))),
				Math.min(this.columns - 1, Math.max(0, get128CellY(y))),
				Math.min(this.rows - 1, Math.max(0, get128CellX(x + width)+1)),
				Math.min(this.columns - 1, Math.max(0, get128CellY(y + height)+1)) };
	}

	public int[] getTerrainModBufferSize(float centerX, float centerY, float radius) {
		return getTerrainModBufferSize(centerX - radius, centerY - radius, radius * 2, radius * 2);
	}

	public void dispose() {
		final GL30 gl = this.gl;
		if (this.grass != null) {
			this.grass.dispose();
			this.grass = null;
		}
		this.groundBanks.dispose(gl);
		for (final CliffMesh mesh : this.cliffMeshes) {
			mesh.dispose();
		}
		for (final SplatModel model : this.uberSplatModelsList) {
			model.dispose(gl);
		}
		for (final SplatModel model : this.unitShadowSplatModels) {
			model.dispose(gl);
		}
		if (this.groundTextureData != -1) {
			gl.glDeleteTexture(this.groundTextureData);
		}
		gl.glDeleteTexture(this.groundHeight);
		gl.glDeleteTexture(this.groundCornerHeight);
		gl.glDeleteTexture(this.groundCornerHeightLinear);
		gl.glDeleteTexture(this.cliffTextureArray);
		gl.glDeleteTexture(this.waterHeight);
		gl.glDeleteTexture(this.waterExists);
		gl.glDeleteTexture(this.waterTextureArray);
		this.waterDetail.dispose(gl);
		gl.glDeleteTexture(this.shadowMap);
		gl.glDeleteTexture(this.fogOfWarMap);
		gl.glDeleteBuffer(this.testElementBuffer);
		gl.glDeleteBuffer(this.quadVertexBuffer);
		gl.glDeleteBuffer(this.quadIndexBuffer);
	}

	public void updateGroundBuffer(int[] rect, float[] modBuffer) {
		updateGroundBuffer(rect[0], rect[1], rect[2]-rect[0] + 1, rect[3]-rect[1] + 1, modBuffer);
	}

	public void updateGroundBuffer(int x, int y, int width, int height, float[] modBuffer) {
		for (int j = (int) y; j < (y + height); j++) {
			for (int i = (int) x; i < (x + width); i++) {
				final int vertex = ((j * (columns - 1)) + i) * 4;
				softwareGroundMesh.setHeight(vertex,
						softwareGroundMesh.height(vertex) + modBuffer[(i - x) + (j - y) * width]);
				this.corners.setGroundHeight(i, j,
						this.corners.getGroundHeight(i, j) + modBuffer[(i - x) + (j - y) * width] / 512);
			}
		}
		this.updateGroundHeights(tempRect.set(x, y, width, height));

	}
}
