package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField;

public class CustomCameraSetup extends CameraSetup implements CHandle {
	/** Unnumbered in a save from before it was kept here: the allocator knows the number, if a script asked for it. */
	@SavedDefault("-2147483648")
	private int handleId = HandleIdAllocator.UNNUMBERED;
	private float destPositionX;
	private float destPositionY;
	private String label = "";
	private int cameraType;
	/** Over how many seconds each field moves when the setup is applied, by CCameraField; null while none has a time. */
	@SavedDefault("null")
	private float[] fieldDurations;
	@SavedDefault("0")
	private float destDuration;

	public CustomCameraSetup(final float aoa, final float fov, final float rotation, final float roll,
			final float distance, final float farZ, final float nearZ, final float height) {
		super(aoa, fov, rotation, roll, distance, farZ, nearZ, height);
	}

	public CustomCameraSetup(final CustomCameraSetup other) {
		super(other);
		this.destPositionX = other.destPositionX;
		this.destPositionY = other.destPositionY;
		this.label = other.label;
		this.cameraType = other.cameraType;
		this.fieldDurations = other.fieldDurations == null ? null : other.fieldDurations.clone();
		this.destDuration = other.destDuration;
	}

	/** This setup, or a copy with what lies beyond the reach of the camera brought back to it. */
	CustomCameraSetup inReach() {
		CustomCameraSetup result = this;
		for (final CCameraField field : CCameraField.VALUES) {
			final float value = getField(field);
			if (GameCameraManager.inReach(value) != value) {
				result = result == this ? new CustomCameraSetup(this) : result;
				result.setField(field, GameCameraManager.inReach(value));
			}
		}
		if ((GameCameraManager.inReach(this.destPositionX) != this.destPositionX)
				|| (GameCameraManager.inReach(this.destPositionY) != this.destPositionY)) {
			result = result == this ? new CustomCameraSetup(this) : result;
			result.destPositionX = GameCameraManager.inReach(this.destPositionX);
			result.destPositionY = GameCameraManager.inReach(this.destPositionY);
		}
		return result;
	}

	@Override
	public int getHandleId() {
		return this.handleId;
	}

	public void setHandleId(final int handleId) {
		this.handleId = handleId;
	}

	public void setDestPositionX(final float destPositionX) {
		this.destPositionX = destPositionX;
	}

	public void setDestPositionY(final float destPositionY) {
		this.destPositionY = destPositionY;
	}

	public String getLabel() {
		return this.label;
	}

	public void setLabel(final String label) {
		this.label = label;
	}

	public int getCameraType() {
		return this.cameraType;
	}

	public void setCameraType(final int cameraType) {
		this.cameraType = cameraType;
	}

	public float getDestPositionX() {
		return this.destPositionX;
	}

	public float getDestPositionY() {
		return this.destPositionY;
	}

	public void setFieldDuration(final CCameraField field, final float duration) {
		if (this.fieldDurations == null) {
			if (duration <= 0) {
				return;
			}
			this.fieldDurations = new float[CCameraField.VALUES.length];
		}
		this.fieldDurations[field.ordinal()] = duration;
	}

	public float getFieldDuration(final CCameraField field) {
		return (this.fieldDurations == null) || (field.ordinal() >= this.fieldDurations.length) ? 0
				: this.fieldDurations[field.ordinal()];
	}

	public boolean hasFieldDurations() {
		return this.fieldDurations != null;
	}

	public void setDestDuration(final float destDuration) {
		this.destDuration = destDuration;
	}

	public float getDestDuration() {
		return this.destDuration;
	}

}
