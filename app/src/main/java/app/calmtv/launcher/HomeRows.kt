package app.calmtv.launcher

import app.calmtv.launcher.data.*

internal fun arrangeRows(rows: List<RowContent>, settings: Settings): List<RowContent> {
    val sources = rows.filter { it.spec.kind in setOf(RowSpec.Kind.KODI, RowSpec.Kind.PLAY_NEXT) }
    val merge = settings.unified && sources.size == 2
    return rows.mapNotNull { row ->
        if (!merge || row !in sources) row
        else if (row != sources.first()) null
        else {
            val streams = sources.map { source ->
                source.programs.filter {
                    (it.kodiRef != null || !it.intentUri.isNullOrBlank()) &&
                        (it.durationMs <= 0 || it.positionMs < it.durationMs)
                }
            }
            val merged = (0 until streams.maxOf { it.size }).flatMap { i -> streams.mapNotNull { it.getOrNull(i) } }
                .sortedByDescending { it.engaged }
                .distinctBy { it.externalId ?: (it.pkg + "|" + (it.kodiRef ?: it.intentUri)) }
            row.copy(spec = row.spec.copy(title = "Continue watching · All"),
                programs = merged, combined = true)
        }
    }
}

internal fun suggestions(rows: List<RowContent>, settings: Settings): List<RowContent> {
    val p = settings.personal
    if (!p.smart && p.customRow.isBlank()) return emptyList()
    val all = rows.flatMap { it.programs }.distinctBy { it.externalId ?: it.pkg + "|" + (it.kodiRef ?: it.intentUri ?: it.title) }
        .filter { item ->
            val key = item.intentUri?.takeIf { item.pkg in Packages.YOUTUBE_SOURCES }?.let { Starter.youtubeVideoId(it) }?.let { "yt:$it" } ?: "${item.pkg}:${item.intentUri ?: item.title}"
            key !in settings.completed && (item.durationMs <= 0L || item.positionMs < item.durationMs)
        }
    val result = mutableListOf<RowContent>()
    fun add(id: String, title: String, cards: List<Program>) {
        if (cards.isNotEmpty()) result += RowContent(RowSpec(RowSpec.Kind.CHANNEL, "calm.smart", id, title), cards, true)
    }
    if (p.customRow.isNotBlank()) add("custom", p.customRow, all.filter { item ->
        p.customRow.terms().any { it in (item.title + " " + item.channel.orEmpty()).lowercase() }
    })
    if (p.smart) {
        add("finish", "Finish watching", all.filter { it.durationMs > 0 && it.positionMs >= it.durationMs * .7 })
        add("short", "Under 30 minutes", all.filter { it.durationMs in 1L until 1800000L })
        add("new", "Recently added", all.filter { it.published > 0 }.sortedByDescending { it.published })
        add("episodes","New episodes",all.filter { it.positionMs == 0L && it.subtitle?.contains(Regex("(?i)S[0-9]+ *E[0-9]+")) == true })
        add("weekend","Weekend cinema",all.filter { it.durationMs >= 5400000L })
        add("tonight","Tonight",all.sortedWith(compareByDescending<Program> { it.channel?.lowercase() in p.priority.terms() }
            .thenByDescending { it.positionMs > 0 }.thenByDescending { it.engaged }).take(8))
    }
    return result
}
