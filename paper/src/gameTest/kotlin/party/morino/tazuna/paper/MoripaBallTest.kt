/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper

import net.kyori.adventure.key.Key
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import party.morino.fukurou.eventually
import party.morino.fukurou.world.BlockPos
import party.morino.fukurou.world.GameMode
import party.morino.tazuna.paper.network.ANIMAL_NAME
import party.morino.tazuna.paper.network.TazunaNetwork
import party.morino.tazuna.paper.network.animals
import party.morino.tazuna.paper.network.buriedAnimals
import party.morino.tazuna.paper.network.carriedBalls
import party.morino.tazuna.paper.network.distanceTo
import party.morino.tazuna.paper.network.droppedBalls
import party.morino.tazuna.paper.network.flyingBalls
import party.morino.tazuna.paper.network.giveDatapackBall
import party.morino.tazuna.paper.network.giveMobBall
import party.morino.tazuna.paper.network.hasBallMarks
import party.morino.tazuna.paper.network.model.AnimalState
import party.morino.tazuna.paper.network.leads
import party.morino.tazuna.paper.network.positionOf
import party.morino.tazuna.paper.network.refuseNextSpawn
import party.morino.tazuna.paper.network.removeBallInFlight

/**
 * 以前のデータパックと MobBall のボールを実際のクライアントで投げ、モブが増えも減りもせずに、落ちた場所に現れることを確かめる
 */
@ExtendWith(TazunaNetwork::class)
class MoripaBallTest {
    @Test
    @DisplayName("A stacked datapack ball releases its mob and a rider where it lands")
    suspend fun `datapack ball`(network: TazunaNetwork) {
        // 乗っているモブには、捕まえた場所の座標と UUID が残っている
        val rider = """{id:"minecraft:rabbit",CustomName:"$ANIMAL_NAME",NoAI:1b,UUID:[I;1,2,3,4],Pos:[5000.0d,-60.0d,5000.0d]}"""
        // 捕まえたときにフェンスにつながれていた。リードは、そのときに落ちている
        val leash = "leash:[I;5000,-60,5000]"
        val marks = """Tags:["moripa_ball.summoned_mob"],data:{moripa_ball:{type:0,scale:1.0d}}"""
        val items = "[{Slot:0b,id:diamond,count:7}]"
        val donkey = """{CustomName:"$ANIMAL_NAME",NoAI:1b,Tame:1b,ChestedHorse:1b,Items:$items,$leash,$marks,Passengers:[$rider]}"""
        network.res.command(giveDatapackBall("Alice", """{id:"minecraft:donkey",data:$donkey}""", amount = 2))
        network.throwBall()

        val animals = network.awaitAnimals(2)
        assertEquals(listOf("DONKEY", "RABBIT"), animals.map { it.type })
        assertEquals(listOf("DIAMOND x7"), animals.first().chest)
        assertEquals("DONKEY", animals.last().vehicle)
        network.assertLandedAway(animals)
        assertEquals(1, network.res.carriedBalls("Alice"), "exactly one ball is used up")
        assertEquals(0, network.res.leads(), "the lead was already dropped when the mob was caught")
        network.alice.screenshot("restored")

        // 同じボールをもう 1 つ投げても、乗っているモブの UUID は重ならない
        network.throwBall()
        assertEquals(4, network.awaitAnimals(4).map { it.uuid }.toSet().size)
        assertEquals(0, network.res.carriedBalls("Alice"))
    }

    @Test
    @DisplayName("Nothing is left in the world when one of two riders is refused")
    suspend fun `refused rider`(network: TazunaNetwork) {
        val riders = listOf("rabbit", "chicken").joinToString { """{id:"minecraft:$it",CustomName:"$ANIMAL_NAME",NoAI:1b}""" }
        val camel = """{CustomName:"$ANIMAL_NAME",NoAI:1b,Passengers:[$riders]}"""
        network.res.command(giveDatapackBall("Alice", """{id:"minecraft:camel",data:$camel}"""))
        listOf("RABBIT", "CHICKEN").forEach { refused ->
            val mark = network.alice.mark()
            network.res.refuseNextSpawn(refused)
            network.throwBall()
            network.alice.awaitChat(Regex("The mob could not be released\\..*"), after = mark)
            assertEquals(emptyList<AnimalState>(), network.res.animals(), "$refused was refused")
            assertEquals(1, network.res.carriedBalls("Alice"))
        }
    }

