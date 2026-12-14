package io.github.magnusencoded.stationtostation.screenshot

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ScreenshotCoverageTest {

    private val productionDestinations = listOf(
        "splash",
        "timeline",
        "exchange",
        "friend",
        "import",
        "event",
        "search",
        "friends",
        "setlists",
        "confirm",
        "settings",
        "handover",
        "programme",
    )

    private fun goldenDir(): File =
        listOf(
            File("src/test/snapshots/images"),
            File("app/src/test/snapshots/images"),
        ).firstOrNull { it.isDirectory }
            ?: error("Golden directory src/test/snapshots/images not found from ${File("").absolutePath}")

    @Test
    fun `every production AppNavigation destination has at least one non-empty golden`() {
        val dir = goldenDir()
        val pngs = dir.listFiles { f -> f.isFile && f.extension == "png" }.orEmpty()
        assertTrue("No golden PNGs found in ${dir.path}", pngs.isNotEmpty())

        for (destination in productionDestinations) {
            val matching = pngs.filter { it.name.startsWith("${destination}_") }
            assertTrue(
                "Missing golden PNG for production destination '$destination' in ${dir.path}",
                matching.isNotEmpty(),
            )
            for (file in matching) {
                assertTrue("Golden PNG ${file.name} is empty", file.length() > 0L)
            }
        }

        val debugGoldens = pngs.filter { it.name.startsWith("bleprobe_") }
        assertTrue(
            "Debug-only destination bleprobe must not have golden PNGs: ${debugGoldens.map { it.name }}",
            debugGoldens.isEmpty(),
        )
    }
}
