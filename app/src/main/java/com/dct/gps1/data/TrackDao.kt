package com.dct.gps1.data

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.dct.gps1.data.Track
import com.dct.gps1.data.TrackPoint

@Dao
interface TrackDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertTrack(track: Track): Long

    @Update
    suspend fun updateTrack(track: Track)

    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertTrackPoint(trackPoint: TrackPoint)

    @Query("SELECT * FROM tracks WHERE id = :trackId")
    suspend fun getTrackById(trackId: Long): Track?

    @Query("SELECT * FROM tracks ORDER BY startTime DESC")
    fun getAllTracks(): LiveData<List<Track>>

    @Delete
    suspend fun deleteTrack(track: Track)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCalibratedPoint(point: CalibratedPoint)

    @Query("SELECT * FROM calibrated_points")
    suspend fun getAllCalibratedPoints(): List<CalibratedPoint>
}