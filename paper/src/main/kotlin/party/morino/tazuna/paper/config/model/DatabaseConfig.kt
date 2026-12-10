/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.config.model

import kotlinx.serialization.Serializable

/**
 * 動物を預ける PostgreSQL への接続設定
 *
 * @property url JDBC の URL
 * @property user ユーザー名
 * @property password パスワード
 */
@Serializable
data class DatabaseConfig(
    val url: String,
    val user: String,
    val password: String,
) {
    init {
        // 接続は後から行うため、明らかな間違いは起動時に知らせる
        require(url.startsWith("jdbc:postgresql:")) { "database.url must start with 'jdbc:postgresql:'" }
    }
}
