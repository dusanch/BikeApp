package com.dct.gps1.data

import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dct.gps1.data.AppDatabase
import com.dct.gps1.R
import com.dct.gps1.TrackAdapter
import kotlinx.coroutines.launch

class HistoryActivity : AppCompatActivity() {

    private val db by lazy { AppDatabase.Companion.getDatabase(this) }
    private val trackDao by lazy { db.trackDao() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)

        val rvTracks = findViewById<RecyclerView>(R.id.rvTracks)
        val btnBack = findViewById<Button>(R.id.btnBack)
        val trackAdapter = TrackAdapter()

        rvTracks.apply {
            adapter = trackAdapter
            layoutManager = LinearLayoutManager(this@HistoryActivity)
        }

        // Nastavenie swipe-to-delete
        val itemTouchHelperCallback = object : ItemTouchHelper.SimpleCallback(
            0, ItemTouchHelper.RIGHT
        ) {
            override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
                return false
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.adapterPosition
                val trackToDelete = trackAdapter.currentList[position] // OPRAVA: Použitie currentList

                AlertDialog.Builder(this@HistoryActivity)
                    .setTitle("Zmazať trasu")
                    .setMessage("Naozaj si želáte natrvalo zmazať túto trasu?")
                    .setPositiveButton("Zmazať") { _, _ ->
                        lifecycleScope.launch {
                            trackDao.deleteTrack(trackToDelete)
                        }
                    }
                    .setNegativeButton("Zrušiť") { _, _ ->
                        trackAdapter.notifyItemChanged(position)
                    }
                    .setOnCancelListener {
                        trackAdapter.notifyItemChanged(position)
                    }
                    .create()
                    .show()
            }
        }

        ItemTouchHelper(itemTouchHelperCallback).attachToRecyclerView(rvTracks)

        trackDao.getAllTracks().observe(this) { tracks ->
            trackAdapter.submitList(tracks)
        }

        btnBack.setOnClickListener {
            finish()
        }
    }
}