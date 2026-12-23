/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.compat

import net.kyori.adventure.nbt.BinaryTagIO
import net.kyori.adventure.nbt.BinaryTagIO.Compression
import net.kyori.adventure.nbt.BinaryTagTypes
import net.kyori.adventure.nbt.CompoundBinaryTag
import net.kyori.adventure.nbt.DoubleBinaryTag
import net.kyori.adventure.nbt.ListBinaryTag
import net.kyori.adventure.nbt.StringBinaryTag
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import party.morino.tazuna.paper.compat.model.MoripaBall
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * 以前のデータパック (`moripa_ball`) と MobBall のボールの中身を読み取る
 *
 * エンチャントは砥石などで外れるため、判定には使わない。
 */
object MoripaBallReader {
    // データパックは、ハッピーガストに食べられないように、ボールをスライムボールに変えていることがある
    private val MATERIALS = setOf(Material.SNOWBALL, Material.SLIME_BALL)

    private const val DATAPACK = "moripa_ball"

    /** MobBall がアイテムとモブの両方に付けた、ボールの種類 */
    val MOB_BALL_TYPE = NamespacedKey("mob_ball", "ball_type")

    // 2 つ目は 2024 年 2 月までの MobBall のもの。空のボールにも、文字列の値で付いている
    private val MOB_BALL_DATA = listOf(NamespacedKey("mob_ball", "mob_data"), NamespacedKey("mobball", "mobball"))

    /** [item] の中身を返す。ボールでなければ null を返す */
    fun read(item: ItemStack): MoripaBall? {
        // 普通の雪玉まで毎回シリアライズしない
        if (item.type !in MATERIALS || !item.hasItemMeta()) return null
        return runCatching { readMobBall(item) ?: readDatapack(customData(item), Bukkit.getUnsafe().dataVersion) }
            .getOrElse { MoripaBall.Unreadable(it) }
    }

    /**
     * データパックのボールの中身を返す。ボールでなければ null を返す
     *
     * データパックは捕まえたときのバージョンを記録していないため、[dataVersion] (今のバージョン) のデータとして扱う。
     * データパック自身も、変換せずにそのまま出現させていた。
     */
    fun readDatapack(
        customData: CompoundBinaryTag,
        dataVersion: Int,
    ): MoripaBall? {
        val ball = customData.get(DATAPACK) as? CompoundBinaryTag ?: return null
        val entityData = ball.get("entityData") ?: return MoripaBall.Empty
        val id = (entityData as? CompoundBinaryTag)?.get("id") as? StringBinaryTag
        val data = (entityData as? CompoundBinaryTag)?.get("data") as? CompoundBinaryTag
        if (id == null || data == null) return MoripaBall.Unreadable(IllegalArgumentException("moripa_ball.entityData has no id or data"))
        return MoripaBall.Filled(clean(data).put("id", id).putInt("DataVersion", dataVersion))
    }

    /**
     * [entity] を、deserializeEntity に渡せる形にする
     *
     * 乗っているモブは、保存されている座標にそのまま追加される。捕まえた場所で行方不明にならないように、[location] に書き換える。
     */
    fun toBytes(
        entity: CompoundBinaryTag,
        location: Location,
    ): ByteArray {
        val position = ListBinaryTag.from(listOf(location.x, location.y, location.z).map(DoubleBinaryTag::doubleBinaryTag))
        return ByteArrayOutputStream().also { BinaryTagIO.writer().write(moveRiders(entity, position), it, Compression.GZIP) }.toByteArray()
    }

    private fun readMobBall(item: ItemStack): MoripaBall? {
        val container = item.persistentDataContainer
        val data = MOB_BALL_DATA.firstOrNull { container.has(it, PersistentDataType.BYTE_ARRAY) }
        return when {
            data != null -> MoripaBall.Filled(parse(container.get(data, PersistentDataType.BYTE_ARRAY)!!))
            (MOB_BALL_DATA + MOB_BALL_TYPE).any(container::has) -> MoripaBall.Empty
            else -> null
        }
    }

    private fun customData(item: ItemStack): CompoundBinaryTag =
        parse(item.serializeAsBytes()).getCompound("components").getCompound("minecraft:custom_data")

    // 既定の reader() は 128 KiB までしか読めず、荷物の多いロバなどで失敗する
    private fun parse(bytes: ByteArray): CompoundBinaryTag = BinaryTagIO.unlimitedReader().read(ByteArrayInputStream(bytes), Compression.GZIP)

    /** データパックがモブに付けた目印と、捕まえるために変えた値を元に戻す */
    private fun clean(data: CompoundBinaryTag): CompoundBinaryTag {
        val tags = data.getList("Tags").filterNot { it is StringBinaryTag && it.value().startsWith(DATAPACK) }
        val cleaned =
            data
                // リードは、データパックが捕まえたときにその場に落ちている
                .remove("leash")
                .put("Tags", ListBinaryTag.from(tags))
                .put("data", data.getCompound("data").remove(DATAPACK))
        // 1.1.2 より前は、捕まえるときに必ずこの 3 つをまとめて付け、大きさも縮めていた
        val flags = listOf("Invulnerable", "NoAI", "Silent")
        if (!flags.all(data::getBoolean)) return cleaned
        return flags.fold(resetScale(cleaned)) { entity, flag -> entity.remove(flag) }
    }

    private fun resetScale(data: CompoundBinaryTag): CompoundBinaryTag {
        val attributes =
            data.getList("attributes", BinaryTagTypes.COMPOUND).map {
                val attribute = it as CompoundBinaryTag
                if (attribute.getString("id") == "minecraft:scale") attribute.putDouble("base", 1.0) else attribute
            }
        return data.put("attributes", ListBinaryTag.from(attributes))
    }

    private fun moveRiders(
        entity: CompoundBinaryTag,
        position: ListBinaryTag,
    ): CompoundBinaryTag {
        val riders = entity.getList("Passengers", BinaryTagTypes.COMPOUND)
        if (riders.isEmpty) return entity
        return entity.put("Passengers", ListBinaryTag.from(riders.map { moveRiders((it as CompoundBinaryTag).put("Pos", position), position) }))
    }
}
