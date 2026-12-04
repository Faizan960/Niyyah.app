# Namaaz Engine 2.0 and Salah Lock

## Calculation and prayer windows

The previous repository could use cached AlAdhan rows or user-entered Jamaat times as prayer starts. The prayer repository now calculates daily schedules with the pinned Adhan2 library. Home, the timetable, verification, and alarm planning share its calculation settings. The repository performs calculation and range generation off the main thread and keeps up to 400 days in memory keyed by the complete configuration and civil date.

The selected location's IANA zone controls the civil date, display, and daylight-saving rules. Prayer windows and alarm deadlines use instants. Automatic country profiles are Niyyah recommendations. India, Pakistan, and Bangladesh default to Karachi with Hanafi Asr. The India profile uses 18° for Fajr and Isha. Manual method and Asr settings take precedence. Available methods and high-latitude policies come from the pinned library.

Fajr ends at astronomical sunrise, Dhuhr at the selected Asr start, Asr at astronomical sunset, and Maghrib at the Isha start. Isha uses the selected ending rule. The default is the next Fajr boundary. Islamic midnight is the midpoint between astronomical sunset and the following day's unrounded Fajr calculation. Settings and prayer details expose both interpretations. A qualified religious reviewer still needs to review the terminology and default before a production release.

A custom adjustment applies once to the method's configured start. Sunrise remains an astronomical event. Its display adjustment and the Maghrib start adjustment do not shift astronomical sunrise or sunset in the prayer windows. The app checks adjustments against a yearly timetable on save. The engine excludes days with impossible calculations and may leave an Isha interval unavailable when a high-latitude estimate produces no positive window for the chosen rule.

## Local Jamaat and locking

A saved Jamaat is valid when its civil time falls in the corresponding calculated window for the selected location. The masjid editor validates changed times. Home and the editor surface saved times that need review as prayer windows change seasonally. Existing Friday times remain display values.

Calculated-start locks expire at prayer start plus the selected duration. Before-Jamaat locks start 5, 10, or 15 minutes before a valid Jamaat and expire 15, 30, 45, or 60 minutes after Jamaat. Prayers with missing or invalid Jamaat times fall back to calculated-start locking. Verification checks the applicable prayer window and releases that prayer and date's lock immediately. For an overnight Isha, the record uses the date on which that Isha started.

Adhan, lock start, automatic unlock, window-ending reminders, and missed-prayer reminders have separate event identities. A missed-prayer reminder follows the calculated window ending. A lock timeout has its own label and event. Reconciliation retains valid active sessions without extending their original deadline. The app restores outstanding lock sessions after a restart when Android allows the foreground service to start. Exact alarms use the existing Android permissions. When exact scheduling is unavailable Android may defer inexact delivery, particularly during Doze. Android can also defer starting a foreground service from an inexact alarm. An expired lock-start event cannot extend an expired session.

## Upgrade and stored data

There is no Room schema change. Prayer history, streaks, emergency history, masjid data, and blocked app rows use their existing storage. Legacy network prayer cache rows stay on disk and are excluded from calculation. Legacy prayer-source values remain readable for backup compatibility.

Existing calculation method, madhab, duration, and per-prayer lock settings keep their keys. Where no method or madhab choice exists, the new preference resolves automatically. Salah Lock defaults to calculated prayer start. The 10-minute preparation setting takes effect only when before-Jamaat mode is selected. Ending reminders default to off. Custom adjustments default to zero.

Location metadata remains in encrypted device preferences. Existing coordinates are read through the legacy storage keys and their timezone can be resolved offline. New saves write full-precision coordinates, the selected zone, and country together. Automatic GPS refresh checks on foreground entry and every 30 minutes while the app stays resumed. A denied permission, missing fix, or invalid automatic selection leaves the last saved location available. Users can select a city or enter coordinates without granting permission.

## Bundled location sources

- GeoNames city records are from [the cities15000 extract](https://download.geonames.org/export/dump/), under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The indexed columns are name, ASCII name, coordinates, country, administrative region, and IANA zone, ordered by population. The index covers 34,258 entries as downloaded on 3 December 2026.
- The coordinate-to-zone grid is adapted from [the BikepackPro timezone raster](https://github.com/trinmaja/bikepackpro-tzraster), which uses [Timezone Boundary Builder 2026c](https://github.com/evansiroky/timezone-boundary-builder/releases/tag/2026c) and data © OpenStreetMap contributors. The derived grid is under the [Open Database License](../app/src/main/assets/prayer_timezone_LICENSE.txt). The machine-readable copy and its transformation are in the repository. Niyyah samples the upstream grid at 0.01° and uses the Android IANA/ICU data for offsets and country codes. The sampled cell or upstream boundary can differ from a jurisdiction near a border. A coordinate selection can override the detected zone.

To regenerate the assets, download the upstream BikepackPro raster and the GeoNames archive. Extract the city text file, then run the generator.

```sh
node tools/build-prayer-location-data.mjs tzraster.bin cities15000.txt app/src/main/assets
```

The generator checks the upstream raster SHA-256 before converting it.

## Local verification

The Android app sources still target Java 17. Gradle runs JVM tests on Java 21 because the pinned Adhan2 JVM artifact uses Java 21 bytecode. The Android debug build and instrumentation APK continue through the Android toolchain.

The [Deeniyat comparison report](namaaz-deeniyat-comparison.md) records observed timings and the settings and coordinate limitations of that comparison.