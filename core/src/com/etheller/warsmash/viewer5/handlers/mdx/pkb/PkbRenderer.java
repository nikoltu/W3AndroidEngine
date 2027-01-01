package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.HashSet;
import java.util.Set;

/** How a layer of an effect draws its particles. */
public final class PkbRenderer {
	public static final int BILLBOARD = 0;
	public static final int RIBBON = 1;
	public static final int MESH = 2;
	public static final int LIGHT = 3;

	/** The renderer has no blend property. */
	public static final int BLEND_NONE = -1;
	public static final int BLEND_ADD = 0;
	public static final int BLEND_NO_ALPHA_ADD = 1;
	public static final int BLEND_BLEND = 2;
	public static final int BLEND_BLEND_ADD = 3;
	public static final int BLEND_OPAQUE = 4;
	public static final int BLEND_ALPHA_KEY = 5;

	/** The billboard mode in which particles face the screen. */
	public static final int FACES_SCREEN = 0;
	/** They face the place of the viewer, which the engine does not tell from the screen. */
	public static final int FACES_VIEWER = 1;
	/** The further modes need an axis that the file gives. */
	public static final int AXIAL = 2;
	public static final int AXIAL_SPHEROID = 3;
	/** Like the former but with pointed ends, which are there without an axis too. */
	public static final int AXIAL_CAPSULE = 4;
	public static final int PLANE = 5;

	/** Of ribbons, whose modes are others: across the way and across the axis; before that comes facing the viewer. */
	public static final int RIBBON_ACROSS_AXIS = 1;

	/** Whole numbers of properties are small, and the bits of all but the tiniest floats are above this. */
	private static final int LEAST_FLOAT_BITS = 1 << 24;

	/** One of {@link #BILLBOARD} and the following, or a number that is not known. */
	public final int rendererClass;
	/** The file name of the material, without its folders; empty when the file names none. */
	public final String material;
	/** Null when the renderer has no texture. */
	public final String texture;
	public final int blend;
	public final int billboardMode;
	public final int drawOrder;
	public final int atlasColumns;
	public final int atlasRows;
	public final float softnessDistance;
	/** Of ribbons: whether each point tells its place in the texture. */
	final boolean ownTexture;
	final boolean flipsU;
	final boolean flipsV;
	final boolean rotatesTexture;
	final boolean bendsTextureEvenly;
	final boolean transformsTexture;
	/** All that the file says of it, for the log. */
	private final String told;

	PkbRenderer(final PkbObject data) {
		this.rendererClass = data.getInt("RendererClass", BILLBOARD);
		final String path = data.getString("FeatureSetPath", "");
		this.material = path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1);
		String diffuse = null;
		int blendType = BLEND_NONE;
		int mode = FACES_SCREEN;
		int order = data.getInt("DrawOrder", 0);
		int columns = 1;
		int rows = 1;
		float softness = 0;
		final StringBuilder text = new StringBuilder(this.material.isEmpty() ? "no material" : this.material);
		final Set<String> on = new HashSet<>();
		for (final PkbObject property : data.getLinks("Properties")) {
			if (property == null) {
				continue;
			}
			final int[] numbers = property.getInts("PropertyValueNumeric", new int[4]);
			text.append(", ").append(property.getString("PropertyName", "")).append('=')
					.append(tell(property.getString("PropertyValueStr", ""), numbers));
			if (numbers[0] != 0) {
				on.add(property.getString("PropertyName", ""));
			}
			switch (property.getString("PropertyName", "")) {
			case "Diffuse.DiffuseMap":
				diffuse = property.getString("PropertyValueStr", null);
				break;
			case "Transparent.Type":
				blendType = numbers[0];
				break;
			case "BillboardingMode":
				mode = numbers[0];
				break;
			case "DrawOrder":
				order = numbers[0];
				break;
			case "Atlas.SubDiv":
				columns = numbers[0];
				rows = numbers[1];
				break;
			case "SoftParticles.SoftnessDistance":
				softness = Float.intBitsToFloat(numbers[0]);
				break;
			default:
				break;
			}
		}
		this.ownTexture = on.contains("CustomTextureU");
		this.flipsU = on.contains("TextureUVs.FlipU");
		this.flipsV = on.contains("TextureUVs.FlipV");
		this.rotatesTexture = on.contains("TextureUVs.RotateTexture");
		this.bendsTextureEvenly = on.contains("CorrectDeformation");
		this.transformsTexture = on.contains("TransformUVs");
		this.texture = diffuse;
		this.blend = blendType;
		this.billboardMode = mode;
		this.drawOrder = order;
		this.atlasColumns = columns;
		this.atlasRows = rows;
		this.softnessDistance = softness;
		this.told = text.toString();
	}

	/** The text, or the numbers without the zeros at the end; the file does not tell whether they are whole ones. */
	private static String tell(final String text, final int[] numbers) {
		if ((text != null) && !text.isEmpty()) {
			return text;
		}
		int count = numbers.length;
		while ((count > 1) && (numbers[count - 1] == 0)) {
			count--;
		}
		final StringBuilder told = new StringBuilder();
		for (int i = 0; i < count; i++) {
			told.append(i == 0 ? "" : " ");
			if (Math.abs((long) numbers[i]) < LEAST_FLOAT_BITS) {
				told.append(numbers[i]);
			}
			else {
				told.append(Float.intBitsToFloat(numbers[i]));
			}
		}
		return told.toString();
	}

	/** Whether it has no color of its own but bends the picture behind it, which nothing else in an effect needs. */
	boolean isDistortion() {
		return (this.rendererClass == BILLBOARD) && (this.blend == BLEND_NONE) && this.material.startsWith("Distortion_");
	}

	/** The material and the properties by the names that the file has for them. */
	String getTold() {
		return this.told;
	}
}
