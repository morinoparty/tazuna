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
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Cow
import org.bukkit.entity.Item
import org.bukkit.entity.Snowball
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import party.morino.fukurou.server.GameServer
import java.util.UUID

private val BALL_TYPE = NamespacedKey("mob_ball", "ball_type")

/** データパックの custom_data を付けた [item] を、[player] に渡すコマンド */
fun giveDatapackBall(
    player: String,
    entityData: String?,
    amount: Int = 1,
    item: String = "snowball",
): String {
    val filled = entityData?.let { ",entityData:$it" }.orEmpty()
    return "give $player $item[custom_data={moripa_ball:{type:0$filled}}] $amount"
}

/** MobBall と同じ方法で、テスト用の牛を入れたボールを作り、[player] のオフハンドに持たせる。[filled] が false なら空にする */
suspend fun GameServer.giveMobBall(
    player: String,
    amount: Int,
    filled: Boolean = true,
) = run {
    val holder = Bukkit.getPlayerExact(player)!!
    val cow = holder.world.spawn(holder.location, Cow::class.java)
    cow.customName(Component.text(ANIMAL_NAME))
    cow.setAI(false)
    cow.persistentDataContainer.set(BALL_TYPE, PersistentDataType.STRING, "moripa")
    val ball = ItemStack.of(Material.SNOWBALL, amount)
    ball.editPersistentDataContainer {
        it.set(BALL_TYPE, PersistentDataType.STRING, "moripa")
        if (filled) it.set(NamespacedKey("mob_ball", "mob_data"), PersistentDataType.BYTE_ARRAY, Bukkit.getUnsafe().serializeEntity(cow))
    }
    cow.remove()
    holder.inventory.setItem(EquipmentSlot.OFF_HAND, ball)
}

/** [player] が持っている雪玉の数 */
suspend fun GameServer.carriedBalls(player: String): Int =
    run {
        Bukkit
            .getPlayerExact(player)!!
            .inventory.contents
            .filterNotNull()
            .filter { it.type == Material.SNOWBALL }
            .sumOf { it.amount }
    }

/** 地面に落ちている雪玉のアイテムの数 */
suspend fun GameServer.droppedBalls(): Int =
    run {
        Bukkit
            .getWorlds()
            .flatMap { it.getEntitiesByClass(Item::class.java) }
            .filter { it.itemStack.type == Material.SNOWBALL }
            .sumOf { it.itemStack.amount }
    }

/** 飛んでいる雪玉の数 */
suspend fun GameServer.flyingBalls(): Int = run { Bukkit.getWorlds().sumOf { it.getEntitiesByClass(Snowball::class.java).size } }

/** [player] が利き手に持っているボールを飛んでいることにして、着弾する前に取り除く。[owned] が false なら、投げた人がいないことにする */
suspend fun GameServer.removeBallInFlight(
    player: String,
    owned: Boolean,
) = run {
    val holder = Bukkit.getPlayerExact(player)!!
    val ball = holder.inventory.itemInMainHand
    holder.inventory.setItemInMainHand(null)
    val snowball = holder.world.spawn(Location(holder.world, 0.5, -50.0, 5.5), Snowball::class.java)
    snowball.item = ball
    if (owned) snowball.shooter = holder
    snowball.remove()
}

/** ほかのプラグインが出現を拒否したときのように、次に出現する [type] のモブを 1 回だけ拒否する */
suspend fun GameServer.refuseNextSpawn(type: String) =
    run {
        val listener = object : Listener {}
        Bukkit.getPluginManager().registerEvent(
            CreatureSpawnEvent::class.java,
            listener,
            EventPriority.NORMAL,
            { _, event ->
                if (event is CreatureSpawnEvent && event.entityType.name == type) {
                    event.isCancelled = true
                    HandlerList.unregisterAll(listener)
                }
            },
            Bukkit.getPluginManager().getPlugin("Tazuna")!!,
        )
    }

/** エンティティ [id] の座標 (x, y, z) */
suspend fun GameServer.positionOf(id: UUID): List<Double> = run { Bukkit.getEntity(id)!!.location.let { arrayListOf(it.x, it.y, it.z) } }

/** エンティティ [id] に、データパックか MobBall の目印が残っているか */
suspend fun GameServer.hasBallMarks(id: UUID): Boolean =
    run {
        val entity = Bukkit.getEntity(id)!!
        entity.persistentDataContainer.has(BALL_TYPE) || "moripa_ball" in entity.asString!!
    }
