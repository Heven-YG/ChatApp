package com.example.chatapp;

import android.app.Application;

import com.example.chatapp.firebase.NotificationHelper;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * Application entry point. Creates the notification channel at startup so notifications
 * that Android displays for background FCM messages use the app's channel.
 */
public class ChatApplication extends Application {

    /** Address of the development machine as seen from the Android emulator. */
    private static final String EMULATOR_HOST = "10.0.2.2";

    /** Default port of the Firebase Authentication emulator. */
    private static final int AUTH_EMULATOR_PORT = 9099;

    /** Default port of the Cloud Firestore emulator. */
    private static final int FIRESTORE_EMULATOR_PORT = 8080;

    /**
     * Initializes app-wide state when the process starts.
     */
    @Override
    public void onCreate() {
        super.onCreate();
        connectToLocalEmulatorsIfEnabled();
        NotificationHelper.createNotificationChannel(this);
    }

    /**
     * Points Firebase Authentication and Cloud Firestore at the local emulators when the
     * debug build was made with {@code -PuseFirebaseEmulator=true}. Must run before any other
     * Firebase call. Normal builds always use the real Firebase project.
     */
    private void connectToLocalEmulatorsIfEnabled() {
        if (!BuildConfig.USE_FIREBASE_EMULATOR) {
            return;
        }
        FirebaseAuth.getInstance().useEmulator(EMULATOR_HOST, AUTH_EMULATOR_PORT);
        FirebaseFirestore.getInstance().useEmulator(EMULATOR_HOST, FIRESTORE_EMULATOR_PORT);
    }
}
