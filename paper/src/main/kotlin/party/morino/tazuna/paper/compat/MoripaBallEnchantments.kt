/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.compat

import io.papermc.paper.plugin.bootstrap.BootstrapContext
import io.papermc.paper.registry.RegistryKey
import io.papermc.paper.registry.data.EnchantmentRegistryEntry.EnchantmentCost
import io.papermc.paper.registry.event.RegistryEvents
import io.papermc.paper.registry.keys.EnchantmentKeys
import io.papermc.paper.registry.keys.ItemTypeKeys
import io.papermc.paper.registry.set.RegistrySet
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import org.bukkit.inventory.EquipmentSlotGroup

/**
 * 以前のデータパックが定義していたエンチャントの登録
 *
 * プレイヤーが持っている古いアイテムにはこのエンチャントが付いており、定義がなくなるとアイテムを読み込めなくなる。
 * アイテムを残すためだけのもので、効果はない。入手できないように、どのタグにも追加しない。
 */
@Suppress("UnstableApiUsage")
object MoripaBallEnchantments {
    private val KEYS = listOf("moripa_ball_empty", "moripa_ball_with_mob").map { EnchantmentKeys.create(Key.key("moripa_ball", it)) }

    /** エンチャントを登録する */
    fun register(context: BootstrapContext) {
        context.lifecycleManager.registerEventHandler(
            RegistryEvents.ENCHANTMENT.compose().newHandler { event ->
                KEYS.forEach { key ->
                    event.registry().register(key) {
                        it
                            .description(Component.text("もりぱボール"))
                            .supportedItems(RegistrySet.keySet(RegistryKey.ITEM, ItemTypeKeys.AIR))
                            .weight(1)
                            .maxLevel(1)
                            .minimumCost(EnchantmentCost.of(0, 0))
                            .maximumCost(EnchantmentCost.of(0, 0))
                            .anvilCost(0)
                            .activeSlots(EquipmentSlotGroup.MAINHAND, EquipmentSlotGroup.OFFHAND)
                    }
                }
            },
        )
    }
}
