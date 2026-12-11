/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.translation

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.minimessage.translation.Argument
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.kyori.adventure.translation.GlobalTranslator
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.Locale
import java.util.Properties
import java.util.logging.Logger
import kotlin.test.assertEquals

class TranslationsTest {
    @TempDir
    lateinit var directory: File

    private var translations: Translations? = null

    @AfterEach
    fun tearDown() {
        translations?.unload()
    }

    @Test
    @DisplayName("Text follows the player's language, and other languages use the default")
    fun followsLocale() {
        load()
        assertEquals("すごい手綱", text(Locale.JAPAN))
        assertEquals("Sugoi Tazuna", text(Locale.US))
        assertEquals("Sugoi Tazuna", text(Locale.UK))
        assertEquals("すごい手綱", text(Locale.FRANCE))
        assertEquals("すごい手綱", text(Locale.ROOT))
    }

    @Test
    @DisplayName("The default language can be changed, and an unknown one is replaced")
    fun defaultLocale() {
        load("en_US")
        assertEquals("Sugoi Tazuna", text(Locale.FRANCE))
        translations?.unload()
        load("xx_XX")
        assertEquals("すごい手綱", text(Locale.FRANCE))
    }

    @Test
    @DisplayName("Files in the plugin folder override single keys and add languages")
    fun overrides() {
        directory.resolve("en_US.properties").writeText("tazuna.item.name=<red>Magic Lead")
        directory.resolve("fr_FR.properties").writeText("tazuna.item.name=Laisse")
        // 壊れたファイルや名前の違うファイルは、ほかの翻訳に影響しない
        directory.resolve("ja_JP.properties").writeText("tazuna.item.name=\\uZZZZ")
        directory.resolve("messages.properties").writeText("tazuna.item.name=x")
        load()
        assertEquals("Magic Lead", text(Locale.US))
        assertEquals("This animal is already on a lead.", text(Locale.US, "tazuna.refusal.already_leashed"))
        assertEquals("Laisse", text(Locale.FRANCE))
        assertEquals("この動物は、もうつながれています。", text(Locale.FRANCE, "tazuna.refusal.already_leashed"))
        assertEquals("すごい手綱", text(Locale.JAPAN))
    }

    @Test
    @DisplayName("Arguments and colours are applied")
    fun argumentsAndColours() {
        load()
        val message =
            Component.translatable("tazuna.command.give.success", Argument.string("player", "<red>Alice"), Argument.numeric("amount", 3))
        assertEquals("Gave 3 Sugoi Tazuna to <red>Alice.", plain(GlobalTranslator.render(message, Locale.US)))
        assertEquals(NamedTextColor.RED, GlobalTranslator.render(Component.translatable("tazuna.refusal.not_target"), Locale.US).color())
    }

    @Test
    @DisplayName("Both languages have exactly the keys used in code")
    fun keysAreConsistent() {
        val used =
            File("src/main/kotlin")
                .walk()
                .filter { it.extension == "kt" }
                .flatMap { KEY.findAll(it.readText()).map { match -> match.groupValues[1] } }
                // 権限は翻訳キーではない
                .filterNot { it == "tazuna.command.give" }
                .toSet()
        assertEquals(used, keys("ja_JP"))
        assertEquals(used, keys("en_US"))
    }

    private fun load(defaultLocale: String = "ja_JP") {
        translations = Translations(directory, defaultLocale, Logger.getAnonymousLogger()).also { it.load() }
    }

    private fun keys(name: String): Set<String> =
        Properties().apply { load(checkNotNull(Translations::class.java.getResourceAsStream("/translate/$name.properties")).reader()) }.stringPropertyNames()

    private fun text(
        locale: Locale,
        key: String = "tazuna.item.name",
    ) = plain(GlobalTranslator.render(Component.translatable(key), locale))

    private fun plain(component: Component) = PlainTextComponentSerializer.plainText().serialize(component)

    private companion object {
        val KEY = Regex("\"(tazuna\\.[a-z0-9_]+\\.[a-z0-9_.]+)\"")
    }
}
