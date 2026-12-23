/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.config.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.entity.EntityType
import org.bukkit.entity.Mob

/**
 * config.conf の内容
 *
 * @property database 動物を預けるデータベース
 * @property destination 移動先のサーバー名。null の場合、このサーバーから動物を連れ出せない
 * @property targetEntities 「すごい手綱」を付けられるエンティティの種類の名前
 * @property defaultLocale 翻訳のない言語のプレイヤーとコンソールに使う言語
 * @property restoreMoripaBall 以前のデータパックか MobBall のボールを投げて、中身のモブを出せるか
 */
@Serializable
data class TazunaConfig(
    val database: DatabaseConfig,
    val destination: String? = null,
    @SerialName("target-entities")
    val targetEntities: List<String>,
    @SerialName("default-locale")
    val defaultLocale: String = "ja_JP",
    @SerialName("restore-moripa-ball")
    val restoreMoripaBall: Boolean = true,
) {
    /** [targetEntities] を Bukkit の種類に変換したもの */
    @Transient
    val targetTypes: Set<EntityType> = targetEntities.map(::parseType).toSet()

    init {
        // 空文字のまま動物を預けると、どのサーバーでも受け取れなくなる
        require(destination == null || destination.isNotBlank()) { "destination must not be blank" }
    }

    /**
     * エンティティの種類の名前を変換する。リードを付けられるのは Mob だけなので、それ以外も設定の誤りとして扱う
     */
    private fun parseType(name: String): EntityType {
        val type = NamespacedKey.fromString(name)?.let { Registry.ENTITY_TYPE.get(it) }
        val entityClass = type?.entityClass
        require(entityClass != null && Mob::class.java.isAssignableFrom(entityClass)) {
            "target-entities has an unknown entity type or one that is not a mob: '$name'"
        }
        return type
    }
}
