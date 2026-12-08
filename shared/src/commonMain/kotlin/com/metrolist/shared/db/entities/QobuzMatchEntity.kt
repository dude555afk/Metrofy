package com.metrolist.shared.db.entities

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlin.time.Clock

@Entity(tableName = "qobuz_match")
data class QobuzMatchEntity(
    @PrimaryKey val youtubeId: String,
    val qobuzTrackId: String,
    @ColumnInfo(defaultValue = "0")
    val hires: Boolean = false,
    @ColumnInfo(name = "bitDepth", defaultValue = "NULL")
    val bitDepth: Int? = null,
    @ColumnInfo(name = "samplingRateKhz", defaultValue = "NULL")
    val samplingRateKhz: Double? = null,
    val matchedAt: Long = Clock.System.now().toEpochMilliseconds(),
)
