package com.example.eventtracker;

import android.os.Bundle;
import android.content.Intent;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import android.Manifest;
import android.content.pm.PackageManager;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class MainActivity extends AppCompatActivity {

    // Login screen controls
    private EditText etUsername;
    private EditText etPassword;

    private Button btnLogin;
    private Button btnCreateAccount;

    // Database helper
    private DatabaseHelper databaseHelper;

    private static final int SMS_PERMISSION_CODE = 100;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_login);

        // Connect screen controls
        etUsername = findViewById(R.id.etUsername);
        etPassword = findViewById(R.id.etPassword);

        btnLogin = findViewById(R.id.btnLogin);
        btnCreateAccount = findViewById(R.id.btnCreateAccount);

        // Create database helper
        databaseHelper = new DatabaseHelper(this);

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.SEND_SMS)
                != PackageManager.PERMISSION_GRANTED) {

            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.SEND_SMS},
                    SMS_PERMISSION_CODE);
        }

        /**********************************************************************
         //Create Account Button
         *
         //Saves a new username and password to the database.
         *********************************************************************/
        btnCreateAccount.setOnClickListener(v -> {

            String username = etUsername.getText().toString().trim();
            String password = etPassword.getText().toString().trim();

            // Make sure both fields contain information.
            if (username.isEmpty() || password.isEmpty()) {

                Toast.makeText(
                        MainActivity.this,
                        "Please enter both a username and password.",
                        Toast.LENGTH_SHORT).show();

                return;
            }

            // Attempt to create the account.
            boolean success = databaseHelper.addUser(username, password);

            if (success) {

                Toast.makeText(
                        MainActivity.this,
                        "Account created successfully!",
                        Toast.LENGTH_SHORT).show();

                // Clear the text boxes.
                etUsername.setText("");
                etPassword.setText("");

            } else {

                Toast.makeText(
                        MainActivity.this,
                        "Username already exists.",
                        Toast.LENGTH_SHORT).show();
            }

        });
            /**********************************************************************
             //Log In Button
             *
             //Checks the username and password against the database.
             *********************************************************************/
            btnLogin.setOnClickListener(v -> {

                String username = etUsername.getText().toString().trim();
                String password = etPassword.getText().toString().trim();

                // Make sure both fields contain information.
                if (username.isEmpty() || password.isEmpty()) {

                    Toast.makeText(
                            MainActivity.this,
                            "Please enter both a username and password.",
                            Toast.LENGTH_SHORT).show();

                    return;
                }

                // Check the username and password.
                boolean validLogin = databaseHelper.checkUser(username, password);

                if (validLogin) {

                    Toast.makeText(
                            MainActivity.this,
                            "Login successful!",
                            Toast.LENGTH_SHORT).show();

                    Intent intent = new Intent(
                            MainActivity.this,
                            EventListActivity.class);

                    startActivity(intent);

                    finish();

                } else {

                    Toast.makeText(
                            MainActivity.this,
                            "Invalid username or password.",
                            Toast.LENGTH_SHORT).show();
                }

            });


        //ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
        //    Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
        //    v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
        //    return insets;
        //});
    }
}