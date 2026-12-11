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
import net.kyori.adventure.key.Key
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import party.morino.fukurou.awaitUntil
import party.morino.fukurou.eventually
import party.morino.fukurou.pause
import party.morino.fukurou.player.KeySym
import party.morino.fukurou.player.Player
import party.morino.fukurou.server.GameServer
import party.morino.fukurou.world.BlockPos
import party.morino.tazuna.paper.network.ANIMAL_NAME
import party.morino.tazuna.paper.network.TazunaNetwork
import party.morino.tazuna.paper.network.TestDatabase
import party.morino.tazuna.paper.network.animals
import party.morino.tazuna.paper.network.buriedAnimals
import party.morino.tazuna.paper.network.clear
import party.morino.tazuna.paper.network.distanceTo
import party.morino.tazuna.paper.network.findByUuid
import party.morino.tazuna.paper.network.itemNames
import party.morino.tazuna.paper.network.leads
import party.morino.tazuna.paper.network.model.AnimalState
import party.morino.tazuna.paper.network.moveAnimals
import party.morino.tazuna.paper.network.sugoiTazuna
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.atan2
import kotlin.time.Duration.Companion.seconds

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

        val tied = network.tie("donkey")

        // 比べる値が本当に入っていることを確かめておく
        val donkey = tied.first()
        assertEquals(listOf("DONKEY", "RABBIT"), tied.map { it.type })
        assertEquals(network.alice.uuid, donkey.owner)
        assertEquals(listOf("DIAMOND x7", "BOOK x2"), donkey.chest)
        assertEquals(23.0, donkey.attributes["max_health"])
        network.assertMovesToMain(tied)
    }

    @Test
    @DisplayName("A tied animal returns after a rejoin and can still move")
    suspend fun `leave and rejoin`(network: TazunaNetwork) {
        network.summon("cow")
        val tied = network.tie("cow")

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

        network.alice.awaitChat(Regex("You cannot use the Sugoi Tazuna on this\\."))
        network.alice.screenshot("refused")
        assertEquals(listOf<String?>(null), network.res.animals().map { it.leashedTo })
        assertEquals(1, network.res.leads())
    }

    @Test
    @DisplayName("Messages and the item follow the language of each player")
    suspend fun languages(network: TazunaNetwork) {
        // 同じ場所に立つと、相手の体に隠れて動物をクリックできない
        network.alice.teleport(-5.5, -60.0, 0.5)
        network.assertLanguage(network.bob, "すごい手綱は、この相手には使えません。", "すごい手綱")
        network.bob.teleport(5.5, -60.0, 0.5)
        network.assertLanguage(network.alice, "You cannot use the Sugoi Tazuna on this\\.", "Sugoi Tazuna")
    }

    @Test
    @DisplayName("A picked up item is rewritten in the language of the player and stacks")
    suspend fun `picked up item`(network: TazunaNetwork) {
        // 外した動物から落ちたアイテムは、既定の言語 (日本語) で書かれている
        network.summon("cow")
        network.tie("cow")
        network.alice.useItem()
        eventually { assertEquals(1, network.res.sugoiTazuna(), "the item is dropped") }
        network.res.command("tazuna give Alice")
        network.alice.teleport(0.5, -60.0, 2.5)
        eventually { assertEquals(listOf("Sugoi Tazuna" to 2), network.res.itemNames("Alice")) }
    }

    @Test
    @DisplayName("A panda, which vanilla leads refuse, can be tied and moved")
    suspend fun panda(network: TazunaNetwork) {
        network.summon("panda")
        network.assertMovesToMain(network.tie("panda"))
    }

    @Test
    @DisplayName("Several animals of different kinds move together")
    suspend fun `several animals`(network: TazunaNetwork) {
        // 歩く、飛ぶ、泳ぐ動物と、手なずける動物
        val types = listOf("bee", "camel", "cat", "fox", "turtle")
        types.forEach { type ->
            network.summon(type)
            network.tie(type)
            // 次の動物をクリックできるように、つないだまま後ろへ動かす
            network.res.moveAnimals(0.5, -2.5)
        }
        val tied = network.res.animals()
        assertEquals(types.map { it.uppercase() }, tied.map { it.type })
        network.assertMovesToMain(tied)
        // 届いた動物は同じ場所に重なっているので、並べて撮り直す
        network.main.moveAnimals(-4.0, 5.0, spacing = 2.0)
        network.alice.teleport(0.0, -60.0, -2.0, 0f, 10f)
        pause(2.seconds)
        network.alice.screenshot("lined-up")
    }

    @Test
    @DisplayName("A horse keeps its speed, jump strength, health, looks and equipment")
    suspend fun `horse abilities`(network: TazunaNetwork) {
        val attributes =
            listOf("movement_speed" to 0.3123, "jump_strength" to 0.8765, "max_health" to 27.0)
                .joinToString(",", "[", "]") { (key, value) -> """{id:"minecraft:$key",base:${value}d}""" }
        // Variant 1027 は、3 (栗毛) + 4 x 256 (黒い斑点)
        network.summon(
            "horse",
            """Tame:1b,Owner:${intArray(network.alice.uuid)},Variant:1027,Health:13.5f,attributes:$attributes,""" +
                "equipment:{saddle:{id:saddle,count:1},body:{id:diamond_horse_armor,count:1}}",
        )
        val tied = network.tie("horse")
        val horse = tied.single()
        assertEquals(0.3123, horse.attributes["movement_speed"])
        assertEquals(0.8765, horse.attributes["jump_strength"])
        assertEquals(27.0, horse.attributes["max_health"])
        assertEquals(13.5, horse.health)
        assertTrue("Variant:1027" in horse.data, horse.data.toString())
        assertTrue(horse.data.any { "saddle" in it && "diamond_horse_armor" in it }, horse.data.toString())
        network.assertMovesToMain(tied)
    }

    @Test
    @DisplayName("A baby keeps its age and colour, and a rider that is not a target stays behind")
    suspend fun `baby and rider`(network: TazunaNetwork) {
        network.summon("sheep", """Age:-24000,AgeLocked:1b,Color:6b""")
        val sheep = network.tie("sheep")
        assertTrue(sheep.single().data.containsAll(listOf("Age:-24000", "Color:6b")), sheep.toString())
        network.assertMovesToMain(sheep, "sheep")

        network.alice.switchTo("res")
        network.summon("horse", """Tame:1b,Owner:${intArray(network.alice.uuid)},Passengers:[{id:villager,CustomName:"$ANIMAL_NAME",NoAI:1b}]""")
        val (horse, villager) = network.tie("horse")
        assertEquals("HORSE", villager.vehicle)
        network.alice.switchTo("main")
        awaitUntil("the horse has arrived on main") { network.main.animals().size == 2 && TestDatabase.count() == 0 }
        assertEquals(listOf(horse.copy(leashedTo = null), sheep.single().copy(leashedTo = null)), network.main.animals())
        assertEquals(listOf(villager.copy(vehicle = null)), network.res.animals())
        network.alice.screenshotAnimals("horse-arrived")
    }

    @Test
    @DisplayName("Each player takes only their own animals")
    suspend fun `two players`(network: TazunaNetwork) {
        val (alice, bob) = network.alice to network.bob
        network.summon("cow")
        network.tie("cow")
        // Bob の正面を空ける
        alice.teleport(-5.5, -60.0, 0.5)
        network.res.moveAnimals(-5.5, 2.5)
        network.summon("pig", player = bob)
        val (cow, pig) = network.tie("pig", player = bob)
        assertEquals(listOf("Alice", "Bob"), listOf(cow.leashedTo, pig.leashedTo))

        alice.switchTo("main")
        awaitUntil("the cow has arrived on main") { network.main.animals().isNotEmpty() && TestDatabase.count() == 0 }
        assertEquals(listOf(cow.copy(leashedTo = null)), network.main.animals())
        assertEquals(listOf(pig), network.res.animals(), "the pig of Bob stays with him")
        // 先に着いた Alice から離れた場所に着いても、豚は Bob のそばに現れる
        alice.teleport(20.5, -60.0, 20.5)
        bob.switchTo("main")
        awaitUntil("the pig has arrived on main") { network.main.animals().size == 2 && TestDatabase.count() == 0 }
        assertEquals(listOf(cow, pig).map { it.copy(leashedTo = null) }, network.main.animals())
        assertEquals(emptyList<AnimalState>(), network.res.animals())
        assertTrue(network.main.distanceTo("Bob", pig.uuid) < 3, "the pig is not next to Bob")
        bob.screenshotAnimals("arrived")
    }

    @Test
    @DisplayName("A large animal does not arrive inside the walls next to the player")
    suspend fun `beside walls`(network: TazunaNetwork) {
        // 2 つの壁の角に体を付けて立つ。ラクダをプレイヤーと同じ位置に出すと、頭が壁に埋まる
        network.main.fill(BlockPos(11, -60, 7), BlockPos(11, -56, 11), "minecraft:stone")
        network.main.fill(BlockPos(7, -60, 11), BlockPos(11, -56, 11), "minecraft:stone")
        network.standOnMain(10.7, -60.0, 10.7)
        network.summon("camel")
        val camel = network.tie("camel")
        network.assertMovesToMain(camel)
        network.assertUnharmedOnMain(camel)
    }

    @Test
    @DisplayName("An animal waits until there is enough room for it")
    suspend fun `narrow room`(network: TazunaNetwork) {
        val (low, high) = BlockPos(19, -60, 19) to BlockPos(21, -57, 21)
        // 幅 1 ブロック、高さ 2 ブロックの部屋
        network.main.fill(low, high, "minecraft:glass")
        network.main.fill(BlockPos(20, -60, 20), BlockPos(20, -59, 20), "minecraft:air")
        network.standOnMain(20.5, -60.0, 20.5)
        network.summon("camel")
        val camel = network.tie("camel")
        network.alice.switchTo("main")
        network.assertWaits("no-room")

        network.main.fill(low, high, "minecraft:air")
        network.assertArrivesUnharmed(camel)
        network.alice.screenshotAnimals("arrived")
    }

    @Test
    @DisplayName("An animal waits until the player is near the ground")
    suspend fun `in the air`(network: TazunaNetwork) {
        // 重力をなくして、空中に留まる
        network.alice.switchTo("main")
        network.main.command("attribute Alice minecraft:gravity base set 0")
        network.alice.teleport(0.5, -40.0, 0.5)
        network.alice.switchTo("res")
        network.summon("cow")
        val cow = network.tie("cow")
        network.alice.switchTo("main")
        network.assertWaits("in-the-air")

        network.alice.teleport(0.5, -60.0, 0.5)
        network.main.command("attribute Alice minecraft:gravity base reset")
        network.assertArrivesUnharmed(cow)
    }

    @Test
    @DisplayName("Animals only move from res to main")
    suspend fun `one way`(network: TazunaNetwork) {
        network.summon("cow")
        val cow = network.tie("cow")
        network.assertMovesToMain(cow)

        // main ではつなげない
        network.summon("pig", server = network.main)
        network.rightClickWithSugoiTazuna(server = network.main)
        network.alice.awaitChat(Regex("You cannot use the Sugoi Tazuna on this server\\."))
        network.alice.screenshot("refused-on-main")
        assertEquals(listOf<String?>(null, null), network.main.animals().map { it.leashedTo })
        assertEquals(1, network.main.leads(), "the item is kept")
        // 持ち物はサーバーごとに保存される。次に main へ来るテストに残さない
        network.main.command("clear Alice")

        network.alice.switchTo("res")
        network.assertNothingArrives(network.res)
        assertEquals(listOf("COW", "PIG"), network.main.animals().map { it.type })
    }

    @Test
    @DisplayName("Animals on a plain lead, released or tied to a fence stay on res")
    suspend fun `animals that stay`(network: TazunaNetwork) {
        val alice = network.alice
        // 放した動物。もう一度右クリックすると、すごい手綱が落ちて戻ってくる
        network.summon("cow")
        network.tie("cow")
        alice.useItem()
        eventually { assertEquals(listOf<String?>(null), network.res.animals().map { it.leashedTo }) }
        assertEquals(1, network.res.sugoiTazuna(), "the item is dropped")
        network.res.clear()

        // フェンスにつないだ動物。次の豚をクリックできるように、横へ動かしておく
        network.summon("sheep")
        network.tie("sheep")
        network.res.setBlock(BlockPos(2, -60, 0), "minecraft:oak_fence")
        network.res.moveAnimals(3.5, 2.5)
        alice.look(-90f, 29f)
        alice.useItem()
        val knot = eventually { network.res.animals().single().leashedTo.also { assertTrue(it != null && it != alice.name, "the sheep is tied to $it") } }

        // 普通のリードでつないだ動物
        network.summon("pig")
        alice.give(Key.key("minecraft:lead"))
        alice.useItem()
        eventually { assertEquals(listOf(alice.name, knot), network.res.animals().map { it.leashedTo }) }
        alice.screenshot("plain-lead-and-fence")

        alice.switchTo("main")
        network.assertNothingArrives(network.main)
        assertEquals(listOf("PIG" to null, "SHEEP" to knot), network.res.animals().map { it.type to it.leashedTo })
        alice.switchTo("res")
        alice.screenshotAnimals("stayed")
    }

    @Test
    @DisplayName("An animal that cannot be stored is put back and the item is returned")
    suspend fun `database failure`(network: TazunaNetwork) {
        network.summon("cow")
        val tied = network.tie("cow")
        TestDatabase.refusingInserts {
            network.alice.switchTo("main")
            eventually(20.seconds) { assertEquals(tied.map { it.copy(leashedTo = null) }, network.res.animals()) }
        }
        assertEquals(1, network.res.sugoiTazuna(), "the item is returned")
        network.assertNothingArrives(network.main)
        network.alice.switchTo("res")
        network.alice.screenshotAnimals("put-back")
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

    /** [player] を移動させてから、その正面に動かない [type] を出現させ、クライアントに見えるまで待つ */
    private suspend fun TazunaNetwork.summon(
        type: String,
        nbt: String = "",
        player: Player = alice,
        server: GameServer = res,
    ) {
        player.teleport(0.5, -60.0, 0.5, 0f, 25f)
        server.command("""summon $type 0.5 -60 2.5 {CustomName:"$ANIMAL_NAME",NoAI:1b${if (nbt.isEmpty()) "" else ",$nbt"}}""")
        val name = player.name
        // 大きさは種類ごとに違うので、胴体の真ん中を見る
        var pitch = 0f
        awaitUntil("$type is sent to the client") {
            pitch =
                server.run {
                    val viewer = Bukkit.getPlayerExact(name)!!
                    viewer.world
                        .getNearbyEntities(viewer.location, 5.0, 5.0, 5.0)
                        .firstOrNull { it.type.key.key == type && viewer in it.trackedBy && it.location.z > viewer.location.z }
                        ?.let { Math.toDegrees(atan2(viewer.eyeHeight - it.height / 2, 2.0)).toFloat() }
                } ?: return@awaitUntil false
            true
        }
        player.look(0f, pitch)
    }

    /** 「すごい手綱」を 1 個だけ持たせ、クライアントのマウスで右クリックする */
    private suspend fun TazunaNetwork.rightClickWithSugoiTazuna(
        player: Player = alice,
        server: GameServer = res,
    ) {
        server.command("tazuna give ${player.name}")
        assertEquals(1, server.leads())
        // アイテムと動物がクライアントに届く前にクリックすると、何も起こらない
        server.awaitTicks(10)
        player.useItem()
    }

    /** 目の前の [type] をつないで撮影し、つないだあとの res のすべての動物の状態を返す */
    private suspend fun TazunaNetwork.tie(
        type: String,
        player: Player = alice,
    ): List<AnimalState> {
        val before = res.animals().count { it.leashedTo == player.name }
        rightClickWithSugoiTazuna(player)
        eventually { assertEquals(before + 1, res.animals().count { it.leashedTo == player.name }, "animals tied by ${player.name} with the $type") }
        assertEquals(0, res.leads(), "the item is used up")
        player.screenshot("$type-tied")
        return res.animals()
    }

    /** main に移動し、[tied] がリードなしで 1 体ずつ Alice のそばに届き、動物もリードもほかのどこにも残らないことを確かめる */
    private suspend fun TazunaNetwork.assertMovesToMain(
        tied: List<AnimalState>,
        name: String = "animal",
    ) {
        alice.switchTo("main")
        // 行の削除は出現のあとに確定する。行がなくなれば、同じ動物がもう 1 体現れることはない
        awaitUntil("the animals have arrived on main") { main.animals().size >= tied.size && TestDatabase.count() == 0 }
        assertEquals(tied.map { it.copy(leashedTo = null) }, main.animals(), "animals on main")
        assertEquals(emptyList<AnimalState>(), res.animals(), "animals left on res")
        assertEquals(tied.map { it.uuid }, main.findByUuid(tied), "UUIDs on main")
        assertEquals(emptyList<UUID>(), res.findByUuid(tied), "UUIDs on res")
        assertEquals(0, main.leads(), "leads on main")
        assertEquals(0, res.leads(), "leads on res")
        tied.forEach { assertTrue(main.distanceTo(alice.name, it.uuid) < 3, "${it.type} is not next to Alice") }
        alice.screenshotAnimals("$name-arrived")
    }

    /** 使えなかったときの [refusal] と、アイテムの [itemName] が [player] の言語で書かれていることを確かめ、説明を撮影する */
    private suspend fun TazunaNetwork.assertLanguage(
        player: Player,
        refusal: String,
        itemName: String,
    ) {
        summon("villager", player = player)
        rightClickWithSugoiTazuna(player)
        player.awaitChat(Regex(refusal))
        assertEquals(listOf(itemName to 1), res.itemNames(player.name))
        // 持ち物を開いて、アイテムにカーソルを合わせる
        player.pressKey(KeySym("e"))
        player.mouseMove(496, 494)
        pause(1.seconds)
        player.screenshot("item")
        player.pressKey(KeySym("Escape"))
        res.clear()
    }

    /** 次に main へ移動したときに現れる場所を決めて、res に戻る */
    private suspend fun TazunaNetwork.standOnMain(
        x: Double,
        y: Double,
        z: Double,
    ) {
        alice.switchTo("main")
        alice.teleport(x, y, z)
        alice.switchTo("res")
    }

    /** 到着を調べる間隔 (1 秒) より長く待っても、動物が現れず、預けられたままになることを確かめる */
    private suspend fun TazunaNetwork.assertWaits(name: String) {
        main.awaitTicks(60)
        alice.screenshot(name)
        assertEquals(emptyList<AnimalState>(), main.animals(), "animals on main")
        assertEquals(1, TestDatabase.count(), "stored animals")
    }

    private suspend fun TazunaNetwork.assertArrivesUnharmed(tied: List<AnimalState>) {
        awaitUntil("the animal has arrived on main") { main.animals().isNotEmpty() && TestDatabase.count() == 0 }
        assertUnharmedOnMain(tied)
    }

    /** 窒息や落下のダメージを受ける時間が過ぎても、動物が変わらず、ブロックに埋まっていないことを確かめる */
    private suspend fun TazunaNetwork.assertUnharmedOnMain(tied: List<AnimalState>) {
        main.awaitTicks(60)
        assertEquals(tied.map { it.copy(leashedTo = null) }, main.animals())
        assertEquals(0, main.buriedAnimals(), "animals inside blocks")
    }

    /** 到着を調べる間隔 (1 秒) より長く待っても、[server] の動物が増えないことを確かめる */
    private suspend fun TazunaNetwork.assertNothingArrives(server: GameServer) {
        assertEquals(0, TestDatabase.count(), "stored animals")
        server.awaitTicks(60)
        assertEquals(emptyList<AnimalState>(), server.animals())
    }

    /** 重なっている動物が見えるように、少し離れた場所から撮影する */
    private suspend fun Player.screenshotAnimals(name: String) {
        val at = state().location
        teleport(at.x, at.y, at.z - 5, 0f, 15f)
        // 描画を待つ
        pause(2.seconds)
        screenshot(name)
    }

    /** UUID を NBT の int 配列 ([I;a,b,c,d]) にする */
    private fun intArray(uuid: UUID): String {
        val bytes = ByteBuffer.allocate(Long.SIZE_BYTES * 2).putLong(uuid.mostSignificantBits).putLong(uuid.leastSignificantBits).flip()
        return List(4) { bytes.getInt() }.joinToString(",", "[I;", "]")
    }
}
