package com.kant.wearpiano.rec

import java.io.File

data class NoteEvent(val timeMs: Long, val midi: Int, val velocity: Float)

data class Recording(
    val name: String,
    val title: String,
    val createdAt: Long,
    val events: List<NoteEvent>,
) {
    val durationMs: Long get() = events.lastOrNull()?.timeMs ?: 0

    /** Simple line-based text format (no JSON lib needed, easy to unit test). */
    fun encode(): String = buildString {
        append("#wearpiano v1\n")
        append("title=").append(title.replace('\n', ' ')).append('\n')
        append("created=").append(createdAt).append('\n')
        for (e in events) append(e.timeMs).append(',').append(e.midi).append(',').append("%.3f".format(java.util.Locale.US, e.velocity)).append('\n')
    }

    companion object {
        fun decode(name: String, text: String): Recording {
            var title = name
            var created = 0L
            val ev = ArrayList<NoteEvent>()
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                when {
                    line.isEmpty() || line.startsWith("#") -> {}
                    line.startsWith("title=") -> title = line.removePrefix("title=")
                    line.startsWith("created=") -> created = line.removePrefix("created=").toLongOrNull() ?: 0
                    else -> {
                        val p = line.split(',')
                        if (p.size >= 3) {
                            val t = p[0].toLongOrNull(); val m = p[1].toIntOrNull(); val v = p[2].toFloatOrNull()
                            if (t != null && m != null && v != null) ev += NoteEvent(t, m, v)
                        }
                    }
                }
            }
            return Recording(name, title, created, ev.sortedBy { it.timeMs })
        }
    }
}

/** Captures note events relative to the moment recording started. */
class Recorder {
    private var startMs = 0L
    private val events = ArrayList<NoteEvent>()
    @Volatile var active = false
        private set

    fun start(nowMs: Long) { synchronized(this) { events.clear(); startMs = nowMs; active = true } }

    fun record(nowMs: Long, midi: Int, velocity: Float) {
        if (!active) return
        synchronized(this) { events += NoteEvent(nowMs - startMs, midi, velocity) }
    }

    fun stop(): List<NoteEvent> = synchronized(this) { active = false; events.toList() }
}

class RecordingStore(private val dir: File) {
    init { dir.mkdirs() }

    fun list(): List<Recording> = (dir.listFiles { f -> f.name.endsWith(".rec") } ?: emptyArray())
        .mapNotNull { f -> runCatching { Recording.decode(f.nameWithoutExtension, f.readText()) }.getOrNull() }
        .sortedByDescending { it.createdAt }

    fun save(title: String, createdAt: Long, events: List<NoteEvent>): Recording? {
        if (events.isEmpty()) return null
        val name = "rec_$createdAt"
        val r = Recording(name, title, createdAt, events)
        File(dir, "$name.rec").writeText(r.encode())
        return r
    }

    fun delete(name: String) { File(dir, "$name.rec").delete() }
}
