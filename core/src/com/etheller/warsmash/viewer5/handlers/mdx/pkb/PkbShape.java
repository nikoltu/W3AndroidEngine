package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

/** A shape sampler of an effect layer: random points in or on a body. */
public final class PkbShape {
	public static final String CLASS_NAME = "CParticleNodeSamplerData_Shape";

	private static final int BOX = 0;
	private static final int SPHERE = 1;
	private static final int ELLIPSOID = 2;
	private static final int CYLINDER = 3;
	private static final int CAPSULE = 4;
	private static final int CONE = 5;
	private static final int VOLUME = 3;
	/** Of the largest, in place of none. */
	private static final double LEAST_AXIS = 1e-7;
	private static final int HALVINGS = 50;
	private static final double TAU = 2 * Math.PI;

	private final int type;
	private final boolean volume;
	private final double radius;
	private final double innerRadius;
	private final double height;
	private final boolean hemisphere;
	private final float[] box;
	private final float[] scale;
	private final float[] position;
	private final boolean translated;
	private final boolean rotated;
	private final double[] sines = new double[3];
	private final double[] cosines = new double[3];

	/** Reads the shape from an object of the class {@link #CLASS_NAME}. */
	public PkbShape(final PkbObject data) {
		this.type = data.getInt("ShapeType", BOX);
		this.volume = data.getInt("SampleDimensionality", 2) == VOLUME;
		this.radius = data.getFloat("Radius", 1);
		this.innerRadius = data.getFloat("InnerRadius", 0);
		this.height = data.getFloat("Height", 0);
		this.hemisphere = data.getBool("Hemisphere", false);
		final float[] writtenBox = data.getFloats("BoxDimensions", new float[] { 0.5f, 0.5f, 0.5f });
		this.box = new float[] { writtenBox[0], writtenBox[2], writtenBox[1] };
		final float[] writtenScale = data.getFloats("NonUniformScale", new float[] { 1, 1, 1 });
		this.scale = new float[] { writtenScale[0], writtenScale[2], writtenScale[1] };
		final float[] writtenPosition = data.getFloats("Position", new float[3]);
		this.position = new float[] { writtenPosition[0], -writtenPosition[2], writtenPosition[1] };
		this.translated = data.getBool("TransformTranslate", true);
		final float[] angles = data.getFloats("EulerOrientation", new float[3]);
		this.rotated = data.getBool("TransformRotate", true)
				&& ((angles[0] != 0) || (angles[1] != 0) || (angles[2] != 0));
		for (int i = 0; i < 3; i++) {
			final double angle = Math.toRadians(angles[i]);
			this.sines[i] = Math.sin(angle);
			this.cosines[i] = Math.cos(angle);
		}
	}

	/** Writes a random point into the first three lanes; false when points of this kind of shape are not supported. */
	boolean samplePosition(final PkbFunctions random, final PkbValue result) {
		switch (this.type) {
		case BOX: {
			final double x = pointOfEdge(random.unit(), this.box[0]);
			final double y = pointOfEdge(random.unit(), this.box[1]);
			final double z = pointOfEdge(random.unit(), this.box[2]);
			finish(x, y, z, result);
			return true;
		}
		case SPHERE:
		case ELLIPSOID:
			sphere(random, 0, result);
			return true;
		case CYLINDER:
			cylinder(random, result);
			return true;
		case CAPSULE:
			capsule(random, result);
			return true;
		case CONE:
			cone(random, result);
			return true;
		default:
			return false;
		}
	}

	private static double pointOfEdge(final double unit, final double length) {
		return (((2 * unit) - 1) * length) / 2;
	}

	/** A number from 0 to below 1 of the lowest 15 bits. */
	private static double half(final int bits) {
		return Float.intBitsToFloat(((bits & 0x7FFF) << 8) | 0x3F800000) - 1;
	}

	private static double cube(final double value) {
		return value * value * value;
	}

