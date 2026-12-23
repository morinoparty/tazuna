/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.transfer

import org.bukkit.entity.Entity
import org.bukkit.entity.Mob
import org.bukkit.util.Vector

/** このエンティティと、その上に乗っているすべてのエンティティ */
fun Entity.withRiders(): List<Entity> = listOf(this) + passengers.flatMap { it.withRiders() }

/** 乗っているものも含めて、出現した直後に消えたり、落下のダメージを受けたりしないようにする */
fun Entity.settle() =
    withRiders().forEach {
        // つながれていない動物は、プレイヤーから離れると自然に消えることがある
        if (it is Mob) it.removeWhenFarAway = false
        // 落下やジャンプの途中で預けられていることがある
        it.velocity = Vector()
        it.fallDistance = 0f
    }
