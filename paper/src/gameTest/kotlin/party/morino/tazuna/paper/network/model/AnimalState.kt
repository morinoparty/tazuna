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
 * @property health 今の体力
 * @property attributes 能力値 (速さ、ジャンプ力、最大体力など) のキーと基本値
 * @property chest 運んでいるチェストの中身
 * @property vehicle 乗っている動物の種類
 * @property data 保存されるデータのうち、場所やリードのように移動で変わるものを除いたもの (毛色や種類などの個体差を含む)
 * @property leashedTo リードを持っているプレイヤーの名前。つながれていなければ null
 */
data class AnimalState(
    val type: String,
    val uuid: UUID,
    val owner: UUID?,
    val health: Double,
    val attributes: Map<String, Double>,
    val chest: List<String>,
    val vehicle: String?,
    val data: List<String>,
    val leashedTo: String?,
) : Serializable
