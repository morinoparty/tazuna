/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.compat

import io.mockk.every
import io.mockk.mockk
import net.kyori.adventure.nbt.CompoundBinaryTag
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataContainer
import org.bukkit.persistence.PersistentDataType

/** テスト用のボールに入っているモブ */
val COW: CompoundBinaryTag = CompoundBinaryTag.builder().putString("id", "minecraft:cow").putInt("DataVersion", 1).build()

val COW_BYTES: ByteArray = MoripaBallReader.toBytes(COW, Location(null, 0.0, 0.0, 0.0))

/** PDC だけを付けた雪玉。MockBukkit では custom_data を直接書けないため、MobBall の形式でテストする */
fun ball(edit: PersistentDataContainer.() -> Unit): ItemStack =
    ItemStack.of(Material.SNOWBALL).apply { editPersistentDataContainer { it.edit() } }

/** 普通の雪玉。MockBukkit では、何も付けていないアイテムでも hasItemMeta が true になる */
fun plainSnowball(): ItemStack =
    mockk {
        every { type } returns Material.SNOWBALL
        every { hasItemMeta() } returns false
        every { clone() } returns this@mockk
    }

/** MobBall の空のボール */
fun emptyBall(): ItemStack = ball { set(NamespacedKey("mob_ball", "ball_type"), PersistentDataType.STRING, "moripa") }

/** MobBall の、牛が入ったボール */
fun filledBall(): ItemStack =
    emptyBall().apply {
        editPersistentDataContainer { it.set(NamespacedKey("mob_ball", "mob_data"), PersistentDataType.BYTE_ARRAY, COW_BYTES) }
    }
