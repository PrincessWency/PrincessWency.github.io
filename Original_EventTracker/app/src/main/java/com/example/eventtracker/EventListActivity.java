package com.example.eventtracker;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;

public class EventListActivity extends AppCompatActivity
        implements EventAdapter.OnEventClickListener {

    private RecyclerView recyclerEvents;
    private TextView tvEmptyEvents;
    private Button btnAddEvent;

    private DatabaseHelper databaseHelper;
    private EventAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_event_list);

        recyclerEvents = findViewById(R.id.recyclerEvents);
        tvEmptyEvents = findViewById(R.id.tvEmptyEvents);
        btnAddEvent = findViewById(R.id.btnAddEvent);

        databaseHelper = new DatabaseHelper(this);

        recyclerEvents.setLayoutManager(new LinearLayoutManager(this));

        loadEvents();

        btnAddEvent.setOnClickListener(v -> {

            Intent intent = new Intent(
                    EventListActivity.this,
                    AddEditEventActivity.class);

            startActivity(intent);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadEvents();
    }

    private void loadEvents() {

        ArrayList<Event> events = databaseHelper.getAllEvents();

        adapter = new EventAdapter(events, this);

        recyclerEvents.setAdapter(adapter);

        if (events.isEmpty()) {
            recyclerEvents.setVisibility(View.GONE);
            tvEmptyEvents.setVisibility(View.VISIBLE);
        } else {
            recyclerEvents.setVisibility(View.VISIBLE);
            tvEmptyEvents.setVisibility(View.GONE);
        }
    }

    @Override
    public void onEditClick(Event event) {

        Intent intent = new Intent(
                EventListActivity.this,
                AddEditEventActivity.class);

        intent.putExtra("event", event);

        startActivity(intent);
    }

    @Override
    public void onDeleteClick(Event event) {

        new AlertDialog.Builder(this)
                .setTitle("Delete Event")
                .setMessage("Are you sure you want to delete this event?")
                .setPositiveButton("Yes", (dialog, which) -> {

                    databaseHelper.deleteEvent(event.getId());

                    loadEvents();

                    Toast.makeText(
                            this,
                            "Event deleted.",
                            Toast.LENGTH_SHORT).show();

                })
                .setNegativeButton("No", null)
                .show();
    }
}