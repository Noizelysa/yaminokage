package com.yaminokage.unicodepad

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class CustomBoardEntry(
    val text: String,
    var label: String = "",
)

@Serializable
data class CustomBoard(
    val id: String,
    var name: String,
    val entries: MutableList<CustomBoardEntry> = mutableListOf(),
)

@Serializable
data class CustomBoardStoreData(
    var activeBoardId: String = "",
    val boards: MutableList<CustomBoard> = mutableListOf(),
)

/**
 * Persists user-created Custom Boards in app-private local storage (filesDir/custom_boards.json).
 */
internal object CustomBoardRepository {
    private const val FILE_NAME = "custom_boards.json"

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Volatile
    private var cached: CustomBoardStoreData? = null

    fun load(context: Context, forceReload: Boolean = false): CustomBoardStoreData {
        if (!forceReload) {
            cached?.let { return it }
        }
        val file = File(context.filesDir, FILE_NAME)
        val loaded = if (file.exists()) {
            try {
                decode(file.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                createDefaultData()
            }
        } else {
            createDefaultData().also { saveToFile(file, it) }
        }
        ensureValidState(loaded)
        cached = loaded
        return loaded
    }

    fun save(context: Context, data: CustomBoardStoreData) {
        ensureValidState(data)
        cached = data
        saveToFile(File(context.filesDir, FILE_NAME), data)
    }

    private fun saveToFile(file: File, data: CustomBoardStoreData) {
        try {
            file.parentFile?.mkdirs()
            file.writeText(encode(data), Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }

    fun encode(data: CustomBoardStoreData): String = json.encodeToString(data)

    fun decode(raw: String): CustomBoardStoreData {
        val decoded = json.decodeFromString<CustomBoardStoreData>(raw)
        ensureValidState(decoded)
        return decoded
    }

    fun createDefaultData(): CustomBoardStoreData {
        val starter = listOf("★", "✦", "♡", "→", "【", "】", "꧁", "꧂", "(◕‿◕)")
            .map { CustomBoardEntry(it) }
            .toMutableList()
        val defaultBoard = CustomBoard(
            id = "board_default",
            name = "My Board",
            entries = starter,
        )
        return CustomBoardStoreData(
            activeBoardId = defaultBoard.id,
            boards = mutableListOf(defaultBoard),
        )
    }

    private fun ensureValidState(data: CustomBoardStoreData) {
        if (data.boards.isEmpty()) {
            data.boards.addAll(createDefaultData().boards)
        }
        if (data.boards.none { it.id == data.activeBoardId }) {
            data.activeBoardId = data.boards.first().id
        }
    }

    fun activeBoard(data: CustomBoardStoreData): CustomBoard {
        ensureValidState(data)
        return data.boards.first { it.id == data.activeBoardId }
    }

    fun addEntry(board: CustomBoard, text: String, label: String = ""): Boolean {
        val trimmed = text
        if (trimmed.isEmpty()) return false
        board.entries.add(CustomBoardEntry(trimmed, label.trim()))
        return true
    }

    fun removeEntry(board: CustomBoard, index: Int): Boolean {
        if (index !in board.entries.indices) return false
        board.entries.removeAt(index)
        return true
    }

    fun moveEntry(board: CustomBoard, fromIndex: Int, toIndex: Int): Boolean {
        if (fromIndex !in board.entries.indices || toIndex !in board.entries.indices) return false
        if (fromIndex == toIndex) return false
        val item = board.entries.removeAt(fromIndex)
        board.entries.add(toIndex, item)
        return true
    }

    fun renameEntry(board: CustomBoard, index: Int, newLabel: String): Boolean {
        if (index !in board.entries.indices) return false
        board.entries[index].label = newLabel.trim()
        return true
    }

    fun renameBoard(board: CustomBoard, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty()) return false
        board.name = clean
        return true
    }

    fun addBoard(data: CustomBoardStoreData, name: String): CustomBoard {
        val clean = name.trim().ifEmpty { "Board ${data.boards.size + 1}" }
        val board = CustomBoard(
            id = "board_${UUID.randomUUID().toString().take(8)}",
            name = clean,
        )
        data.boards.add(board)
        data.activeBoardId = board.id
        return board
    }

    fun deleteBoard(data: CustomBoardStoreData, boardId: String): Boolean {
        if (data.boards.size <= 1) return false
        val removed = data.boards.removeAll { it.id == boardId }
        if (removed) {
            ensureValidState(data)
        }
        return removed
    }
}
