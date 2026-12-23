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
import io.mockk.every
import io.mockk.mockk
import org.bukkit.Material
import org.bukkit.entity.HappyGhast
import org.bukkit.entity.Snowball
import org.bukkit.event.block.BlockDispenseEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.koin.core.context.GlobalContext
import org.mockbukkit.mockbukkit.entity.PlayerMock
import party.morino.tazuna.paper.TazunaTest
import party.morino.tazuna.paper.config.model.TazunaConfig
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@ExtendWith(TazunaTest::class)
class MoripaBallListenerTest {
    private val config: TazunaConfig = GlobalContext.get().get()
    private lateinit var player: PlayerMock

    @BeforeEach
    fun setUp() {
        player = TazunaTest.server.addPlayer()
    }

    @AfterEach
    fun restoreConfig() {
        GlobalContext.get().declare(config)
    }

    @Test
    @DisplayName("Only filled balls can be thrown")
    fun launch() {
        assertTrue(isLaunchCancelled(emptyBall()))
        assertNotNull(player.nextComponentMessage())
        assertFalse(isLaunchCancelled(filledBall()))
        assertFalse(isLaunchCancelled(plainSnowball()))
    }

    @Test
    @DisplayName("Filled balls cannot be thrown when restoring is disabled")
    fun disabled() {
        GlobalContext.get().declare(config.copy(restoreMoripaBall = false))
        assertTrue(isLaunchCancelled(filledBall()))
        assertNotNull(player.nextComponentMessage())
        assertFalse(isLaunchCancelled(plainSnowball()))
    }

    @Test
    @DisplayName("Dispensers do not fire balls but droppers drop them")
    fun dispense() {
        assertTrue(isDispenseCancelled(Material.DISPENSER, filledBall()))
        assertFalse(isDispenseCancelled(Material.DROPPER, filledBall()))
        assertFalse(isDispenseCancelled(Material.DISPENSER, plainSnowball()))
    }

    @Test
    @DisplayName("Balls are not fed to a happy ghast")
    fun feed() {
        assertTrue(isFeedCancelled(filledBall()))
        assertEquals(1, player.inventory.itemInMainHand.amount)
        assertFalse(isFeedCancelled(ItemStack.of(Material.WHEAT)))
    }

    private fun isLaunchCancelled(item: ItemStack): Boolean {
        val snowball = player.world.spawn(player.location, Snowball::class.java)
        return PlayerLaunchProjectileEvent(player, item, snowball).also(MoripaBallListener()::onLaunch).isCancelled
    }

    private fun isDispenseCancelled(
        type: Material,
        item: ItemStack,
    ): Boolean {
        val block = player.world.getBlockAt(0, 10, 0).apply { this.type = type }
        return BlockDispenseEvent(block, item, Vector()).also(MoripaBallListener()::onDispense).isCancelled
    }

    private fun isFeedCancelled(item: ItemStack): Boolean {
        // MockBukkit は、ハッピーガストが雪玉を食べることを知らない
        val ghast = mockk<HappyGhast> { every { isBreedItem(any<ItemStack>()) } returns true }
        player.inventory.setItemInMainHand(item)
        return PlayerInteractEntityEvent(player, ghast, EquipmentSlot.HAND).also(MoripaBallListener()::onFeed).isCancelled
    }
}
