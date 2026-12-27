# Wheel — Specification (v1, Android)

Project: **Wheel** (Android).  
Status: draft v1 · Target: **Android (Kotlin)** · iOS: later port.

## Decisions log

| Area | Decision |
|---|---|
| Platform / stack | **Android first, Kotlin** (Jetpack Compose, MVVM), minSdk 26. iOS later. |
| Storage / backup | **Local-first files**: per-trip `.gpx` + JSON sidecar, `vehicles.json`, `settings.json`, `manifest.json` → one **ZIP**. Open/editable, no server. Optional Room/SQLite cache rebuilt from files. |
| ETA benchmark | **Routing API start→end** at trip save (`departure_time` = trip start). Store `etaSeconds` + source. |
| v1 triggers | **Car Bluetooth**, **Android Auto connection**, **QS tile / app shortcut / widget / automation intent**, **manual**. (No motion/activity trigger in v1.) |
| GPS jumps | **Two-layer**: online gate while recording + batch lookahead clean at save. Heuristic default (Kalman optional). Store cleaned GPX with `<trkseg>` breaks + anomaly metadata in sidecar. |
| Release | **Personal / self-use** — sideload; no Play publish, no store privacy policy required. |
| Units / locale | **Metric only** (km/h, km, m); single UI locale (no i18n required). |
| Migration | **Import single or multiple GPX files**, plus a **ZIP of GPX** (e.g. `galileo-gpx.zip`). Parse standard GPX + Galileo extensions. |
| Map vendor | **Google Maps Platform** — Maps SDK for Android (+ Maps Compose), Directions API (traffic-aware ETA), Geocoding API. API key + billing; free tier for personal volume; **no offline**. |
| Speed-limit / over-speed | **Roadmap (v2) — post-trip analysis only** (no live in-drive alerts). Compare recorded speed to road `maxspeed`; source = **offline OSM `maxspeed`** (Geofabrik extract). |

---

## 1. Goals / non-goals

**Goals:** reliable background trip recording; speedometer/heading/map while driving; rich trip analysis (route map, graphs, replay); all-time stats incl. per-vehicle, countries, You-vs-ETA; open-format backup/restore (GPX+JSON+ZIP); GPX import.

**Non-goals (v1):** Android Auto/CarPlay **screen UI** (only connection detection), navigation/routing display, cloud accounts/backend, iOS (later port), fuel/cost tracking, encrypted/signed backup (open + editable chosen).

## 2. Platform & stack

- Android, **minSdk 26**, target latest; **Kotlin**, Jetpack Compose + Material 3, coroutines/Flow, MVVM/MVI.
- Location: `FusedLocationProviderClient` (HIGH_ACCURACY) or `LocationManager` GPS to avoid Play Services; ~1 Hz.
- Storage: app-private filesystem (+ SAF for export/import). Canonical data = files; optional Room cache rebuilt from files for fast stats.
- Maps/routing/geocoding: **Google Maps Platform** — Maps SDK for Android (Maps Compose), Directions API (ETA), Geocoding API; wrapped behind a provider interface so Mapbox/MapLibre remain swappable.

## 3. Permissions & system integration

- Location: `ACCESS_FINE_LOCATION` (+`COARSE`), `ACCESS_BACKGROUND_LOCATION` (separate grant flow), `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`, `BLUETOOTH_CONNECT`/`SCAN`, `INTERNET`.
- Battery-optimization exemption prompt + OEM autostart guidance (Samsung et al.).
- Foreground service (`location` type) owns recording + the ongoing notification.
- Personal build: sideload via Android Studio/ADB; still request runtime permissions correctly.

## 4. Triggers

