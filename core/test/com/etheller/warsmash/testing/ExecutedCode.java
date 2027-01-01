package com.etheller.warsmash.testing;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Counts what every method of the engine and its libraries executes, in instructions of its own: about what it costs
 * on a phone that has not compiled it. Unlike a profiler it says the same of the same work on any machine. It works in
 * a Java of its own, started by {@link #run}, as an agent that adds the counting to each class when it is loaded.
 */
public final class ExecutedCode {
	/** A call costs an interpreter about as much as this many other instructions. */
	private static final int CALL = 8;
	private static final int MOST_METHODS = 1 << 17;
	private static final long[] COST = new long[MOST_METHODS];
	private static final List<String> METHODS = new ArrayList<>();

	private ExecutedCode() {
	}

	/** What the methods executed from one {@link #section} to the next. */
	public static final class Section {
		public final String name;
		/** Methods as the baseline profile names them, without its flags. */
		public final Map<String, Long> costs = new LinkedHashMap<>();
		public long total;

		private Section(final String name) {
			this.name = name;
		}
	}

	/** Runs the main method of the class in a Java of its own and gives what it executed in each of its sections. */
	public static List<Section> run(final Class<?> main, final List<String> options, final String... arguments)
			throws IOException, InterruptedException {
		final Path agent = Files.createTempFile("executed-code", ".jar");
		try {
			final Manifest manifest = new Manifest();
			manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
			manifest.getMainAttributes().putValue("Premain-Class", ExecutedCode.class.getName());
			try (OutputStream file = Files.newOutputStream(agent)) {
				new JarOutputStream(file, manifest).close();
			}
			final List<String> command = new ArrayList<>(List.of(
					Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-XX:+UseSerialGC",
					"-javaagent:" + agent, "-cp", System.getProperty("java.class.path")));
			command.addAll(options);
			command.add(main.getName());
			command.addAll(Arrays.asList(arguments));
			final Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
			final List<Section> sections = new ArrayList<>();
			final StringBuilder said = new StringBuilder();
			try (BufferedReader reader = new BufferedReader(
					new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
				for (String line = reader.readLine(); line != null; line = reader.readLine()) {
					if (line.startsWith("SECTION ")) {
						sections.add(new Section(line.substring(8)));
					}
					else if (line.startsWith("EXECUTED ")) {
						final String[] parts = line.split(" ");
						final Section section = sections.get(sections.size() - 1);
						section.costs.put(parts[2], Long.parseLong(parts[1]));
						section.total += Long.parseLong(parts[1]);
					}
					else {
						said.append(line).append('\n');
					}
				}
			}
			if (process.waitFor() != 0) {
				throw new IllegalStateException(main.getName() + " failed:\n" + said);
			}
			return sections;
		}
		finally {
			Files.delete(agent);
		}
	}

	/**
	 * The methods that take at least this share of a section and that the Android app does not compile when it is
	 * installed, as the lines its profile should have: only the lines with an H are compiled.
	 *
	 * @param notInTheApp the packages and classes, as in the profile, that only the tests or the desktop have
	 */
	public static List<String> notCompiledAhead(final List<Section> sections, final double share,
			final String... notInTheApp) throws IOException {
		final Path inProject = Path.of("android", "baseline-prof.txt");
		final Set<String> compiled = new HashSet<>();
		for (final String line : Files.readAllLines(
				Files.exists(inProject) ? inProject : Path.of("..").resolve(inProject))) {
			if (line.startsWith("H")) {
				compiled.add(line.substring(line.indexOf('L')));
			}
		}
		final Map<String, String> missing = new TreeMap<>();
		for (final Section section : sections) {
			for (final Map.Entry<String, Long> entry : section.costs.entrySet()) {
				final String method = entry.getKey();
				if ((entry.getValue() >= (section.total * share)) && !compiled.contains(method)
						&& Arrays.stream(notInTheApp).noneMatch(method.substring(1)::startsWith)) {
					missing.merge("HP" + method, String.format(Locale.ROOT, "%.2f %% of %s",
							(100.0 * entry.getValue()) / section.total, section.name), (a, b) -> a + ", " + b);
				}
			}
		}
		final List<String> lines = new ArrayList<>();
		missing.forEach((line, where) -> lines.add(line + "   " + where));
		return lines;
	}

	/** Forgets what was executed so far, as the loading of what is to be counted. */
	public static synchronized void forget() {
		Arrays.fill(COST, 0);
	}

	/** Gives what was executed since the last call to the program that started this one. */
	public static synchronized void section(final String name) {
		final StringBuilder text = new StringBuilder("SECTION ").append(name).append('\n');
		for (int i = 0; i < METHODS.size(); i++) {
			if (COST[i] != 0) {
				text.append("EXECUTED ").append(COST[i]).append(' ').append(METHODS.get(i)).append('\n');
			}
		}
		System.out.print(text);
		System.out.flush();
		forget();
	}

	/** Called by the code that is counted. */
	public static void add(final int cost, final int method) {
		COST[method] += cost;
	}

	public static void premain(final String arguments, final Instrumentation instrumentation) {
		instrumentation.addTransformer(new ClassFileTransformer() {
			@Override
			public byte[] transform(final ClassLoader loader, final String name, final Class<?> redefined,
					final ProtectionDomain domain, final byte[] file) {
				if ((loader != ClassLoader.getSystemClassLoader()) || (redefined != null)
						|| name.startsWith("org/objectweb/asm/") || isOfATest(domain)) {
					return null;
				}
				return counted(name, file);
			}
		});
	}

	private static boolean isOfATest(final ProtectionDomain domain) {
		return domain.getCodeSource().getLocation().getPath().endsWith("/test/");
	}

	private static synchronized byte[] counted(final String owner, final byte[] file) {
		final ClassReader reader = new ClassReader(file);
		final ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
		reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
			@Override
			public MethodVisitor visitMethod(final int access, final String name, final String descriptor,
					final String signature, final String[] exceptions) {
				METHODS.add("L" + owner + ";->" + name + descriptor);
				return new Counting(super.visitMethod(access, name, descriptor, signature, exceptions),
						METHODS.size() - 1);
			}
		}, 0);
		return writer.toByteArray();
	}

	/** Adds up the instructions up to the next place the code may come to or leave, and counts them there. */
	private static final class Counting extends MethodVisitor {
		private final int method;
		private int cost = CALL;

		private Counting(final MethodVisitor next, final int method) {
			super(Opcodes.ASM9, next);
			this.method = method;
		}

		private void count() {
			if (this.cost > 0) {
				super.visitLdcInsn(this.cost);
				super.visitLdcInsn(this.method);
				super.visitMethodInsn(Opcodes.INVOKESTATIC, "com/etheller/warsmash/testing/ExecutedCode", "add", "(II)V",
						false);
				this.cost = 0;
			}
		}

		@Override
		public void visitLabel(final Label label) {
			count();
			super.visitLabel(label);
		}

		@Override
		public void visitInsn(final int opcode) {
			this.cost++;
			if (((opcode >= Opcodes.IRETURN) && (opcode <= Opcodes.RETURN)) || (opcode == Opcodes.ATHROW)) {
				count();
			}
			super.visitInsn(opcode);
		}

		@Override
		public void visitJumpInsn(final int opcode, final Label label) {
			this.cost++;
			count();
			super.visitJumpInsn(opcode, label);
		}

		@Override
		public void visitTableSwitchInsn(final int min, final int max, final Label other, final Label... labels) {
			this.cost++;
			count();
			super.visitTableSwitchInsn(min, max, other, labels);
		}

		@Override
		public void visitLookupSwitchInsn(final Label other, final int[] keys, final Label[] labels) {
			this.cost++;
			count();
			super.visitLookupSwitchInsn(other, keys, labels);
		}

		@Override
		public void visitMethodInsn(final int opcode, final String owner, final String name, final String descriptor,
				final boolean ofInterface) {
			this.cost += CALL;
			super.visitMethodInsn(opcode, owner, name, descriptor, ofInterface);
		}

		@Override
		public void visitInvokeDynamicInsn(final String name, final String descriptor, final Handle handle,
				final Object... arguments) {
			this.cost += CALL;
			super.visitInvokeDynamicInsn(name, descriptor, handle, arguments);
		}

		@Override
		public void visitVarInsn(final int opcode, final int variable) {
			this.cost++;
			super.visitVarInsn(opcode, variable);
		}

		@Override
		public void visitIincInsn(final int variable, final int increment) {
			this.cost++;
			super.visitIincInsn(variable, increment);
		}

		@Override
		public void visitFieldInsn(final int opcode, final String owner, final String name, final String descriptor) {
			this.cost++;
			super.visitFieldInsn(opcode, owner, name, descriptor);
		}

		@Override
		public void visitTypeInsn(final int opcode, final String type) {
			this.cost++;
			super.visitTypeInsn(opcode, type);
		}

		@Override
		public void visitIntInsn(final int opcode, final int operand) {
			this.cost++;
			super.visitIntInsn(opcode, operand);
		}

		@Override
		public void visitLdcInsn(final Object value) {
			this.cost++;
			super.visitLdcInsn(value);
		}
	}
}