	/** @param lift how far the upper half is moved up and the lower half down */
	private void sphere(final PkbFunctions random, final double lift, final PkbValue result) {
		final double r = this.radius;
		final double inner = this.innerRadius;
		final double angle = random.unit() * TAU;
		final int bits = random.nextBits();
		final double cosine = 1 - (2 * half(bits));
		final double sine = Math.sqrt(Math.max(0, 1 - (cosine * cosine)));
		final double share = half(bits >>> 16);
		double distance = r;
		if (this.volume) {
			distance = Math.cbrt(Math.max(0, cube(inner) + ((cube(r) - cube(inner)) * share)));
		}
		else if ((inner > 0) && ((share * ((r * r) + (inner * inner))) >= (r * r))) {
			distance = inner;
		}
		double x = distance * sine * Math.cos(angle);
		double y = distance * sine * Math.sin(angle);
		double z = distance * cosine;
		if (this.type == ELLIPSOID) {
			x *= this.scale[0];
			y *= this.scale[1];
			z = (this.hemisphere ? Math.abs(z) : z) * this.scale[2];
		}
		finish(x, y, z >= 0 ? z + lift : z - lift, result);
	}

	private void cylinder(final PkbFunctions random, final PkbValue result) {
		final double r = this.radius;
		final double inner = this.innerRadius;
		final double angle = random.unit() * TAU;
		final int bits = random.nextBits();
		final double distance;
		final double z;
		if (this.volume) {
			z = (half(bits) - 0.5) * this.height;
			final double exponent = 0.5 * ((r > 0 ? inner / r : 0) + 1);
			distance = (Math.pow(half(bits >>> 16), exponent) * (r - inner)) + inner;
		}
		else {
			distance = (inner > 0) && !(random.unit() > (inner / (r + inner))) ? inner : r;
			z = (this.height * random.unit()) - (0.5 * this.height);
		}
		finish(distance * Math.sin(angle), distance * Math.cos(angle), z, result);
	}

	private void capsule(final PkbFunctions random, final PkbValue result) {
		final double r = this.radius;
		final double inner = this.innerRadius;
		final double cylinder;
		final double sphere;
		if (this.volume) {
			cylinder = Math.PI * Math.max(0, (r * r) - (inner * inner)) * this.height;
			sphere = (4.0 / 3.0) * Math.PI * Math.max(0, cube(r) - cube(inner));
		}
		else {
			cylinder = TAU * (r + inner) * this.height;
			sphere = 2 * TAU * ((r * r) + (inner * inner));
		}
		final double sum = cylinder + sphere;
		if ((sum > 0) && ((random.unit() * sum) < cylinder)) {
			cylinder(random, result);
		}
		else {
			sphere(random, this.height / 2, result);
		}
	}

	private void cone(final PkbFunctions random, final PkbValue result) {
		final double angle = random.unit() * TAU;
		final double fromTip;
		final double distance;
		if (this.volume) {
			fromTip = Math.cbrt(random.unit());
			distance = this.radius * fromTip * Math.sqrt(random.unit());
		}
		else {
			fromTip = Math.sqrt(random.unit());
			distance = this.radius * fromTip;
		}
		finish(distance * Math.sin(angle), distance * Math.cos(angle), this.height * (1 - fromTip), result);
	}

	/** Writes the place nearest to another one that this can have as a random point; false when that is not supported. */
	boolean findNearest(final PkbValue place, final PkbValue result) {
		final double[] p = toOwnAxes(place);
		final double aside = Math.sqrt((p[0] * p[0]) + (p[1] * p[1]));
		switch (this.type) {
		case BOX:
			finish(clamp(p[0], this.box[0] / 2), clamp(p[1], this.box[1] / 2), clamp(p[2], this.box[2] / 2), result);
			return true;
		case ELLIPSOID:
			nearestOfEllipsoid(p, result);
			return true;
		case SPHERE:
			nearestOfSphere(p, 0, result);
			return true;
		case CYLINDER: {
			final double distance = nearestDistance(aside);
			finish(aside > 0 ? (p[0] / aside) * distance : distance, aside > 0 ? (p[1] / aside) * distance : 0,
					clamp(p[2], this.height / 2), result);
			return true;
		}
		case CAPSULE:
			nearestOfSphere(p, clamp(p[2], this.height / 2), result);
			return true;
		case CONE:
			nearestOfCone(p, aside, result);
			return true;
		default:
			return false;
		}
	}

	private void nearestOfSphere(final double[] p, final double middle, final PkbValue result) {
		final double up = p[2] - middle;
		final double away = Math.sqrt((p[0] * p[0]) + (p[1] * p[1]) + (up * up));
		final double distance = nearestDistance(away);
		if (away > 0) {
			finish((p[0] / away) * distance, (p[1] / away) * distance, middle + ((up / away) * distance), result);
		}
		else {
			finish(distance, 0, middle, result);
		}
	}

