/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.transfer

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.util.Vector
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import party.morino.tazuna.paper.Tazuna
import party.morino.tazuna.paper.item.SugoiTazuna
import party.morino.tazuna.paper.network.ServerName
import party.morino.tazuna.paper.transfer.model.StoredAnimal
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Level

/**
 * 預けられた動物を、オンラインのプレイヤーのそばに出現させる
 *
 * 移動元で預ける前に移動先へ参加することがあり、データベースが止まっていることもあるため、
 * 参加時に 1 回だけ調べるのではなく、定期的に調べる。
 */
class ArrivalService : KoinComponent {
    private val plugin: Tazuna by inject()
    private val serverName: ServerName by inject()
    private val store: AnimalStore by inject()

    // 出現に失敗した行。再起動するまで再試行しない
    private val broken: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    // データベース用のスレッドが待っている、メインスレッドでの出現の結果
    @Volatile
    private var waiting: CompletableFuture<Boolean>? = null

    @Volatile
    private var polling = false

    @Volatile
    private var databaseDown = false

    /** 定期的な確認を始める */
    fun start() {
        plugin.server.scheduler.runTaskTimer(plugin, Runnable(::poll), POLL_INTERVAL_TICKS, POLL_INTERVAL_TICKS)
    }

    /**
     * 停止時にメインスレッドから呼び出す。メインスレッドを待っている処理を失敗させ、動物を預けたままにする
     */
    fun stop() {
        waiting?.complete(false)
    }

    private fun poll() {
        val server = serverName.value ?: return
        val players = plugin.server.onlinePlayers.map { it.uniqueId }
        if (polling || players.isEmpty()) return
        polling = true
        store
            .run { (store.findIds(players, server) - broken).forEach { id -> store.take(id) { spawnOnMainThread(id, it, server) } } }
            .whenComplete { _, error ->
                polling = false
                logDatabaseState(error)
            }
    }

    /** データベースの障害は、毎秒ではなく、状態が変わったときだけ記録する */
    private fun logDatabaseState(error: Throwable?) {
        // 停止処理中の失敗は、動物を預けたままにするためのもの
        if (databaseDown == (error != null) || !plugin.isEnabled) return
        databaseDown = error != null
        if (error != null) {
            plugin.logger.log(Level.WARNING, "Failed to look for stored animals, retrying every second", error)
        } else {
            plugin.logger.info("Looking for stored animals works again")
        }
    }

    /** データベース用のスレッドから呼び出し、メインスレッドで出現させて結果を待つ */
    private fun spawnOnMainThread(
        id: Long,
        animal: StoredAnimal,
        server: String,
    ): Boolean {
        val result = CompletableFuture<Boolean>()
        // タスクの登録より先に公開する。停止処理が始まっていれば runTask が例外を投げ、そうでなければ stop が待機を解く
        waiting = result
        plugin.server.scheduler.runTask(plugin, Runnable { result.complete(spawn(id, animal, server)) })
        return result.join()
    }

    /** プレイヤーのそばに動物を出現させる。出現したら true を返し、安全な場所がなければ預けたままにして次の機会を待つ */
    private fun spawn(
        id: Long,
        animal: StoredAnimal,
        server: String,
    ): Boolean {
        // 出現させる前に離れた場合は、預けたままにして次の機会を待つ
        val player = plugin.server.getPlayer(animal.player)?.takeUnless { it.isDead } ?: return false
        val entity =
            runCatching {
                val entity = Bukkit.getUnsafe().deserializeEntity(animal.data, player.world, true, true)
                settle(entity)
                val spot = ArrivalSpot.find(entity, player.location)
                if (spot == null) {
                    // 調べるたびに送り直すので、待っている間は表示され続ける
                    player.sendActionBar(NO_ROOM)
                    return false
                }
                check(entity.spawnAt(spot)) { "The server refused to spawn ${entity.type} ${entity.uniqueId}" }
                entity
            }.getOrElse {
                broken += id
                plugin.logger.log(Level.SEVERE, "Failed to spawn stored animal $id of ${player.name}, not retrying until restart", it)
                return false
            }
        // 移動元に戻ってきた場合は使わなかったことになるため、つながれた状態に戻す
        if (animal.source == server) {
            if ((entity as LivingEntity).setLeashHolder(player)) {
                SugoiTazuna.mark(entity)
            } else {
                player.world.dropItemNaturally(player.location, SugoiTazuna.create())
            }
        }
        return true
    }

    /** 乗っている動物も含めて、到着した直後に消えたり、落下のダメージを受けたりしないようにする */
    private fun settle(entity: Entity) {
        // つながれていない動物は、プレイヤーから離れると自然に消えることがある
        if (entity is Mob) entity.removeWhenFarAway = false
        // 落下やジャンプの途中で預けられていることがある
        entity.velocity = Vector()
        entity.fallDistance = 0f
        entity.passengers.forEach(::settle)
    }

    private companion object {
        const val POLL_INTERVAL_TICKS = 20L
        val NO_ROOM = Component.text("動物が出られる場所がありません。広い地面に移動してください。", NamedTextColor.YELLOW)
    }
}
