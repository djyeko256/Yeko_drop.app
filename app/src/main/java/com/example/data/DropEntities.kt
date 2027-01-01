package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "exported_drops")
data class DropEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val script: String,
    val voiceLabel: String,
    val filterSummary: String,
    val filterJson: String,
    val sfxSummary: String,
    val filePath: String,
    val publicUri: String? = null,
    val durationMs: Long,
    val bitrateKbps: Int,
    val fileSizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "custom_presets")
data class CustomPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val filterJson: String,
    val createdAt: Long = System.currentTimeMillis(),
)
