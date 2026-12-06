package com.tikrec.app.recorder

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession

object FfmpegEngine {

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    /**
     * Starts a stream-copy remux into a fragmented MP4. Fragmented MP4 keeps the
     * file playable even if the process is killed mid-recording.
     */
    fun start(
        url: String,
        outputPath: String,
        onDone: () -> Unit,
        onSize: (Long) -> Unit,
    ): FFmpegSession {
        val command = "-y -hide_banner -loglevel error " +
            "-reconnect 1 -reconnect_streamed 1 -reconnect_delay_max 5 " +
            "-user_agent \"$UA\" " +
            "-i \"$url\" -c copy -bsf:a aac_adtstoasc " +
            "-movflags +frag_keyframe+empty_moov -f mp4 \"$outputPath\""

        return FFmpegKit.executeAsync(
            command,
            { onDone() },
            { /* logs suppressed; progress comes from statistics */ },
            { stats -> onSize(stats.size) },
        )
    }
}
