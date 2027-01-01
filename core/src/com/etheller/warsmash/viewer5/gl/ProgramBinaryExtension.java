package com.etheller.warsmash.viewer5.gl;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/** The calls that take a built program out of the driver and give it back, which GL30 of libGDX lacks. */
public interface ProgramBinaryExtension {
	void glProgramParameteri(int program, int pname, int value);

	/** @param binary has room for all of it; how much it is stands in the length afterwards */
	void glGetProgramBinary(int program, IntBuffer length, IntBuffer binaryFormat, ByteBuffer binary);

	/** @param binary from its position to its limit */
	void glProgramBinary(int program, int binaryFormat, ByteBuffer binary);
}
