package com.app.smartform.testing

import org.junit.Assert.fail

/**
 * Runs a test that describes correct behaviour the app doesn't have yet.
 *
 * It passes only while [body] fails with [symptom] in the message, so the suite stays green
 * while proving the bug is real. Once the bug is fixed this fails, as a reminder to
 * remove the wrapper and let the test guard the fix.
 *
 * @param task the matching entry in V2_TASKS.md.
 */
fun knownBug(task: String, symptom: String, body: () -> Unit) {
    val error = try {
        body()
        null
    } catch (e: AssertionError) {
        e
    }
    when {
        error == null ->
            fail("Task $task looks fixed. Remove the knownBug wrapper from this test.")
        symptom !in error.message.orEmpty() ->
            fail("Task $task fails differently than recorded. Expected \"$symptom\", got: ${error.message}")
    }
}
