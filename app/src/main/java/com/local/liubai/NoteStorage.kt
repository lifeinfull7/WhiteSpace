package com.local.liubai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class NoteStorage(private val context: Context) {

    private val prefs = context.getSharedPreferences("liubai_prefs", Context.MODE_PRIVATE)
    private val notesFile = File(context.filesDir, "liubai_notes.json")

    companion object {
        private const val KEY_ZONE_ID = "zone_id"
        private const val KEY_ZONE_NAME = "zone_name"
        private const val KEY_TAGS_JSON = "tags_json"

        val DEFAULT_TAGS = listOf(
            SceneTag("🏠", "家"),
            SceneTag("🛋️", "沙发"),
            SceneTag("🛏️", "床上"),
            SceneTag("💤", "睡觉"),
            SceneTag("🫕", "厨房"),
            SceneTag("🛣️", "路上"),
            SceneTag("🏙️", "街道"),
            SceneTag("🚇", "地铁"),
            SceneTag("🚄", "高铁"),
            SceneTag("🚌", "公交车"),
            SceneTag("🏢", "公司"),
            SceneTag("🏫", "学校"),
            SceneTag("🛍️", "商场"),
            SceneTag("🏦", "银行"),
            SceneTag("🍽️", "餐厅")
        )
    }

    fun getZoneId(): String = prefs.getString(KEY_ZONE_ID, "Asia/Hong_Kong") ?: "Asia/Hong_Kong"

    fun getZoneName(): String = prefs.getString(KEY_ZONE_NAME, "香港 (UTC+8)") ?: "香港 (UTC+8)"

    fun saveTimezone(zoneId: String, zoneName: String) {
        prefs.edit()
            .putString(KEY_ZONE_ID, zoneId)
            .putString(KEY_ZONE_NAME, zoneName)
            .apply()
    }

    fun loadTags(): MutableList<SceneTag> {
        val raw = prefs.getString(KEY_TAGS_JSON, null) ?: return DEFAULT_TAGS.toMutableList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<SceneTag>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val emoji = obj.optString("emoji", "")
                val label = obj.optString("label", "")
                if (label.isNotBlank()) {
                    list.add(SceneTag(emoji, label))
                }
            }
            if (list.isEmpty()) DEFAULT_TAGS.toMutableList() else list
        } catch (_: Exception) {
            DEFAULT_TAGS.toMutableList()
        }
    }

    fun saveTags(tags: List<SceneTag>) {
        val arr = JSONArray()
        for (t in tags) {
            arr.put(JSONObject().apply {
                put("emoji", t.emoji)
                put("label", t.label)
            })
        }
        prefs.edit().putString(KEY_TAGS_JSON, arr.toString()).apply()
    }

    fun loadNotes(): MutableList<NoteItem> {
        if (!notesFile.exists()) return mutableListOf()
        return try {
            val text = notesFile.readText(Charsets.UTF_8)
            val arr = JSONArray(text)
            val list = mutableListOf<NoteItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    NoteItem(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        content = obj.optString("content", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }
            list.sortByDescending { it.updatedAt }
            list
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun saveNotes(notes: List<NoteItem>) {
        val arr = JSONArray()
        for (n in notes) {
            arr.put(JSONObject().apply {
                put("id", n.id)
                put("content", n.content)
                put("createdAt", n.createdAt)
                put("updatedAt", n.updatedAt)
            })
        }
        val tmpFile = File(context.filesDir, "liubai_notes.json.tmp")
        tmpFile.writeText(arr.toString(2), Charsets.UTF_8)
        if (notesFile.exists()) {
            notesFile.delete()
        }
        tmpFile.renameTo(notesFile)
    }

    fun getNoteById(id: String): NoteItem? {
        return loadNotes().firstOrNull { it.id == id }
    }

    fun upsertNote(note: NoteItem) {
        val list = loadNotes()
        val idx = list.indexOfFirst { it.id == note.id }
        if (idx >= 0) {
            list[idx] = note
        } else {
            list.add(0, note)
        }
        saveNotes(list)
    }

    fun deleteNote(id: String) {
        val list = loadNotes()
        list.removeAll { it.id == id }
        saveNotes(list)
    }

    fun buildExportTxt(): String {
        val zoneId = getZoneId()
        val notes = loadNotes().sortedBy { it.createdAt }
        val blocks = mutableListOf<String>()

        for (note in notes) {
            val trimmed = note.content.trim()
            if (trimmed.isEmpty()) continue

            val formattedTime = TimeUtils.formatMillis(note.createdAt, zoneId)
            val block = when {
                TimeUtils.startsWithFormattedTime(trimmed) -> trimmed
                trimmed.startsWith("[") -> "$formattedTime $trimmed"
                else -> "$formattedTime\n$trimmed"
            }
            blocks.add(block)
        }
        return blocks.joinToString("\n\n")
    }

    fun buildBackupJson(): String {
        val root = JSONObject()
        root.put("app", "留白")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("zoneId", getZoneId())
        root.put("zoneName", getZoneName())

        val tagsArr = JSONArray()
        for (t in loadTags()) {
            tagsArr.put(JSONObject().apply {
                put("emoji", t.emoji)
                put("label", t.label)
            })
        }
        root.put("tags", tagsArr)

        val notesArr = JSONArray()
        for (n in loadNotes()) {
            notesArr.put(JSONObject().apply {
                put("id", n.id)
                put("content", n.content)
                put("createdAt", n.createdAt)
                put("updatedAt", n.updatedAt)
            })
        }
        root.put("notes", notesArr)
        return root.toString(2)
    }

    fun restoreFromBackupJson(jsonText: String, overwrite: Boolean): Int {
        val root = JSONObject(jsonText)
        val importedNotes = mutableListOf<NoteItem>()
        val notesArr = root.optJSONArray("notes") ?: JSONArray()
        for (i in 0 until notesArr.length()) {
            val obj = notesArr.getJSONObject(i)
            importedNotes.add(
                NoteItem(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    content = obj.optString("content", ""),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }

        if (overwrite) {
            saveNotes(importedNotes)
        } else {
            val existing = loadNotes()
            val map = existing.associateBy { it.id }.toMutableMap()
            for (n in importedNotes) {
                val old = map[n.id]
                if (old == null || n.updatedAt >= old.updatedAt) {
                    map[n.id] = n
                }
            }
            saveNotes(map.values.sortedByDescending { it.updatedAt })
        }

        val zoneId = root.optString("zoneId", "")
        val zoneName = root.optString("zoneName", "")
        if (zoneId.isNotBlank() && zoneName.isNotBlank()) {
            saveTimezone(zoneId, zoneName)
        }

        val tagsArr = root.optJSONArray("tags")
        if (tagsArr != null && tagsArr.length() > 0) {
            val restoredTags = mutableListOf<SceneTag>()
            for (i in 0 until tagsArr.length()) {
                val obj = tagsArr.getJSONObject(i)
                val emoji = obj.optString("emoji", "")
                val label = obj.optString("label", "")
                if (label.isNotBlank()) {
                    restoredTags.add(SceneTag(emoji, label))
                }
            }
            if (restoredTags.isNotEmpty()) {
                saveTags(restoredTags)
            }
        }
        return importedNotes.size
    }
}
