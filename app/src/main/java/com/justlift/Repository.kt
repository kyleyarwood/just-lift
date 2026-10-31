package com.justlift

import kotlinx.serialization.json.Json
import java.io.File

val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = false
}

/** Whole app state lives in one JSON file; it's small and makes export/import trivial. */
class Repository(private val file: File) {

    fun load(): AppData {
        if (!file.exists()) return AppData()
        return runCatching { AppJson.decodeFromString(AppData.serializer(), file.readText()) }
            .getOrElse {
                // Keep the unreadable file around rather than silently losing it.
                file.copyTo(File(file.parentFile, "data.corrupt.${System.currentTimeMillis()}.json"))
                AppData()
            }
    }

    @Synchronized
    fun save(data: AppData) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(AppJson.encodeToString(AppData.serializer(), data))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    companion object {
        fun export(data: AppData): String =
            Json(from = AppJson) { prettyPrint = true }.encodeToString(AppData.serializer(), data)

        fun import(text: String): AppData = AppJson.decodeFromString(AppData.serializer(), text)
    }
}
