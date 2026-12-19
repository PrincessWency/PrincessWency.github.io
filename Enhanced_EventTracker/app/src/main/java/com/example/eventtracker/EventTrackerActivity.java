package com.example.eventtracker;

import android.content.Intent;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

abstract class EventTrackerActivity extends AppCompatActivity {
    EventTrackerApp app() {
        return (EventTrackerApp) getApplication();
    }

    void setScreen(int layout) {
        setContentView(layout);
        View root = findViewById(android.R.id.content);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, window) -> {
            Insets bars = window.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return window;
        });
        ViewCompat.requestApplyInsets(root);
    }

    void showMessage(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    void openLogin() {
        Intent login = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(login);
        finish();
    }

    void reportError(Exception failure, String fallback) {
        showMessage(failure instanceof IllegalArgumentException ? failure.getMessage() : fallback);
    }
}
