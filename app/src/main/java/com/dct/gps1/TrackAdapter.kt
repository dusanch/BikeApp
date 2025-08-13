package com.dct.gps1

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dct.gps1.data.Track
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class TrackAdapter : ListAdapter<Track, TrackAdapter.TrackViewHolder>(DiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TrackViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_track, parent, false)
        return TrackViewHolder(view)
    }

    override fun onBindViewHolder(holder: TrackViewHolder, position: Int) {
        val track = getItem(position)
        holder.bind(track)
    }

    class TrackViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvTrackDate: TextView = itemView.findViewById(R.id.tvTrackDate)
        private val tvTrackDistance: TextView = itemView.findViewById(R.id.tvTrackDistance)
        private val tvTrackDuration: TextView = itemView.findViewById(R.id.tvTrackDuration)

        fun bind(track: Track) {
            val dateFormat = SimpleDateFormat("dd. MMMM yyyy, HH:mm", Locale.getDefault())
            tvTrackDate.text = dateFormat.format(Date(track.startTime))

            tvTrackDistance.text = "Vzdialenosť: %.1f km".format(track.totalDistance / 1000)

            val duration = (track.endTime ?: track.startTime) - track.startTime
            val hours = TimeUnit.MILLISECONDS.toHours(duration)
            val minutes = TimeUnit.MILLISECONDS.toMinutes(duration) % 60
            val seconds = TimeUnit.MILLISECONDS.toSeconds(duration) % 60
            tvTrackDuration.text = "Trvanie: %d:%02d:%02d".format(hours, minutes, seconds)
        }
    }

    class DiffCallback : DiffUtil.ItemCallback<Track>() {
        override fun areItemsTheSame(oldItem: Track, newItem: Track) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Track, newItem: Track) = oldItem == newItem
    }
}