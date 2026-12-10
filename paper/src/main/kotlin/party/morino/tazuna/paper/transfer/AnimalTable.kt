/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.transfer

import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.java.javaUUID

/**
 * 移動中の動物を預けるテーブル。受け取ったサーバーが行を削除する
 */
object AnimalTable : Table("tazuna_animal") {
    val id = long("id").autoIncrement()
    val player = javaUUID("player").index()
    // source は Exposed の ColumnSet が使っている名前のため、避ける
    val sourceServer = text("source")
    val destinationServer = text("destination")
    val data = binary("data")

    /** 預けた時刻 (UNIX 時間のミリ秒)。運用時の調査に使う */
    val created = long("created").clientDefault { System.currentTimeMillis() }

    override val primaryKey = PrimaryKey(id)
}
