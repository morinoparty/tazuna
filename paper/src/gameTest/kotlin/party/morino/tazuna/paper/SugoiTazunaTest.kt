/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper

import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import party.morino.fukurou.awaitUntil
import party.morino.fukurou.eventually
import party.morino.tazuna.paper.network.ANIMAL_NAME
import party.morino.tazuna.paper.network.TazunaNetwork
import party.morino.tazuna.paper.network.TestDatabase
import party.morino.tazuna.paper.network.animals
import party.morino.tazuna.paper.network.leads
import party.morino.tazuna.paper.network.model.AnimalState
import java.nio.ByteBuffer
import java.util.UUID

/**
 * 実際のクライアントで「すごい手綱」を使い、動物が増えも減りもせずにサーバーを移動することを確かめる
 */
@ExtendWith(TazunaNetwork::class)
class SugoiTazunaTest {
    @Test
    @DisplayName("A tied animal moves to main once with its data")
    suspend fun `switch servers`(network: TazunaNetwork) {
        val owner = intArray(network.alice.uuid)
        val items = "[{Slot:0b,id:diamond,count:7},{Slot:3b,id:book,count:2}]"
        val attributes = """[{id:"minecraft:max_health",base:23.0d}]"""
        val rider = """{id:rabbit,CustomName:"$ANIMAL_NAME",NoAI:1b}"""
        network.summon("donkey", "Tame:1b,Owner:$owner,ChestedHorse:1b,Items:$items,attributes:$attributes,Passengers:[$rider]")

        val tied = network.tie()

        // 比べる値が本当に入っていることを確かめておく
        val donkey = tied.first()
        assertEquals(listOf("DONKEY", "RABBIT"), tied.map { it.type })
        assertEquals(network.alice.uuid, donkey.owner)
        assertEquals(listOf("DIAMOND x7", "BOOK x2"), donkey.chest)
        assertEquals(23.0, donkey.maxHealth)
        network.assertMovesToMain(tied)
    }

    @Test
    @DisplayName("A tied animal returns after a rejoin and can still move")
    suspend fun `leave and rejoin`(network: TazunaNetwork) {
        network.summon("cow")
        val tied = network.tie()

        network.alice.leave()
        awaitUntil("the cow is stored") { TestDatabase.count() == 1 }
        assertEquals(emptyList<AnimalState>(), network.res.animals())

        network.alice.rejoin()
        awaitUntil("the cow is back on res") { network.res.animals().isNotEmpty() && TestDatabase.count() == 0 }
        assertEquals(tied, network.res.animals())
        assertEquals(0, network.res.leads())
        network.assertMovesToMain(tied)
    }

    @Test
    @DisplayName("A refused entity stays free and the item is kept")
    suspend fun `refused entity`(network: TazunaNetwork) {
        network.summon("villager")
        network.rightClickWithSugoiTazuna()

        network.alice.awaitChat(Regex("すごい手綱は、この相手には使えません。"))
        assertEquals(listOf<String?>(null), network.res.animals().map { it.leashedTo })
        assertEquals(1, network.res.leads())
    }

    @Test
    @DisplayName("A panda, which vanilla leads refuse, can be tied and moved")
    suspend fun panda(network: TazunaNetwork) {
        network.summon("panda")
        network.assertMovesToMain(network.tie())
    }

    @Test
    @DisplayName("The enchantments of the old datapack stay registered")
    suspend fun enchantments(network: TazunaNetwork) {
        listOf(network.res, network.main).forEach { server ->
            server.run {
                val enchantments = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT)
                listOf("moripa_ball_empty", "moripa_ball_with_mob").forEach {
                    assertNotNull(enchantments.get(NamespacedKey("moripa_ball", it)), it)
                }
            }
        }
    }

    /** Alice を移動させてから、その正面に動かない [type] を出現させ、クライアントに見えるまで待つ */
    private suspend fun TazunaNetwork.summon(
        type: String,
        nbt: String = "",
    ) {
        // 少し下を向き、2 ブロック先の動物の胴体を見る
        alice.teleport(0.5, -60.0, 0.5, 0f, 25f)
        res.command("""summon $type 0.5 -60 2.5 {CustomName:"$ANIMAL_NAME",NoAI:1b${if (nbt.isEmpty()) "" else ",$nbt"}}""")
        val name = alice.name
        awaitUntil("$type is sent to the client") {
            res.run {
                val player = Bukkit.getPlayerExact(name)!!
                player.world.getNearbyEntities(player.location, 5.0, 5.0, 5.0).any { it != player && player in it.trackedBy }
            }
        }
    }

    /** 「すごい手綱」を 1 個だけ持たせ、クライアントのマウスで右クリックする */
    private suspend fun TazunaNetwork.rightClickWithSugoiTazuna() {
        res.command("tazuna give ${alice.name}")
        assertEquals(1, res.leads())
        alice.useItem()
    }

    /** 目の前の動物をつなぎ、つないだあとの状態を返す */
    private suspend fun TazunaNetwork.tie(): List<AnimalState> {
        rightClickWithSugoiTazuna()
        eventually { assertEquals(1, res.animals().count { it.leashedTo == alice.name }, "animals tied by Alice") }
        assertEquals(0, res.leads(), "the item is used up")
        return res.animals()
    }

    /** main に移動し、[tied] がリードなしで 1 体ずつ届き、動物もリードもほかのどこにも残らないことを確かめる */
    private suspend fun TazunaNetwork.assertMovesToMain(tied: List<AnimalState>) {
        alice.switchTo("main")
        // 行の削除は出現のあとに確定する。行がなくなれば、同じ動物がもう 1 体現れることはない
        awaitUntil("the animal has arrived on main") { main.animals().isNotEmpty() && TestDatabase.count() == 0 }
        assertEquals(tied.map { it.copy(leashedTo = null) }, main.animals(), "animals on main")
        assertEquals(emptyList<AnimalState>(), res.animals(), "animals left on res")
        assertEquals(0, main.leads(), "leads on main")
        assertEquals(0, res.leads(), "leads on res")
    }

    /** UUID を NBT の int 配列 ([I;a,b,c,d]) にする */
    private fun intArray(uuid: UUID): String {
        val bytes = ByteBuffer.allocate(Long.SIZE_BYTES * 2).putLong(uuid.mostSignificantBits).putLong(uuid.leastSignificantBits).flip()
        return List(4) { bytes.getInt() }.joinToString(",", "[I;", "]")
    }
}
