package com.local.liubai

data class NoteItem(
    val id: String,
    val content: String,
    val createdAt: Long,
    val updatedAt: Long
)

data class SceneTag(
    val emoji: String,
    val label: String
)

data class TimezonePreset(
    val name: String,
    val zoneId: String
)
