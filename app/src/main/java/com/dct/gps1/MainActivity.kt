package com.dct.gps1

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.dct.gps1.data.HistoryActivity
import java.util.*
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private val REQUEST_CODE_LOCATION_PERMISSION = 1
    private val REQUEST_CODE_NOTIFICATION_PERMISSION = 2

    private lateinit var altitudeSourceIndicator: View

    // UI prvky
    private lateinit var tvSpeed: TextView
    private lateinit var tvAccuracy: TextView
    private lateinit var tvSatellites: TextView
    private lateinit var btnStartStop: Button
    private lateinit var recordingIndicator: View
    private lateinit var tvDistance: TextView
    private lateinit var tvAvgSpeed: TextView
    private lateinit var tvAltitude: TextView
    private lateinit var tvAscent: TextView
    private lateinit var tvMovingTime: TextView
    private lateinit var tvMaxSpeed: TextView
    private lateinit var elevationChart: ElevationChartView
    private lateinit var btnHistory: Button

    private var isRecording = false
    private var isPaused = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Inicializácia UI
        tvSpeed = findViewById(R.id.tvSpeed)
        tvAccuracy = findViewById(R.id.tvAccuracyValue)
        tvSatellites = findViewById(R.id.tvSatellitesValue)
        btnStartStop = findViewById(R.id.btnStartStop)
        recordingIndicator = findViewById(R.id.recordingIndicator)
        tvDistance = findViewById(R.id.tvDistanceValue)
        tvAvgSpeed = findViewById(R.id.tvAvgSpeedValue)
        tvAltitude = findViewById(R.id.tvAltitudeValue)
        tvAscent = findViewById(R.id.tvAscentValue)
        tvMovingTime = findViewById(R.id.tvMovingTimeValue)
        tvMaxSpeed = findViewById(R.id.tvMaxSpeedValue)
        elevationChart = findViewById(R.id.elevationChart)
        btnHistory = findViewById(R.id.btnHistory)
        altitudeSourceIndicator = findViewById(R.id.altitudeSourceIndicator)


        btnStartStop.setOnClickListener {
            toggleService()
        }

        btnHistory.setOnClickListener {
            val intent = Intent(this, HistoryActivity::class.java)
            startActivity(intent)
        }

        subscribeToObservers()
        requestPermissions()
    }

    private fun toggleService() {
        if (isRecording) {
            sendCommandToService(TrackingService.ACTION_STOP_SERVICE)
        } else {
            sendCommandToService(TrackingService.ACTION_START_OR_RESUME_SERVICE)
        }
    }

    private fun subscribeToObservers() {
        TrackingService.isRecording.observe(this) {
            isRecording = it
            updateButtonUI()
        }
        TrackingService.isPausedLive.observe(this) {
            isPaused = it
            updateButtonUI()
        }
        TrackingService.currentSpeed.observe(this) {
            tvSpeed.text = String.format(Locale.US, "%.2f", maxOf(0f, it))
        }
        TrackingService.distance.observe(this) {
            tvDistance.text = String.format(Locale.US, "%.3f", it / 1000f)
        }
        TrackingService.avgSpeed.observe(this) {
            tvAvgSpeed.text = String.format(Locale.US, "%.2f", it / 1000f)
        }
        TrackingService.altitude.observe(this) {
            tvAltitude.text = String.format(Locale.US, "%.2f", it / 1f)
        }
        TrackingService.ascent.observe(this) {
            // tvAscent.text = "${it.toFloat()}"
            tvAscent.text = String.format(Locale.US, "%.2f", it.toFloat())
        }
        TrackingService.movingTime.observe(this) {
            val minutes = TimeUnit.MILLISECONDS.toMinutes(it)
            val seconds = TimeUnit.MILLISECONDS.toSeconds(it) % 60
            tvMovingTime.text = "%d:%02d".format(minutes, seconds)
        }
        TrackingService.maxSpeedLive.observe(this) {
            tvMaxSpeed.text = "${it.toInt()}"
        }
        TrackingService.altitudeHistoryLive.observe(this) {
            elevationChart.updateData(it)
        }
        TrackingService.accuracy.observe(this) {
            tvAccuracy.text = "$it"
        }
        TrackingService.satellites.observe(this) {
            tvSatellites.text = it
        }
        TrackingService.altitudeSensorType.observe(this) { sensorType ->
            when (sensorType) {
                TrackingService.AltitudeSensorType.BAROMETER -> {
                    altitudeSourceIndicator.setBackgroundResource(R.drawable.indicator_green)
                }
                TrackingService.AltitudeSensorType.GPS -> {
                    altitudeSourceIndicator.setBackgroundResource(R.drawable.indicator_red)
                }
                null -> {
                    altitudeSourceIndicator.visibility = View.GONE
                }
            }
        }
    }

    private fun updateButtonUI() {
        if (isRecording) {
            if (isPaused) {
                btnStartStop.text = "Paused"
                btnStartStop.setBackgroundResource(R.drawable.lcd_button_background_paused)
                btnStartStop.setTextColor(Color.WHITE)
            } else {
                btnStartStop.text = "Stop"
                btnStartStop.setBackgroundResource(R.drawable.lcd_button_background_stop)
                btnStartStop.setTextColor(Color.WHITE)
                recordingIndicator.visibility = View.VISIBLE
            }
        } else {
            btnStartStop.text = "Štart"
            btnStartStop.setBackgroundResource(R.drawable.lcd_button_background)
            btnStartStop.setTextColor(Color.BLACK)
            recordingIndicator.visibility = View.GONE
        }
    }

    private fun sendCommandToService(action: String) {
        Intent(this, TrackingService::class.java).also {
            it.action = action
            startService(it)
        }
    }

    private fun requestPermissions() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), REQUEST_CODE_LOCATION_PERMISSION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_CODE_NOTIFICATION_PERMISSION)
            }
        }
    }
}
