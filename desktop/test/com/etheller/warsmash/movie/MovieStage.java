package com.etheller.warsmash.movie;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.parsers.fdf.BoxFont;

/** A graphics context that draws nothing, and movies made up. */
abstract class MovieStage {
	@TempDir
	Path folder;
	final AtomicInteger glCalls = new AtomicInteger();
	private Application app;
	private com.badlogic.gdx.Files files;
	private Graphics graphics;
	private Input input;
	private GL20 gl;
	private GL20 gl20;

	@BeforeEach
	void open() {
		this.app = Gdx.app;
		this.files = Gdx.files;
		this.graphics = Gdx.graphics;
		this.input = Gdx.input;
		this.gl = Gdx.gl;
		this.gl20 = Gdx.gl20;
		GdxNativesLoader.load();
		final InvocationHandler nothing = (proxy, method, arguments) -> {
			final Class<?> type = method.getReturnType();
			return type == int.class ? (Object) 480 : type == boolean.class ? (Object) false
					: type == float.class ? (Object) 0f : null;
		};
		Gdx.gl20 = stub(GL20.class, (proxy, method, arguments) -> {
			this.glCalls.incrementAndGet();
			if (method.getName().equals("glGetShaderiv") || method.getName().equals("glGetProgramiv")) {
				final int asked = (Integer) arguments[1];
				((IntBuffer) arguments[2]).put(0,
						(asked == GL20.GL_COMPILE_STATUS) || (asked == GL20.GL_LINK_STATUS) ? 1 : 0);
			}
			return nothing.invoke(proxy, method, arguments);
		});
		Gdx.gl = Gdx.gl20;
		Gdx.graphics = stub(Graphics.class, nothing);
		Gdx.input = stub(Input.class, nothing);
		Gdx.files = stub(com.badlogic.gdx.Files.class,
				(proxy, method, arguments) -> method.getName().equals("absolute")
						? BoxFont.handle(new File((String) arguments[0]))
						: method.getReturnType() == FileHandle.class
								? new FileHandle(this.folder.resolve((String) arguments[0]).toFile())
								: nothing.invoke(proxy, method, arguments));
		Gdx.app = stub(Application.class, (proxy, method, arguments) -> {
			if (method.getName().equals("postRunnable")) {
				((Runnable) arguments[0]).run();
				return null;
			}
			return method.getName().equals("getType") ? Application.ApplicationType.HeadlessDesktop
					: nothing.invoke(proxy, method, arguments);
		});
	}

	@AfterEach
	void close() {
		Gdx.app = this.app;
		Gdx.files = this.files;
		Gdx.graphics = this.graphics;
		Gdx.input = this.input;
		Gdx.gl = this.gl;
		Gdx.gl20 = this.gl20;
	}

	private static <T> T stub(final Class<T> type, final InvocationHandler handler) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, handler));
	}

	private static byte[] chunk(final String id, final byte[]... parts) {
		int size = 0;
		for (final byte[] part : parts) {
			size += part.length;
		}
		final ByteBuffer chunk = ByteBuffer.allocate(8 + size).order(ByteOrder.LITTLE_ENDIAN);
		chunk.put(id.getBytes(StandardCharsets.US_ASCII)).putInt(size);
		for (final byte[] part : parts) {
			chunk.put(part);
		}
		return chunk.array();
	}

	private static byte[] name(final String name) {
		return name.getBytes(StandardCharsets.US_ASCII);
	}

	/** A movie of a second whose frames are empty. */
	File movie() throws IOException {
		final byte[][] frames = new byte[24][];
		Arrays.fill(frames, new byte[4]);
		return movie(frames);
	}

	/** A movie of these frames, 24 a second. */
	File movie(final byte[]... data) throws IOException {
		final ByteBuffer header = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN);
		header.put(name("vidsVP90")).putInt(20, 1).putInt(24, 24).putInt(32, data.length);
		final ByteBuffer format = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN);
		format.putInt(40).putInt(16).putInt(16).putInt(0x180001).put(name("VP90"));
		final ByteArrayOutputStream frames = new ByteArrayOutputStream();
		for (final byte[] frame : data) {
			frames.write(chunk("00dc", frame));
		}
		final Path file = this.folder.resolve("movie.avi");
		Files.write(file, chunk("RIFF", name("AVI "),
				chunk("LIST", name("hdrl"),
						chunk("LIST", name("strl"), chunk("strh", header.array()), chunk("strf", format.array()))),
				chunk("LIST", name("movi"), frames.toByteArray())));
		return file.toFile();
	}
}
