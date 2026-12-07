package io.github.magnusencoded.stationtostation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * F269: a fixture that blanks vendor lines passes a parser the real PDF defeats. A
 * `████` line is allowed only when the fixture's `about` says why it was blanked
 * ("redacted because …" or "blanked because …"). The rule is in fixtures/ticket/README.md.
 */
class TicketFixtureRedactionTest {

    private val reason = Regex("(redacted|blanked) because", RegexOption.IGNORE_CASE)

    @Test
    fun everyBlankedLineHasAReasonInAbout() {
        val dir = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "fixtures/ticket") }
            .firstOrNull { it.isDirectory }
            ?: error("fixtures/ticket not found")
        val offenders = dir.listFiles().orEmpty()
            .filter { it.extension == "json" }
            .sortedBy { it.name }
            .mapNotNull { file ->
                val root = Json.parseToJsonElement(file.readText()).jsonObject
                val blanked = root["readings"]!!.jsonArray.sumOf { r ->
                    r.jsonObject["lines"]!!.jsonArray.count { it.jsonPrimitive.content.trim() == "████" }
                }
                val about = root["about"]?.jsonPrimitive?.content.orEmpty()
                if (blanked > 0 && !reason.containsMatchIn(about)) "${file.name}: $blanked blanked lines, about gives no reason" else null
            }
        assertTrue("Blanked lines without a reason:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
