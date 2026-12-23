/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.commands

import io.papermc.paper.command.brigadier.CommandSourceStack
import net.kyori.adventure.text.minimessage.translation.Argument
import org.incendo.cloud.CommandManager
import org.koin.core.context.GlobalContext
import party.morino.tazuna.paper.Tazuna
import party.morino.tazuna.paper.translation.Translations.Companion.sendTranslated

/**
 * config.conf と翻訳を読み込み直すコマンド `/tazuna reload`
 */
class ReloadCommand(
    private val commandManager: CommandManager<CommandSourceStack>,
) {
    /** コマンドを登録する */
    fun register() {
        commandManager.command(
            commandManager
                .commandBuilder("tazuna")
                .literal("reload")
                .permission("tazuna.command.reload")
                .handler { context ->
                    val sender = context.sender().sender
                    // 設定の誤りで有効化できなかったサーバーにも、コマンドだけは登録されている。翻訳もまだ使えない
                    val plugin = GlobalContext.getOrNull()?.getOrNull<Tazuna>()
                    if (plugin == null) {
                        sender.sendRichMessage("<red>Tazuna is not enabled. Fix config.conf and restart the server.</red>")
                        return@handler
                    }
                    plugin
                        .reload()
                        .onSuccess { needsRestart ->
                            sender.sendTranslated("tazuna.command.reload.success")
                            if (needsRestart) sender.sendTranslated("tazuna.command.reload.database")
                        }.onFailure {
                            sender.sendTranslated("tazuna.command.reload.failed", Argument.string("reason", it.message.orEmpty()))
                        }
                },
        )
    }
}
