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
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.translation.GlobalTranslator
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Entity
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataHolder
import org.bukkit.persistence.PersistentDataType
import java.util.Locale

/**
 * 1 回使い切りのアイテム「すごい手綱」
 *
 * 見た目と挙動はバニラのリードのままで、PDC の印だけで区別する。
 * 同じ印を、このアイテムでつないだ動物にも付ける。
 */
object SugoiTazuna {
    private val KEY = NamespacedKey("tazuna", "sugoi_tazuna")

    /** [locale] で書いた「すごい手綱」を [amount] 個作る。ROOT の場合は既定の言語になる */
    fun create(
        locale: Locale = Locale.ROOT,
        amount: Int = 1,
    ): ItemStack =
        ItemStack.of(Material.LEAD, amount).also {
            it.editMeta(::mark)
            localize(it, locale)
        }

    /** 名前と説明を [locale] で書き直す。Paper はアイテムの文字を見る人の言語に翻訳しないため、訳した文字を持たせる */
    fun localize(
        item: ItemStack,
        locale: Locale,
    ) {
        fun text(key: String) = GlobalTranslator.render(Component.translatable(key), locale)
        item.editMeta {
            it.itemName(text("tazuna.item.name"))
            it.lore(listOf("tazuna.item.lore.1", "tazuna.item.lore.2").map { key -> text(key).decoration(TextDecoration.ITALIC, false) })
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
