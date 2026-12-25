/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.kyori.adventure.translation.GlobalTranslator
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.koin.core.context.GlobalContext
import party.morino.tazuna.paper.config.model.TazunaConfig
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@ExtendWith(TazunaTest::class)
class ReloadTest {
    private val folder = TazunaTest.plugin.dataFolder
    private val file = folder.resolve("config.conf")
    private val config: TazunaConfig get() = GlobalContext.get().get()

    @Test
    @DisplayName("Reload applies the config and translations, and keeps them when the config is broken")
    fun reload() {
        val original = file.readText()
        val database = config.database

        file.writeText("$original\nrestore-moripa-ball = false\ndefault-locale = en_US")
        folder.resolve("translate").mkdirs()
        folder.resolve("translate/en_US.properties").writeText("tazuna.moripa_ball.empty=Changed")
        assertEquals(false, TazunaTest.plugin.reload().getOrThrow())
        assertEquals(false, config.restoreMoripaBall)
        // 翻訳のない言語には、新しい default-locale の、新しい文章を表示する
        assertEquals("Changed", text())

        file.writeText("$original\nrestore-moripa-ball = maybe")
        folder.resolve("translate/en_US.properties").delete()
        assertTrue(TazunaTest.plugin.reload().isFailure)
        assertEquals(false, config.restoreMoripaBall)
        assertEquals("Changed", text())

        // 接続先は変えずに、何度読み込み直しても再起動が必要なことを知らせる
        file.writeText("$original\ndatabase.user = other")
        repeat(2) { assertEquals(true, TazunaTest.plugin.reload().getOrThrow()) }
        assertEquals(database, config.database)
        assertEquals(true, config.restoreMoripaBall)
    }

    private fun text() =
        PlainTextComponentSerializer.plainText().serialize(
            GlobalTranslator.render(Component.translatable("tazuna.moripa_ball.empty"), Locale.FRANCE),
        )
}
