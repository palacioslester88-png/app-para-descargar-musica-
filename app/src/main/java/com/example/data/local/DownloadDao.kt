package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads WHERE status != 'COMPLETED' ORDER BY createdAtEpochMs DESC")
    fun observeQueueTasks(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' ORDER BY completedAtEpochMs DESC")
    fun observeCompletedHistory(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT id FROM downloads WHERE status = 'QUEUED' ORDER BY createdAtEpochMs ASC")
    suspend fun getQueuedTaskIds(): List<String>

    @Query("DELETE FROM downloads WHERE status IN ('FAILED', 'CANCELLED')")
    suspend fun clearFailedAndCancelled()

    @Query("UPDATE downloads SET status = 'FAILED', errorMessage = 'Interrumpido al cerrar la app' WHERE status IN ('DOWNLOADING', 'TAGGING')")
    suspend fun markInterruptedAsFailed()
}
