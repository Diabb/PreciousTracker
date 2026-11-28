package com.diabb.precioustracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * DAO pour l'accès aux résultats de spermogrammes.
 */
@Dao
abstract class SpermTestDao {
    @Query("SELECT * FROM sperm_test_results ORDER BY date DESC")
    abstract fun getAll(): Flow<List<SpermTestResult>>

    @Insert
    abstract suspend fun insert(result: SpermTestResult): Long

    @Query("DELETE FROM sperm_test_results WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("DELETE FROM sperm_test_results")
    abstract suspend fun deleteAll()
}
