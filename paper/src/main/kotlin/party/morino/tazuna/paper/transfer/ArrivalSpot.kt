/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.transfer

import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.entity.Entity
import org.bukkit.util.BoundingBox
import kotlin.math.ceil
import kotlin.math.floor

/**
 * 到着した動物が、窒息したり、溶岩に入ったり、高い所から落ちたりしない場所を探す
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
    ): Location? {
        val width = stack(entity).maxOf { it.width }
        val height = stack(entity).sumOf { it.height }
        val reach = (width / 2 - PLAYER_HALF_WIDTH).coerceAtLeast(0.0)
        return STEPS_UP
            .flatMap { y -> SHIFTS.flatMap { x -> SHIFTS.map { z -> player.clone().add(x * reach, y, z * reach) } } }
            .sortedBy { it.distanceSquared(player) }
            .firstOrNull { isSafe(player.world, BoundingBox.of(it, width / 2, 0.0, width / 2).expand(0.0, 0.0, 0.0, 0.0, height, 0.0)) }
    }

    /** [entity] と、その上に乗っているすべてのエンティティ */
    private fun stack(entity: Entity): List<Entity> = listOf(entity) + entity.passengers.flatMap(::stack)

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
