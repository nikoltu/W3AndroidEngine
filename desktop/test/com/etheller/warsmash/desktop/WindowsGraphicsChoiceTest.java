package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.LauncherStore;

/** The fast graphics card is asked of Windows only when the player wants it, and taken back without a trace. */
class WindowsGraphicsChoiceTest {
	private static final String JAVA = "C:\\Spiele\\Größe 1\\bin\\javaw.exe";

	private static final class Kept implements WindowsGraphicsChoice.Values {
		private final Map<String, String> texts = new HashMap<>();
		private int changes;
		private boolean refuses;

		@Override
		public String read(final String name) {
			return this.texts.get(name);
		}

		@Override
		public void write(final String name, final String text) throws IOException {
			if (this.refuses) {
				throw new IOException("refused");
			}
			this.changes++;
			this.texts.put(name, text);
		}

		@Override
		public void delete(final String name) {
			this.changes++;
			this.texts.remove(name);
		}
	}

	private final Kept registry = new Kept();
	private final Map<Object, Object> stored = new HashMap<>();
	private final LauncherStore store = store(this.stored);

	private static LauncherStore store(final Map<Object, Object> values) {
		final ClassLoader loader = LauncherStore.class.getClassLoader();
		final Object edit = Proxy.newProxyInstance(loader, new Class<?>[] { LauncherStore.Edit.class },
				(proxy, method, arguments) -> {
					if (method.getName().startsWith("put")) {
						values.put(arguments[0], arguments[1]);
					}
					else if (method.getName().equals("remove")) {
						values.remove(arguments[0]);
					}
					return method.getReturnType() == void.class ? null : proxy;
				});
		return (LauncherStore) Proxy.newProxyInstance(loader, new Class<?>[] { LauncherStore.class },
				(proxy, method, arguments) -> method.getName().equals("edit") ? edit
						: values.getOrDefault(arguments[0], arguments[1]));
	}

	private WindowsGraphicsChoice choice(final String program) {
		return new WindowsGraphicsChoice(this.registry, program, this.store);
	}

	@Test
	void lookingAndLeavingItAutomaticWritesNothing() throws IOException {
		assertFalse(choice(JAVA).isFast());
		choice(JAVA).setFast(false);
		assertEquals(0, this.registry.changes);
		assertTrue(this.stored.isEmpty());
	}

	@Test
	void theFastCardIsAskedForAndTakenBackWithoutATrace() throws IOException {
		choice(JAVA).setFast(true);
		assertEquals("GpuPreference=2;", this.registry.texts.get(JAVA));
		assertTrue(choice(JAVA).isFast());
		choice(JAVA).setFast(false);
		assertTrue(this.registry.texts.isEmpty());
		assertTrue(this.stored.isEmpty());
	}

	@Test
	void whatWindowsHeldBeforeStaysAndComesBack() throws IOException {
		final String before = "SwapEffectUpgradeEnable=1;GpuPreference=1;";
		this.registry.texts.put(JAVA, before);
		assertFalse(choice(JAVA).isFast());
		choice(JAVA).setFast(true);
		assertEquals("SwapEffectUpgradeEnable=1;GpuPreference=2;", this.registry.texts.get(JAVA));
		choice(JAVA).setFast(false);
		assertEquals(before, this.registry.texts.get(JAVA));
	}

	@Test
	void aChoiceMadeInTheSettingsOfWindowsIsShownAndLosesOnlyTheCard() throws IOException {
		this.registry.texts.put(JAVA, "AutoHDREnable=1;GpuPreference=2;");
		assertTrue(choice(JAVA).isFast());
		choice(JAVA).setFast(true);
		assertEquals(0, this.registry.changes);
		choice(JAVA).setFast(false);
		assertEquals("AutoHDREnable=1;", this.registry.texts.get(JAVA));
	}

	@Test
	void aCopyInAnotherFolderTakesTheOldOnesChoiceBack() throws IOException {
		choice("C:\\old\\javaw.exe").setFast(true);
		choice(JAVA).setFast(true);
		assertEquals(Map.of(JAVA, "GpuPreference=2;"), this.registry.texts);
	}

	@Test
	void aRefusedWriteLeavesTheChoiceOpen() throws IOException {
		this.registry.refuses = true;
		assertThrows(IOException.class, () -> choice(JAVA).setFast(true));
		assertFalse(choice(JAVA).isFast());
		this.registry.refuses = false;
		choice(JAVA).setFast(true);
		choice(JAVA).setFast(false);
		assertTrue(this.registry.texts.isEmpty());
	}

	@Test
	void theTextIsFoundInWhatRegPrints() {
		assertEquals("SwapEffectUpgradeEnable=1;GpuPreference=2;", WindowsGraphicsChoice.Registry.parse(
				"\r\nHKEY_CURRENT_USER\\Software\\Microsoft\\DirectX\\UserGpuPreferences\r\n    " + JAVA
						+ "    REG_SZ    SwapEffectUpgradeEnable=1;GpuPreference=2;\r\n\r\n"));
		assertNull(WindowsGraphicsChoice.Registry.parse("ERROR: The system was unable to find the specified value.\r\n"));
	}
}
