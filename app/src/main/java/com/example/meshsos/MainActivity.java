package com.example.meshsos; // MAKE SURE THIS MATCHES YOUR PACKAGE NAME

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.firebase.firestore.FirebaseFirestore;

import org.osmdroid.config.Configuration;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;

public class MainActivity extends AppCompatActivity {

    // UI Elements
    private Button btnThemeToggle;
    private Button btnLanguageToggle;
    private boolean isDarkMode = true; // Default state
    private Spinner statusSpinner;
    private Button btnBroadcastSos;
    private Button btnCall112;
    private TextView tvNetworkStatus;
    private MapView map;
    private Marker myLocationMarker;
    private org.osmdroid.views.overlay.Marker rescuerMarker; // NEW: To track the ambulance
    // Core Engines
    private FirebaseFirestore db;
    private FusedLocationProviderClient fusedLocationClient;

    // Identity & State
    private SharedPreferences prefs;
    private int myUniqueId = -1;
    private String myName = "Unknown";
    private boolean isBroadcasting = false;

    // If GPS fails indoors, default to VIT Campus coordinates for testing
    private double currentLat = 12.8406;
    private double currentLng = 80.1534;

    // Bluetooth Mesh
    private BluetoothAdapter bluetoothAdapter;
    private BluetoothLeAdvertiser bluetoothLeAdvertiser;
    private BluetoothLeScanner bluetoothLeScanner;
    private HashSet<String> messageCache = new HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 1. FIX THE BLUE MAP: Tell OpenStreetMap who we are so they don't block us
        Configuration.getInstance().setUserAgentValue(getPackageName());
        setContentView(R.layout.activity_main);

        // 2. Link UI
        statusSpinner = findViewById(R.id.statusSpinner);
        btnBroadcastSos = findViewById(R.id.btnBroadcastSos);
        btnCall112 = findViewById(R.id.btnCall112);
        tvNetworkStatus = findViewById(R.id.tvNetworkStatus);
        map = findViewById(R.id.mapView);

        // 3. Setup Map
        map.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK);
        map.setMultiTouchControls(true);
        map.getController().setZoom(16.0);
        map.getController().setCenter(new GeoPoint(currentLat, currentLng));

        // 4. Power up Engines
        db = FirebaseFirestore.getInstance();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        BluetoothManager bluetoothManager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        bluetoothAdapter = bluetoothManager.getAdapter();
        if (bluetoothAdapter != null) {
            bluetoothLeAdvertiser = bluetoothAdapter.getBluetoothLeAdvertiser();
            bluetoothLeScanner = bluetoothAdapter.getBluetoothLeScanner();
        }

        // 5. Setup Dropdown
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(this,
                R.array.emergency_status_array, android.R.layout.simple_spinner_item);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        statusSpinner.setAdapter(adapter);

        // 6. Request Permissions & Initialize Features
        checkPermissions();
        checkUserIdentity();
        fetchRealLocation();
        startListeningForSos();
        listenForRescuerUpdates();

        // --- BUTTON TRIGGERS ---

        // The MESH SOS Button
        btnBroadcastSos.setOnClickListener(v -> {
            if (!isBroadcasting) {
                startSosBroadcast();
            } else {
                stopSosBroadcast();
            }
        });

        btnThemeToggle = findViewById(R.id.btnThemeToggle);
        btnLanguageToggle = findViewById(R.id.btnLanguageToggle);

        btnThemeToggle = findViewById(R.id.btnThemeToggle);
        btnLanguageToggle = findViewById(R.id.btnLanguageToggle);

        // --- 1. SMART THEME DETECTION ON STARTUP ---
        int currentNightMode = getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        isDarkMode = (currentNightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES);
        btnThemeToggle.setText(isDarkMode ? "☀ LIGHT" : "🌙 DARK"); // Sets the correct text immediately

        // --- 2. THEME TOGGLE CLICK LOGIC ---
        btnThemeToggle.setOnClickListener(v -> {
            if (isDarkMode) {
                androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO);
                btnThemeToggle.setText("🌙 DARK"); // It is now Light mode, so the button offers Dark
                isDarkMode = false;
            } else {
                androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES);
                btnThemeToggle.setText("☀ LIGHT"); // It is now Dark mode, so the button offers Light
                isDarkMode = true;
            }
        });

        // --- 3. PAN-INDIA LANGUAGE MENU ---
        btnLanguageToggle.setOnClickListener(v -> {
            showLanguagePickerDialog();
        });
