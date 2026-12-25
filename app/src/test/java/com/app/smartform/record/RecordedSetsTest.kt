package com.app.smartform.record

import com.app.smartform.testing.RecordedSetFile
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sets done in front of a real phone. To add one, see recordings/README.md in the test resources. */
class RecordedSetsTest {

    @Test
    fun everyRecordedSet_countsTheRepsThatWereDone() {
        val wrong = RecordedSetFile.all().mapNotNull { (name, set) ->
            val counted = set.replay().reps
            "$name: did ${set.reps}, counted $counted".takeIf { counted != set.reps }
        }
        assertTrue(wrong.joinToString("\n", prefix = "\n"), wrong.isEmpty())
    }
}
