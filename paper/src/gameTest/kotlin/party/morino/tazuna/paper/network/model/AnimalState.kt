/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.network.model

import java.io.Serializable
import java.util.UUID

/**
 * サーバー上の動物の状態。サーバーの JVM からテストの JVM にコピーされる
 *
 * @property type 種類
 * @property uuid UUID
 * @property owner 飼い主
 * @property maxHealth 最大体力 (個体ごとに違う能力値の例)
 * @property chest 運んでいるチェストの中身
 * @property vehicle 乗っている動物の種類
 * @property leashedTo リードを持っているプレイヤーの名前。つながれていなければ null
 */
data class AnimalState(
    val type: String,
    val uuid: UUID,
    val owner: UUID?,
    val maxHealth: Double,
    val chest: List<String>,
    val vehicle: String?,
    val leashedTo: String?,
) : Serializable
