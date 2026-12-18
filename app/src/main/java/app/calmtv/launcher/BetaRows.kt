package app.calmtv.launcher

import app.calmtv.launcher.data.*

internal fun arrangeRows(rows: List<RowContent>, settings: Settings): List<RowContent> {
    val sources = rows.filter { it.spec.kind in setOf(RowSpec.Kind.KODI, RowSpec.Kind.PLAY_NEXT) }
    val merge = settings.unified && sources.size == 2
    return rows.mapNotNull { row ->
        val limit = settings.limits[row.spec.key] ?: Int.MAX_VALUE
        if (!merge || row !in sources) row.copy(programs = row.programs.take(limit))
        else if (row != sources.first()) null
        else {
            val streams = sources.map { source ->
                source.programs.filter {
                    (it.kodiRef != null || !it.intentUri.isNullOrBlank()) &&
                        (it.durationMs <= 0 || it.positionMs < it.durationMs)
                }
            }
            val merged = (0 until streams.maxOf { it.size }).flatMap { i -> streams.mapNotNull { it.getOrNull(i) } }
                .distinctBy { it.pkg to (it.kodiRef ?: it.intentUri) }
            row.copy(spec = row.spec.copy(title = "Continue watching · All"),
                programs = merged.take(limit), combined = true)
        }
    }
}
