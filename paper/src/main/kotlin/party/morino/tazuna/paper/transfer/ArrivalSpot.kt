/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.transfer

import org.bukkit.FluidCollisionMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.BlockFace
import org.bukkit.entity.Entity
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector
import kotlin.math.ceil
import kotlin.math.floor

/**
 * 到着した動物や、ボールから出たモブが、窒息したり、溶岩に入ったり、高い所から落ちたりしない場所を探す
 */
object ArrivalSpot {
    // プレイヤーの体の幅の半分。プレイヤーは、どの壁からもこれだけ離れている
    private const val PLAYER_HALF_WIDTH = 0.3

    // 落下のダメージを受けない高さ
    private const val SAFE_FALL = 3.0

    // 床や壁に触れているだけなら、重なっているとみなさない
    private const val TOUCHING = 0.01

    // 坂や階段では、隣のブロックがプレイヤーの足元より高いことがある
    private val STEPS_UP = listOf(0.0, 0.5, 1.0)

    // ずらせる距離に対する割合。狭い通路でも収まる位置が見つかるように、途中も調べる
    private val SHIFTS = listOf(-1.0, -0.5, 0.0, 0.5, 1.0)

    /**
     * [entity] とその乗客が収まる、[player] の位置に最も近い場所を返す。なければ null を返す
     *
     * ずらす距離は、プレイヤーに触れている壁を避けるのに必要な分までにする。これより遠くを探すと、壁の向こう側に出ることがある。
     */
    fun find(
        entity: Entity,
        player: Location,
    ): Location? = search(entity, player, PLAYER_HALF_WIDTH, listOf(player))

    /**
     * [entity] とその乗客が収まる、雪玉の当たった位置 [impact] に最も近い場所を返す。なければ null を返す
     *
     * 雪玉は壁に触れるまで近づくため、体の幅の半分までずらす。[face] はブロックに当たった面で、その面より奥には出さない。
     * 壁や天井に当たったときは体が上に収まらないことがあるため、真下の床の上も調べる。
     */
    fun findAtImpact(
        entity: Entity,
        impact: Location,
        face: BlockFace?,
    ): Location? {
        // 面の上から真下を調べると、当たったブロック自体に触れてしまう
        val start = impact.clone().add((face?.direction ?: Vector()).multiply(TOUCHING))
        val drop = heightOf(entity) + SAFE_FALL
        val floor = impact.world.rayTraceBlocks(start, Vector(0, -1, 0), drop, FluidCollisionMode.NEVER, true)
        val feet = listOfNotNull(impact, floor?.let { impact.clone().apply { y = it.hitPosition.y } })
        return search(entity, impact, 0.0, feet) { face == null || isInFront(it, impact, face) }
    }

    /**
     * [feet] のそれぞれから、壁を避けられる分だけずらした場所のうち、[origin] に最も近い安全なものを返す
     *
     * @param clearance [origin] から壁までの、必ず空いている距離
     * @param accepts 体の範囲が条件を満たすか
     */
    private fun search(
        entity: Entity,
        origin: Location,
        clearance: Double,
        feet: List<Location>,
        accepts: (BoundingBox) -> Boolean = { true },
    ): Location? {
        val width = entity.withRiders().maxOf { it.width }
        val height = heightOf(entity)
        val reach = (width / 2 - clearance).coerceAtLeast(0.0)
        return feet
            .flatMap { foot -> STEPS_UP.flatMap { y -> SHIFTS.flatMap { x -> SHIFTS.map { z -> foot.clone().add(x * reach, y, z * reach) } } } }
            .sortedBy { it.distanceSquared(origin) }
            .firstOrNull {
                val body = BoundingBox.of(it, width / 2, 0.0, width / 2).expand(0.0, 0.0, 0.0, 0.0, height, 0.0)
                accepts(body) && isSafe(origin.world, body)
            }
    }

    private fun heightOf(entity: Entity): Double = entity.withRiders().sumOf { it.height }

    /** [body] が、[impact] を通る面 [face] の手前側に収まっているか */
    private fun isInFront(
        body: BoundingBox,
        impact: Location,
        face: BlockFace,
    ): Boolean =
        when (face) {
            BlockFace.EAST -> body.minX >= impact.x - TOUCHING
            BlockFace.WEST -> body.maxX <= impact.x + TOUCHING
            BlockFace.SOUTH -> body.minZ >= impact.z - TOUCHING
            BlockFace.NORTH -> body.maxZ <= impact.z + TOUCHING
            BlockFace.DOWN -> body.maxY <= impact.y + TOUCHING
            else -> body.minY >= impact.y - TOUCHING
        }

    private fun isSafe(
        world: World,
        body: BoundingBox,
    ): Boolean {
        val below = BoundingBox(body.minX, body.minY - SAFE_FALL, body.minZ, body.maxX, body.minY, body.maxZ)
        return !world.hasCollisionsIn(body.clone().expand(-TOUCHING)) &&
            !world.contains(body, Material.LAVA) &&
            (world.hasCollisionsIn(below) || world.contains(below, Material.WATER))
    }

    private fun World.contains(
        box: BoundingBox,
        material: Material,
    ): Boolean =
        blocks(box.minX, box.maxX).any { x ->
            blocks(box.minY, box.maxY).any { y -> blocks(box.minZ, box.maxZ).any { z -> getBlockAt(x, y, z).type == material } }
        }

    /** [min] から [max] までに重なるブロックの座標 */
    private fun blocks(
        min: Double,
        max: Double,
    ): IntRange = floor(min).toInt()..<ceil(max).toInt()
}
