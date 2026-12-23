/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.compat

import org.bukkit.Material
import org.bukkit.block.BlockFace
import org.bukkit.entity.Item
import org.bukkit.entity.Snowball
import org.bukkit.event.entity.EntityRemoveEvent
import org.bukkit.event.entity.EntityRemoveEvent.Cause
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockbukkit.mockbukkit.entity.PlayerMock
import party.morino.tazuna.paper.TazunaTest
import kotlin.test.assertEquals

@ExtendWith(TazunaTest::class)
class MoripaBallLandingTest {
    private val landing = MoripaBallLanding()
    private lateinit var player: PlayerMock
    private lateinit var snowball: Snowball

    @BeforeEach
    fun setUp() {
        player = TazunaTest.server.addPlayer()
        player.world.getEntitiesByClass(Item::class.java).forEach { it.remove() }
        snowball = player.world.spawn(player.location, Snowball::class.java)
        snowball.item = filledBall()
        snowball.shooter = player
    }

    @Test
    @DisplayName("The ball is returned when the mob cannot be restored")
    fun failedRestore() {
        // MockBukkit はモブを復元できないため、必ず失敗する
        landing.onHit(ProjectileHitEvent(snowball, null, snowball.location.block, BlockFace.UP))
        landing.onRemove(EntityRemoveEvent(snowball, Cause.HIT))
        assertEquals(1, carried())
    }

    @Test
    @DisplayName("A ball lost in flight is returned, but not when its chunk unloads")
    fun lostInFlight() {
        landing.onRemove(EntityRemoveEvent(snowball, Cause.UNLOAD))
        assertEquals(0, carried())
        landing.onRemove(EntityRemoveEvent(snowball, Cause.OUT_OF_WORLD))
        assertEquals(1, carried())
    }

    @Test
    @DisplayName("A ball that was not used up is not returned")
    fun freeBall() {
        MoripaBallLanding.markFree(snowball)
        landing.onRemove(EntityRemoveEvent(snowball, Cause.PLUGIN))
        assertEquals(0, carried())
        assertEquals(0, droppedBalls())
    }

    @Test
    @DisplayName("The ball is dropped when the inventory is full")
    fun fullInventory() {
        repeat(player.inventory.size) { player.inventory.setItem(it, ItemStack.of(Material.STONE, 64)) }
        landing.onRemove(EntityRemoveEvent(snowball, Cause.PLUGIN))
        assertEquals(1, droppedBalls())
    }

    private fun carried(): Int = player.inventory.contents.filterNotNull().filter { it.type == Material.SNOWBALL }.sumOf { it.amount }

    private fun droppedBalls(): Int = player.world.getEntitiesByClass(Item::class.java).count { it.itemStack.type == Material.SNOWBALL }
}
