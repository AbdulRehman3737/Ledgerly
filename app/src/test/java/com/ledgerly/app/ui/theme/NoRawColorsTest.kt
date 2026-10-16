package com.ledgerly.app.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every UI color must come from the theme tokens so light and dark stay designed as a pair
 * (spec C9). Fails on raw hex Color literals anywhere under ui except ui/theme.
 */
class NoRawColorsTest {

    private val pattern = Regex("\\bColor\\(0x")

    @Test
    fun `no raw color literals outside the theme`() {
        val root = listOf(File("src/main/java/com/ledgerly/app/ui"), File("app/src/main/java/com/ledgerly/app/ui"))
            .first { it.exists() }
        val offenders = mutableListOf<String>()
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && !it.path.replace('\\', '/').contains("/ui/theme/") }
            .forEach { file ->
                file.readLines().forEachIndexed { i, line ->
                    if (pattern.containsMatchIn(line)) offenders += file.name + ":" + (i + 1)
                }
            }
        assertTrue("Raw colors outside ui/theme: " + offenders, offenders.isEmpty())
    }
}
