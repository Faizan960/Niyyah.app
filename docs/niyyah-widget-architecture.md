# Niyyah Widget Collection — architecture audit and plan

## Reused authorities

- **Prayer times:** `PrayerTimesRepository` is the only schedule authority. It already
  calculates today and tomorrow offline in the selected location's time zone.
  Widgets use calculated starts for countdowns. Jamaat times are used for the lock schedule.
- **Prayer completion:** `PrayerRecordDao` and `StreakRepository` remain the only
  completion store and write path. Widgets read verified records for the fixed local
  owner and never write completion state.
- **Verification:** `LockViewModel` continues to complete prayers only after the
  existing verification flow succeeds. A successful write merely requests a widget
  refresh.
- **Quran:** `QuranRepository` loads the bundled Uthmani Arabic and Saheeh
  International English corpus from `assets/quran.json`.
- **Hadith:** `KnowledgeRepository` and `HadithDao` expose the existing Room cache,
  populated from the fawazahmed0 Hadith API. The widget does not ship a second corpus
  or invent fallback narrations.
- **Scheduling:** `PrayerAlarmCoordinator`, `AlarmRefreshWorker`, prayer alarms, and
  the time/date receivers already own prayer lifecycle scheduling.
- **Visual system:** the renderer follows the supplied responsive Figma widget
  system on page `0:1`: Next Prayer nodes `1:25`, `1:46`, `1:72`; Salah nodes
  `1:129`, `1:161`, `1:216`; Ayah nodes `1:296`, `1:313`, `1:334`; and Hadith
  nodes `1:379`, `1:395`, `1:416`. It uses the design's `#192320` forest surface,
  `#34433D` border, `#F4F6F3` text, `#9AA8A1` muted text, and `#C3E8AC` accent.

## Root cause of the failed responsive rendering

The original implementation rendered every dynamic label, prayer state, Arabic
line, translation and Hadith into one `Bitmap`, placed that bitmap in a full-size
`ImageView`, and used `fitXY`. Launchers therefore scaled the bitmap independently
on both axes. Text, corner radii, spacing and artwork were distorted whenever the
allocated aspect ratio differed from the generated canvas. Next Prayer then placed a
native `Chronometer` over prayer text already inside that bitmap, which caused the
observed overlaps. Font sizes and gaps were also percentages of bitmap height, so
taller allocations produced stretched-looking typography and excessive whitespace.

The corrected boundary is native `RemoteViews`: dynamic text is always a `TextView`
or `Chronometer`, prayer icons and mosque artwork are independent `ImageView`s, and
each supported size family has its own sequential layout. No live widget uses
`fitXY`, Canvas text, a whole-widget bitmap, or absolute text positioning.

## Launcher grid matrix

| Widget | Compact/strip | Default | Full width | Expanded |
| --- | --- | --- | --- | --- |
| Salah Tracker | N×1 | 4×2 | N×2 | N×3 / N×4 |
| Next Prayer | 2×2 | 4×2 | N×2 | N×3 |
| Ayah of the Day | 4×2 | 4×3 | N×3 | N×4 |
| Hadith of the Day | 4×2 | 4×3 | N×3 | N×4 |

Each range has a dedicated composition. Launcher option changes select a breakpoint;
the renderer never scales the same text layout blindly across all grid sizes.

`N` is the launcher's available column count. Provider metadata supplies an initial
target only; every provider permits horizontal resizing and declares no maximum
width. Ayah and Hadith retain a readable four-column minimum and never expose a 2×2
layout.

## Implementation

1. Add a read-only `NiyyahWidgetDataProvider` that takes one coherent snapshot from
   the existing repositories/DAOs. Missing location, offline fallback, stale dates,
   and an unprepared hadith cache are explicit states.
2. Keep the four original provider class names so installed instances survive. Add
   lightweight picker entries for `Next Prayer — Compact` and `Salah Tracker —
   Strip`; they reuse the same updater, snapshot, worker and business logic.
3. Classify actual allocated width and height into bounded width/height classes.
   Android 12+ uses `OPTION_APPWIDGET_SIZES` and responsive `RemoteViews` maps.
   Older Android versions pair the orientation-correct min/max dimensions instead
   of combining unrelated extrema. `onAppWidgetOptionsChanged` renders the resized
   instance immediately.
4. Render all religious and timing content with native RemoteViews-compatible text.
   Ayah layouts prioritize the trusted translation at every supported size and use
   an original-wording excerpt when the complete translation cannot fit. Arabic is
   shown only in the in-app reader. Long Hadith text is cut only at a word boundary
   and marked `[Excerpt]`.
5. Use a `Chronometer` in the Next Prayer RemoteViews so the countdown advances in
   the launcher without per-second application work.
6. Use one unique WorkManager refresh job. A 30-minute periodic job repairs stale
   launcher state; app-widget lifecycle events, accepted prayer alarms, time/date
   changes, app updates, and successful prayer verification request immediate work.
7. Keep last valid daily content in widget-only preferences. This is a small display
   cache, not a second prayer/content database; it lets launchers keep rendering when
   Room or the network is temporarily unavailable.
8. Add pure JVM tests for daily selection, responsive classification, excerpt safety,
   and completion counting. No Room migration is required.

## Risk boundaries

- Widget code never mutates prayer records, verification, alarms, auth, or Room.
- Existing alarm receivers retain their validation and side-effect order; widget
  refresh is an independent, best-effort enqueue.
- Hadith remains empty with an honest preparation message until the existing library
  cache contains attributable text. No fabricated narration is displayed.
- Launcher refresh timing is ultimately constrained by Android/OEM scheduling. The
  live chronometer remains accurate between redraws, while prayer-name rollover is
  repaired by the existing prayer alarm and periodic work.

## Verification record

- `testDebugUnitTest assembleDebug`: passed (145 tests, 0 failures, 0 skipped).
- `lintDebug`: passed with 0 errors. The widget-only warnings are the expected
  API-31 availability notices for `previewLayout` and `targetCellWidth/Height`.
- Vivo I2012, Android 14 / API 34, 1080×2400 at 440 dpi, font scale 1.0:
  in-place installation retained user data and existing widget instances.
- Vivo's short wide allocation measured about 85 dp high. The measured-height
  breakpoint correctly selected the five-column Salah strip, with all five prayers
  visible and no clipped row.
- The installed Hadith widget displayed an explicitly marked excerpt and its tap
  target opened the exact `Sahih al-Bukhari 444` reader item.
- Ayah exact-reader routing is covered by the JVM route test. A physical Ayah and
  Next Prayer instance were not already present on the connected launcher, so their
  add/resize screenshots remain a manual-device QA item.
