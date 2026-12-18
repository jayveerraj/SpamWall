package com.jayveerraj.spamwall.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every list published in the repository's `lists/` folder must parse without a single bad line. */
class PublishedListsTest {
    @Test
    fun `published lists are valid`() {
        val files = File("../lists").listFiles { f -> f.extension == "csv" }.orEmpty()
        assertTrue("no lists found in ${File("../lists").absolutePath}", files.isNotEmpty())
        for (file in files) {
            val result = file.bufferedReader().useLines { RuleListParser.parse(it) }
            assertEquals("invalid lines in ${file.name}", 0, result.skipped)
            assertTrue("${file.name} has no rules", result.rules.isNotEmpty())
        }
    }
}
