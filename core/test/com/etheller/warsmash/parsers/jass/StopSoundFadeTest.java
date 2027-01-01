package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SimSound;

/** StopSound tells the voice whether to fade out and then that it is done with; for the script the sound is stopped. */
class StopSoundFadeTest {
	private static List<String> voiceHears(final boolean killWhenDone, final boolean fadeOut) {
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", program);
		TestObjects.set(environment, "simulation", TestObjects.allocate(CSimulation.class));
		globals.loadTypeDefinition("sound", "handle");
		new SoundNatives(environment).register();
		final SimSound sound = new SimSound(SimSound.Kind.FILE, "own.wav", false, false, false, 0, 127, "", null, null,
				5);
		sound.start(0);
		final List<String> heard = new ArrayList<>();
		sound.setVoice((CSound) Proxy.newProxyInstance(StopSoundFadeTest.class.getClassLoader(),
				new Class<?>[] { CSound.class }, (proxy, method, args) -> {
					heard.add(method.getName() + (args == null ? "" : " " + args[0]));
					return null;
				}));
		program.getJassNativeManager().getUndeclaredNative("StopSound")
				.call(Arrays.asList(new HandleJassValue(globals.getHandleType("sound"), sound),
						BooleanJassValue.of(killWhenDone), BooleanJassValue.of(fadeOut)), globals,
						TriggerExecutionScope.EMPTY);
		assertFalse(sound.isPlaying(0));
		assertEquals(killWhenDone, sound.isKilled(0));
		return heard;
	}

	@Test
	void theVoiceFadesOutOnlyWhereTheScriptAsksForIt() {
		assertEquals(Arrays.asList("stop true"), voiceHears(false, true));
		assertEquals(Arrays.asList("stop false"), voiceHears(false, false));
		assertEquals(Arrays.asList("stop true", "killWhenDone"), voiceHears(true, true));
	}
}