	private void nearestOfEllipsoid(final double[] p, final PkbValue result) {
		final double up = this.scale[2] < 0 ? -1 : 1;
		final double[] place = { p[0], p[1], p[2] * up };
		final boolean below = this.hemisphere && (place[2] < 0);
		final double[] onBase = { p[0], p[1], 0 };
		if (this.volume) {
			// the flat side of a half one belongs to it
			final double[] from = below ? onBase : place;
			if (isWithin(from, this.radius)) {
				final double[] nearest = isWithin(from, this.innerRadius) ? nearestOnEllipsoid(from, this.innerRadius) : from;
				finish(nearest[0], nearest[1], nearest[2] * up, result);
				return;
			}
		}
		double[] nearest = nearestOnEllipsoid(place, this.radius, below);
		if (this.innerRadius > 0) {
			final double[] inner = nearestOnEllipsoid(place, this.innerRadius, below);
			nearest = square(inner, place) < square(nearest, place) ? inner : nearest;
		}
		finish(nearest[0], nearest[1], nearest[2] * up, result);
	}

	private boolean isWithin(final double[] place, final double size) {
		double sum = 0;
		for (int i = 0; i < 3; i++) {
			final double share = place[i] / (size * this.scale[i]);
			sum += place[i] == 0 ? 0 : share * share;
		}
		return (size > 0) && (sum < 1);
	}

	/** @param below whether the place lies on the other side of the half that there is */
	private double[] nearestOnEllipsoid(final double[] place, final double size, final boolean below) {
		if (!below) {
			return nearestOnEllipsoid(place, size);
		}
		final double[] above = nearestOnEllipsoid(new double[] { place[0], place[1], -place[2] }, size);
		final double[] rim = nearestOnEllipsoid(new double[] { place[0], place[1], 0 }, size, 2);
		return square(above, place) < square(rim, place) ? above : rim;
	}

	private double[] nearestOnEllipsoid(final double[] place, final double size) {
		return nearestOnEllipsoid(place, size, 3);
	}

	/** Where a line across the surface meets the place, of an ellipsoid or, for two axes, of an ellipse. */
	private double[] nearestOnEllipsoid(final double[] place, final double size, final int axes) {
		final double[] half = new double[axes];
		final double[] away = new double[axes];
		double largest = 0;
		for (int i = 0; i < axes; i++) {
			largest = Math.max(largest, Math.abs(size * this.scale[i]));
		}
		if (largest == 0) {
			return new double[3];
		}
		double least = Double.POSITIVE_INFINITY;
		double sum = 0;
		for (int i = 0; i < axes; i++) {
			// from the middle and in the planes between the axes there is more than one way, of which one is taken
			half[i] = Math.max(Math.abs(size * this.scale[i]) / largest, LEAST_AXIS);
			away[i] = Math.max(Math.abs(place[i]) / largest, LEAST_AXIS);
			least = Math.min(least, half[i]);
			sum += half[i] * half[i] * away[i] * away[i];
		}
		double low = -least * least;
		double high = low + Math.sqrt(sum);
		for (int step = 0; step < HALVINGS; step++) {
			final double middle = (low + high) / 2;
			double squares = 0;
			for (int i = 0; i < axes; i++) {
				final double share = (half[i] * away[i]) / (middle + (half[i] * half[i]));
				squares += share * share;
			}
			if (squares > 1) {
				low = middle;
			}
			else {
				high = middle;
			}
		}
		final double[] nearest = new double[3];
		for (int i = 0; i < axes; i++) {
			nearest[i] = Math.copySign((half[i] * half[i] * away[i]) / (high + (half[i] * half[i])), place[i]) * largest;
		}
		return nearest;
	}

	private static double square(final double[] a, final double[] b) {
		double square = 0;
		for (int i = 0; i < 3; i++) {
			square += (a[i] - b[i]) * (a[i] - b[i]);
		}
		return square;
	}

	/** Of the radii that a point can have, the nearest. */
	private double nearestDistance(final double away) {
		if (this.volume) {
			return Math.min(Math.max(away, this.innerRadius), this.radius);
		}
		return (this.innerRadius > 0) && (away < ((this.innerRadius + this.radius) / 2)) ? this.innerRadius : this.radius;
	}

