package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StationDao {
    @Query("SELECT * FROM stations ORDER BY isCustom DESC, isVerified DESC, name ASC")
    fun observeAll(): Flow<List<StationEntity>>

    @Query("SELECT COUNT(*) FROM stations")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(stations: List<StationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(station: StationEntity)

    @Query("DELETE FROM stations WHERE id = :id AND isCustom = 1")
    suspend fun deleteCustom(id: String)

    @Query("SELECT id FROM stations WHERE isCustom = 1")
    suspend fun getCustomIds(): List<String>

    @Query("DELETE FROM stations WHERE id IN (:ids) AND isCustom = 0")
    suspend fun deleteNonCustomByIds(ids: List<String>)

    @Query("DELETE FROM stations WHERE isCustom = 0 AND isVerified = 0")
    suspend fun clearRemoteCache()
}
