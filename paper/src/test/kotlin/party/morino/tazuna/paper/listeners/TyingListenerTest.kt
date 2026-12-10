/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.listeners

import org.bukkit.Material
import org.bukkit.entity.Cow
import org.bukkit.entity.Item
import org.bukkit.event.entity.EntityDropItemEvent
import org.bukkit.event.entity.PlayerLeashEntityEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockbukkit.mockbukkit.entity.PlayerMock
import party.morino.tazuna.paper.TazunaTest
import party.morino.tazuna.paper.item.SugoiTazuna
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@ExtendWith(TazunaTest::class)
class TyingListenerTest {
    private val listener = TyingListener()
    private lateinit var player: PlayerMock
    private lateinit var cow: Cow

    @BeforeEach
    fun setUp() {
        player = TazunaTest.server.addPlayer()
        cow = player.world.spawn(player.location, Cow::class.java)
    }

    @Test
    @DisplayName("Tying with a plain lead clears an old mark")
    fun plainLeadClearsMark() {
        SugoiTazuna.mark(cow)
        listener.onLeash(leashEvent())
        assertFalse(SugoiTazuna.isMarked(cow))
    }

    @Test
    @DisplayName("Taking an animal from a fence keeps its mark")
    fun takingFromFenceKeepsMark() {
        SugoiTazuna.mark(cow)
        cow.setLeashHolder(player)
        listener.onLeash(leashEvent())
        assertTrue(SugoiTazuna.isMarked(cow))
    }

    @Test
    @DisplayName("Marked animal drops the item exactly once")
    fun dropsItemOnce() {
        SugoiTazuna.mark(cow)
        assertTrue(SugoiTazuna.isItem(drop()))
        assertFalse(SugoiTazuna.isItem(drop()))
    }

    @Test
    @DisplayName("Lead thrown by an animal that is still tied stays plain")
    fun thrownLeadStaysPlain() {
        SugoiTazuna.mark(cow)
        cow.setLeashHolder(player)
        assertFalse(SugoiTazuna.isItem(drop()))
        assertTrue(SugoiTazuna.isMarked(cow))
    }

    private fun leashEvent() = PlayerLeashEntityEvent(cow, player, player, EquipmentSlot.HAND)

    /** 動物がバニラのリードを落としたときに、実際に落ちるアイテムを返す */
    private fun drop(): ItemStack {
        val item: Item = cow.world.dropItem(cow.location, ItemStack.of(Material.LEAD))
        listener.onDropItem(EntityDropItemEvent(cow, item))
        return item.itemStack
    }
}