- **Manual:** in-app Record/Stop, notification Stop action, **QS tile** (`TileService`), home **widget** (Glance), app **Shortcut**, exported **automation Intent** (start/stop) for Tasker/MacroDroid/Samsung Routines.
- **Car Bluetooth:** the user picks the car from the paired devices; a manifest receiver for `ACL_CONNECTED/DISCONNECTED` starts and stops trips on every API level (exempt from the background limits with `BLUETOOTH_CONNECT`).
- **Android Auto:** `CarConnection` (Car App Library) connection state.
- **Rules:** start on connect; auto-stop when the source disconnects (+ grace / stationary N s); start is idempotent (BT + Auto won't double-start); quick "discard" window after auto-start.

## 5. Recording engine

- Start: create `tripId`, store start **UTC + local offset**, start FGS, request updates.
- Points: `ts, lat, lng, ele, speed, bearing, accuracy`; use `elapsedRealtimeNanos` for Δt.
- Crash/kill/reboot: periodic checkpoint, resume the same trip.
- Stop → finalize: clean track (§6), compute stats, reverse-geocode start/end, call ETA (`departure_time` = trip start), write GPX + sidecar JSON.
- GPS gaps are flagged, never fabricated.

## 6. GPS quality & outlier handling

A sudden jump otherwise corrupts distance, max speed, elevation, countries, and the live speedometer. Two layers:

**Online gate (real-time):** accept fix → checks (accuracy, mock, provider) → implied speed vs last *accepted* point → if suspicious, hold in a **pending buffer**; don't move the marker or update the speedometer; accept a relocation only after **K≈3 corroborating fixes**; otherwise discard. Live speed uses reported (Doppler) `Location.speed`, median-smoothed.

**Batch clean (on save, with lookahead):**
1. Flag points failing accuracy / implied-speed gates.
2. Drop **transient spikes** (prev→next stays local).
3. Keep **sustained clusters** as a new **segment** with a gap between (relocation after tunnel/off/pause).
4. Build cleaned track as a **list of segments**; compute stats only within segments (no jump distance, no fabricated points).
5. Ignore transient outliers for **country** detection (require sustained presence); smooth elevation separately.

**Decision table**

| Pattern | Meaning | Action |
|---|---|---|
| One/few far points, next returns near prev | transient multipath spike | drop points |
| Big jump after long Δt (>15–30 s), then stays, normal movement within new cluster | genuine relocation | **segment break** (gap); no jump distance |
| Wrong cluster (impossible implied speed vs Δt), stays | bad fixes (coarse→GPS, glitch) | drop until plausible fix; flag gap |
| Coarse network fix then GPS fix | provider switch | reject coarse; accept GPS only |
| Bearing/speed flips with position jump | spike | drop |

**Defaults (configurable in Settings):** `ACC_MAX` 50 m · `MAX_SPEED` 250 km/h (or adaptive max(200, 1.5× recent 99th pct)) · `GAP_T` 20 s · corroboration `K` 3 · reject mock · GPS / fused-high-accuracy only · optional sensitivity preset (Normal/Strict). Use `Location.getSpeedAccuracyMetersPerSecond()` when available.

**What to store:** GPX = cleaned track, **separate `<trkseg>` per continuous segment** (standard discontinuity, so no viewer draws a long straight line). Sidecar JSON: `droppedOutliers`, `gaps:[{fromUtc,toUtc,distM}]`, `maxImpliedRejected`, `mockRejected`. Raw points optional (debug, off by default). Replay/map skip gaps; ETA routing still start→end.

**Notes:** heuristic + lookahead is default (simple, explainable); constant-velocity **Kalman filter with innovation gating** (noise = f(accuracy)) is the optional principled upgrade. Real example seen in old Fuelio data (68 s gap + distance/speed anomaly) — this design prevents it.

## 7. Screens

- **Recording:** big speed, heading compass, toggle to live map; trigger source; Stop.
- **Ongoing notification:** speed + elapsed + **Stop** action.
- **Look:** instrument cluster, dark only. Dials, odometer drums, thumbwheels and backlit keys, set in Arimo. Four tabs: Home, Stats, Vehicles, Settings.
- **Home/dashboard:** 30-day distance dial, all-time distance, recent trips, and Start trip (or Open recording and Stop while recording).
- **Recording:** speedometer with odometer, trip distance and threshold marks; elevation and GPS accuracy; elapsed time; status lamps; live map as an alternative view.
- **Trip detail:** route map with replay; avg/max speed, elevation, start/end address, **duration vs ETA**; speed & elevation charts; time-in-speed-bucket histogram; post-trip over-speed summary (over-limit time/distance, max overage); **Replay** (animated marker, scrubber, 1–16×, synced graphs).
- **Stats:** all-time/period, average and maximum speed, per vehicle, countries, median duration/distance, time-of-day/weekday histogram, You-vs-ETA (Δ and %), longest trip.
- **Vehicles:** CRUD (make, model, year, plate, nickname, fuel, odometer, notes, photo); each recorded trip advances the odometer of its vehicle; default vehicle; assign trip→vehicle.
- **Settings:** speed thresholds, triggers, auto-stop delay, GPS filtering sensitivity, backup/restore, battery-help, map provider.

## 8. Data model & file formats

```
trips/<id>.gpx      GPX 1.1 track + custom <extensions> (speed m/s, course, accuracy)
trips/<id>.json     sidecar: vehicleId, title, notes, tags, start/end address,
                    etaSeconds/source, countries[], computed stats, anomalies, weather, schemaVersion
vehicles.json       [{id, make, model, year, plate, nickname, fuelType, odometer, guid,…}]
settings.json       thresholds, trigger config, defaultVehicleId, provider, filter sensitivity
manifest.json       {schemaVersion, appVersion, exportedAt, counts}
```

- **Backup ZIP** = `trips/` + `vehicle-photos/` + `vehicles.json` + `settings.json` + `manifest.json`. Import: validate schema version → **Merge** (dedupe by `tripId`) or **Replace**. Fuelio backups import vehicles and trip tracks only.
- **GPX import:** single or multiple `.gpx` files **and** a `.zip` containing `.gpx` (e.g. `galileo-gpx.zip`). Parse standard GPX + Galileo extensions (`startDateDetails`, `distance`, `maxSpeed`, point `speed`); dedupe on re-import (start epoch + track hash); assign to default vehicle; store as trips.
- Single-trip GPX export/import. Timestamps stored **UTC + local offset**. Countries from geocoding or offline polygons.

## 9. Stats definitions

distance = Σ geodesic segments (within segments, gaps excluded) · avg = distance/duration · max = max point speed · elevation gain/loss = Σ smoothed deltas · time-in-bucket = Σ Δt · **ETA = routing start→end** · You-vs-ETA = actual − ETA (and %) · medians/longest · start-local-hour/weekday histogram · over-speed (post-trip) = Σ Δt where speed > road maxspeed (also distance, max overage).

## 10. Privacy & security

Local-first, no account/analytics; only routing/geocoding calls leave the device (disclose provider + coordinates), and, if the user turns it on or asks for past trips, weather requests to Open-Meteo with the date and the location rounded to 0.1°. Open/unencrypted backup — anyone with the ZIP can read trips. Personal use: no store privacy policy needed.

## 11. Edge cases

BT reconnect mid-trip (no split) · Auto+BT dedupe · tunnels/GPS loss · DST/midnight/country crossing · noisy elevation (optional offline DEM later) · permission revoked mid-trip · OEM process kill · duplicate import · offline → queue ETA/geocode and retry.

## 12. Phasing

- **MVP (v1):** manual + BT + Android Auto + QS/widget/shortcuts; FGS recording + notification; phone speedometer/heading/map; GPS filter (§6); save GPX+JSON; trip detail (map/stats/graphs); dashboard; basic stats; vehicles; ZIP backup/restore + GPX import (single/multi/ZIP); ETA via routing.
- **v2:** replay; advanced stats (offline country polygons, heatmap, ETA trends); **post-trip speed-limit analysis** using offline OSM maxspeed (no live alerts); offline DEM; enriched live notification; single-trip share.
- **iOS (later):** Swift/SwiftUI, CoreLocation background, Live Activities + App Intents/Shortcuts (CarPlay/Bluetooth automations, BLE/audio heuristics), MapKit; no CarPlay tracker UI; no classic-BT detection.

## 13. Resolved decisions

- **Map / geocoding / routing:** **Google Maps Platform** (alternatives considered: Mapbox offline regions/MAU tier, MapLibre+OSM free/offline self-hosted tiles+routing+geocoding).
- **Speed-limit / over-speed (v2): post-trip analysis only** (no live in-drive alerts). After a trip is saved, compare each segment's speed to the nearest road's `maxspeed` and report time/distance over the limit and max overage (speed − limit), in trip detail and stats.
  - **Data source: offline OSM `maxspeed`** (Geofabrik Germany extract, indexed for nearest-road lookup). Segments without a `maxspeed` tag are skipped. Alternatives considered: HERE/TomTom (managed EU coverage), Google Roads API `speedLimits` (limited country coverage).
