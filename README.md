# FiberTrace-OSP 🧵📍

**FiberTrace-OSP** is a 100% offline-first native Android application built in **Kotlin** and **Jetpack Compose** for Wireless Internet Service Providers (WISP) and Outside Plant (OSP) field technicians. 

Designed for remote fiber maintenance without cellular coverage, it combines offline **PMTiles** vector mapping, **OTDR fault distance pinpointing**, **magnetic snap repair logging**, and **peer-to-peer animated QR sync**.

---

## ✨ Key Features

### 🗺️ 100% Offline Mapping & Hardware GPS
* **PMTiles Vector Maps:** Load local `.pmtiles` files directly from device storage via Android's Storage Access Framework—no API keys, tile servers, or internet connection required.
* **Full Metadata Rendering:** Displays all embedded barangay, sitio, road, river, and landmark names from your PMTiles dataset.
* **Pure Hardware GPS:** Uses Android's `LocationManager.GPS_PROVIDER` directly for satellite positioning, elevation, and heading without relying on Google Play Services.

### 🧵 Fiber Route Mapping & Multi-Cable Corridor Management
* **Dual Drawing Modes:**
  * **Manual Pole-by-Pole Placement:** Tap or use the precision center crosshair to drop vertex dots with live segment and cumulative distances.
  * **GPS Drive-Record Mode:** Automatically drops dots while driving along trunk routes with pause/resume support.
  * **Safe Tap-Undo:** Only the most recently placed dot (`N`) responds to tap-undo, preventing accidental deletion of earlier poles.
* **Shared Corridor Hints & Gray-Out Focus:**
  * Overlapping cables sharing the same pole line render as a clean **segmented multi-color line** with a cable count badge.
  * Tapping a shared corridor opens a **Color-Coded Anchor Bubble** to select the exact cable.
  * Selecting any cable **grays out all other fibers** on the map, isolating only the active route in its vibrant signature color.
* **Zero-Clutter Controls:** Every route and asset pin has dedicated **Eye (Show/Hide)**, **Pencil (Edit)**, and **Trash (Delete)** icons so hidden or locked lines are never accidentally modified.

### 🎯 Live OTDR "Drive-to-Fault" HUD
* **Chainage Calculation:** Enter an OTDR fault reading (in meters) and select the test origin (`Start -> End`, `End -> Start`, or any saved splice/NAP pin).
* **Slack Factor Calibration:** Automatically adjusts optical OTDR distance against physical GPS map distance using each cable's configured Slack/Service Loop percentage (e.g., `+3%`).
* **Live Countdown HUD:** Projects your live GPS location onto the cable route as you drive, showing your current meter mark and a rolling odometer countdown to the fault.

### 🔧 Magnetic Snap Repair & Splice History
* **Auto-Snap to Nearest Fiber:** Tapping or logging a repair magnetically snaps within a 50m radius onto the exact fiber line and calculates the precise meter mark.
* **Point & Span Repairs:** Log single-point splice closures or highlight entire replaced cable spans (`Start Meter -> End Meter`).
* **Replacement Decision Tracking:** Tracks cumulative repairs per cable with cause tags (vehicle snag, tree fall, typhoon, rodent), closure types, and attenuation loss so crews know when an aging span needs full replacement.

### 📷 Serverless Peer-to-Peer QR Sync
* **Offline Field Sharing:** Compress fiber routes, pins, and repair logs (`GZIP + Base64`) into static or rapid-fire animated QR codes for instant crew-to-crew sharing in cellular dead zones.
* **CameraX Scanner & Conflict Review:** Built-in QR scanner previews newly acquired routes/repairs before importing, flags timestamp conflicts side-by-side (`Keep Scanned`, `Keep Mine`, or `Keep Both`), and requires explicit confirmation.

---

## 🛠️ Tech Stack

* **Language:** Kotlin
* **UI Framework:** Jetpack Compose (Material 3 + Morphing Container/HUD Animations)
* **Map Engine:** MapLibre Native Android (`PMTiles` offline vector source)
* **Local Persistence:** Room Database (SQLite)
* **Camera & QR:** CameraX + ML Kit Barcode Scanning + ZXing
* **Location:** Android Native `LocationManager` (`GPS_PROVIDER`)

---

## 🚀 Getting Started

### Prerequisites
* Android Studio Ladybug (or newer)
* Android SDK 26+ (Android 8.0 Oreo or higher)
* A local `.pmtiles` vector map file covering your service area (e.g., generated via Protomaps / Tippecanoe)

### Installation
1. Clone the repository:
   ```bash
   git clone https://github.com
   ```
2. Open the project in **Android Studio** and let Gradle sync dependencies.
3. Connect an Android device with GPS hardware and run the `app` configuration.
4. On first launch, grant **Location** and **Camera** permissions and select your `.pmtiles` file to load your offline map.

---

## 📱 Field Workflow Summary

1. **Map Trunk:** Tap **`+` -> Draw Fiber Route**, set core count, color, and slack `%`, then map poles manually or via GPS drive recording.
2. **Locate Cut:** Tap **`+` -> OTDR Fault Locate**, select the cable, input the OTDR distance, and follow the live meter countdown to the pole.
3. **Log Repair:** Tap **Log Repair Here**—the marker snaps to the fiber line at the exact meter mark to record cause and splice hardware.
4. **Sync Crew:** Tap the **QR Sync** icon to show your updated plant QR code or scan a teammate's screen to merge new repairs offline.
