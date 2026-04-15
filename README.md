# 🚨 MeshSOS: Offline Peer-to-Peer Emergency Network

MeshSOS is a decentralized emergency response system engineered for off-grid and disaster-stricken environments. When standard cellular infrastructure fails (e.g., during cyclones or earthquakes), MeshSOS utilizes Bluetooth Low Energy (BLE) to create an ad-hoc civilian mesh network, routing critical distress payloads to safety.

**Engineered for Bharat** with Pan-India localization, offline mapping, and multi-hop routing capabilities.

## 🛠 Tech Stack
* **Mobile Node:** Java, Android SDK, Bluetooth Low Energy (BLE)
* **Mapping Engine:** OSMDroid (Offline-capable OpenStreetMap)
* **Command Center:** HTML, Vanilla JavaScript, Firebase Firestore (v9/v10)
* **Backend:** Firebase (Real-time NoSQL Database)

## 🌟 Core Features
* **Decentralized BLE Mesh:** Broadcasts and relays encrypted 17-byte SOS payloads (`UserId, Lat, Lng, Timestamp, StatusCode`) purely device-to-device without internet or cellular data.
* **Good Samaritan Radar:** Automatically detects nearby offline distress signals and alerts the user by plotting the victim's precise coordinates on the local map.
* **National Failsafe (112 Dialer):** Bypasses Android permission constraints via `ACTION_DIAL` intent to force a connection to standard cellular towers (even without an active SIM card) as a first line of defense.
* **Pan-India Localization:** Dynamic runtime UI translation supporting English, Hindi, Tamil, Gujarati, Marathi, Bengali, and Telugu.
* **Live Command Center (Web):** A real-time dispatch dashboard for NDRF/Emergency officials to monitor incoming mesh signals and deploy units.

## 🚑 Command Center Dispatch (Proof of Concept)
The Web Dashboard currently includes a **Live Tracking Simulator**. When a dispatcher assigns an ETA to a victim, the dashboard simulates the GPS coordinates of an incoming rescue vehicle, updating the victim's mobile map in real-time. 
* *Note:* This is an API-ready Proof of Concept (PoC) loop designed to demonstrate the bi-directional communication architecture. In a production environment, this simulator loop is replaced with a live REST API feed from a hospital/NDRF fleet-tracking system.

## 🚀 Setup & Installation
1. Clone this repository.
2. The Android Node requires an active Firebase Project. Download your `google-services.json` file from Firebase and place it in the `app/` directory.
3. For the Web Dashboard, insert your Firebase `firebaseConfig` keys into `dashboard.html`.
4. Build and run via Android Studio on a physical device (BLE advertising is not supported on standard emulators).
