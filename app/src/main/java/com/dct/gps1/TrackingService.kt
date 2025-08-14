package com.dct.gps1 // !!! NAHRAĎTE NÁZVOM VÁŠHO BALÍČKA !!!

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.MutableLiveData
import com.dct.gps1.data.AppDatabase
import com.dct.gps1.data.CalibratedPoint
import com.dct.gps1.data.Track
import com.dct.gps1.data.TrackPoint
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.URL

class TrackingService : Service(), SensorEventListener {

    // Maximálna nepresnosť GPS v metroch, aby sme považovali polohu za "presnú"
    private val REQUIRED_ACCURACY_METERS = 25.0f

    // Okruh v metroch, v ktorom hľadáme uložený kalibračný bod
    private val CALIBRATION_RADIUS_METERS = 50.0f


    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private lateinit var locationManager: LocationManager
    private var gnssStatusCallback: GnssStatus.Callback? = null
    private val binder = LocalBinder()
    private val db by lazy { AppDatabase.getDatabase(this) }
    private val trackDao by lazy { db.trackDao() }

    private lateinit var speedKalmanFilter: KalmanFilter

    // Premenné pre tlakomer
    private var isAltitudeCalibrated = false
    private var currentCalibratedAltitude: Double? = null
    private var initialAltitude: Double? = null

    private lateinit var sensorManager: SensorManager
    private var pressureSensor: Sensor? = null
    private var lastPressureValue: Float? = null
    private var initialAltitudeFromGps: Double? = null
    private var initialPressure: Float? = null


    // Stavové premenné
    private var currentTrackId: Long? = null
    private var totalDistance = 0f
    private var totalAscent = 0f
    private var lastLocation: Location? = null
    private var trackStartTime: Long = 0
    private var movingTimeInMillis: Long = 0L
    private var maxSpeed: Float = 0f
    private val altitudeHistory = mutableListOf<Float>()

    // Premenné pre Auto-Pause
    private var isPaused = false
    private var stationarySinceTimestamp: Long = 0L

    enum class AltitudeSensorType { GPS, BAROMETER }

    companion object {
        val isRecording = MutableLiveData<Boolean>()
        val isPausedLive = MutableLiveData<Boolean>() // Nové LiveData pre stav pauzy
        val currentSpeed = MutableLiveData<Float>()
        val distance = MutableLiveData<Float>()
        val avgSpeed = MutableLiveData<Float>()
        val altitude = MutableLiveData<Float>()
        val ascent = MutableLiveData<Float>()
        val movingTime = MutableLiveData<Long>()
        val maxSpeedLive = MutableLiveData<Float>()
        val altitudeHistoryLive = MutableLiveData<List<Float>>()
        val accuracy = MutableLiveData<Int>()
        val satellites = MutableLiveData<String>()

        const val ACTION_START_OR_RESUME_SERVICE = "ACTION_START_OR_RESUME_SERVICE"
        const val ACTION_STOP_SERVICE = "ACTION_STOP_SERVICE"

        val altitudeSensorType = MutableLiveData<AltitudeSensorType>()
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        speedKalmanFilter = KalmanFilter(R = 0.01f, Q = 3.0f)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
        isRecording.postValue(false)
        isPausedLive.postValue(false)

        // Detekcia senzora a nastavenie LiveData
        if (pressureSensor != null) {
            altitudeSensorType.postValue(AltitudeSensorType.BAROMETER)
        } else {
            altitudeSensorType.postValue(AltitudeSensorType.GPS)
        }

    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.let {
            when (it.action) {
                ACTION_START_OR_RESUME_SERVICE -> {
                    if (isRecording.value != true) {
                        startForegroundService()
                        isRecording.postValue(true)
                    }
                }

                ACTION_STOP_SERVICE -> {
                    stopService()
                }
            }
        }
        return START_STICKY
    }

