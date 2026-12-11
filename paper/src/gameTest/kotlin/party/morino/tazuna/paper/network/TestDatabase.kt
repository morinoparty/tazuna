/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.network

import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID

/**
 * 動物を預ける PostgreSQL。接続先は環境変数 `TAZUNA_TEST_DATABASE_URL` / `_USER` / `_PASSWORD` で変えられる
 *
 * ほかの実行が預けた動物が混ざらないように、テストの JVM ごとに新しいスキーマを使う。
 */
object TestDatabase {
    private val schema = "game_test_${UUID.randomUUID().toString().replace("-", "")}"
    private val baseUrl = setting("URL", "jdbc:postgresql://localhost:5432/tazuna")

    /** このスキーマだけを見る JDBC の URL */
    val url = baseUrl + (if ('?' in baseUrl) "&" else "?") + "currentSchema=$schema"
    val user = setting("USER", "tazuna")
    val password = setting("PASSWORD", "tazuna")

    /** スキーマを作る。Tazuna が接続する前に呼び出すこと */
    fun createSchema() = connect { it.createStatement().execute("CREATE SCHEMA IF NOT EXISTS $schema") }

    /** Tazuna がテーブルを作り終えたか。作るのは、サーバー名が分かり、プレイヤーがいるときだけ */
    fun hasTable(): Boolean =
        connect {
            val result = it.createStatement().executeQuery("SELECT to_regclass('$schema.tazuna_animal') IS NOT NULL")
            result.next() && result.getBoolean(1)
        }

    /** 預けられている動物の数 */
    fun count(): Int =
        connect {
            val result = it.createStatement().executeQuery("SELECT count(*) FROM tazuna_animal")
            result.next()
            result.getInt(1)
        }

    /** 失敗したテストが預けたままにした動物を消す */
    fun clear() = connect { it.createStatement().execute("DELETE FROM tazuna_animal") }

    /** [block] の間、動物を預ける処理を失敗させる */
    suspend fun refusingInserts(block: suspend () -> Unit) {
        connect { it.createStatement().execute("ALTER TABLE tazuna_animal ADD CONSTRAINT refuse_inserts CHECK (false) NOT VALID") }
        try {
            block()
        } finally {
            connect { it.createStatement().execute("ALTER TABLE tazuna_animal DROP CONSTRAINT refuse_inserts") }
        }
    }

    private fun <T> connect(block: (Connection) -> T): T = DriverManager.getConnection(url, user, password).use(block)

    private fun setting(
        name: String,
        default: String,
    ): String = System.getenv("TAZUNA_TEST_DATABASE_$name")?.ifBlank { null } ?: default
}
