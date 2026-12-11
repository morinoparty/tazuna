/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.translation

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ComponentLike
import net.kyori.adventure.text.minimessage.translation.MiniMessageTranslationStore
import net.kyori.adventure.translation.GlobalTranslator
import net.kyori.adventure.translation.Translator
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import java.io.File
import java.io.IOException
import java.io.Reader
import java.util.Locale
import java.util.Properties
import java.util.logging.Logger

/**
 * 翻訳 (MiniMessage) を Adventure の GlobalTranslator に登録する
 *
 * 同梱の translate/<locale>.properties に、[directory] の同じ名前のファイルに書かれたキーを上書きする。
 * 同梱していない言語のファイルを置くと、その言語が増える。足りないキーは既定の言語で表示される。
 */
class Translations(
    private val directory: File,
    private val defaultLocale: String,
    private val logger: Logger,
) {
    private val store = MiniMessageTranslationStore.create(Key.key("tazuna", "translations"))

    /** 翻訳を読み込んで登録する */
    fun load() {
        val added = directory.listFiles { file -> file.extension == "properties" }.orEmpty().map { it.nameWithoutExtension }
        val translations =
            (BUNDLED + added)
                .distinct()
                .associate { name -> locale(name) to (bundled(name) + overrides(name)) }
                .filterKeys { it != null }
                .mapKeys { it.key!! }
        // 国だけが違うプレイヤー (en_GB など) にも、同じ言語の翻訳を表示する
        val byLanguage = translations.entries.associate { (locale, texts) -> Locale.of(locale.language) to texts }
        (byLanguage + translations).forEach { (locale, texts) -> store.registerAll(locale, texts) }
        store.defaultLocale(
            locale(defaultLocale)?.takeIf { it in translations } ?: Locale.JAPAN.also {
                logger.warning("default-locale '$defaultLocale' has no translations, using $it. Available: ${translations.keys}")
            },
        )
        GlobalTranslator.translator().addSource(store)
    }

    /** 登録を外す */
    fun unload() {
        GlobalTranslator.translator().removeSource(store)
    }

    private fun bundled(name: String): Map<String, String> =
        javaClass.getResourceAsStream("/translate/$name.properties")?.reader()?.use(::read).orEmpty()

    /** サーバーの管理者が置いたファイルを読む。壊れていれば、そのファイルだけを無視する */
    private fun overrides(name: String): Map<String, String> {
        val file = directory.resolve("$name.properties")
        if (!file.isFile) return emptyMap()
        return try {
            if (locale(name) == null) throw IOException("the name must be like ja_JP or en")
            file.reader().use(::read)
        } catch (e: IOException) {
            emptyMap<String, String>().also { logger.warning("Ignoring $file: ${e.message}") }
        } catch (e: IllegalArgumentException) {
            emptyMap<String, String>().also { logger.warning("Ignoring $file: ${e.message}") }
        }
    }

    private fun read(reader: Reader): Map<String, String> =
        Properties().apply { load(reader) }.entries.associate { (key, text) -> key.toString() to text.toString() }

    private fun locale(name: String): Locale? = name.takeIf(LOCALE_NAME::matches)?.let(Translator::parseLocale)

    companion object {
        private val BUNDLED = listOf("ja_JP", "en_US")
        private val LOCALE_NAME = Regex("[a-z]{2,3}(_[A-Z]{2})?")

        /** [key] の翻訳を、受け取る人の言語で送る。コンソールには既定の言語で送る */
        fun CommandSender.sendTranslated(
            key: String,
            vararg args: ComponentLike,
        ) = sendMessage(translate(key, *args))

        /** [key] を、受け取る人の言語に翻訳する */
        fun CommandSender.translate(
            key: String,
            vararg args: ComponentLike,
        ): Component =
            // ROOT には翻訳がないため、既定の言語になる
            GlobalTranslator.render(Component.translatable(key, *args), (this as? Player)?.locale() ?: Locale.ROOT)
    }
}
