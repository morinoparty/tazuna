/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.config

import com.typesafe.config.ConfigException
import org.bukkit.entity.EntityType
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.io.TempDir
import party.morino.tazuna.paper.TazunaTest
import party.morino.tazuna.paper.config.model.TazunaConfig
import java.io.File
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// エンティティの種類の変換に Bukkit のレジストリが必要
@ExtendWith(TazunaTest::class)
class ConfigLoaderTest {
    @TempDir
    lateinit var directory: File

    @Test
    @DisplayName("Default file has no destination and only known target types")
    fun loadsDefaultFile() {
        val config = load(checkNotNull(javaClass.getResource("/config.conf")).readText())

        assertEquals(null, config.destination)
        assertEquals(38, config.targetTypes.size)
        assertTrue(config.restoreMoripaBall)
    }

    @Test
    @DisplayName("Balls are restored unless disabled")
    fun loadsRestoreMoripaBall() {
        val required = "$DATABASE\ntarget-entities = []"
        assertTrue(load(required).restoreMoripaBall)
        assertFalse(load("$required\nrestore-moripa-ball = false").restoreMoripaBall)

        val wrongType = assertThrows<IllegalArgumentException> { load("$required\nrestore-moripa-ball = 1") }
        assertContains(wrongType.message.orEmpty(), "restore-moripa-ball")
    }

    @Test
    @DisplayName("Written values are read")
    fun loadsValues() {
        val config = load("$DATABASE\ndestination = main\ntarget-entities = [cow, \"minecraft:wolf\"]")

        assertEquals("main", config.destination)
        assertEquals(setOf(EntityType.COW, EntityType.WOLF), config.targetTypes)
    }

    @Test
    @DisplayName("Errors name the broken key")
    fun errorsNameTheKey() {
        val unknownType = assertThrows<IllegalArgumentException> { load("$DATABASE\ntarget-entities = [cowww]") }
        assertContains(unknownType.message.orEmpty(), "target-entities")
        assertContains(unknownType.message.orEmpty(), "cowww")

        // ボートにはリードを付けられるが、動物ではない
        assertThrows<IllegalArgumentException> { load("$DATABASE\ntarget-entities = [oak_boat]") }

        val missing = assertThrows<ConfigException> { load(DATABASE) }
        assertContains(missing.message.orEmpty(), "target-entities")

        val wrongType = assertThrows<IllegalArgumentException> { load("$DATABASE\ntarget-entities = []\ndestination { a = 1 }") }
        assertContains(wrongType.message.orEmpty(), "destination")
    }

    private fun load(text: String): TazunaConfig = ConfigLoader.load(directory.resolve("config.conf").apply { writeText(text) })

    private companion object {
        const val DATABASE = """database { url = "jdbc:postgresql://localhost/tazuna", user = a, password = b }"""
    }
}
