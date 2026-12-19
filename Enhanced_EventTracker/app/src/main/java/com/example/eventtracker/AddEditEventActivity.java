package com.example.eventtracker;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import android.content.pm.PackageManager;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.ChronoUnit;

public class AddEditEventActivity extends EventTrackerActivity {
    static final String EVENT_ID = "event_id";

    private EditText title;
    private EditText location;
    private EditText notes;
    private Button startDate;
    private Button startTime;
    private Button endDate;
    private Button endTime;
    private Button save;
    private Button cancel;
    private Spinner reminders;
    private TextView zoneLabel;
    private LocalDateTime start;
    private LocalDateTime end;
    private ZoneId zone;
    private long account;
    private long id;
    private boolean ready;
    private SaveOperation operation;

    private static final class SaveOperation {
        final EventDraft draft;
        final boolean confirmed;
        EventService.SaveResult result;
        Exception failure;
        boolean complete;
        AddEditEventActivity screen;

        SaveOperation(EventDraft draft, boolean confirmed, AddEditEventActivity screen) {
            this.draft = draft;
            this.confirmed = confirmed;
            this.screen = screen;
        }
    }

    private final ActivityResultLauncher<String> notificationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> saveFromFields(false));

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        account = app().session.currentAccount();
        if (account == 0) {
            openLogin();
            return;
        }
        id = getIntent().getLongExtra(EVENT_ID, 0);
        setScreen(R.layout.activity_add_edit_event);
        title = findViewById(R.id.etEventTitle);
        location = findViewById(R.id.etLocation);
        notes = findViewById(R.id.etNotes);
        startDate = findViewById(R.id.startDate);
        startTime = findViewById(R.id.startTime);
        endDate = findViewById(R.id.endDate);
        endTime = findViewById(R.id.endTime);
        save = findViewById(R.id.btnSaveEvent);
        cancel = findViewById(R.id.btnCancel);
        reminders = findViewById(R.id.reminderLead);
        zoneLabel = findViewById(R.id.eventZone);
        ArrayAdapter<CharSequence> reminderOptions = ArrayAdapter.createFromResource(this,
                R.array.reminder_options, android.R.layout.simple_spinner_item);
        reminderOptions.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        reminders.setAdapter(reminderOptions);

        startDate.setOnClickListener(view -> pickDate(true));
        startTime.setOnClickListener(view -> pickTime(true));
        endDate.setOnClickListener(view -> pickDate(false));
        endTime.setOnClickListener(view -> pickTime(false));
        cancel.setOnClickListener(view -> finish());
        save.setOnClickListener(view -> requestSave());

        zone = ZoneId.systemDefault();
        start = LocalDateTime.now(zone).truncatedTo(ChronoUnit.MINUTES).plusHours(1);
        end = start.plusHours(1);
        if (state != null && state.containsKey("zone")) {
            zone = ZoneId.of(state.getString("zone"));
            start = LocalDateTime.parse(state.getString("start"));
            end = LocalDateTime.parse(state.getString("end"));
            ready = true;
        } else {
            ready = id == 0;
        }
        updateTimes();
        operation = (SaveOperation) getLastCustomNonConfigurationInstance();
        if (operation != null) {
            SaveOperation retained = operation;
            retained.screen = this;
            setBusy(true);
            // Restore EditText and Spinner state before applying the save outcome.
            save.post(() -> finishOperation(retained));
        } else if (!ready) {
            setBusy(true);
            app().run(this, () -> {
                app().requireSession(account);
                return app().events.find(account, id);
            }, this::showEvent, failure -> {
                reportError(failure, "The event could not be loaded.");
                finish();
            });
        } else {
            setBusy(false);
        }
    }

    @Override
    public Object onRetainCustomNonConfigurationInstance() {
        return operation;
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (ready) {
            state.putString("zone", zone.getId());
            state.putString("start", start.toString());
            state.putString("end", end.toString());
        }
    }

    @Override
    protected void onDestroy() {
        if (operation != null && operation.screen == this) {
            operation.screen = null;
        }
        super.onDestroy();
    }

    private void showEvent(Event event) {
        if (event == null) {
            showMessage("This event is unavailable.");
            finish();
            return;
        }
        EventDraft draft = event.details;
        title.setText(draft.title);
        location.setText(draft.location);
        notes.setText(draft.notes);
        zone = ZoneId.of(draft.zone);
        start = LocalDateTime.ofInstant(Instant.ofEpochMilli(draft.start), zone);
        end = LocalDateTime.ofInstant(Instant.ofEpochMilli(draft.end), zone);
        if (draft.leadMinutes != EventDraft.NO_REMINDER && draft.reminderTime() > System.currentTimeMillis()) {
            for (int index = 0; index < EventDraft.LEAD_MINUTES.length; index++) {
                if (EventDraft.LEAD_MINUTES[index] == draft.leadMinutes) {
                    reminders.setSelection(index);
                    break;
                }
            }
        }
        ready = true;
        updateTimes();
        setBusy(false);
    }

    private void pickDate(boolean pickingStart) {
        LocalDateTime value = pickingStart ? start : end;
        new DatePickerDialog(this, (view, year, month, day) -> {
            LocalDateTime selected = java.time.LocalDate.of(year, month + 1, day).atTime(value.toLocalTime());
            changeTime(pickingStart, selected);
        }, value.getYear(), value.getMonthValue() - 1, value.getDayOfMonth()).show();
    }

    private void pickTime(boolean pickingStart) {
        LocalDateTime value = pickingStart ? start : end;
        new TimePickerDialog(this, (view, hour, minute) ->
                changeTime(pickingStart, value.withHour(hour).withMinute(minute)),
                value.getHour(), value.getMinute(), DateFormat.is24HourFormat(this)).show();
    }

    private void changeTime(boolean changingStart, LocalDateTime value) {
        if (changingStart) {
            start = value;
            if (!end.isAfter(start)) {
                end = start.plusHours(1);
            }
        } else {
            end = value;
        }
        updateTimes();
    }

    private void updateTimes() {
        DateTimeFormatter date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM);
        DateTimeFormatter time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT);
        startDate.setText(date.format(start));
        startTime.setText(time.format(start));
        endDate.setText(date.format(end));
        endTime.setText(time.format(end));
        zoneLabel.setText(getString(R.string.event_timezone, zone.getId()));
    }

    private void requestSave() {
        EventDraft draft = readDraft();
        if (draft == null) {
            return;
        }
        if (draft.leadMinutes != EventDraft.NO_REMINDER && Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            saveDraft(draft, false);
        }
    }

    private void saveFromFields(boolean confirmed) {
        EventDraft draft = readDraft();
        if (draft != null) {
            saveDraft(draft, confirmed);
        }
    }

    private EventDraft readDraft() {
        if (!ready || operation != null) {
            return null;
        }
        try {
            EventDraft draft = new EventDraft(title.getText().toString(),
                    EventTimes.toMillis(start, zone), EventTimes.toMillis(end, zone),
                    zone.getId(), location.getText().toString(), notes.getText().toString(),
                    EventDraft.LEAD_MINUTES[reminders.getSelectedItemPosition()]);
            draft.validate();
            return draft;
        } catch (IllegalArgumentException failure) {
            showMessage(failure.getMessage());
            return null;
        }
    }

    private void saveDraft(EventDraft draft, boolean confirmed) {
        EventTrackerApp app = app();
        long owner = account;
        long event = id;
        SaveOperation pending = new SaveOperation(draft, confirmed, this);
        operation = pending;
        setBusy(true);
        // Retain the completion across rotation so a new screen cannot submit a duplicate insert.
        app.worker.execute(() -> {
            EventService.SaveResult result = null;
            Exception failure = null;
            try {
                app.requireSession(owner);
                result = app.events.save(owner, event, pending.draft, pending.confirmed);
            } catch (Exception error) {
                failure = error;
            }
            EventService.SaveResult value = result;
            Exception problem = failure;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                pending.result = value;
                pending.failure = problem;
                pending.complete = true;
                if (pending.screen != null) {
                    pending.screen.finishOperation(pending);
                }
            });
        });
    }

    private void finishOperation(SaveOperation pending) {
        if (operation != pending || !pending.complete || isFinishing() || isDestroyed()) {
            return;
        }
        operation = null;
        pending.screen = null;
        setBusy(false);
        if (pending.failure != null) {
            reportError(pending.failure, "The event could not be saved. Try again.");
            return;
        }
        if (pending.result == EventService.SaveResult.CONFLICT) {
            new AlertDialog.Builder(this).setTitle("Overlapping event")
                    .setMessage("This time overlaps another event on your agenda.")
                    .setNegativeButton("Keep editing", null)
                    .setPositiveButton("Save anyway", (dialog, choice) -> saveDraft(pending.draft, true))
                    .show();
            return;
        }
        if (pending.result == EventService.SaveResult.REMINDER_BLOCKED) {
            showMessage("Event saved. Enable notifications to receive its reminder.");
        } else if (pending.result == EventService.SaveResult.REMINDER_WARNING) {
            showMessage("Event saved. Reminder scheduling could not be confirmed.");
        } else {
            showMessage("Event saved.");
        }
        finish();
    }

    private void setBusy(boolean busy) {
        save.setEnabled(!busy);
        cancel.setEnabled(operation == null);
        startDate.setEnabled(!busy);
        startTime.setEnabled(!busy);
        endDate.setEnabled(!busy);
        endTime.setEnabled(!busy);
        reminders.setEnabled(!busy);
        title.setEnabled(!busy);
        location.setEnabled(!busy);
        notes.setEnabled(!busy);
    }
}
