package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WidgetDao {
    @Query("SELECT * FROM widgets ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<WidgetEntity>>

    @Query("SELECT * FROM widgets")
    suspend fun getAllSync(): List<WidgetEntity>

    @Query("SELECT * FROM widgets WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): WidgetEntity?

    @Query("SELECT * FROM widgets ORDER BY updatedAtMillis DESC LIMIT 1")
    suspend fun getLatest(): WidgetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(widget: WidgetEntity): Long

    @Update
    suspend fun update(widget: WidgetEntity)

    @Query("UPDATE widgets SET favorite = :favorite, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateFavorite(id: Long, favorite: Boolean, updatedAtMillis: Long)

    @Query("DELETE FROM widgets WHERE id = :id")
    suspend fun deleteById(id: Long)
}
