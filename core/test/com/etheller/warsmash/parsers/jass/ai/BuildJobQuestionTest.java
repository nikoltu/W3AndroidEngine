package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** Whether a worker is on its way to build is asked thousands of times a second, so the question leaves no garbage. */
class BuildJobQuestionTest {
	private static final int QUESTIONS = 300;

	private static long allocated() {
		return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean())
				.getThreadAllocatedBytes(Thread.currentThread().getId());
	}

	@Test
	void theQuestionAllocatesNothing() {
		final AIController ai = TestObjects.allocate(AIController.class);
		final ArrayList<AIBuildJob> jobs = new ArrayList<>();
		TestObjects.set(ai, "buildJobs", jobs);
		final CUnit worker = TestObjects.allocate(CUnit.class);
		final CUnit other = TestObjects.allocate(CUnit.class);
		final AIBuildJob job = TestObjects.allocate(AIBuildJob.class);
		TestObjects.set(job, "worker", worker);
		jobs.add(job);
		assertTrue(ai.isBuildJobWorker(worker));
		assertFalse(ai.isBuildJobWorker(other));
		allocated();
		final long before = allocated();
		for (int i = 0; i < QUESTIONS; i++) {
			ai.isBuildJobWorker(other);
		}
		final long bytes = allocated() - before;
		assertTrue(bytes < (QUESTIONS * 8), bytes + " bytes");
	}
}
