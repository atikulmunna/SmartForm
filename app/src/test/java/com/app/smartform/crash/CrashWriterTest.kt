package com.app.smartform.crash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CrashWriterTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val passedOn = mutableListOf<Throwable>()

    private fun crash(file: File, error: Throwable) =
        CrashWriter(file, "SmartForm 2.0, Android 16, Test Phone") { _, e -> passedOn += e }
            .uncaughtException(Thread.currentThread(), error)

    @Test
    fun crash_isWrittenDown_andPassedOnToAndroid() {
        val file = File(folder.root, "crash.txt")
        val error = IllegalStateException("camera gone", RuntimeException("the real cause"))
        crash(file, error)
        val report = file.readText()
        assertTrue(report.startsWith("SmartForm 2.0, Android 16, Test Phone\n"))
        for (part in listOf("camera gone", "the real cause", "CrashWriterTest")) assertTrue(part, part in report)
        assertEquals(listOf<Throwable>(error), passedOn)
    }

    @Test
    fun reportThatCannotBeWritten_doesNotHideTheCrash() {
        val error = IllegalStateException()
        crash(File(folder.root, "no such folder/crash.txt"), error)
        assertEquals(listOf<Throwable>(error), passedOn)
    }

    @Test
    fun endlessRecursion_staysShortEnoughToShare() {
        val file = File(folder.root, "crash.txt")
        fun forever(n: Int): Int = forever(n + 1) + 1
        crash(file, runCatching { forever(0) }.exceptionOrNull()!!)
        val report = file.readText()
        assertTrue("${report.length} characters", report.length < 13_000)
        assertTrue("StackOverflowError" in report && report.trimEnd().endsWith("(shortened)"))
    }
}