    @Test
    @DisplayName("A MobBall ball in the off hand releases its mob where it lands")
    suspend fun `mobball in the off hand`(network: TazunaNetwork) {
        network.res.giveMobBall("Alice", amount = 3)
        network.throwBall()

        val animals = network.awaitAnimals(1)
        assertEquals("COW", animals.single().type)
        network.assertLandedAway(animals)
        assertEquals(2, network.res.carriedBalls("Alice"), "exactly one ball is used up")
        assertEquals(0, network.res.droppedBalls())
    }

    @Test
    @DisplayName("A mob appears in front of the wall, and a mob without room stays in the ball")
    suspend fun `low corridor`(network: TazunaNetwork) {
        // 高さ 2 ブロックの通路と、突き当たりの薄い壁。壁の向こうは広い
        network.res.fill(BlockPos(-3, -58, 2), BlockPos(3, -57, 8), "minecraft:stone")
        network.res.fill(BlockPos(-3, -60, 8), BlockPos(3, -57, 8), "minecraft:glass_pane")
        try {
            network.res.command(giveDatapackBall("Alice", mob("camel")))
            network.throwBall()
            network.alice.awaitChat(Regex("There is no room for your animal.*"))
            assertEquals(emptyList<AnimalState>(), network.res.animals())
            assertEquals(1, network.res.carriedBalls("Alice"), "the ball is returned once")
            assertEquals(0, network.res.droppedBalls())

            network.res.command("clear Alice")
            // 村人の高さは 1.95 ブロックで、通路にぎりぎり収まる
            network.res.command(giveDatapackBall("Alice", mob("villager")))
            network.throwBall()
            val villager = network.awaitAnimals(1).single()
            network.alice.screenshot("corridor")
            assertTrue(network.res.positionOf(villager.uuid)[2] in 5.0..8.5, "the villager is in front of the wall")
            assertEquals(0, network.res.buriedAnimals(), "animals inside blocks")
            assertEquals(0, network.res.carriedBalls("Alice"))
        } finally {
            network.res.fill(BlockPos(-3, -60, 2), BlockPos(3, -57, 8), "minecraft:air")
        }
    }

    @Test
    @DisplayName("A ball deflected by a breeze releases its mob only once")
    suspend fun `deflected ball`(network: TazunaNetwork) {
        // テスト用のサーバーはピースフルで、ブリーズはすぐに消えてしまう
        network.res.command("difficulty easy")
        try {
            network.res.command("summon breeze 0.5 -60 6.5 {NoAI:1b,Silent:1b}")
            network.res.command(giveDatapackBall("Alice", mob("cow")))
            network.throwBall()
            val cow = network.awaitAnimals(1).single()
            assertTrue(network.res.positionOf(cow.uuid)[2] < 5.5, "the ball flew back from the breeze")
            network.alice.screenshot("deflected")
            assertEquals(0, network.res.carriedBalls("Alice") + network.res.droppedBalls())
        } finally {
            network.res.command("difficulty peaceful")
        }
    }

    @Test
    @DisplayName("A monster stays in the ball in a peaceful world")
    suspend fun `peaceful world`(network: TazunaNetwork) {
        network.res.command(giveDatapackBall("Alice", mob("zombie")))
        network.throwBall()
        network.alice.awaitChat(Regex("The mob could not be released\\..*"))
        assertEquals(1, network.res.carriedBalls("Alice"))
        assertEquals(emptyList<AnimalState>(), network.res.animals())
    }

    @Test
    @DisplayName("A ball removed in flight goes back to the thrower, or drops without one")
    suspend fun `removed in flight`(network: TazunaNetwork) {
        network.res.command(giveDatapackBall("Alice", mob("cow")))
        network.res.removeBallInFlight("Alice", owned = true)
        network.alice.awaitChat(Regex("The mob was not released, so the ball was returned\\."))
        assertEquals(1, network.res.carriedBalls("Alice"))
        assertEquals(0, network.res.droppedBalls())

        network.res.removeBallInFlight("Alice", owned = false)
        assertEquals(0, network.res.carriedBalls("Alice"))
        assertEquals(1, network.res.droppedBalls())
        assertEquals(emptyList<AnimalState>(), network.res.animals())
    }