	private void nearestOfCone(final double[] p, final double aside, final PkbValue result) {
		final double r = this.radius;
		final double square = (r * r) + (this.height * this.height);
		// from the edge of the bottom to the tip
		final double share = square == 0 ? 0
				: Math.min(Math.max((((r - aside) * r) + (p[2] * this.height)) / square, 0), 1);
		double distance = r * (1 - share);
		double z = this.height * share;
		if (this.volume) {
			if ((p[2] >= 0) && (p[2] <= this.height) && ((aside * this.height) <= (r * (this.height - p[2])))) {
				distance = aside;
				z = p[2];
			}
			else if ((p[2] < 0) && (aside < r)) {
				distance = aside;
				z = 0;
			}
		}
		finish(aside > 0 ? (p[0] / aside) * distance : distance, aside > 0 ? (p[1] / aside) * distance : 0, z, result);
	}

	/** Writes the direction out of the surface at a place on it; false when that is not supported. */
	boolean findNormal(final PkbValue place, final PkbValue result) {
		if (this.volume || (this.innerRadius > 0)) {
			return false;
		}
		final double[] p = toOwnAxes(place);
		final double aside = Math.sqrt((p[0] * p[0]) + (p[1] * p[1]));
		switch (this.type) {
		case ELLIPSOID:
			for (int i = 0; i < 3; i++) {
				p[i] /= (double) this.scale[i] * this.scale[i];
			}
			break;
		case SPHERE:
			break;
		case CYLINDER:
			p[2] = 0;
			break;
		case CAPSULE:
			p[2] -= clamp(p[2], this.height / 2);
			break;
		case CONE:
			p[0] *= aside > 0 ? this.height / aside : 0;
			p[1] *= aside > 0 ? this.height / aside : 0;
			p[2] = this.radius;
			break;
		default:
			return false;
		}
		final double length = Math.sqrt((p[0] * p[0]) + (p[1] * p[1]) + (p[2] * p[2]));
		if (!(length > 0)) {
			return false;
		}
		turn(p[0] / length, p[1] / length, p[2] / length, result);
		return true;
	}

	private static double clamp(final double value, final double most) {
		return Math.min(Math.max(value, -most), most);
	}

	/** The place in the axes that the kinds of shapes are told in. */
	private double[] toOwnAxes(final PkbValue place) {
		final double[] from = new double[3];
		for (int i = 0; i < 3; i++) {
			from[i] = place.getFloat(i) - (this.translated ? this.position[i] : 0);
		}
		final double[] own = new double[3];
		final PkbValue axis = new PkbValue().reset(PkbValue.FLOAT3);
		for (int i = 0; i < 3; i++) {
			turn(i == 0 ? 1 : 0, i == 1 ? 1 : 0, i == 2 ? 1 : 0, axis);
			own[i] = (from[0] * axis.getFloat(0)) + (from[1] * axis.getFloat(1)) + (from[2] * axis.getFloat(2));
		}
		return own;
	}

	private void finish(final double pointX, final double pointY, final double pointZ, final PkbValue result) {
		turn(pointX, pointY, pointZ, this.translated ? this.position : null, result);
	}

	private void turn(final double pointX, final double pointY, final double pointZ, final PkbValue result) {
		turn(pointX, pointY, pointZ, null, result);
	}

	private void turn(final double pointX, final double pointY, final double pointZ, final float[] moved,
			final PkbValue result) {
		double x = pointX;
		double y = pointY;
		double z = pointZ;
		if (this.rotated) {
			// the angles are those of the file, whose second axis points up and whose third is our second reversed
			final double i1 = pointZ;
			final double i2 = -pointY;
			final double j1 = (this.cosines[0] * i1) - (this.sines[0] * i2);
			final double j2 = (this.sines[0] * i1) + (this.cosines[0] * i2);
			final double k0 = (this.cosines[1] * pointX) + (this.sines[1] * j2);
			final double k2 = (this.cosines[1] * j2) - (this.sines[1] * pointX);
			x = (this.cosines[2] * k0) - (this.sines[2] * j1);
			y = -k2;
			z = (this.sines[2] * k0) + (this.cosines[2] * j1);
		}
		if (moved != null) {
			x += moved[0];
			y += moved[1];
			z += moved[2];
		}
		result.setFloat(0, (float) x);
		result.setFloat(1, (float) y);
		result.setFloat(2, (float) z);
	}
}
