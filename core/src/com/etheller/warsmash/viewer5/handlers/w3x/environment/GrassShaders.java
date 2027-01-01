package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import com.etheller.warsmash.viewer5.Shaders;

/**
 * The shaders of the grass. A tuft has one colour, that of the ground at its root with the ground's light, shadow and
 * fog of war, so all of it is worked out by the vertex: many blades lie over each other in a pixel.
 */
final class GrassShaders {
	private GrassShaders() {
	}

	static String vert() {
		return "#version 330 core\r\n" + //
				// Across the tuft, and where in the picture: left to right, bottom to top.
				"in vec4 a_corner;\r\n" + //
				"in vec2 a_place;\r\n" + //
				// Size, turn, variant and, as the last of a_tint, the slope of the ground: all from 0 to 1.
				"in vec4 a_shape;\r\n" + //
				"in vec4 a_tint;\r\n" + //
				"\r\n" + //
				"uniform mat4 u_mvp;\r\n" + //
				"uniform vec2 u_camera;\r\n" + //
				"uniform vec4 u_groundMapping;\r\n" + //
				"uniform vec3 u_wind;\r\n" + //
				"uniform float u_grade;\r\n" + //
				"uniform bool u_lighting;\r\n" + //
				"uniform sampler2D u_picture;\r\n" + //
				"uniform sampler2D u_heights;\r\n" + //
				"uniform sampler2D u_groundShadowMap;\r\n" + //
				"uniform sampler2D u_groundFogOfWarMap;\r\n" + //
				"uniform sampler2D u_lightTexture;\r\n" + //
				"uniform float u_lightCount;\r\n" + //
				"uniform float u_lightTextureHeight;\r\n" + //
				"uniform vec2 u_fogTexel;\r\n" + //
				"\r\n" + //
				"out vec2 v_uv;\r\n" + //
				"out vec3 v_color;\r\n" + //
				"out vec3 v_fogPos;\r\n" + //
				"\r\n" + //
				Shaders.LINEAR_LIGHT + //
				Shaders.GROUND_SHADE + //
				"float softFog(sampler2D map, vec2 uv) {\r\n" + //
				"	vec2 t = u_fogTexel;\r\n" + //
				"	uv *= " + Shaders.FOG_CELLS_IN_MAP + ";\r\n" + //
				"	float m = texture(map, uv).r * 0.25;\r\n" + //
				"	m += (texture(map, uv + vec2(t.x, 0.0)).r + texture(map, uv - vec2(t.x, 0.0)).r\r\n" + //
				"		+ texture(map, uv + vec2(0.0, t.y)).r + texture(map, uv - vec2(0.0, t.y)).r) * 0.125;\r\n" + //
				"	m += (texture(map, uv + t).r + texture(map, uv - t).r\r\n" + //
				"		+ texture(map, uv + vec2(t.x, -t.y)).r + texture(map, uv + vec2(-t.x, t.y)).r) * 0.0625;\r\n" + //
				"	return m;\r\n" + //
				"}\r\n" + //
				"\r\n" + //
				// On the two triangles the ground draws a cell with.
				"float groundHeight() {\r\n" + //
				"	vec2 at = (a_place - u_groundMapping.xy) / 128.0;\r\n" + //
				"	ivec2 cell = ivec2(floor(at));\r\n" + //
				"	vec2 part = at - floor(at);\r\n" + //
				"	float bottomRight = texelFetch(u_heights, cell + ivec2(1, 0), 0).r;\r\n" + //
				"	float topLeft = texelFetch(u_heights, cell + ivec2(0, 1), 0).r;\r\n" + //
				"	bool lower = part.x + part.y < 1.0;\r\n" + //
				"	float corner = texelFetch(u_heights, lower ? cell : cell + ivec2(1, 1), 0).r;\r\n" + //
				"	vec2 along = lower ? part : 1.0 - part.yx;\r\n" + //
				"	return (corner + (bottomRight - corner) * along.x + (topLeft - corner) * along.y) * 128.0;\r\n" + //
				"}\r\n" + //
				"\r\n" + //
				"void main() {\r\n" + //
				"	float near = clamp((" + GrassRenderer.DISTANCE + " - distance(a_place, u_camera)) / "
				+ GrassRenderer.FADE + ", 0.0, 1.0);\r\n" + //
				"	float size = (0.8 + 0.4 * a_shape.x) * near;\r\n" + //
				"	float width = " + GrassRenderer.WIDTH + " * size;\r\n" + //
				"	float height = " + GrassRenderer.HEIGHT + " * size;\r\n" + //
				"	vec3 root = vec3(a_place, groundHeight());\r\n" + //
				"\r\n" + //
				"	float turn = a_shape.y * 6.2831853;\r\n" + //
				"	vec2 turned = vec2(cos(turn), sin(turn));\r\n" + //
				"	vec2 across = vec2(a_corner.x * turned.x - a_corner.y * turned.y, a_corner.x * turned.y + a_corner.y * turned.x);\r\n"
				+ //
				"	vec3 position = root + vec3(across * width, a_corner.w * height);\r\n" + //
				"\r\n" + //
				// The top bends, the root stays: a wave over the map, and gusts that wander with the noise.
				"	float amplitude = min(height, 100.0) * a_corner.w * 0.015;\r\n" + //
				"	vec2 phase = 6.2831853 * (root.xy / 256.0 + u_wind.x);\r\n" + //
				"	position.xy += vec2(sin(phase.x), cos(phase.y)) * amplitude;\r\n" + //
				"	vec2 gust = textureLod(u_picture, root.xy / " + GrassRenderer.GUST_SPAN + " + u_wind.yz, 0.0).gb * 2.0 - 1.0;\r\n"
				+ //
				"	vec2 push = gust * 10.0 * amplitude;\r\n" + //
				"	position.xy += push * min(1.0, 0.5 * width / max(length(push), 0.001));\r\n" + //
				"\r\n" + //
				"	gl_Position = u_mvp * vec4(position, 1.0);\r\n" + //
				"	v_fogPos = position;\r\n" + //
				"	v_uv = vec2(a_shape.z < 0.5 ? a_corner.z : 1.0 - a_corner.z, a_corner.w);\r\n" + //
				"\r\n" + //
				"	vec2 slope = vec2(a_shape.w, a_tint.w) * 2.0 - 1.0;\r\n" + //
				"	vec3 normal = vec3(slope, sqrt(max(0.0, 1.0 - dot(slope, slope))));\r\n" + //
				Shaders.lightSystem("normal", "root", "u_lightTexture", "u_lightTextureHeight", "u_lightCount", true) + //
				"	vec3 shadeColor = clamp(lightFactor, 0.0, 1.0);\r\n" + //
				"	vec2 at = (a_place - u_groundMapping.xy) * u_groundMapping.zw;\r\n" + //
				"	vec2 ground = textureLod(u_groundShadowMap, at, 0.0).rg;\r\n" + //
				"	float fog = softFog(u_groundFogOfWarMap, at);\r\n" + //
				"	float shadow = groundShade(ground, fog);\r\n" + //
				"	vec3 color = a_tint.rgb;\r\n" + //
				"	if (u_lighting && u_grade > 0.5) {\r\n" + //
				"		color = toDisplay(toLight(color) * toLight(shadeColor)) * (1.0 - shadow);\r\n" + //
				"	} else if (u_lighting) {\r\n" + //
				"		color = (color * (1.0 - shadow) + shadowTint(ground, fog)) * shadeColor;\r\n" + //
				"	} else {\r\n" + //
				"		color = color * (1.0 - shadow);\r\n" + //
				"	}\r\n" + //
				"	v_color = color + groundTint(ground, fog);\r\n" + //
				"}\r\n";
	}

	static String frag() {
		return "#version 330 core\r\n" + //
				"uniform sampler2D u_picture;\r\n" + //
				"uniform float u_grade;\r\n" + //
				"uniform vec4 u_fogColor;\r\n" + //
				"uniform vec4 u_fogParams;\r\n" + //
				"uniform vec4 u_fogHeight;\r\n" + //
				"uniform vec3 u_fogOrigin;\r\n" + //
				"in vec2 v_uv;\r\n" + //
				"in vec3 v_color;\r\n" + //
				"in vec3 v_fogPos;\r\n" + //
				"out vec4 color;\r\n" + //
				"void main() {\r\n" + //
				"	vec4 blade = texture(u_picture, v_uv);\r\n" + //
				"	if (blade.a < 0.5) {\r\n" + //
				"		discard;\r\n" + //
				"	}\r\n" + //
				// Dark between the roots, lighter than the ground at the tips.
				"	color = vec4(v_color * (0.8 + 0.5 * blade.r), 1.0);\r\n" + //
				Shaders.fogSystem(false, null) + //
				TerrainShaders.GRADE + //
				"}\r\n";
	}
}
