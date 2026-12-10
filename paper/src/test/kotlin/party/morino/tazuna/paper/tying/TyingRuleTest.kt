/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.tying

import org.bukkit.entity.EntityType
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import party.morino.tazuna.paper.TazunaTest
import party.morino.tazuna.paper.config.model.DatabaseConfig
import party.morino.tazuna.paper.config.model.TazunaConfig
import java.util.UUID
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@ExtendWith(TazunaTest::class)
class TyingRuleTest {
    private val player = UUID.randomUUID()
    private val config = TazunaConfig(DatabaseConfig("jdbc:postgresql:a", "a", "a"), "main", listOf("cow", "wolf"))

    @Test
    @DisplayName("Wild animals and own pets can be tied")
    fun allowed() {
        assertNull(TyingRule.refusal(EntityType.COW, null, player, "res", config))
        assertNull(TyingRule.refusal(EntityType.WOLF, player, player, "res", config))
    }

    @Test
    @DisplayName("Other types, other players' pets and wrong servers are refused")
    fun refused() {
        assertNotNull(TyingRule.refusal(EntityType.VILLAGER, null, player, "res", config))
        assertNotNull(TyingRule.refusal(EntityType.WOLF, UUID.randomUUID(), player, "res", config))
        assertNotNull(TyingRule.refusal(EntityType.COW, null, player, "main", config))
        assertNotNull(TyingRule.refusal(EntityType.COW, null, player, null, config))
        assertNotNull(TyingRule.refusal(EntityType.COW, null, player, "res", config.copy(destination = null)))
    }
}
