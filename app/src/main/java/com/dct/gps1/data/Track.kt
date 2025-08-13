package com.dct.gps1.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class Track(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val startTime: Long = System.currentTimeMillis(),
    var endTime: Long? = null,
    var totalDistance: Float = 0f,
    var totalAscent: Float = 0f,
    var movingTime: Long = 0L, // Celkový čas pohybu v sekundách
    var maxSpeed: Float = 0f     // Maximálna rýchlosť v km/h
)