    @Test
    @DisplayName("Empty balls of both kinds cannot be thrown, but snowballs can")
    suspend fun `empty balls`(network: TazunaNetwork) {
        network.res.command(giveDatapackBall("Alice", null))
        network.throwBall()
        network.alice.awaitChat(Regex("This ball can no longer be used\\."))
        assertEquals(1, network.res.carriedBalls("Alice"))
        network.res.command("clear Alice")

        val mark = network.alice.mark()
        network.res.giveMobBall("Alice", amount = 1, filled = false)
        network.throwBall()
        network.alice.awaitChat(Regex("This ball can no longer be used\\."), after = mark)
        assertEquals(1, network.res.carriedBalls("Alice"))
        assertEquals(0, network.res.flyingBalls())
        network.res.command("clear Alice")

        network.alice.give(Key.key("minecraft:snowball"))
        network.throwBall()
        eventually { assertEquals(0, network.res.carriedBalls("Alice")) }
    }

    @Test
    @DisplayName("A ball left as a slime ball by the datapack turns back and can be thrown")
    suspend fun `disguised ball`(network: TazunaNetwork) {
        network.res.command(giveDatapackBall("Alice", mob("cow"), item = "slime_ball"))
        network.throwBall()
        eventually { assertEquals(1, network.res.carriedBalls("Alice")) }
        network.throwBall()
        network.assertLandedAway(network.awaitAnimals(1))
        assertEquals(0, network.res.carriedBalls("Alice"))
    }

    @Test
    @DisplayName("A ball thrown in creative mode is kept and never returned twice")
    suspend fun `creative mode`(network: TazunaNetwork) {
        network.alice.gamemode(GameMode.CREATIVE)
        try {
            network.res.command(giveDatapackBall("Alice", mob("cow")))
            network.throwBall()
            network.awaitAnimals(1)
            // 存在しない種類は復元できない
            network.res.command("clear Alice")
            network.res.command(giveDatapackBall("Alice", """{id:"minecraft:unknown_mob",data:{}}"""))
            network.throwBall()
            network.alice.awaitChat(Regex("The mob could not be released\\..*"))
            assertEquals(1, network.res.carriedBalls("Alice"))
            assertEquals(0, network.res.droppedBalls())
        } finally {
            network.alice.gamemode(GameMode.SURVIVAL)
        }
    }

    private fun mob(type: String): String = """{id:"minecraft:$type",data:{CustomName:"$ANIMAL_NAME",NoAI:1b}}"""

    /** 14 ブロックほど先に落ちるように正面を向き、クライアントのマウスで右クリックする */
    private suspend fun TazunaNetwork.throwBall() {
        alice.teleport(0.5, -60.0, 0.5, 0f, 0f)
        // アイテムがクライアントに届く前にクリックすると、何も起こらない
        res.awaitTicks(10)
        alice.useItem()
    }

    /** モブが [count] 体になるのを待ち、そのあとも増えも減りもしないことを確かめる */
    private suspend fun TazunaNetwork.awaitAnimals(count: Int): List<AnimalState> {
        eventually { assertEquals(count, res.animals().size, "restored animals") }
        res.awaitTicks(20)
        assertEquals(0, res.flyingBalls())
        return res.animals().also { assertEquals(count, it.size, "restored animals after a second") }
    }

    /** 投げた人の足元ではなく、落ちた場所に現れ、ボールの目印が残っていないことを確かめる */
    private suspend fun TazunaNetwork.assertLandedAway(animals: List<AnimalState>) =
        animals.forEach {
            assertTrue(res.distanceTo("Alice", it.uuid) in 8.0..20.0, "${it.type} is not where the ball landed")
            assertFalse(res.hasBallMarks(it.uuid), "${it.type} has marks of the ball")
        }
}
