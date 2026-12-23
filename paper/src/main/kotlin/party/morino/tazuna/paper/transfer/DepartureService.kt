/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.transfer

import io.papermc.paper.entity.EntitySerializationFlag
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Tameable
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject
import party.morino.tazuna.paper.Tazuna
import party.morino.tazuna.paper.config.model.TazunaConfig
import party.morino.tazuna.paper.item.SugoiTazuna
import party.morino.tazuna.paper.network.ServerName
import party.morino.tazuna.paper.transfer.model.StoredAnimal
import party.morino.tazuna.paper.tying.TyingRule
import java.util.concurrent.CompletableFuture
import java.util.logging.Level

/**
 * サーバーを離れるプレイヤーの動物をデータベースに預ける
 *
 * サーバーの移動とログアウトは区別できないため、どちらの場合も預ける。
 * ログアウトだった場合は、戻ってきたときに [ArrivalService] が返す。
 */
class DepartureService :
    Listener,
    KoinComponent {
    private val plugin: Tazuna by inject()

    // 再読み込みした設定を使うため、毎回取り出す
    private val config: TazunaConfig get() = get()
    private val serverName: ServerName by inject()
    private val store: AnimalStore by inject()

    // 預け終わっていない動物と、元いた場所。メインスレッドだけで扱う
    private val inFlight = mutableMapOf<CompletableFuture<Void>, Pair<StoredAnimal, Location>>()

    /**
     * 「すごい手綱」でつないだ動物を預ける。条件を満たさない動物には触れず、バニラの処理でリードが外れるのに任せる
     */
    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        val player = event.player
        val source = serverName.value ?: return
        val destination = config.destination ?: return
        // ワールドを移動してもリードは外れないため、すべてのワールドから探す
        plugin.server.worlds
            .flatMap { it.livingEntities }
            .filter { it.isLeashed && it.leashHolder == player && SugoiTazuna.isMarked(it) }
            .filter {
                val owner = (it as? Tameable)?.ownerUniqueId
                TyingRule.refusal(it.type, owner, player.uniqueId, source, config) == null
            }.forEach { depart(it, player, source, destination) }
    }

    /** 動物をワールドから取り除いて預ける。預けられない場合はその場に残し、アイテムを落とす */
    private fun depart(
        animal: LivingEntity,
        player: Player,
        source: String,
        destination: String,
    ) {
        val location = animal.location
        ejectNonTargets(animal)
        // 移動先ではリードのない状態で現れるように、先に外しておく
        animal.setLeashHolder(null)
        SugoiTazuna.unmark(animal)
        val data = serialize(animal)
        if (data == null) {
            dropItem(location)
            return
        }
        remove(animal)
        val stored = StoredAnimal(player.uniqueId, source, destination, data)
        val insertion = store.insert(stored)
        inFlight[insertion] = stored to location
        insertion.whenComplete { _, _ ->
            // 停止処理中はタスクを登録できないため、finishAll に任せる
            if (plugin.isEnabled) plugin.server.scheduler.runTask(plugin, Runnable { finish(insertion) })
        }
    }

    /** 停止時に、[AnimalStore.shutdown] のあとで呼び出す。預けられなかった動物を元の場所に戻す */
    fun finishAll() = inFlight.keys.toList().forEach(::finish)

    /** 預ける処理の結果を確認し、失敗していれば動物を元の場所に戻す */
    private fun finish(insertion: CompletableFuture<Void>) {
        val (animal, location) = inFlight.remove(insertion) ?: return
        if (insertion.isDone && !insertion.isCompletedExceptionally) return
        val cause = if (insertion.isDone) insertion.exceptionNow() else null
        plugin.logger.log(Level.WARNING, "Failed to store an animal of ${animal.player}, putting it back at $location", cause)
        // プレイヤーが離れたあとなので、チャンクが読み込まれていないことがある
        location.chunk.load()
        val entity = Bukkit.getUnsafe().deserializeEntity(animal.data, location.world, true, true)
        if (!entity.spawnAt(location)) plugin.logger.severe("Failed to put back ${entity.type} ${entity.uniqueId} at $location")
        dropItem(location)
    }

    /** 動物をシリアライズする。失敗した場合や大きすぎる場合は null を返す */
    private fun serialize(animal: LivingEntity): ByteArray? {
        val result = runCatching { Bukkit.getUnsafe().serializeEntity(animal, EntitySerializationFlag.PASSENGERS) }
        result.onFailure { plugin.logger.log(Level.WARNING, "Failed to serialize ${animal.type} ${animal.uniqueId}", it) }
        val data = result.getOrNull() ?: return null
        if (data.size <= MAX_BYTES) return data
        plugin.logger.warning("${animal.type} ${animal.uniqueId} is too large to transfer: ${data.size} bytes")
        return null
    }

    /**
     * 設定で対象になっていない乗客を、孫以降も含めて降ろす
     *
     * 対象外のモブが一緒に移動するのを防ぐ。プレイヤーも必ず対象外で、乗ったままではシリアライズできない。
     */
    private fun ejectNonTargets(entity: Entity) {
        entity.passengers.forEach { if (it.type in config.targetTypes) ejectNonTargets(it) else entity.removePassenger(it) }
    }

    /** 乗っている動物ごとワールドから取り除く */
    private fun remove(entity: Entity) {
        entity.passengers.forEach(::remove)
        entity.remove()
    }

    private fun dropItem(location: Location) {
        location.world.dropItemNaturally(location, SugoiTazuna.create())
    }

    private companion object {
        /** 預けられるデータの上限 (8 MiB) */
        const val MAX_BYTES = 8 * 1024 * 1024
    }
}
