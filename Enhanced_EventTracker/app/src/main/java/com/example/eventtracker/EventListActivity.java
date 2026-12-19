package com.example.eventtracker;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

public class EventListActivity extends EventTrackerActivity implements EventAdapter.OnEventClickListener {
    private EventAdapter adapter;
    private RecyclerView rows;
    private TextView empty;
    private Button checkSchedule;
    private long account;
    private CheckBox nextSevenDays;
    private int refreshGeneration;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        account = app().session.currentAccount();
        if (account == 0) {
            openLogin();
            return;
        }
        setScreen(R.layout.activity_event_list);
        nextSevenDays = findViewById(R.id.cbNextSevenDays);
        if (savedInstanceState != null) nextSevenDays.setChecked(savedInstanceState.getBoolean("nextSevenDays"));
        nextSevenDays.setOnCheckedChangeListener((button, checked) -> refresh());
        rows = findViewById(R.id.recyclerEvents);
        empty = findViewById(R.id.tvEmptyEvents);
        rows.setLayoutManager(new LinearLayoutManager(this));
        adapter = new EventAdapter(this);
        rows.setAdapter(adapter);
        findViewById(R.id.btnAddEvent).setOnClickListener(view -> openEditor(0));
        checkSchedule = findViewById(R.id.btnCheckSchedule);
        checkSchedule.setOnClickListener(view -> checkSchedule());
        ((Button) findViewById(R.id.btnSignOut)).setOnClickListener(view -> {
            app().session.end();
            openLogin();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter == null || isFinishing()) {
            return;
        }
        if (app().session.currentAccount() != account) {
            openLogin();
            return;
        }
        refresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (nextSevenDays != null) state.putBoolean("nextSevenDays", nextSevenDays.isChecked());
    }

    private void refresh() {
        final boolean filtered = nextSevenDays.isChecked();
        final int generation = ++refreshGeneration;
        app().run(this, () -> {
            app().requireSession(account);
            app().events.restoreReminders();
            return filtered ? app().events.listNextSevenDays(account) : app().events.list(account);
        }, events -> {
            if (generation != refreshGeneration) return;
            if (app().session.currentAccount() != account) {
                openLogin();
                return;
            }
            empty.setText(filtered ? R.string.no_events_in_range : R.string.no_events);
            adapter.submitList(events);
            rows.setVisibility(events.isEmpty() ? View.GONE : View.VISIBLE);
            empty.setVisibility(events.isEmpty() ? View.VISIBLE : View.GONE);
        }, failure -> {
            if (generation == refreshGeneration) reportError(failure, "The agenda could not be loaded. Reopen it to retry.");
        });
    }

    private void openEditor(long eventId) {
        Intent editor = new Intent(this, AddEditEventActivity.class)
                .putExtra(AddEditEventActivity.EVENT_ID, eventId);
        startActivity(editor);
    }

    private void checkSchedule() {
        checkSchedule.setEnabled(false);
        app().run(this, () -> {
            app().requireSession(account);
            return app().events.checkSchedule(account);
        }, result -> {
            checkSchedule.setEnabled(true);
            if (app().session.currentAccount() != account) {
                openLogin();
                return;
            }
            String message;
            if (result.hasConflict()) {
                Event a = result.first;
                Event b = result.second;
                message = getString(R.string.schedule_conflict_details,
                        a.details.title, EventTimes.format(a.details.start, a.details.zone),
                        EventTimes.format(a.details.end, a.details.zone), a.details.zone,
                        b.details.title, EventTimes.format(b.details.start, b.details.zone),
                        EventTimes.format(b.details.end, b.details.zone), b.details.zone);
            } else {
                message = getString(R.string.schedule_no_conflict, result.eventCount);
            }
            new AlertDialog.Builder(this)
                    .setTitle(result.hasConflict() ? R.string.schedule_conflict_title : R.string.schedule_check_title)
                    .setMessage(message)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        }, failure -> {
            checkSchedule.setEnabled(true);
            reportError(failure, getString(R.string.schedule_check_failed));
        });
    }

    @Override
    public void onEditClick(Event event) {
        openEditor(event.id);
    }

    @Override
    public void onDeleteClick(Event event) {
        new AlertDialog.Builder(this).setTitle("Delete event?")
                .setMessage("This also removes the event’s reminder.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, choice) -> app().run(this, () -> {
                    app().requireSession(account);
                    return app().events.delete(account, event.id);
                }, cancelled -> {
                    showMessage(cancelled ? "Event deleted." : "Event deleted. Reminder cleanup could not be confirmed.");
                    refresh();
                }, failure -> reportError(failure, "The event could not be deleted. Try again.")))
                .show();
    }
}
