/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.listeners

import com.destroystokyo.paper.event.entity.EntityZapEvent
import io.papermc.paper.entity.Leashable
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.entity.Tameable
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDropItemEvent
import org.bukkit.event.entity.EntityTransformEvent
import org.bukkit.event.entity.EntityUnleashEvent
import org.bukkit.event.entity.PlayerLeashEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.EquipmentSlot
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject
import party.morino.tazuna.paper.config.model.TazunaConfig
import party.morino.tazuna.paper.item.SugoiTazuna
import party.morino.tazuna.paper.network.ServerName
import party.morino.tazuna.paper.translation.Translations.Companion.sendTranslated
import party.morino.tazuna.paper.tying.TyingRule
import java.util.UUID

/**
 * 「すごい手綱」でつなぐ・外れるときの処理
 *
 * 動物に付けた印は「いま動物についているリードは、すごい手綱である」ことを表す。
 */
class TyingListener :
    Listener,
    KoinComponent {

    // 再読み込みした設定を使うため、毎回取り出す
    private val config: TazunaConfig get() = get()
    private val serverName: ServerName by inject()

    // 最後に処理したクリック。同じクリックがもう片方の手でも届いたときに無視するために覚えておく
    private var lastClick: Click? = null

    /**
     * 「すごい手綱」を持って右クリックした動物をつなぐ
     *
     * バニラのリードはパンダやカメ、怒っているオオカミなどを拒否するため、すべての動物をここでつなぐ。
     * 保護プラグインなどが取り消したクリックには関わらないように、最後に処理する。
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onInteract(event: PlayerInteractEntityEvent) {
        val player = event.player
        // 額縁やリードの結び目など、リードを付けられない相手には関わらない
        val entity = event.rightClicked as? Leashable ?: return
        val click = Click(player.uniqueId, entity.uniqueId, player.server.currentTick)
        if (event.hand == EquipmentSlot.OFF_HAND && click == lastClick) {
            event.isCancelled = true
            return
        }
        val item = player.inventory.getItem(event.hand)
        // スペクテイターのクリックでもイベントは発生する
        if (!SugoiTazuna.isItem(item) || player.gameMode == GameMode.SPECTATOR) return
        lastClick = click
        // バニラの処理に進むと、普通のリードとして使われたり、馬に乗ったりしてしまう
        event.isCancelled = true
        // 既にあるリードは setLeashHolder で消えてしまう
        val refusal = if (entity.isLeashed) "tazuna.refusal.already_leashed" else refusal(entity, player)
        if (refusal != null) {
            player.sendTranslated(refusal)
            return
        }
        if (entity.isDead || !entity.setLeashHolder(player)) return
        SugoiTazuna.mark(entity)
        if (player.gameMode != GameMode.CREATIVE) player.inventory.setItem(event.hand, item.subtract())
        entity.world.playSound(entity.location, Sound.ITEM_LEAD_TIED, 1f, 1f)
    }

    /**
     * 「すごい手綱」でフェンスにつながれた動物を、連れて行けないプレイヤーが外すのを防ぐ
     */
    @EventHandler(ignoreCancelled = true)
    fun onTakeFromKnot(event: PlayerLeashEntityEvent) {
        val entity = event.entity
        if (event.leashHolder != event.player || !SugoiTazuna.isMarked(entity) || !isLeashed(entity)) return
        val refusal = refusal(entity, event.player) ?: return
        event.isCancelled = true
        event.player.sendTranslated(refusal)
    }

    /**
     * 普通のリードでつないだ動物から、前に付けた印を消す
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onLeash(event: PlayerLeashEntityEvent) {
        // フェンスなどへの結び替えや、結び目から手に戻す操作ではアイテムが消費されず、リードは元のまま
        if (event.leashHolder == event.player && !isLeashed(event.entity)) SugoiTazuna.unmark(event.entity)
    }

    /**
     * リードを落とさずに外れる場合 (クリエイティブモードなど) は、印だけを消す
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onUnleash(event: EntityUnleashEvent) {
        if (!event.isDropLeash) SugoiTazuna.unmark(event.entity)
    }

    /**
     * 印の付いた動物が落とすリードを「すごい手綱」に置き換える
     */
    @EventHandler(ignoreCancelled = true)
    fun onDropItem(event: EntityDropItemEvent) {
        val entity = event.entity
        if (event.itemDrop.itemStack.type != Material.LEAD || !SugoiTazuna.isMarked(entity)) return
        // つながれたままなら、アレイやキツネが持っていたリードを落としただけ
        if (isLeashed(entity)) return
        event.itemDrop.itemStack = SugoiTazuna.create()
        SugoiTazuna.unmark(entity)
    }

    /**
     * 別の種類に変わった動物 (毛を刈られたムーシュルームなど) はリードだけを引き継ぐため、印も引き継ぐ
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTransform(event: EntityTransformEvent) {
        if (!SugoiTazuna.isMarked(event.entity)) return
        event.transformedEntities.filter(::isLeashed).forEach(SugoiTazuna::mark)
    }

    /**
     * 雷に打たれた豚にも [onTransform] と同じ処理を行う。このイベントは EntityTransformEvent のリスナーには届かない
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onZap(event: EntityZapEvent) = onTransform(event)

    /** つなげない理由の翻訳キーを返す。つないでよい場合は null */
    private fun refusal(
        entity: Entity,
        player: Player,
    ): String? =
        TyingRule.refusal(
            entity.type,
            (entity as? Tameable)?.ownerUniqueId,
            player.uniqueId,
            serverName.value,
            config,
        )

    private fun isLeashed(entity: Entity): Boolean = entity is Leashable && entity.isLeashed

    /** 1 回の右クリック */
    private data class Click(
        val player: UUID,
        val entity: UUID,
        val tick: Int,
    )
}
