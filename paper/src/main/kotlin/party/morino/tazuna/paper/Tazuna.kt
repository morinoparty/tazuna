/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper

import com.github.shynixn.mccoroutine.bukkit.SuspendingJavaPlugin
import com.typesafe.config.ConfigException
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.context.GlobalContext
import org.koin.core.context.GlobalContext.getOrNull
import org.koin.dsl.module
import party.morino.tazuna.paper.config.ConfigLoader
import party.morino.tazuna.paper.config.model.TazunaConfig
import party.morino.tazuna.paper.listeners.ItemLanguageListener
import party.morino.tazuna.paper.listeners.TyingListener
import party.morino.tazuna.paper.network.ServerName
import party.morino.tazuna.paper.transfer.AnimalStore
import party.morino.tazuna.paper.transfer.ArrivalService
import party.morino.tazuna.paper.transfer.DepartureService
import party.morino.tazuna.paper.translation.Translations

open class Tazuna :
    SuspendingJavaPlugin(),
    KoinComponent {
    // 設定の誤りで起動をやめた場合は、停止時に片付けるものがない
    private var started = false

    override suspend fun onEnableAsync() {
        val config = loadConfig()
        if (config == null) {
            server.pluginManager.disablePlugin(this)
            return
        }
        setupKoin(config)
        get<Translations>().load()
        get<ServerName>().registerChannels()
        listOf(get<ServerName>(), TyingListener(), ItemLanguageListener(), get<DepartureService>())
            .forEach { server.pluginManager.registerEvents(it, this) }
        get<ArrivalService>().start()
        started = true
        logger.info("${pluginMeta.name} v${pluginMeta.version} has been enabled! Destination: ${config.destination ?: "none"}")
    }

    override suspend fun onDisableAsync() {
        if (!started) return
        // メインスレッドを待つ処理を先に解いてから、データベースの処理が終わるのを待つ
        get<ArrivalService>().stop()
        get<AnimalStore>().shutdown()
        // ワールドの保存より前に実行されるため、ここで戻した動物も保存される
        get<DepartureService>().finishAll()
        get<Translations>().unload()
        logger.info("${pluginMeta.name} has been disabled!")
    }

    /**
     * config.conf を読み込む。なければ既定のファイルを書き出す
     *
     * @return 読み込んだ設定。誤りがある場合は、原因を記録して null を返す
     */
    private fun loadConfig(): TazunaConfig? {
        val file = dataFolder.resolve(CONFIG_FILE)
        if (!file.exists()) saveResource(CONFIG_FILE, false)
        return try {
            ConfigLoader.load(file)
        } catch (e: ConfigException) {
            logger.severe("$CONFIG_FILE is invalid: ${e.message}")
            null
        } catch (e: IllegalArgumentException) {
            logger.severe("$CONFIG_FILE is invalid: ${e.message}")
            null
        }
    }

    /**
     * Koin DI コンテナの初期化
     * テスト環境では既に初期化済みの場合があるため、モジュールの追加だけを行う
     */
    private fun setupKoin(config: TazunaConfig) {
        val appModule =
            module {
                single<Tazuna> { this@Tazuna }
                single<TazunaConfig> { config }
                single { Translations(dataFolder.resolve("translate"), config.defaultLocale, this@Tazuna.logger) }
                single { ServerName() }
                single { AnimalStore() }
                single { DepartureService() }
                single { ArrivalService() }
            }
        if (getOrNull() == null) GlobalContext.startKoin {}
        GlobalContext.loadKoinModules(appModule)
    }

    private companion object {
        const val CONFIG_FILE = "config.conf"
    }
}