// --- 4. DYNAMIC LANGUAGE BUTTON TEXT ---
        // Check what language the system is currently using
        String currentLangCode = getResources().getConfiguration().locale.getLanguage();
        String displayLangName;

        switch (currentLangCode) {
            case "hi": displayLangName = "हिन्दी"; break;
            case "bn": displayLangName = "বাংলা"; break;
            case "te": displayLangName = "తెలుగు"; break;
            case "mr": displayLangName = "मराठी"; break;
            case "ta": displayLangName = "தமிழ்"; break;
            case "gu": displayLangName = "ગુજરાતી"; break;
            default:   displayLangName = "English"; break;
        }

        // Update the button to show the current language!
        btnLanguageToggle.setText("🌐 LANG - " + displayLangName);
        // The Direct Cell-Tower Call Button
        if (btnCall112 != null) {
            btnCall112.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_DIAL);
                intent.setData(android.net.Uri.parse("tel:112"));
                startActivity(intent);
            });
        }

         // --- SMART VOICE ASSISTANT TRIGGER ---
        // Only auto-fires if Google Assistant explicitly passes an emergency intent
        Intent intent = getIntent();
        if (Intent.ACTION_VOICE_COMMAND.equals(intent.getAction()) || intent.getBooleanExtra("AUTO_SOS", false)) {
            if (!isBroadcasting) {
                startSosBroadcast();
                Toast.makeText(this, "VOICE COMMAND ACCEPTED: Broadcasting SOS...", Toast.LENGTH_LONG).show();
            }
        }
    }

    // ================= THE IDENTITY ENGINE =================
    private void checkUserIdentity() {
        prefs = getSharedPreferences("MeshSOS_Prefs", MODE_PRIVATE);
        myUniqueId = prefs.getInt("USER_ID", -1);
        myName = prefs.getString("USER_NAME", "Unknown");

        if (myUniqueId == -1) {
            android.widget.EditText input = new android.widget.EditText(this);
            input.setHint("Full Name (For Rescue Manifest)");

            new android.app.AlertDialog.Builder(this)
                    .setTitle("MeshSOS Node Initialization")
                    .setMessage("Connecting to civilian rescue grid.\nEnter name for NDRF dispatch manifest.")
                    .setView(input)
                    .setCancelable(false)
                    .setPositiveButton("INITIALIZE NODE", (dialog, which) -> {
                        myName = input.getText().toString();
                        myUniqueId = new Random().nextInt(90000) + 10000;

                        prefs.edit().putInt("USER_ID", myUniqueId).putString("USER_NAME", myName).apply();

                        Map<String, Object> userProfile = new HashMap<>();
                        userProfile.put("userId", myUniqueId);
                        userProfile.put("name", myName);
                        if (db != null) db.collection("Users").document(String.valueOf(myUniqueId)).set(userProfile);

                        Toast.makeText(this, "Node Active: " + myName, Toast.LENGTH_LONG).show();
                    }).show();
        }
    }

    // ================= THE GPS SATELLITE ENGINE =================
    private void fetchRealLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;

        fusedLocationClient.getLastLocation().addOnSuccessListener(this, location -> {
            if (location != null) {
                currentLat = location.getLatitude();
                currentLng = location.getLongitude();

                // Update UI Map
                GeoPoint startPoint = new GeoPoint(currentLat, currentLng);
                map.getController().animateTo(startPoint);

                if (myLocationMarker != null) map.getOverlays().remove(myLocationMarker);
                myLocationMarker = new Marker(map);
                myLocationMarker.setPosition(startPoint);
                myLocationMarker.setTitle("My Location");
                map.getOverlays().add(myLocationMarker);
                map.invalidate();
            }
        });
    }

    // ================= RESCUE ETA LISTENER =================
    // ================= RESCUE ETA & LIVE TRACKING =================
    private void listenForRescuerUpdates() {
        if (db == null || myUniqueId == -1) return;

        db.collection("Users").document(String.valueOf(myUniqueId))
                .addSnapshotListener((snapshot, e) -> {
                    if (e != null || snapshot == null || !snapshot.exists()) return;

                    // 1. Check for ETA Text
                    if (snapshot.contains("rescue_eta")) {
                        String eta = snapshot.getString("rescue_eta");
                        tvNetworkStatus.setText("🚨 RESCUE INBOUND! ETA: " + eta);
                        tvNetworkStatus.setTextColor(android.graphics.Color.parseColor("#FF9800")); // Orange alert
                    }

                    // 2. Check for Live Rescuer Coordinates on the Map!
                    if (snapshot.contains("rescuer_lat") && snapshot.contains("rescuer_lng")) {
                        double rLat = snapshot.getDouble("rescuer_lat");
                        double rLng = snapshot.getDouble("rescuer_lng");

                        // Draw the Rescue Team on the map
                        org.osmdroid.util.GeoPoint rescuerLocation = new org.osmdroid.util.GeoPoint(rLat, rLng);

                        if (rescuerMarker != null) map.getOverlays().remove(rescuerMarker);
                        rescuerMarker = new org.osmdroid.views.overlay.Marker(map);
                        rescuerMarker.setPosition(rescuerLocation);
                        rescuerMarker.setTitle("🚑 RESCUE TEAM INBOUND");

                        // Use a built-in Android icon for the rescue pin
                        rescuerMarker.setIcon(getResources().getDrawable(android.R.drawable.ic_menu_directions));

                        map.getOverlays().add(rescuerMarker);
                        map.invalidate(); // Refresh map graphics

                        Toast.makeText(MainActivity.this, "Rescue Team location updated on map!", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    // ================= CLOUD GATEWAY =================
    private void uploadToCloud(SosPayload payload, String statusText) {
        if (db == null) return;
        Map<String, Object> emergencyData = new HashMap<>();
        emergencyData.put("userId", payload.userId);
        emergencyData.put("latitude", payload.latitude);
        emergencyData.put("longitude", payload.longitude);
        emergencyData.put("timestamp", payload.timestamp);
        emergencyData.put("status", statusText);

        String documentId = payload.userId + "_" + payload.timestamp;
        db.collection("Emergencies").document(documentId).set(emergencyData);
    }

    // ================= BROADCASTER (SENDER) =================
    private void startSosBroadcast() {
        if (bluetoothLeAdvertiser == null) return;

        // Fetch fresh location right before sending
        fetchRealLocation();

        int currentTimestamp = (int) (System.currentTimeMillis() / 1000);
        byte statusCode = (byte) statusSpinner.getSelectedItemPosition();

        SosPayload payload = new SosPayload(myUniqueId, (float)currentLat, (float)currentLng, currentTimestamp, statusCode);

        // Push to Cloud
        String[] statusTextArray = getResources().getStringArray(R.array.emergency_status_array);
        uploadToCloud(payload, statusTextArray[statusCode]);

        // Broadcast to Mesh
        AdvertiseSettings settings = new AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                .setConnectable(false).build();

        AdvertiseData data = new AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .addManufacturerData(0xFFFF, payload.toBytes()).build();

        try {
            bluetoothLeAdvertiser.startAdvertising(settings, data, advertisingCallback);
            isBroadcasting = true;
            btnBroadcastSos.setText("STOP BROADCAST");
            btnBroadcastSos.setBackgroundColor(android.graphics.Color.parseColor("#4CAF50")); // Green when safe
            tvNetworkStatus.setText("🚨 BROADCASTING TO MESH & CLOUD");
            tvNetworkStatus.setTextColor(android.graphics.Color.parseColor("#D32F2F"));
        } catch (SecurityException e) { }
    }

    private void stopSosBroadcast() {
        if (bluetoothLeAdvertiser != null) {
            try { bluetoothLeAdvertiser.stopAdvertising(advertisingCallback); } catch (SecurityException e) { }
        }
        isBroadcasting = false;
        btnBroadcastSos.setText("MESH SOS\n(OFFLINE)");
        btnBroadcastSos.setBackgroundColor(android.graphics.Color.parseColor("#D32F2F"));
        tvNetworkStatus.setText("● MESH STANDBY (Listening)");
        tvNetworkStatus.setTextColor(android.graphics.Color.parseColor("#138808"));
    }

    private AdvertiseCallback advertisingCallback = new AdvertiseCallback() {
        @Override
        public void onStartSuccess(AdvertiseSettings settingsInEffect) { super.onStartSuccess(settingsInEffect); }
    };

    // ================= RADAR (RECEIVER) =================
    private void startListeningForSos() {
        if (bluetoothLeScanner == null) return;
        ScanFilter filter = new ScanFilter.Builder().setManufacturerData(0xFFFF, new byte[]{}, new byte[]{}).build();
        ScanSettings settings = new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build();
        try { bluetoothLeScanner.startScan(Collections.singletonList(filter), settings, scanCallback);
        } catch (SecurityException e) { }
    }

    private ScanCallback scanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            super.onScanResult(callbackType, result);
            byte[] rawData = result.getScanRecord().getManufacturerSpecificData(0xFFFF);

            if (rawData != null && rawData.length == 17) {
                SosPayload receivedPayload = SosPayload.fromBytes(rawData);
                String messageSignature = receivedPayload.userId + "_" + receivedPayload.timestamp;

                if (messageCache.contains(messageSignature) || receivedPayload.userId == myUniqueId) return;
                messageCache.add(messageSignature);

                String[] statusText = getResources().getStringArray(R.array.emergency_status_array);
                String decodedStatus = (receivedPayload.statusCode >= 0 && receivedPayload.statusCode < statusText.length)
                        ? statusText[receivedPayload.statusCode] : "Unknown";

                // 1. PLOT STRANGER ON YOUR MAP
                runOnUiThread(() -> {
                    GeoPoint victimLocation = new GeoPoint(receivedPayload.latitude, receivedPayload.longitude);
                    Marker victimMarker = new Marker(map);
                    victimMarker.setPosition(victimLocation);
                    victimMarker.setTitle("⚠️ VICTIM DETECTED: ID " + receivedPayload.userId);
                    victimMarker.setSnippet(decodedStatus);
                    victimMarker.setIcon(getResources().getDrawable(android.R.drawable.ic_menu_mylocation));
                    map.getOverlays().add(victimMarker);
                    map.invalidate();
                    Toast.makeText(MainActivity.this, "NEARBY EMERGENCY CAUGHT! Relaying...", Toast.LENGTH_LONG).show();
                });

                // 2. SEND STRANGER TO CLOUD
                uploadToCloud(receivedPayload, decodedStatus);

                // 3. PHYSICAL HARDWARE RELAY (Multi-Hop)
                relayStrangerSos(rawData);
            }
        }
    };

    // ================= THE RELAY ENGINE =================
    private void relayStrangerSos(byte[] rawBytesToForward) {
        if (bluetoothLeAdvertiser == null) return;
        AdvertiseSettings settings = new AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                .setConnectable(false).build();

        AdvertiseData data = new AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .addManufacturerData(0xFFFF, rawBytesToForward).build();

        AdvertiseCallback tempRelayCallback = new AdvertiseCallback() {
            @Override
            public void onStartSuccess(AdvertiseSettings settingsInEffect) { }
        };

        try {
            bluetoothLeAdvertiser.startAdvertising(settings, data, tempRelayCallback);
            // Stop relaying after 15 seconds to prevent network storms
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try { bluetoothLeAdvertiser.stopAdvertising(tempRelayCallback); } catch (SecurityException e) { }
            }, 15000);
        } catch (SecurityException e) { }
    }

    private void checkPermissions() {
        String[] permissions = {
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.INTERNET, Manifest.permission.ACCESS_NETWORK_STATE
        };
        ActivityCompat.requestPermissions(this, permissions, 1);
    }
    // ================= LOCALIZATION ENGINE =================
    private void setAppLocale(String languageCode) {
        java.util.Locale locale = new java.util.Locale(languageCode);
        java.util.Locale.setDefault(locale);
        android.content.res.Configuration config = new android.content.res.Configuration();
        config.locale = locale;
        getResources().updateConfiguration(config, getResources().getDisplayMetrics());

        // Restart the app smoothly to apply the language change immediately
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }
    // ================= PAN-INDIA LANGUAGE MENU =================
    private void showLanguagePickerDialog() {
        // The display names for the UI
        String[] languages = {
                "English",
                "हिन्दी (Hindi)",
                "বাংলা (Bengali)",
                "తెలుగు (Telugu)",
                "मराठी (Marathi)",
                "தமிழ் (Tamil)",
                "ગુજરાતી (Gujarati)"
        };

        // The actual Android system language codes
        String[] languageCodes = {"en", "hi", "bn", "te", "mr", "ta", "gu"};

        new android.app.AlertDialog.Builder(this)
                .setTitle("Select Language / भाषा चुनें")
                .setItems(languages, (dialog, which) -> {
                    // Trigger the locale swap based on what they clicked
                    setAppLocale(languageCodes[which]);
                })
                .show();
    }
}