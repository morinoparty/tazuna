/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.listeners

import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityPickupItemEvent
import party.morino.tazuna.paper.item.SugoiTazuna

/**
 * 拾われた「すごい手綱」の名前と説明を、拾ったプレイヤーの言語に書き直す
 *
 * 外れたリードから落ちたアイテムは既定の言語で書かれている。同じ言語にそろえないと、持っているアイテムと重ならない。
 */
class ItemLanguageListener : Listener {
    /** プレイヤーが拾ったアイテムを書き直す */
    @EventHandler(ignoreCancelled = true)
    fun onPickup(event: EntityPickupItemEvent) {
        val player = event.entity as? Player ?: return
        val item = event.item.itemStack
        if (!SugoiTazuna.isItem(item)) return
        SugoiTazuna.localize(item, player.locale())
        event.item.itemStack = item
    }
}
