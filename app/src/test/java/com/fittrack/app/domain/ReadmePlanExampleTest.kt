package com.fittrack.app.domain

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The example of the README is a plan that the app accepts.
 *
 * The README shows the format of a plan file. An example that the parser refuses would send a
 * user who copies it to the file picker into a validation error, so the example is parsed by the
 * same parser that an import uses.
 */
class ReadmePlanExampleTest {

    @Test
    fun theExampleOfTheReadmeIsAPlanThatTheAppAccepts() {
        val readme = readmeFile().readText()
        val example = readme.substringAfter("```json").substringBefore("```").trim()

        val result = WorkoutPlanJson.parse(example)

        assertTrue(
            "the example of the README has to be a valid plan, but it was: $result",
            result is WorkoutPlanParseResult.Valid
        )
    }

    /** The README above the module directory of the app. */
    private fun readmeFile(): File {
        var directory = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (true) {
            val candidate = File(directory, "README.md")
            if (candidate.isFile) return candidate
            directory = directory.parentFile
                ?: error("README.md was not found above ${System.getProperty("user.dir")}")
        }
    }
}
