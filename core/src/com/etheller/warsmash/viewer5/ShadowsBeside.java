package com.etheller.warsmash.viewer5;

/** Which of the models the camera does not see lay a shadow into its picture all the same. */
public interface ShadowsBeside {
	/** To be called for each update of the scene, before the other methods. */
	void begin(Camera camera);

	/** How far the shadow of something as tall as shadows are looked for reaches along x. */
	float reachX();

	float reachY();

	/** Whether the shadow of an instance that is not seen itself may lie in the picture. */
	boolean reaches(ModelInstance instance);
}
