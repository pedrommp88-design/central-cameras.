package br.tio.cameras

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource

object Players {
    /** Cria um player RTSP. onState(null) = imagem chegando; onState(texto) = problema. */
    @OptIn(UnstableApi::class)
    fun create(ctx: Context, url: String, onState: (String?) -> Unit): ExoPlayer {
        val player = ExoPlayer.Builder(ctx).build()
        val source = RtspMediaSource.Factory()
            .setForceUseRtpTcp(true)
            .setTimeoutMs(8000)
            .createMediaSource(MediaItem.fromUri(url))
        player.setMediaSource(source)
        player.volume = 0f
        player.playWhenReady = true
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) onState(null)
            }

            override fun onPlayerError(error: PlaybackException) {
                onState("Sem imagem.\nConfira a senha e se o celular está no mesmo Wi-Fi da câmera.")
            }
        })
        player.prepare()
        return player
    }
}
