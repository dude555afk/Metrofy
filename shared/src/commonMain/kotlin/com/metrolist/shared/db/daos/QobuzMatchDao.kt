package com.metrolist.shared.db.daos

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import com.metrolist.shared.db.entities.QobuzMatchEntity

@Dao
interface QobuzMatchDao {
    @Query("SELECT * FROM qobuz_match WHERE youtubeId = :youtubeId LIMIT 1")
    fun getQobuzMatch(youtubeId: String): QobuzMatchEntity?

    @Upsert
    fun upsertQobuzMatch(match: QobuzMatchEntity)

    @Query("DELETE FROM qobuz_match WHERE youtubeId = :youtubeId")
    fun deleteQobuzMatch(youtubeId: String)
}
