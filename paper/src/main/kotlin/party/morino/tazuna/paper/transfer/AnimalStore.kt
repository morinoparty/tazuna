/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.transfer

import org.jetbrains.exposed.v1.core.DatabaseConfig
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.deleteReturning
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.postgresql.ds.PGSimpleDataSource
import party.morino.tazuna.paper.config.model.TazunaConfig
import party.morino.tazuna.paper.transfer.model.StoredAnimal
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 移動中の動物を預ける PostgreSQL
 *
 * すべての処理を 1 本の専用スレッドで行い、メインスレッドを待たせない。
 */
class AnimalStore : KoinComponent {
    private val config: TazunaConfig by inject()
    private val executor = Executors.newSingleThreadExecutor()

    // 出現させたあとで削除を確定できなかった行。2 回出現させないために覚えておく
    private val spawned = mutableSetOf<Long>()
    private var tableReady = false

    private val database by lazy {
        val source =
            PGSimpleDataSource().apply {
                setURL(config.database.url)
                user = config.database.user
                password = config.database.password
                // 応答のないデータベースを待ち続けると、サーバーを停止できなくなる
                connectTimeout = CONNECT_TIMEOUT_SECONDS
                socketTimeout = SOCKET_TIMEOUT_SECONDS
            }
        // 自動で再試行すると、動物を出現させる処理まで 2 回実行される
        Database.connect(source, databaseConfig = DatabaseConfig { defaultMaxAttempts = 1 })
    }

    /** [task] をデータベース用のスレッドで実行する */
    fun run(task: () -> Unit): CompletableFuture<Void> = CompletableFuture.runAsync(task, executor)

    /** 動物を預ける */
    fun insert(animal: StoredAnimal): CompletableFuture<Void> =
        run {
            query {
                AnimalTable.insert {
                    it[player] = animal.player
                    it[sourceServer] = animal.source
                    it[destinationServer] = animal.destination
                    it[data] = animal.data
                }
            }
        }

    /**
     * [players] が連れている、[server] で受け取れる動物の ID を返す。[run] の中で呼び出すこと
     *
     * 移動元に戻ってきたプレイヤーにも返せるように、移動元が [server] の行も対象にする。
     */
    fun findIds(
        players: List<UUID>,
        server: String,
    ): Set<Long> {
        val found =
            query {
                AnimalTable
                    .select(AnimalTable.id)
                    .where {
                        (AnimalTable.player inList players) and
                            ((AnimalTable.destinationServer eq server) or (AnimalTable.sourceServer eq server))
                    }.map { it[AnimalTable.id] }
            }
        return found.toSet() + spawned
    }

    /**
     * 動物を 1 体取り出して [spawn] に渡す。[run] の中で呼び出すこと
     *
     * [spawn] が true を返したときだけ行の削除を確定し、false や例外のときは預けたままにする。
     */
    fun take(
        id: Long,
        spawn: (StoredAnimal) -> Boolean,
    ) {
        query {
            // ほかのサーバーが先に受け取っていれば行がない
            val row = AnimalTable.deleteReturning { AnimalTable.id eq id }.singleOrNull() ?: return@query
            if (id in spawned) return@query
            val animal =
                StoredAnimal(
                    row[AnimalTable.player],
                    row[AnimalTable.sourceServer],
                    row[AnimalTable.destinationServer],
                    row[AnimalTable.data],
                )
            if (spawn(animal)) spawned += id else rollback()
        }
        // ここまで来れば削除が確定している
        spawned -= id
    }

    /** 新しい処理の受け付けをやめ、実行中の処理が終わるまで待つ */
    fun shutdown() {
        executor.shutdown()
        if (!executor.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) executor.shutdownNow()
    }

    /** テーブルがなければ作ってから、1 つのトランザクションで [statement] を実行する */
    private fun <T> query(statement: JdbcTransaction.() -> T): T {
        if (!tableReady) {
            transaction(database) { SchemaUtils.create(AnimalTable) }
            tableReady = true
        }
        return transaction(database, statement = statement)
    }

    private companion object {
        const val CONNECT_TIMEOUT_SECONDS = 5
        const val SOCKET_TIMEOUT_SECONDS = 10
        const val SHUTDOWN_TIMEOUT_SECONDS = 30L
    }
}
