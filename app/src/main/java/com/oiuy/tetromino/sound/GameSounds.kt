package com.oiuy.tetromino.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.oiuy.tetromino.game.GameEvent
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * Plays the chosen [Soundscape].
 *
 * Sounds play through a [SoundPool] marked as game sound effects. The game never asks Android for
 * audio focus, so music, podcasts and calls in other apps keep playing; the game's sounds simply
 * play on top, at the media volume. Choose [Soundscape.OFF] for silence.
 *
 * The first time a soundscape is chosen its sounds are synthesised on a background thread and
 * cached as WAV files; after that they load straight from the cache. Use from the main thread.
 */
class GameSounds(context: Context) {
    private val cacheRoot = File(context.applicationContext.cacheDir, "sounds")
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "tetromino-sounds").apply { priority = Thread.MIN_PRIORITY; isDaemon = true }
    }
    private val main = Handler(Looper.getMainLooper())
    private val delayedToken = Any()
    private val cues = SoundCues()
    private val random = Random.Default

    var soundscape: Soundscape = Soundscape.OFF
        private set
    /** SoundPool sample ids of the current soundscape, by sound and take. */
    private var samples: Map<SoundId, IntArray> = emptyMap()
    private val ready = HashSet<Int>()
    /** Peak and length of each loaded sample, for [headroom]. */
    private var info: Map<Int, Wav.Info> = emptyMap()
    private val headroom = Headroom()
    /** Samples of the current set that SoundPool is still loading. */
    private val loading = HashSet<Int>()
    private var previewWhenReady = false
    private val lastTake = HashMap<SoundId, Int>()
    private val walkDirection = HashMap<SoundId, Int>()
    /** Bumped on every switch, so a load finishing for an earlier choice is ignored. */
    private var generation = 0
    /** Recently started streams, so [stopAll] can stop them. */
    private val streams = IntArray(MAX_STREAMS * 2)
    private var streamCursor = 0
    private var released = false

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            // Ignore samples of a set that was switched away from while loading.
            if (loading.remove(sampleId) && status == 0) ready += sampleId
            if (loading.isEmpty() && samples.isNotEmpty() && previewWhenReady) {
                previewWhenReady = false
                playPreview()
            }
        }
    }

    /** Switch to [scape], loading (and if needed making) its sounds. The old set is unloaded. */
    fun setSoundscape(scape: Soundscape) {
        if (released || scape == soundscape) return
        soundscape = scape
        cancelPending()
        for (ids in samples.values) for (id in ids) pool.unload(id)
        samples = emptyMap()
        info = emptyMap()
        headroom.clear()
        ready.clear()
        loading.clear()
        previewWhenReady = false
        lastTake.clear()
        walkDirection.clear()
        val gen = ++generation
        val voices = scape.voices() ?: return
        worker.execute {
            val files = try {
                prepareFiles(scape, voices)
            } catch (e: Exception) {
                Log.w(TAG, "Could not make the ${scape.label} sounds", e)
                return@execute
            }
            main.post { load(gen, files) }
        }
    }

    /** Play the sounds that go with a game [event]. [now] is a clock in seconds. */
    fun onEvent(event: GameEvent, now: Double) {
        if (soundscape == Soundscape.OFF) return
        for (cue in cues.cues(event, now)) play(cue)
    }

    /** A short sample of the current soundscape, for the Options screen. Waits for it to load. */
    fun preview() {
        if (soundscape == Soundscape.OFF) return
        if (loading.isNotEmpty() || samples.isEmpty()) previewWhenReady = true else playPreview()
    }

    /** Drop sounds that are waiting to start (for example on pause or when leaving the game). */
    fun cancelPending() {
        main.removeCallbacksAndMessages(delayedToken)
    }

    /** Stop everything now, for example when the app goes to the background. */
    fun stopAll() {
        cancelPending()
        for (i in streams.indices) {
            if (streams[i] != 0) pool.stop(streams[i])
            streams[i] = 0
        }
        headroom.clear()
    }

    fun release() {
        if (released) return
        released = true
        cancelPending()
        worker.shutdownNow()
        pool.release()
    }

    // ------------------------------------------------------------------ internals

    private fun playPreview() {
        play(Cue(SoundId.SOFT_DROP, 0.5f))
        play(Cue(SoundId.HARD_DROP, SoundCues.hardDropVolume(10), delay = 0.25))
        play(Cue(SoundId.CLEAR_2, SoundCues.clearVolume(2f), delay = 0.7))
    }

    private fun play(cue: Cue) {
        if (cue.delay > 0.0) {
            val now = cue.copy(delay = 0.0)
            main.postAtTime({ play(now) }, delayedToken, android.os.SystemClock.uptimeMillis() + (cue.delay * 1000).toLong())
            return
        }
        val voices = soundscape.voices() ?: return
        val takes = samples[cue.id] ?: return
        val take = if (voices.walksTakes(cue.id)) walkTake(cue.id, takes.size) else pickTake(cue.id, takes.size)
        val sample = takes[take]
        if (sample !in ready) return
        val jitter = voices.pitchJitter(cue.id)
        val rate = (cue.rate * (1f + jitter * (random.nextFloat() * 2f - 1f))).coerceIn(0.5f, 2f)
        val quieter = 1f - voices.volumeJitter(cue.id) * random.nextFloat()
        val volume = (cue.volume * voices.level(cue.id) * quieter).coerceIn(0f, 1f)
        val meta = info[sample] ?: return
        // Keep the sum of everything playing below full scale: duck or thin out when sounds pile up.
        val now = android.os.SystemClock.uptimeMillis() / 1000.0
        val priority = priorityOf(cue.id)
        val plan = headroom.plan(now, meta.peak, volume, important = priority >= 2)
        if (plan.volume <= 0f) return
        val stream = pool.play(sample, plan.volume, plan.volume, priority, 0, rate)
        if (stream != 0) {
            streams[streamCursor] = stream
            streamCursor = (streamCursor + 1) % streams.size
            for (v in headroom.started(now, stream, meta.peak, plan, meta.seconds / rate)) {
                pool.setVolume(v.stream, v.volume, v.volume)
            }
        }
    }

    /** A random take, never the same one twice running when there is a choice. */
    private fun pickTake(id: SoundId, count: Int): Int {
        if (count <= 1) return 0
        val last = lastTake[id]
        var t = if (last == null) random.nextInt(count) else random.nextInt(count - 1)
        if (last != null && t >= last) t++
        lastTake[id] = t
        return t
    }

    /**
     * Step one or two takes up or down from the last one, turning back at the ends, so takes that
     * are notes in order make a wandering little tune and never repeat a note twice running.
     */
    private fun walkTake(id: SoundId, count: Int): Int {
        if (count <= 1) return 0
        val last = lastTake[id] ?: random.nextInt(count)
        val step = if (count > 3 && random.nextInt(4) == 0) 2 else 1
        var dir = walkDirection[id] ?: if (random.nextBoolean()) 1 else -1
        if (random.nextInt(5) == 0) dir = -dir
        var t = last + dir * step
        if (t !in 0 until count) {
            dir = -dir
            t = (last + dir * step).coerceIn(0, count - 1)
        }
        walkDirection[id] = dir
        lastTake[id] = t
        return t
    }

    private fun load(gen: Int, files: Map<SoundId, List<Pair<File, Wav.Info>>>) {
        if (released || gen != generation) return
        val map = HashMap<SoundId, IntArray>()
        val meta = HashMap<Int, Wav.Info>()
        for ((id, list) in files) {
            map[id] = IntArray(list.size) { i ->
                pool.load(list[i].first.path, 1).also { loading += it; meta[it] = list[i].second }
            }
        }
        samples = map
        info = meta
    }

    /** Write any missing WAV files for [scape] (background thread). */
    private fun prepareFiles(scape: Soundscape, voices: Voices): Map<SoundId, List<Pair<File, Wav.Info>>> {
        val dir = File(cacheRoot, "v$SOUND_VERSION/${scape.name.lowercase()}")
        cacheRoot.listFiles()?.filter { it.name != "v$SOUND_VERSION" }?.forEach { it.deleteRecursively() }
        dir.mkdirs()
        val out = LinkedHashMap<SoundId, List<Pair<File, Wav.Info>>>()
        for (id in SoundId.entries) {
            out[id] = (0 until voices.variants(id)).map { take ->
                val f = File(dir, "${id.name.lowercase()}_$take.wav")
                if (!f.isFile || f.length() <= 44) {
                    val tmp = File(dir, f.name + ".tmp")
                    tmp.writeBytes(Wav.encode(voices.render(id, take)))
                    tmp.renameTo(f)
                }
                f to Wav.measure(f.readBytes())
            }
        }
        return out
    }

    private fun priorityOf(id: SoundId): Int = when (id) {
        SoundId.MOVE, SoundId.SOFT_DROP, SoundId.ROTATE -> 0
        SoundId.LOCK, SoundId.HOLD, SoundId.COMBO -> 1
        else -> 2
    }

    companion object {
        private const val TAG = "GameSounds"
        private const val MAX_STREAMS = Headroom.MAX_VOICES
        /** Raise when any sound changes, so phones re-make their cached copies. */
        const val SOUND_VERSION = 4
    }
}
