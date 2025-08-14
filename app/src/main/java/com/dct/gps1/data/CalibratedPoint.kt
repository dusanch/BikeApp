package com.dct.gps1.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "calibrated_points")
data class CalibratedPoint(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val latitude: Double,
    val longitude: Double,
    val elevation: Double // Nadmorská výška z API
)