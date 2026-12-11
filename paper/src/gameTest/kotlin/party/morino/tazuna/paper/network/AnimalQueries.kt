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
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.entity.ChestedHorse
import org.bukkit.entity.Item
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Tameable
import party.morino.fukurou.server.GameServer
import party.morino.tazuna.paper.network.model.AnimalState
import java.util.TreeMap
import java.util.UUID

/** テスト用の動物の名前。自然に湧いた動物と区別し、複製された動物も数えられるように、名前で探す */
const val ANIMAL_NAME = "Roba"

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

/** プレイヤー [player] から動物 [animal] までの距離 */
suspend fun GameServer.distanceTo(
    player: String,
    animal: UUID,
): Double = run { Bukkit.getPlayerExact(player)!!.location.distance(Bukkit.getEntity(animal)!!.location) }

/** [animals] のうち、UUID で探して見つかるもの */
suspend fun GameServer.findByUuid(animals: List<AnimalState>): List<UUID> {
    val ids = ArrayList(animals.map { it.uuid })
    return run { ArrayList(ids.filter { Bukkit.getEntity(it) != null }) }
}

/** 地面に落ちている「すごい手綱」の数 */
suspend fun GameServer.sugoiTazuna(): Int =
    run {
        Bukkit
            .getWorlds()
            .flatMap { it.getEntitiesByClass(Item::class.java) }
            .map { it.itemStack }
            .filter { it.persistentDataContainer.has(NamespacedKey("tazuna", "sugoi_tazuna")) }
            .sumOf { it.amount }
    }

/** [player] の持ち物の名前と数 */
suspend fun GameServer.itemNames(player: String): List<Pair<String, Int>> =
    run {
        Bukkit.getPlayerExact(player)!!.inventory.contents.filterNotNull().map {
            PlainTextComponentSerializer.plainText().serialize(it.effectiveName()) to it.amount
        }
    }

/** すべてのテスト用の動物を、つないだまま動かす。[spacing] を指定すると、横に並べる */
suspend fun GameServer.moveAnimals(
    x: Double,
    z: Double,
    spacing: Double = 0.0,
) = run {
    val world = Bukkit.getWorlds().first()
    world.livingEntities.filter { it.customName() == Component.text(ANIMAL_NAME) }.forEachIndexed { index, animal ->
        animal.teleport(Location(world, x + index * spacing, -60.0, z))
    }
}

/** ブロックに重なっているテスト用の動物の数 */
suspend fun GameServer.buriedAnimals(): Int =
    run {
        val world = Bukkit.getWorlds().first()
        // 床や壁に触れているだけの動物を数えないように、少し縮める
        world.livingEntities.count { it.customName() == Component.text(ANIMAL_NAME) && world.hasCollisionsIn(it.boundingBox.expand(-0.02)) }
    }

/** プレイヤー以外のエンティティと、プレイヤーの持ち物をすべて消す */
suspend fun GameServer.clear() =
    run {
        Bukkit.getWorlds().flatMap { it.entities }.filter { it !is Player }.forEach { it.remove() }
        Bukkit.getOnlinePlayers().forEach { it.inventory.clear() }
    }

/** 移動や時間の経過で変わるデータ */
private val CHANGED_BY_MOVING =
    setOf(
        "Pos",
        "Motion",
        "Rotation",
        "leash",
        // つないでいる間だけ付く
        "home_pos",
        "home_radius",
        "BukkitValues",
        "OnGround",
        "fall_distance",
        "Air",
        "Spigot.ticksLived",
        // 馬やラクダは、ときどき足元の草を食べる
        "EatingHaystack",
        // 到着した動物が自然に消えないように、Tazuna が変える
        "PersistenceRequired",
        // 並び順が変わるため、AnimalState.attributes で比べる
        "attributes",
        // 乗っている動物は、それぞれの AnimalState で比べる
        "Passengers",
    )

/** 文字列にした NBT `{a:1,b:{c:2}}` を、一番外側の要素 `a:1` と `b:{c:2}` に分ける */
private fun topLevelEntries(snbt: String): List<String> {
    val entries = mutableListOf(StringBuilder())
    var depth = 0
    var quote: Char? = null
    var escaped = false
    for (char in snbt.trim().removeSurrounding("{", "}")) {
        when {
            escaped -> escaped = false
            quote != null && char == '\\' -> escaped = true
            quote != null -> if (char == quote) quote = null
            char == '"' || char == '\'' -> quote = char
            char in "{[" -> depth++
            char in "}]" -> depth--
        }
        if (char == ',' && depth == 0 && quote == null) entries += StringBuilder() else entries.last().append(char)
    }
    return entries.map { it.toString() }
}

private fun describe(animal: LivingEntity) =
    AnimalState(
        type = animal.type.name,
        uuid = animal.uniqueId,
        owner = (animal as? Tameable)?.ownerUniqueId,
        health = animal.health,
        attributes =
            Registry.ATTRIBUTE
                .mapNotNull { animal.getAttribute(it) }
                .associateTo(TreeMap()) { it.attribute.key.key to it.baseValue },
        chest =
            (animal as? ChestedHorse)
                ?.inventory
                ?.contents
                ?.filterNotNull()
                ?.map { "${it.type} x${it.amount}" }
                .orEmpty(),
        vehicle = animal.vehicle?.type?.name,
        data = topLevelEntries(animal.createSnapshot()!!.asString).filter { it.substringBefore(':').trim('"') !in CHANGED_BY_MOVING },
        leashedTo = if (animal.isLeashed) animal.leashHolder.name else null,
    )
