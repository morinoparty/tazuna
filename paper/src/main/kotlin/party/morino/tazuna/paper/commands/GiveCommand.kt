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
import org.bukkit.entity.Player
import org.incendo.cloud.bukkit.parser.PlayerParser
import org.incendo.cloud.paper.PaperCommandManager
import org.incendo.cloud.parser.standard.IntegerParser
import party.morino.tazuna.paper.item.SugoiTazuna
import party.morino.tazuna.paper.translation.Translations.Companion.sendTranslated

/**
 * 「すごい手綱」を渡すコマンド `/tazuna give <player> [amount]`
 */
class GiveCommand(
    private val commandManager: PaperCommandManager<CommandSourceStack>,
) {
    /** コマンドを登録する */
    fun register() {
        commandManager.command(
            commandManager
                .commandBuilder("tazuna")
                .literal("give")
                .permission("tazuna.command.give")
                .required("player", PlayerParser.playerParser())
                .optional("amount", IntegerParser.integerParser(1, MAX_AMOUNT))
                .handler { context ->
                    val player = context.get<Player>("player")
                    val amount = context.getOrDefault("amount", 1)
                    // 持ち物に入りきらない分は足元に落ちる
                    player.give(SugoiTazuna.create(player.locale(), amount))
                    context.sender().sender.sendTranslated(
                        "tazuna.command.give.success",
                        Argument.string("player", player.name),
                        Argument.numeric("amount", amount),
                    )
                },
        )
    }

    private companion object {
        /** リードの最大スタック数 */
        const val MAX_AMOUNT = 64
    }
}
