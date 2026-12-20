package com.local.liubai

class UndoRedoManager(private val maxHistory: Int = 100) {

    data class Snapshot(val text: String, val cursor: Int)

    private val history = ArrayDeque<Snapshot>()
    private var currentIndex = -1

    fun reset(initialText: String, initialCursor: Int = initialText.length) {
        history.clear()
        history.addLast(Snapshot(initialText, initialCursor.coerceIn(0, initialText.length)))
        currentIndex = 0
    }

    fun record(text: String, cursor: Int) {
        if (currentIndex >= 0 && currentIndex < history.size) {
            if (history[currentIndex].text == text) return
        }
        while (history.size - 1 > currentIndex) {
            history.removeLast()
        }
        history.addLast(Snapshot(text, cursor.coerceIn(0, text.length)))
        if (history.size > maxHistory) {
            history.removeFirst()
        } else {
            currentIndex++
        }
        if (currentIndex >= history.size) {
            currentIndex = history.size - 1
        }
    }

    fun canUndo(): Boolean = currentIndex > 0

    fun canRedo(): Boolean = currentIndex >= 0 && currentIndex < history.size - 1

    fun undo(): Snapshot? {
        if (!canUndo()) return null
        currentIndex--
        return history[currentIndex]
    }

    fun redo(): Snapshot? {
        if (!canRedo()) return null
        currentIndex++
        return history[currentIndex]
    }
}
