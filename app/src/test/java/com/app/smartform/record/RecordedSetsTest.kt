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

    @Test
    fun everyRecordedSet_countsTheSame_onASlowerPhone() {
        // Leaves out frames: about 15, 10 and 7 per second instead of 30, starting at each possible one.
        val wrong = RecordedSetFile.all().flatMap { (name, set) ->
            listOf(2, 3, 4).flatMap { every ->
                (0 until every).mapNotNull { first ->
                    val counted = set.replay(every, first).reps
                    "$name, 1 of $every frames from $first: did ${set.reps}, counted $counted".takeIf { counted != set.reps }
                }
            }
        }
        assertTrue(wrong.joinToString("\n", prefix = "\n"), wrong.isEmpty())
    }
}
