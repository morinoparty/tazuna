/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

package party.morino.tazuna.paper.network

import com.google.common.io.ByteStreams
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerRegisterChannelEvent
import org.bukkit.plugin.messaging.PluginMessageListener
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import party.morino.tazuna.paper.Tazuna

/**
 * プロキシに登録されている、このサーバーの名前
 *
 * Paper は自分の名前を知らないため、最初に参加したプレイヤーの接続を使ってプロキシに問い合わせる。
 */
class ServerName :
    Listener,
    PluginMessageListener,
    KoinComponent {
    private val plugin: Tazuna by inject()

    /** サーバー名。プロキシから返事が来るまでは null */
    var value: String? = null
        private set

    /** プロキシとの通信に使うチャンネルを登録する */
    fun registerChannels() {
        val messenger = plugin.server.messenger
        messenger.registerOutgoingPluginChannel(plugin, CHANNEL)
        messenger.registerIncomingPluginChannel(plugin, CHANNEL, this)
    }

    /**
     * 名前を問い合わせる。PlayerJoinEvent の時点ではチャンネルが未登録で返事が来ないため、登録を待って送る
     */
    @EventHandler
    fun onRegisterChannel(event: PlayerRegisterChannelEvent) {
        if (value != null || event.channel != CHANNEL) return
        val request = ByteStreams.newDataOutput().apply { writeUTF(SUB_CHANNEL) }
        event.player.sendPluginMessage(plugin, CHANNEL, request.toByteArray())
    }

    override fun onPluginMessageReceived(
        channel: String,
        player: Player,
        message: ByteArray,
    ) {
        val response = ByteStreams.newDataInput(message)
        // 同じチャンネルには、ほかのプラグインへの返事も届く
        if (response.readUTF() != SUB_CHANNEL) return
        value = response.readUTF()
    }

    private companion object {
        const val CHANNEL = "BungeeCord"
        const val SUB_CHANNEL = "GetServer"
    }
}
