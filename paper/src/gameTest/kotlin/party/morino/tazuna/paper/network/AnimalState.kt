/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.network

import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.attribute.Attribute
import org.bukkit.entity.ChestedHorse
import org.bukkit.entity.Item
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Tameable
import party.morino.fukurou.server.GameServer
import java.io.Serializable
import java.util.UUID

/** テスト用の動物の名前。自然に湧いた動物と区別し、複製された動物も数えられるように、名前で探す */
const val ANIMAL_NAME = "Roba"

/**
 * サーバー上の動物の状態。サーバーの JVM からテストの JVM にコピーされる
 *
 * @property type 種類
 * @property uuid UUID
 * @property owner 飼い主
 * @property maxHealth 最大体力 (個体ごとに違う能力値の例)
 * @property chest 運んでいるチェストの中身
 * @property vehicle 乗っている動物の種類
 * @property leashedTo リードを持っているプレイヤーの名前。つながれていなければ null
 */
data class AnimalState(
    val type: String,
    val uuid: UUID,
    val owner: UUID?,
    val maxHealth: Double,
    val chest: List<String>,
    val vehicle: String?,
    val leashedTo: String?,
) : Serializable

/** すべてのワールドにいるテスト用の動物を、種類の順に返す */
suspend fun GameServer.animals(): List<AnimalState> =
    run {
        Bukkit
            .getWorlds()
            .flatMap { it.livingEntities }
            .filter { it.customName() == Component.text(ANIMAL_NAME) }
            .map(::describe)
            .sortedBy { it.type }
    }

/** 地面に落ちているリードと、プレイヤーが持っているリードの数 */
suspend fun GameServer.leads(): Int =
    run {
        val dropped = Bukkit.getWorlds().flatMap { it.getEntitiesByClass(Item::class.java) }.map { it.itemStack }
        val carried = Bukkit.getOnlinePlayers().flatMap { it.inventory.contents.filterNotNull() }
        (dropped + carried).filter { it.type == Material.LEAD }.sumOf { it.amount }
    }

private fun describe(animal: LivingEntity) =
    AnimalState(
        type = animal.type.name,
        uuid = animal.uniqueId,
        owner = (animal as? Tameable)?.ownerUniqueId,
        maxHealth = animal.getAttribute(Attribute.MAX_HEALTH)!!.baseValue,
        chest =
            (animal as? ChestedHorse)
                ?.inventory
                ?.contents
                ?.filterNotNull()
                ?.map { "${it.type} x${it.amount}" }
                .orEmpty(),
        vehicle = animal.vehicle?.type?.name,
        leashedTo = if (animal.isLeashed) animal.leashHolder.name else null,
    )
