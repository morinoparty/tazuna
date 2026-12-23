/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.config

import com.typesafe.config.ConfigFactory
import com.typesafe.config.ConfigValueType
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.hocon.Hocon
import kotlinx.serialization.hocon.decodeFromConfig
import party.morino.tazuna.paper.config.model.TazunaConfig
import java.io.File

/**
 * HOCON 形式の config.conf を読み込む
 */
@OptIn(ExperimentalSerializationApi::class)
object ConfigLoader {
    /**
     * 設定ファイルを読み込む
     *
     * @throws com.typesafe.config.ConfigException 構文や値の型が正しくない場合
     * @throws IllegalArgumentException キーが足りない場合や、値が使えない場合
     */
    fun load(file: File): TazunaConfig {
        // resolve で ${?TAZUNA_DATABASE_URL} などの環境変数を展開する
        val config = ConfigFactory.parseFile(file).resolve()
        // kotlinx.serialization の型エラーは行番号しか示さないため、キーが分かるように先に確認する
        STRING_KEYS.filter(config::hasPath).forEach {
            require(config.getValue(it).valueType() == ConfigValueType.STRING) { "$it must be a quoted string" }
        }
        if (config.hasPath(RESTORE_MORIPA_BALL)) {
            require(config.getValue(RESTORE_MORIPA_BALL).valueType() == ConfigValueType.BOOLEAN) { "$RESTORE_MORIPA_BALL must be true or false" }
        }
        config.getStringList("target-entities")
        return Hocon.decodeFromConfig(config)
    }

    private const val RESTORE_MORIPA_BALL = "restore-moripa-ball"

    private val STRING_KEYS = listOf("database.url", "database.user", "database.password", "destination", "default-locale")
}
