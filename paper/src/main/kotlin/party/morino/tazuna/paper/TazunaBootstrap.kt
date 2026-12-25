/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper

import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.plugin.bootstrap.BootstrapContext
import io.papermc.paper.plugin.bootstrap.PluginBootstrap
import io.papermc.paper.plugin.bootstrap.PluginProviderContext
import org.bukkit.plugin.java.JavaPlugin
import org.incendo.cloud.execution.ExecutionCoordinator
import org.incendo.cloud.paper.PaperCommandManager
import party.morino.tazuna.paper.commands.GiveCommand
import party.morino.tazuna.paper.commands.ReloadCommand
import party.morino.tazuna.paper.compat.MoripaBallEnchantments

@Suppress("unused", "UnstableApiUsage")
class TazunaBootstrap : PluginBootstrap {

    /** Cloud の Brigadier 連携が使える（Minecraft 26.1-26.3）かどうか。使えないときは有効化時に Bukkit のコマンドマップへ登録する */
    private var brigadierSupported = true

    override fun bootstrap(context: BootstrapContext) {
        brigadierSupported = hasNmsArgumentTypeRegistry()
        if (brigadierSupported) {
            val commandManager: PaperCommandManager<CommandSourceStack> =
                PaperCommandManager
                    .builder()
                    // アイテムを渡す処理はメインスレッドで行う必要がある
                    .executionCoordinator(ExecutionCoordinator.simpleCoordinator())
                    .buildBootstrapped(context)
            GiveCommand(commandManager).register()
            ReloadCommand(commandManager).register()
        } else {
            context.logger.warn(
                "This server has no Brigadier argument type registry that Cloud supports. " +
                    "Commands will be registered through the Bukkit command map instead.",
            )
        }
        MoripaBallEnchantments.register(context)
    }

    override fun createPlugin(context: PluginProviderContext): JavaPlugin = Tazuna(registerLegacyCommands = !brigadierSupported)

    /**
     * cloud-paper の Brigadier 連携が参照する NMS クラスがサーバーにあるかを調べる
     *
     * cloud-paper 2.0.1 は Minecraft 26.4 で削除された ArgumentTypeInfos を `PaperCommandManager` の初期化時に参照し、
     * クラスが無いと有効化に失敗する。そのため、マネージャーを作る前にクラスの有無を確かめる。
     */
    // TODO: cloud-minecraft が 26.4 に対応したら (https://github.com/Incendo/cloud-minecraft/pull/175)、
    //  このチェックと Bukkit のコマンドマップへの登録 (Tazuna.registerLegacyCommands, BukkitCommandSourceStack) を削除する
    private fun hasNmsArgumentTypeRegistry(): Boolean =
        runCatching {
            Class.forName(NMS_ARGUMENT_TYPE_REGISTRY, false, CommandSourceStack::class.java.classLoader)
        }.isSuccess

    private companion object {
        const val NMS_ARGUMENT_TYPE_REGISTRY = "net.minecraft.commands.synchronization.ArgumentTypeInfos"
    }
}
