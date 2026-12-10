/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.transfer.model

import java.util.UUID

/**
 * データベースに預ける動物
 *
 * @property player 動物を連れているプレイヤー
 * @property source 移動元のサーバー名
 * @property destination 移動先のサーバー名
 * @property data 動物 (乗っている動物も含む) をシリアライズしたもの。リードと印は含まない
 */
class StoredAnimal(
    val player: UUID,
    val source: String,
    val destination: String,
    val data: ByteArray,
)