    private fun startForegroundService() {
        startNewTrack()

        val notificationManager =
            getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "tracking_channel",
                "Tracking",
                NotificationManager.IMPORTANCE_LOW
            )
            notificationManager.createNotificationChannel(channel)
        }

        val notificationBuilder = NotificationCompat.Builder(this, "tracking_channel")
            .setAutoCancel(false)
            .setOngoing(true)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("GPS Nahrávanie")
            .setContentText("Trasa sa nahráva...")
            .setContentIntent(getMainActivityPendingIntent())

        startForeground(1, notificationBuilder.build())
        startLocationUpdates()
        registerGnssStatusCallback()
        pressureSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    private fun stopService() {
        isRecording.postValue(false)
        isPausedLive.postValue(false)
        stopLocationUpdates()
        gnssStatusCallback?.let { locationManager.unregisterGnssStatusCallback(it) }
        pressureSensor?.let { sensorManager.unregisterListener(this) }
        stopCurrentTrack()
        stopForeground(true)
        stopSelf()
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000)
            .build()

        Log.d("AltitudeCalibration", "startLocationUpdates")

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                locationResult.lastLocation?.let { location ->
                    processNewLocation(location)
                }
            }
        }
        fusedLocationClient.requestLocationUpdates(
            locationRequest,
            locationCallback,
            Looper.getMainLooper()
        )
    }

    @SuppressLint("MissingPermission")
    private fun registerGnssStatusCallback() {
        gnssStatusCallback = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatus) {
                var localSatellitesInView = 0
                var localSatellitesInUse = 0
                for (i in 0 until status.satelliteCount) {
                    localSatellitesInView++
                    if (status.usedInFix(i)) {
                        localSatellitesInUse++
                    }
                }
                satellites.postValue("$localSatellitesInUse/$localSatellitesInView")
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            locationManager.registerGnssStatusCallback(this.mainExecutor, gnssStatusCallback!!)
        } else {
            @Suppress("DEPRECATION")
            locationManager.registerGnssStatusCallback(gnssStatusCallback!!)
        }
    }

    private fun stopLocationUpdates() {
        if (::locationCallback.isInitialized) {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        }
    }

    private fun processNewLocation(location: Location) {
        // Inicializácia pre barometrické meranie, ak ešte nebola vykonaná
        if (isRecording.value == true && !isAltitudeCalibrated && location.accuracy < REQUIRED_ACCURACY_METERS) {
            isAltitudeCalibrated = true // Označíme, že sme sa pokúsili o kalibráciu (aj keď zlyhá)
            serviceScope.launch {
                calibrateAltitude(location)
            }
        }

        val speedKmh = if (location.hasSpeed()) location.speed * 3.6f else 0.0f

        val isCurrentlyMoving = speedKmh > 2.0f
        if (!isCurrentlyMoving && isRecording.value == true) {
            if (stationarySinceTimestamp == 0L) {
                stationarySinceTimestamp = System.currentTimeMillis()
            }
            if (System.currentTimeMillis() - stationarySinceTimestamp > 5000) {
                isPaused = true
            }
        } else {
            stationarySinceTimestamp = 0L
            isPaused = false
        }

        isPausedLive.postValue(isPaused)

        if (isRecording.value == true) {
            val finalSpeed = if (isPaused) 0f else speedKalmanFilter.filter(speedKmh)

            if (!isPaused) {
                updateRecordingData(location)
                saveTrackPoint(location)
                if (finalSpeed > maxSpeed) {
                    maxSpeed = finalSpeed
                }
            } else {
                speedKalmanFilter.reset()
            }

            //Log.d("AltitudeCalibration", "currentSpeed: $finalSpeed ")
            //Log.d("AltitudeCalibration", "distance: $totalDistance ")
            //Log.d("AltitudeCalibration", "movingtime: $movingTimeInMillis ")
            //Log.d("AltitudeCalibration", "maxSpeedLive: $maxSpeed ")
            //Log.d("AltitudeCalibration", "paused1: " + isPausedLive.toString() + " ")
            //Log.d("AltitudeCalibration", "paused2: " + isPaused.toString() + " ")
            // altitude
            Log.d("AltitudeCalibration", "altitude: " + location.altitude.toFloat() + " ")
            //Log.d("AltitudeCalibration", "altitudeHistory: " + altitudeHistory + " ")

            currentSpeed.postValue(finalSpeed)
            distance.postValue(totalDistance)
            altitude.postValue(location.altitude.toFloat())
            ascent.postValue(totalAscent)
            movingTime.postValue(movingTimeInMillis)
            maxSpeedLive.postValue(maxSpeed)
            altitudeHistoryLive.postValue(ArrayList(altitudeHistory))

            if (movingTimeInMillis > 0) {
                val avgSpeedKmh = (totalDistance / (movingTimeInMillis / 1000000.0)) * 3.6
                avgSpeed.postValue(avgSpeedKmh.toFloat())
            } else {
                avgSpeed.postValue(0f)
            }
        } else {
            currentSpeed.postValue(speedKmh)
            altitude.postValue(location.altitude.toFloat())
        }

        accuracy.postValue(location.accuracy.toInt())
    }

    /*
    val url = URL("https://api.mapy.cz/v1/elevation?lang=cs&positions=${location.longitude}%2C${location.latitude}&apikey=W6-jQRO3QaJLM1P8ar0pAgKcsnTXACUL_WfxNSMu0Qc")
    val response = url.readText()
    Log.d("AltitudeCalibration: ", "https://api.mapy.cz/v1/elevation?lang=cs&positions=${location.longitude}%2C${location.latitude}&apikey=W6-jQRO3QaJLM1P8ar0pAgKcsnTXACUL_WfxNSMu0Qc")
     */


    private suspend fun calibrateAltitude(location: Location) {
        Log.d(
            "AltitudeCalibration",
            "Hľadám bod v cache v okruhu $CALIBRATION_RADIUS_METERS metrov..."
        )
        val cachedPoints = trackDao.getAllCalibratedPoints()
        val nearestPoint = cachedPoints.minByOrNull {
            val pointLocation = Location("").apply {
                latitude = it.latitude
                longitude = it.longitude
            }
            location.distanceTo(pointLocation)
        }

        if (nearestPoint != null) {
            val pointLocation = Location("").apply {
                latitude = nearestPoint.latitude
                longitude = nearestPoint.longitude
            }
            if (location.distanceTo(pointLocation) < CALIBRATION_RADIUS_METERS) {
                currentCalibratedAltitude = nearestPoint.elevation
                Log.d(
                    "AltitudeCalibration",
                    "Nájdený bod v cache! Používam výšku: $currentCalibratedAltitude m"
                )
                return
            }
        }

        Log.d("AltitudeCalibration", "Bod v cache nenájdený. Volám externé API...")
        try {
            val url =
                URL("https://api.example.com/elevation?lat=${location.latitude}&lon=${location.longitude}") // TODO: Nahraďte URL
            val response = url.readText()
            Log.d("AltitudeCalibration", "Odpoveď zo servera: $response")

            val json = JSONObject(response)
            val items = json.getJSONArray("items")
            if (items.length() > 0) {
                val firstItem = items.getJSONObject(0)
                val elevation = firstItem.getDouble("elevation")

                currentCalibratedAltitude = elevation
                Log.d("AltitudeCalibration", "Získaná výška z API: $elevation m")

                val newPoint = CalibratedPoint(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    elevation = elevation
                )
                trackDao.insertCalibratedPoint(newPoint)
                Log.d("AltitudeCalibration", "Nový bod uložený do cache.")
            } else {
                throw Exception("Empty items array")
            }

        } catch (e: Exception) {
            Log.e("AltitudeCalibration", "Chyba pri volaní API: ${e.message}")
            if (location.hasAltitude()) {
                currentCalibratedAltitude = location.altitude
                Log.w(
                    "AltitudeCalibration",
                    "API zlyhalo. Používam záložnú výšku z GPS: $currentCalibratedAltitude m"
                )
            }
        }
    }


    private fun startNewTrack() {
        serviceScope.launch {
            totalDistance = 0f
            totalAscent = 0f
            movingTimeInMillis = 0L
            maxSpeed = 0f
            lastLocation = null
            altitudeHistory.clear()
            initialAltitudeFromGps = null
            initialPressure = null
            isPaused = false
            stationarySinceTimestamp = 0L
            trackStartTime = System.currentTimeMillis()
            val newTrack = Track(startTime = trackStartTime)
            currentTrackId = trackDao.insertTrack(newTrack)
        }
    }

    private fun stopCurrentTrack() {
        serviceScope.launch {
            currentTrackId?.let { trackId ->
                trackDao.getTrackById(trackId)?.let { track ->
                    track.endTime = System.currentTimeMillis()
                    track.totalDistance = totalDistance
                    track.totalAscent = totalAscent
                    track.movingTime = movingTimeInMillis / 1000
                    track.maxSpeed = maxSpeed
                    trackDao.updateTrack(track)
                }
            }
            currentTrackId = null
        }
    }

    private fun updateRecordingData(currentLocation: Location) {
        lastLocation?.let {
            totalDistance += it.distanceTo(currentLocation)
            movingTimeInMillis += currentLocation.time - it.time
        }

        // --- VÝPOČET STÚPANIA ---
        if (pressureSensor != null && lastPressureValue != null && initialAltitude != null) {
            // Metóda 1: Presné meranie pomocou tlakomeru
            val currentAltitude = SensorManager.getAltitude(
                SensorManager.PRESSURE_STANDARD_ATMOSPHERE,
                lastPressureValue!!
            )
            val previousAltitude = SensorManager.getAltitude(
                SensorManager.PRESSURE_STANDARD_ATMOSPHERE,
                this.lastPressureValue!!
            ) // Potrebujeme predchádzajúci tlak
            val altitudeChange = currentAltitude - previousAltitude
            if (altitudeChange > 0) {
                totalAscent += altitudeChange
            }
        } else if (lastLocation != null && currentLocation.hasAltitude() && lastLocation!!.hasAltitude()) {
            // Metóda 2: Záložné meranie pomocou GPS
            val altitudeDifference = currentLocation.altitude - lastLocation!!.altitude
            Log.d("AltitudeCalibration", "altitude2: " + altitudeDifference.toFloat() + " ")

            if (altitudeDifference > 0.1 && altitudeDifference < 2) {
                totalAscent += altitudeDifference.toFloat()
            }
        }

        lastLocation = currentLocation
    }

    private fun saveTrackPoint(location: Location) {
        currentTrackId?.let { trackId ->
            val trackPoint = TrackPoint(
                trackId = trackId,
                latitude = location.latitude,
                longitude = location.longitude,
                altitude = location.altitude,
                speed = location.speed
            )
            serviceScope.launch {
                trackDao.insertTrackPoint(trackPoint)
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_PRESSURE) {
            val currentPressure = event.values[0]
            if (isRecording.value == true && lastPressureValue != null && currentCalibratedAltitude != null) {
                val altitudeChange = SensorManager.getAltitude(
                    currentPressure,
                    lastPressureValue!!
                ) - SensorManager.getAltitude(currentPressure, currentPressure)

                // Aktualizácia kalibrovanej výšky
                currentCalibratedAltitude = currentCalibratedAltitude!! + altitudeChange

                // Pridanie do celkového stúpania
                if (altitudeChange > 0) {
                    totalAscent += altitudeChange
                }
            }
            lastPressureValue = currentPressure
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Nevyužívame
    }

    override fun onBind(intent: Intent?): IBinder = binder

    inner class LocalBinder : Binder() {
        fun getService(): TrackingService = this@TrackingService
    }

    private fun getMainActivityPendingIntent() = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
