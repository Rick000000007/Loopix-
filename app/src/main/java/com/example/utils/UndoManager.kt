package com.example.utils

interface Command {
    fun execute()
    fun undo()
}

class ActionCommand(
    val redoAction: () -> Unit,
    val undoAction: () -> Unit
) : Command {
    override fun execute() { redoAction() }
    override fun undo() { undoAction() }
}

class UndoManager {
    var onStateChanged: (() -> Unit)? = null
    private val undoStack = java.util.ArrayDeque<Command>()
    private val redoStack = java.util.ArrayDeque<Command>()
    
    fun execute(command: Command) {
        command.execute()
        undoStack.push(command)
        if (undoStack.size > 100) {
            undoStack.removeLast()
        }
        redoStack.clear()
        onStateChanged?.invoke()
    }
    
    fun undo() {
        if (undoStack.isNotEmpty()) {
            val command = undoStack.pop()
            command.undo()
            redoStack.push(command)
            onStateChanged?.invoke()
        }
    }
    
    fun redo() {
        if (redoStack.isNotEmpty()) {
            val command = redoStack.pop()
            command.execute()
            undoStack.push(command)
            onStateChanged?.invoke()
        }
    }
    
    fun clear() {
        undoStack.clear()
        redoStack.clear()
        onStateChanged?.invoke()
    }
}
