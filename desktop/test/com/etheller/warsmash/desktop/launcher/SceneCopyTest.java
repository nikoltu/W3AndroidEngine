package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;

/** A scene of packed game data is copied out to be played, and its copy does not outlive it. */
class SceneCopyTest {
	private static Set<String> copies() {
		final String[] names = new File(System.getProperty("java.io.tmpdir"))
				.list((folder, name) -> name.startsWith(SceneRecording.COPY_PREFIX));
		return new TreeSet<>(Arrays.asList(names));
	}

	@Test
	void theCopyOfASceneGoesWhenTheSceneEnds() throws Exception {
		final Set<String> before = copies();
		final CountDownLatch read = new CountDownLatch(1);
		final Set<String> during = Collections.synchronizedSet(new TreeSet<>());
		final DataSource data = (DataSource) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("getResourceAsStream")) {
						during.addAll(copies());
						read.countDown();
						return new ByteArrayInputStream(new byte[5000]);
					}
					return null;
				});
		final SceneRecording scene = new SceneRecording(data, "scene.webm", "scene", true);
		assertTrue(read.await(20, TimeUnit.SECONDS));
		during.removeAll(before);
		assertEquals(1, during.size());
		final long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
		while (!copies().equals(before) && (System.nanoTime() < end)) {
			Thread.sleep(20);
		}
		assertEquals(before, copies());
		scene.close();
	}
}
