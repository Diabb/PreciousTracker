package com.example.precioustracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant

/**
 * Entité représentant un résultat de spermogramme.
 */
@Entity(tableName = "sperm_test_results")
data class SpermTestResult(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Instant,
    val concentrationMillionPerMl: Double?,
    val mobilityPercent: Int?,
    val abstinenceDays: Int?,
    val note: String = "",
    val createdAt: Instant
)
