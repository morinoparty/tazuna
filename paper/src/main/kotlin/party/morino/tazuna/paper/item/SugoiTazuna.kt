/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.item

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Entity
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataHolder
import org.bukkit.persistence.PersistentDataType

/**
 * 1 回使い切りのアイテム「すごい手綱」
 *
 * 見た目と挙動はバニラのリードのままで、PDC の印だけで区別する。
 * 同じ印を、このアイテムでつないだ動物にも付ける。
 */
object SugoiTazuna {
    /** アイテムの表示名。言語ごとに変えると重ねられなくなるため、説明とともに日本語にそろえる */
    private const val NAME = "すごい手綱"

    private val LORE =
        listOf("動物を右クリックしてつなぎ、そのままサーバーを移動すると連れて行けます。", "移動すると、なくなります。")
            .map { Component.text(it, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false) }

    private val KEY = NamespacedKey("tazuna", "sugoi_tazuna")

    /** 「すごい手綱」を [amount] 個作る */
    fun create(amount: Int = 1): ItemStack =
        ItemStack.of(Material.LEAD, amount).apply {
            editMeta {
                it.itemName(Component.text(NAME))
                it.lore(LORE)
                mark(it)
            }
        }

    /** [item] が「すごい手綱」か */
    fun isItem(item: ItemStack): Boolean = item.type == Material.LEAD && item.persistentDataContainer.has(KEY)

    /** [entity] が「すごい手綱」でつながれているか */
    fun isMarked(entity: Entity): Boolean = entity.persistentDataContainer.has(KEY)

    /** 印を付ける */
    fun mark(holder: PersistentDataHolder) = holder.persistentDataContainer.set(KEY, PersistentDataType.BOOLEAN, true)

    /** 印を消す */
    fun unmark(holder: PersistentDataHolder) = holder.persistentDataContainer.remove(KEY)
}
