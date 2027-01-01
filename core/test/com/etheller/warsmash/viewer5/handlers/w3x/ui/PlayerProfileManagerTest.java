package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

class PlayerProfileManagerTest {
	private Application before;
	private Application.ApplicationType type;

	@BeforeEach
	void standIn() {
		this.before = Gdx.app;
		Gdx.app = (Application) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Application.class },
				(proxy, method, arguments) -> method.getName().equals("getType") ? this.type : null);
	}

	@AfterEach
	void restore() {
		Gdx.app = this.before;
	}

	private static Preferences flushedBy(final Runnable flush) {
		return (Preferences) Proxy.newProxyInstance(PlayerProfileManagerTest.class.getClassLoader(),
				new Class<?>[] { Preferences.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("flush")) {
						flush.run();
					}
					return null;
				});
	}

	@Test
	void theDesktopMenuDoesNotStandStillForItsSettings() throws Exception {
		this.type = Application.ApplicationType.Desktop;
		final CountDownLatch otherProgram = new CountDownLatch(1);
		final AtomicReference<Boolean> free = new AtomicReference<>();
		PlayerProfileManager.write(flushedBy(() -> {
			try {
				free.set(otherProgram.await(1, TimeUnit.SECONDS));
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}));
		otherProgram.countDown();
		CSaveStorage.finishSmallWrites();
		assertEquals(Boolean.TRUE, free.get());
	}

	@Test
	void androidsSettingsAreWrittenByTheThreadThatChangesThem() {
		this.type = Application.ApplicationType.Android;
		final AtomicReference<Thread> thread = new AtomicReference<>();
		PlayerProfileManager.write(flushedBy(() -> thread.set(Thread.currentThread())));
		assertSame(Thread.currentThread(), thread.get());
	}
}
