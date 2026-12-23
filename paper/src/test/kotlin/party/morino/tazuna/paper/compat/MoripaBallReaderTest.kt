/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.compat

import net.kyori.adventure.nbt.BinaryTagIO
import net.kyori.adventure.nbt.CompoundBinaryTag
import net.kyori.adventure.nbt.TagStringIO
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.persistence.PersistentDataType
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import party.morino.tazuna.paper.TazunaTest
import party.morino.tazuna.paper.compat.model.MoripaBall
import java.io.ByteArrayInputStream
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

// アイテムの作成に Bukkit のレジストリが必要
@ExtendWith(TazunaTest::class)
class MoripaBallReaderTest {
    @Test
    @DisplayName("Datapack balls are empty, filled or unreadable")
    fun datapackFormat() {
        assertNull(datapack("{other:1b}"))
        assertEquals(MoripaBall.Empty, datapack("{moripa_ball:{type:0}}"))
        assertEquals(nbt("""{id:"minecraft:cow",Age:5,DataVersion:7,Tags:[],data:{}}"""), filled("""{id:"minecraft:cow",data:{Age:5}}"""))
        // 空とみなすと、中身を失う
        assertIs<MoripaBall.Unreadable>(datapack("{moripa_ball:{entityData:{data:{}}}}"))
        assertIs<MoripaBall.Unreadable>(datapack("{moripa_ball:{entityData:{}}}"))
    }

    @Test
    @DisplayName("Marks of the datapack and the lead are removed and other data is kept")
    fun datapackMarks() {
        // リードは捕まえたときに落ちているため、残すと増える
        val data = """{leash:[I;1,2,3],Tags:["moripa_ball.summoned_mob","pet"],data:{moripa_ball:{type:0},other:1b},Invulnerable:1b,Silent:1b}"""
        val expected = """{id:"cow",DataVersion:7,Tags:["pet"],data:{other:1b},Invulnerable:1b,Silent:1b}"""
        assertEquals(nbt(expected), filled("""{id:"cow",data:$data}"""))
    }

    @Test
    @DisplayName("Mobs frozen and shrunk by an early datapack are normal again")
    fun earlyDatapack() {
        val data = """{Invulnerable:1b,NoAI:1b,Silent:1b,attributes:[{id:"minecraft:scale",base:0.25d},{id:"minecraft:armor",base:2.0d}]}"""
        val attributes = """[{id:"minecraft:scale",base:1.0d},{id:"minecraft:armor",base:2.0d}]"""
        assertEquals(nbt("""{id:"cow",DataVersion:7,Tags:[],data:{},attributes:$attributes}"""), filled("""{id:"cow",data:$data}"""))
    }

    @Test
    @DisplayName("Both MobBall formats are read")
    fun mobBallFormats() {
        assertNull(MoripaBallReader.read(plainSnowball()))
        assertEquals(MoripaBall.Empty, MoripaBallReader.read(emptyBall()))
        assertEquals(MoripaBall.Filled(COW), MoripaBallReader.read(filledBall()))

        val legacy = NamespacedKey("mobball", "mobball")
        val empty = ball { set(legacy, PersistentDataType.STRING, "empty") }
        val filled = ball { set(legacy, PersistentDataType.BYTE_ARRAY, COW_BYTES) }
        assertEquals(MoripaBall.Empty, MoripaBallReader.read(empty))
        assertEquals(MoripaBall.Filled(COW), MoripaBallReader.read(filled))
        assertIs<MoripaBall.Unreadable>(MoripaBallReader.read(ball { set(legacy, PersistentDataType.BYTE_ARRAY, byteArrayOf(1)) }))
    }

    @Test
    @DisplayName("Riders are moved to the place where the ball landed")
    fun riders() {
        val entity = nbt("""{id:"pig",Passengers:[{id:"cow",Pos:[9.0d,9.0d,9.0d],Passengers:[{id:"bat"}]}]}""")
        val bytes = MoripaBallReader.toBytes(entity, Location(null, 1.0, 2.0, 3.0))

        val position = "Pos:[1.0d,2.0d,3.0d]"
        assertEquals(
            nbt("""{id:"pig",Passengers:[{id:"cow",$position,Passengers:[{id:"bat",$position}]}]}"""),
            BinaryTagIO.reader().read(ByteArrayInputStream(bytes), BinaryTagIO.Compression.GZIP),
        )
    }

    private fun datapack(customData: String): MoripaBall? = MoripaBallReader.readDatapack(nbt(customData), 7)

    private fun filled(entityData: String): CompoundBinaryTag =
        assertIs<MoripaBall.Filled>(datapack("{moripa_ball:{type:0,entityData:$entityData}}")).entity

    private fun nbt(snbt: String): CompoundBinaryTag = TagStringIO.tagStringIO().asCompound(snbt)
}
