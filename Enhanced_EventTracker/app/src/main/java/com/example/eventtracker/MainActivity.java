package com.example.eventtracker;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;

import java.util.Arrays;

public class MainActivity extends EventTrackerActivity {
    private EditText username;
    private EditText password;
    private Button login;
    private Button register;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (app().session.currentAccount() > 0) {
            openAgenda();
            return;
        }
        setScreen(R.layout.activity_login);
        username = findViewById(R.id.etUsername);
        password = findViewById(R.id.etPassword);
        login = findViewById(R.id.btnLogin);
        register = findViewById(R.id.btnCreateAccount);
        login.setOnClickListener(view -> submit(false));
        register.setOnClickListener(view -> submit(true));
    }

    private void submit(boolean create) {
        String name = username.getText().toString().trim();
        // Version 1 trimmed passwords. Keep that input behavior for migrated accounts.
        char[] secret = password.getText().toString().trim().toCharArray();
        if (name.isEmpty() || secret.length == 0) {
            Arrays.fill(secret, '\0');
            showMessage("Enter both a username and a password.");
            return;
        }
        setBusy(true);
        if (create) {
            app().run(this, () -> {
                try {
                    return app().database.register(name, secret);
                } finally {
                    Arrays.fill(secret, '\0');
                }
            }, created -> {
                setBusy(false);
                if (created) {
                    password.getText().clear();
                }
                showMessage(created ? "Account created. You can sign in now." : "That username is already in use.");
            }, this::onAccountError);
        } else {
            app().run(this, () -> {
                try {
                    return app().database.authenticate(name, secret);
                } finally {
                    Arrays.fill(secret, '\0');
                }
            }, account -> {
                setBusy(false);
                if (account == 0) {
                    showMessage("The username or password did not match.");
                } else {
                    app().session.begin(account);
                    password.getText().clear();
                    openAgenda();
                }
            }, this::onAccountError);
        }
    }

    private void onAccountError(Exception failure) {
        setBusy(false);
        reportError(failure, "The account request could not be completed. Try again.");
    }

    private void openAgenda() {
        startActivity(new Intent(this, EventListActivity.class));
        finish();
    }

    private void setBusy(boolean busy) {
        login.setEnabled(!busy);
        register.setEnabled(!busy);
        username.setEnabled(!busy);
        password.setEnabled(!busy);
    }
}
