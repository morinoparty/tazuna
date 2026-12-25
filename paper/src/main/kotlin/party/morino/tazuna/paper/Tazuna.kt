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
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.command.CommandSender
import org.incendo.cloud.CommandManager
import org.incendo.cloud.SenderMapper
import org.incendo.cloud.execution.ExecutionCoordinator
import org.incendo.cloud.paper.LegacyPaperCommandManager
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.context.GlobalContext
import org.koin.core.context.GlobalContext.getOrNull
import org.koin.dsl.module
import party.morino.tazuna.paper.commands.BukkitCommandSourceStack
import party.morino.tazuna.paper.commands.GiveCommand
import party.morino.tazuna.paper.commands.ReloadCommand
import party.morino.tazuna.paper.compat.MoripaBallLanding
import party.morino.tazuna.paper.compat.MoripaBallListener
import party.morino.tazuna.paper.config.ConfigLoader
import party.morino.tazuna.paper.config.model.TazunaConfig
import party.morino.tazuna.paper.listeners.TyingListener
import party.morino.tazuna.paper.network.ServerName
import party.morino.tazuna.paper.transfer.AnimalStore
import party.morino.tazuna.paper.transfer.ArrivalService
import party.morino.tazuna.paper.transfer.DepartureService
import party.morino.tazuna.paper.translation.Translations

/**
 * @property registerLegacyCommands Cloud の Brigadier 連携が使えないサーバー（Minecraft 26.4 以降）で、
 *  コマンドを Bukkit のコマンドマップに登録するかどうか（[TazunaBootstrap] が決める）
 */
open class Tazuna(
    private val registerLegacyCommands: Boolean = false,
) : SuspendingJavaPlugin(),
    KoinComponent {
    // 設定の誤りで起動をやめた場合は、停止時に片付けるものがない
    private var started = false

    override suspend fun onEnableAsync() {
        // 中断する前（メインスレッドで有効化している間）に登録する
        if (registerLegacyCommands) {
            val commandManager = createLegacyCommandManager()
            GiveCommand(commandManager).register()
            ReloadCommand(commandManager).register()
        }
        val config = loadConfig().getOrNull()
        if (config == null) {
            server.pluginManager.disablePlugin(this)
            return
        }
        setupKoin(config)
        get<Translations>().load()
        get<ServerName>().registerChannels()
        listOf(get<ServerName>(), TyingListener(), MoripaBallListener(), MoripaBallLanding(), get<DepartureService>())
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
     * @return 読み込んだ設定。誤りがある場合は、原因を記録して失敗を返す
     */
    private fun loadConfig(): Result<TazunaConfig> {
        val file = dataFolder.resolve(CONFIG_FILE)
        if (!file.exists()) saveResource(CONFIG_FILE, false)
        return try {
            Result.success(ConfigLoader.load(file))
        } catch (e: ConfigException) {
            invalidConfig(e)
        } catch (e: IllegalArgumentException) {
            invalidConfig(e)
        }
    }

    private fun invalidConfig(cause: Exception): Result<TazunaConfig> {
        logger.severe("$CONFIG_FILE is invalid: ${cause.message}")
        return Result.failure(cause)
    }

    /**
     * config.conf と翻訳を読み込み直す。config.conf に誤りがある場合は、どちらも今のまま変えない
     *
     * 接続中のデータベースは切り替えられないため、起動したときの設定を使い続ける。
     *
     * @return データベースの設定が起動したときから変わっていて、再起動が必要なら true
     */
    fun reload(): Result<Boolean> =
        loadConfig().map { loaded ->
            val database = get<TazunaConfig>().database
            GlobalContext.get().declare(loaded.copy(database = database))
            get<Translations>().load()
            loaded.database != database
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
                single { Translations(dataFolder.resolve("translate"), { get<TazunaConfig>().defaultLocale }, this@Tazuna.logger) }
                single { ServerName() }
                single { AnimalStore() }
                single { DepartureService() }
                single { ArrivalService() }
            }
        if (getOrNull() == null) GlobalContext.startKoin {}
        GlobalContext.loadKoinModules(appModule)
    }

    /**
     * Bukkit のコマンドマップにコマンドを登録する Cloud のマネージャーを作る
     *
     * コマンドの実装は [CommandSourceStack] を受け取るため、送信者は [BukkitCommandSourceStack] で包む。
     * Brigadier の連携（registerBrigadier）は cloud-paper が 26.4 で失敗する部分なので使わない。
     * TODO: cloud-minecraft が 26.4 に対応したら (https://github.com/Incendo/cloud-minecraft/pull/175) 削除する
     */
    @Suppress("UnstableApiUsage")
    private fun createLegacyCommandManager(): CommandManager<CommandSourceStack> =
        LegacyPaperCommandManager(
            this,
            // アイテムを渡す処理はメインスレッドで行う必要がある
            ExecutionCoordinator.simpleCoordinator(),
            SenderMapper.create<CommandSender, CommandSourceStack>(
                { sender -> BukkitCommandSourceStack(sender) },
                { stack -> stack.sender },
            ),
        )

    private companion object {
        const val CONFIG_FILE = "config.conf"
    }
}
