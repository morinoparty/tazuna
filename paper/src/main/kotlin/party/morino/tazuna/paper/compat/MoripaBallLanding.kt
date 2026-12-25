/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.compat

import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.block.BlockFace
import org.bukkit.entity.Entity
import org.bukkit.entity.Projectile
import org.bukkit.entity.Snowball
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityRemoveEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Vector
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject
import party.morino.tazuna.paper.Tazuna
import party.morino.tazuna.paper.compat.model.MoripaBall
import party.morino.tazuna.paper.config.model.TazunaConfig
import party.morino.tazuna.paper.transfer.ArrivalSpot
import party.morino.tazuna.paper.transfer.settle
import party.morino.tazuna.paper.transfer.withRiders
import party.morino.tazuna.paper.translation.Translations.Companion.sendTranslated
import java.util.UUID
import java.util.logging.Level

/**
 * 投げられたボールが落ちた場所に、中身のモブを出現させる。出現させられないときは、ボールを返す
 *
 * 飛んでいる雪玉が持つアイテムだけで判断するため、途中でチャンクが読み込み直されても、サーバーが再起動しても続きから処理できる。
 */
class MoripaBallLanding :
    Listener,
    KoinComponent {
    private val plugin: Tazuna by inject()

    // 再読み込みした設定を使うため、毎回取り出す
    private val config: TazunaConfig get() = get()

    // 最後に何かに当たった雪玉。当たった直後に、同じ雪玉の EntityRemoveEvent が届く
    private var lastHit: Hit? = null

    /**
     * 当たった面を覚えておく
     *
     * ブリーズにはね返されるなど、当たっても飛び続けることがあるため、ここでは出現させない。
     */
    @EventHandler(priority = EventPriority.MONITOR)
    fun onHit(event: ProjectileHitEvent) {
        if (event.entity is Snowball) lastHit = Hit(event.entity.uniqueId, event.hitBlockFace, event.isCancelled)
    }

    /** ボールがワールドからなくなるときに 1 回だけ、モブを出現させるか、ボールを返す */
    @EventHandler(priority = EventPriority.MONITOR)
    fun onRemove(event: EntityRemoveEvent) {
        val snowball = event.entity as? Snowball ?: return
        // アンロードされた雪玉は、あとで続きから飛ぶ。出現を拒否された雪玉や、取り除いたあとの 2 回目のイベントは無視する
        if (event.cause == EntityRemoveEvent.Cause.UNLOAD || !snowball.isValid) return
        val ball = MoripaBallReader.read(snowball.item)
        if (ball == null || ball is MoripaBall.Empty) return
        val hit = lastHit?.takeIf { event.cause == EntityRemoveEvent.Cause.HIT && it.snowball == snowball.uniqueId }
        val failure =
            when {
                // 奈落に落ちた、ほかのプラグインが取り除いた、保護プラグインが着弾を取り消したなど
                hit == null || hit.cancelled -> "tazuna.moripa_ball.returned"
                !config.restoreMoripaBall -> "tazuna.moripa_ball.disabled"
                else -> restore(ball, snowball, hit.face)
            }
        if (failure != null) giveBack(snowball, failure)
    }

    /** 落ちた場所にモブを出現させる。できなければ、何も残さずに理由の翻訳キーを返す */
    private fun restore(
        ball: MoripaBall,
        snowball: Snowball,
        face: BlockFace?,
    ): String? {
        val impact = snowball.location
        var restored = emptyList<Entity>()
        return runCatching {
            if (ball is MoripaBall.Unreadable) throw ball.cause
            val data = MoripaBallReader.toBytes((ball as MoripaBall.Filled).entity, impact)
            // 知らない種類や、ピースフルでの敵対的なモブは、ここで例外になる
            val entity = Bukkit.getUnsafe().deserializeEntity(data, impact.world, false, true)
            restored = entity.withRiders()
            restored.forEach { rider -> MOB_KEYS.forEach(rider.persistentDataContainer::remove) }
            entity.settle()
            val spot = ArrivalSpot.findAtImpact(entity, impact, face) ?: return "tazuna.arrival.no_room"
            // 雪玉の向きではなく、捕まえたときの向きにする
            spot.setRotation(entity.yaw, 0f)
            // 乗っているモブだけが拒否されても、spawnAt は true を返す
            check(entity.spawnAt(spot) && restored.all { it.isValid }) { "The server refused to spawn ${entity.type}" }
            null
        }.getOrElse {
            // 1 体でも拒否されると、残りのモブは降ろされて別々になるため、出現させる前に調べたものをすべて取り除く
            restored.forEach(Entity::remove)
            plugin.logger.log(Level.SEVERE, "Failed to restore the mob in the ball of ${snowball.ownerUniqueId} at $impact", it)
            "tazuna.moripa_ball.failed"
        }
    }

    /** 投げたプレイヤーに [message] を送り、ボールを返す。受け取れなければ、ボールがあった場所に落とす */
    private fun giveBack(
        snowball: Snowball,
        message: String,
    ) {
        val player = snowball.ownerUniqueId?.let(plugin.server::getPlayer)
        player?.sendTranslated(message)
        if (snowball.persistentDataContainer.has(FREE)) return
        // 倒れている間に持ち物に入れると、リスポーンしたときに失われる
        if (player != null && !player.isDead) {
            player.inventory
                .addItem(snowball.item)
                .values
                .forEach { player.world.dropItem(player.location, it) }
            return
        }
        val location = snowball.location
        val inVoid = location.y < location.world.minHeight
        if (inVoid) location.y = location.world.minHeight.toDouble()
        location.world.dropItem(location, snowball.item) {
            // 投げた人が戻るまで、溶岩や時間の経過でなくならないようにする
            it.isInvulnerable = true
            it.isUnlimitedLifetime = true
            it.setGravity(!inVoid)
            it.velocity = Vector()
        }
    }

    /** 雪玉が最後に当たったもの */
    private data class Hit(
        val snowball: UUID,
        val face: BlockFace?,
        val cancelled: Boolean,
    )

    companion object {
        private val FREE = NamespacedKey("tazuna", "free_ball")

        // MobBall が捕まえたモブに付けたもの。MobBall で放したあとにデータパックで捕まえたモブにも残っている
        private val MOB_KEYS = listOf(MoripaBallReader.MOB_BALL_TYPE, NamespacedKey("mob_ball", "owner_uuid"))

        /** 投げてもアイテムが減らなかったことを記録する */
        fun markFree(projectile: Projectile) = projectile.persistentDataContainer.set(FREE, PersistentDataType.BOOLEAN, true)
    }
}
