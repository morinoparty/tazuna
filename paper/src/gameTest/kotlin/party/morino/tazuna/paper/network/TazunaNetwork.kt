/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.network

import party.morino.fukurou.FukurouConfig
import party.morino.fukurou.awaitUntil
import party.morino.fukurou.junit.GameServerExtension
import party.morino.fukurou.plugin.PluginSource
import party.morino.fukurou.server.GameServer
import party.morino.fukurou.server.ServerSpec
import party.morino.fukurou.server.ServerType
import party.morino.fukurou.server.velocity.Velocity
import java.util.Locale
import kotlin.io.path.Path
import kotlin.io.path.readText

/**
 * Velocity の後ろに、移動元の res と移動先の main を置いたネットワーク
 */
class TazunaNetwork : GameServerExtension() {
    /** 動物を連れて移動するプレイヤー。最初は res に参加する */
    val alice by player("Alice")

    /** 同じサーバーに参加する、もう 1 人のプレイヤー。クライアントの言語は日本語 (Alice は英語) */
    val bob by player("Bob", locale = Locale.JAPAN)

    /** 移動元のサーバー */
    val res: GameServer get() = server.backend("res")

    /** 移動先のサーバー */
    val main: GameServer get() = server.backend("main")

    override fun type(config: FukurouConfig): ServerType = Velocity.fromProperties(config, defaultVersion = "26.3")

    override fun ServerSpec.configure() {
        label = "tazuna"
        TestDatabase.createSchema()
        // 最初に宣言したサーバーが、プレイヤーが参加するサーバーになる
        tazunaServer("res", destination = "main")
        tazunaServer("main", destination = null)
    }

    /** 前のテストが失敗しても、残った動物やアイテムが次のテストに混ざらないようにする */
    override suspend fun GameServer.setUp() {
        // テーブルができていれば、res は自分のサーバー名も確認できている
        awaitUntil("Tazuna on res knows its name and has created its table") { TestDatabase.hasTable() }
        TestDatabase.clear()
        backends.forEach { it.clear() }
    }

    /** Tazuna を入れたサーバーを宣言する */
    private fun ServerSpec.tazunaServer(
        name: String,
        destination: String?,
    ) = backend(name) {
        // サーバー 3 台とクライアント 2 台が同時に動くため、小さくする
        serverHeap = "1G"
        plugins { underTest(PluginSource.systemProperty("tazuna")) }
        file(
            "plugins/Tazuna/config.conf",
            // 配布する設定ファイルの対象の動物をそのまま使い、接続先と移動先だけを上書きする
            DEFAULT_CONFIG +
                """
            database {
              url = "${TestDatabase.url}"
              user = "${TestDatabase.user}"
              password = "${TestDatabase.password}"
            }
            ${destination?.let { "destination = \"$it\"" }.orEmpty()}
            """.trimIndent(),
        )
    }

    private companion object {
        val DEFAULT_CONFIG = Path("src/main/resources/config.conf").readText()
    }
}
