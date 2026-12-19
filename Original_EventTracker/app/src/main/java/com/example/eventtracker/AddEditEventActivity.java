package com.example.eventtracker;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.telephony.SmsManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Calendar;

public class AddEditEventActivity extends AppCompatActivity {

    private EditText etEventTitle;
    private EditText etEventDate;
    private EditText etEventTime;
    private EditText etLocation;
    private EditText etNotes;

    private Button btnSaveEvent;
    private Button btnCancel;

    private DatabaseHelper databaseHelper;
    private Event currentEvent = null;

    private static final String REMINDER_PHONE = "5551234567";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_add_edit_event);

        etEventTitle = findViewById(R.id.etEventTitle);
        etEventDate = findViewById(R.id.etEventDate);
        etEventTime = findViewById(R.id.etEventTime);
        etLocation = findViewById(R.id.etLocation);
        etNotes = findViewById(R.id.etNotes);

        btnSaveEvent = findViewById(R.id.btnSaveEvent);
        btnCancel = findViewById(R.id.btnCancel);

        databaseHelper = new DatabaseHelper(this);

        currentEvent = (Event) getIntent().getSerializableExtra("event");

        if (currentEvent != null) {
            etEventTitle.setText(currentEvent.getTitle());
            etEventDate.setText(currentEvent.getDate());
            etEventTime.setText(currentEvent.getTime());
            etLocation.setText(currentEvent.getLocation());
            etNotes.setText(currentEvent.getNotes());
            btnSaveEvent.setText("Update Event");
        }

        etEventDate.setOnClickListener(v -> showDatePicker());
        etEventTime.setOnClickListener(v -> showTimePicker());

        btnSaveEvent.setOnClickListener(v -> saveEvent());

        btnCancel.setOnClickListener(v -> finish());
    }

    private void showDatePicker() {

        Calendar calendar = Calendar.getInstance();

        DatePickerDialog datePickerDialog = new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> {

                    String selectedDate =
                            (month + 1) + "/" + dayOfMonth + "/" + year;

                    etEventDate.setText(selectedDate);
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH));

        datePickerDialog.show();
    }

    private void showTimePicker() {

        Calendar calendar = Calendar.getInstance();

        TimePickerDialog timePickerDialog = new TimePickerDialog(
                this,
                (view, hourOfDay, minute) -> {

                    String amPm = hourOfDay >= 12 ? "PM" : "AM";
                    int hour = hourOfDay % 12;

                    if (hour == 0) {
                        hour = 12;
                    }

                    String selectedTime =
                            hour + ":" + String.format("%02d", minute) + " " + amPm;

                    etEventTime.setText(selectedTime);
                },
                calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE),
                false);

        timePickerDialog.show();
    }

    private void saveEvent() {

        String title = etEventTitle.getText().toString().trim();
        String date = etEventDate.getText().toString().trim();
        String time = etEventTime.getText().toString().trim();
        String location = etLocation.getText().toString().trim();
        String notes = etNotes.getText().toString().trim();

        if (title.isEmpty() || date.isEmpty() || time.isEmpty()) {

            Toast.makeText(
                    this,
                    "Please complete the required fields.",
                    Toast.LENGTH_SHORT).show();

            return;
        }

        boolean success;

        if (currentEvent == null) {

            success = databaseHelper.addEvent(
                    title,
                    date,
                    time,
                    location,
                    notes);

        } else {

            currentEvent.setTitle(title);
            currentEvent.setDate(date);
            currentEvent.setTime(time);
            currentEvent.setLocation(location);
            currentEvent.setNotes(notes);

            success = databaseHelper.updateEvent(currentEvent);
        }

        if (success) {

            String reminder =
                    "Reminder:\n\n"
                            + title
                            + "\n"
                            + date
                            + " at "
                            + time
                            + "\n"
                            + location;

            new AlertDialog.Builder(this)
                    .setTitle("Send SMS Reminder?")
                    .setMessage("Would you like to send yourself an SMS reminder for this event?")
                    .setPositiveButton("Yes", (dialog, which) -> {

                        sendSmsReminder(reminder);
                        finish();

                    })
                    .setNegativeButton("No", (dialog, which) -> finish())
                    .show();

        } else {

            Toast.makeText(
                    this,
                    "Unable to save event.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void sendSmsReminder(String message) {

        try {

            SmsManager smsManager = SmsManager.getDefault();

            smsManager.sendTextMessage(
                    REMINDER_PHONE,
                    null,
                    message,
                    null,
                    null);

            Toast.makeText(
                    this,
                    "SMS reminder sent!",
                    Toast.LENGTH_SHORT).show();

        } catch (Exception e) {

            Toast.makeText(
                    this,
                    "SMS reminder could not be sent on this device.",
                    Toast.LENGTH_LONG).show();
        }
    }
}