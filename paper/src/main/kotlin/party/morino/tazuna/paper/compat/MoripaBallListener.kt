/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.compat

import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent
import io.papermc.paper.datacomponent.DataComponentTypes
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.entity.Animals
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockDispenseEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject
import party.morino.tazuna.paper.Tazuna
import party.morino.tazuna.paper.compat.model.MoripaBall
import party.morino.tazuna.paper.config.model.TazunaConfig
import party.morino.tazuna.paper.translation.Translations.Companion.sendTranslated
import java.util.logging.Level

/**
 * 以前のデータパックか MobBall のボールが、投げられたり、ほかの使い方で中身ごとなくなったりするのを止める
 *
 * 中身を出せるボールだけを投げさせ、落ちたあとは [MoripaBallLanding] に任せる。
 */
class MoripaBallListener :
    Listener,
    KoinComponent {
    private val plugin: Tazuna by inject()

    // 再読み込みした設定を使うため、毎回取り出す
    private val config: TazunaConfig get() = get()

    /** 中身を出せないボールを投げさせない */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onLaunch(event: PlayerLaunchProjectileEvent) {
        val player = event.player
        val refusal =
            when (val ball = MoripaBallReader.read(event.itemStack) ?: return) {
                is MoripaBall.Empty -> "tazuna.moripa_ball.empty"
                is MoripaBall.Unreadable -> {
                    plugin.logger.log(Level.SEVERE, "Failed to read the ball of ${player.name}", ball.cause)
                    "tazuna.moripa_ball.failed"
                }
                is MoripaBall.Filled -> if (config.restoreMoripaBall) null else "tazuna.moripa_ball.disabled"
            }
        if (refusal != null) {
            event.isCancelled = true
            player.sendTranslated(refusal)
            return
        }
        // 手元に残るボールは、中身を出せなくても返さない
        if (player.gameMode == GameMode.CREATIVE || !event.shouldConsume()) MoripaBallLanding.markFree(event.projectile)
    }

    /** ディスペンサーに発射させない。ドロッパーはアイテムのまま落とすので、止めない */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onDispense(event: BlockDispenseEvent) {
        if (event.block.type == Material.DISPENSER && MoripaBallReader.read(event.item) != null) event.isCancelled = true
    }

    /** ハッピーガストなどに食べさせない */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onFeed(event: PlayerInteractEntityEvent) {
        val animal = event.rightClicked as? Animals ?: return
        val item = event.player.inventory.getItem(event.hand)
        if (MoripaBallReader.read(item) == null || !animal.isBreedItem(item)) return
        event.isCancelled = true
        event.player.sendTranslated("tazuna.moripa_ball.not_food")
    }

    /**
     * データパックがスライムボールに変えたままのボールを、右クリックで投げられる雪玉に戻す
     *
     * 空中へのクリックは初めから取り消された扱いになるため、ignoreCancelled は使わない。
     */
    @Suppress("UnstableApiUsage")
    @EventHandler(priority = EventPriority.HIGHEST)
    fun onUseDisguised(event: PlayerInteractEvent) {
        val hand = event.hand ?: return
        if (!event.action.isRightClick || event.useItemInHand() == Event.Result.DENY) return
        val item = event.item?.takeIf { it.type == Material.SLIME_BALL && MoripaBallReader.read(it) != null } ?: return
        event.isCancelled = true
        val ball = item.withType(Material.SNOWBALL)
        ball.resetData(DataComponentTypes.ITEM_MODEL)
        ball.resetData(DataComponentTypes.MAX_STACK_SIZE)
        event.player.inventory.setItem(hand, ball)
    }
}
