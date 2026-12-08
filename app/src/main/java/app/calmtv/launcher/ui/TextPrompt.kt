package app.calmtv.launcher.ui

enum class TextKind { TEXT, NUMBER, PASSWORD }

/** Asks for a line of text (title, current value, kind, then the result). */
typealias TextPrompt = (title: String, current: String, kind: TextKind, onDone: (String) -> Unit) -> Unit
