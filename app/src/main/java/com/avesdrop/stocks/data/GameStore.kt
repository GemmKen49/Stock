package com.avesdrop.stocks.data

import com.avesdrop.stocks.engine.GameState
import com.avesdrop.stocks.engine.RunHistory
import com.avesdrop.stocks.engine.RunRecord
import kotlinx.serialization.json.Json
import java.io.File

/** Single-slot JSON persistence. Writes are atomic (temp file + rename). */
class GameStore(private val dir: File) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        allowSpecialFloatingPointLiterals = true
    }
    private val saveFile get() = File(dir, "save.json")
    private val historyFile get() = File(dir, "history.json")

    fun load(): GameState? = try {
        if (saveFile.exists()) json.decodeFromString(GameState.serializer(), saveFile.readText()) else null
    } catch (e: Exception) {
        null
    }

    fun save(state: GameState) {
        write(saveFile, json.encodeToString(GameState.serializer(), state))
    }

    fun delete() {
        saveFile.delete()
    }

    fun loadHistory(): MutableList<RunRecord> = try {
        if (historyFile.exists()) {
            json.decodeFromString(RunHistory.serializer(), historyFile.readText()).runs
        } else {
            mutableListOf()
        }
    } catch (e: Exception) {
        mutableListOf()
    }

    fun saveHistory(runs: List<RunRecord>) {
        write(historyFile, json.encodeToString(RunHistory.serializer(), RunHistory(runs.toMutableList())))
    }

    private fun write(target: File, text: String) {
        dir.mkdirs()
        val tmp = File(dir, target.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) {
                target.writeText(text)
                tmp.delete()
            }
        }
    }
}
