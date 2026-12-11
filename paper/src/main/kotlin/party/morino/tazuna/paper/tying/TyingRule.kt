/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.tying

import org.bukkit.entity.EntityType
import party.morino.tazuna.paper.config.model.TazunaConfig
import java.util.UUID

/**
 * 「すごい手綱」で動物をつないでよいかの判定
 */
object TyingRule {
    /**
     * つなげない理由を返す
     *
     * @param type 動物の種類
     * @param owner 動物を手なずけたプレイヤー (いなければ null)
     * @param player つなごうとしているプレイヤー
     * @param serverName このサーバーの名前 (まだ分からなければ null)
     * @param config 設定
     * @return プレイヤーに見せる理由の翻訳キー。つないでよい場合は null
     */
    fun refusal(
        type: EntityType,
        owner: UUID?,
        player: UUID,
        serverName: String?,
        config: TazunaConfig,
    ): String? =
        when {
            type !in config.targetTypes -> "tazuna.refusal.not_target"
            config.destination == null || config.destination == serverName -> "tazuna.refusal.no_destination"
            serverName == null -> "tazuna.refusal.not_ready"
            owner != null && owner != player -> "tazuna.refusal.not_owner"
            else -> null
        }
}
