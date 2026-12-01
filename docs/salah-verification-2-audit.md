# Salah Verification System 2.0 — Repository audit

## Existing verification architecture

- `PrayerVerificationActivity` launches voluntary verification from Home and
  `LockOverlayActivity` hosts the same `VerificationFlowScreen` while protection is active.
- `LockViewModel` owns the selected prayer and reads verification preferences from
  `UserPreferences`. Before this change, the Compose flow displayed success first and the
  activity wrote completion afterward.
- Text verification uses `VerificationPhraseProvider.matchesTyped`; its prayer-specific
  phrase matching and typo safeguards are retained.

## Database and completion path

- Room `AppDatabase` version 13 is the local source of truth.
- `prayer_records` has an owner/date/prayer unique index. Prayer data is deliberately scoped
  to `OwnerIds.LOCAL`, independent of Clerk authentication, so logout does not remove or hide it.
- `StreakRepository.recordVerification` is the canonical completion path used by both Home
  and the lock overlay. Daily progress observes the same Room table.
- Emergency overrides use their own append-only `emergency_override_events` table and never
  create prayer completion rows.
- No schema migration is required: the existing `verificationType` records accountability
  provenance, while the UI interaction method does not change the meaning of a completion.

## Settings architecture

- Device-local preferences use AndroidX DataStore through `UserPreferences`.
- Verification method, confirmation count, and reminder options already persist locally and
  are not cleared by authentication changes.
- `onboarding_done` can distinguish a fresh install from an upgraded installation when the
  verification-method key is absent.

## Files requiring change

- Verification models and reducer: `verification/VerificationMethod.kt`,
  `verification/SwipeVerificationState.kt`.
- Gesture UI and flow: `ui/verification/SwipeVerificationScreen.kt`,
  `VerificationFlowScreen.kt`, `TextVerificationScreen.kt`.
- State and persistence coordination: `ui/lock/LockViewModel.kt`, both verification-host
  activities, `StreakRepository`, and `PrayerRecordDao`.
- Preferences and selection UI: `UserPreferences`, `ProfileScreen`, `ProfileViewModel`, and
  onboarding.
- Unit, Compose UI, and Room integration tests.

## Regression risks and controls

- Duplicate third-swipe events: guarded in ViewModel and by Room's unique natural key with
  conflict-safe insertion.
- False success on database failure: success is rendered only from committed ViewModel state.
- Prayer identity drift: the activity-provided prayer remains fixed for the session.
- Configuration/process interruption: incomplete swipes are ViewModel state only and never
  write Room; process death therefore cannot create a completion.
- Existing preference upgrades: explicit text values remain text; legacy voice/ask values
  safely resolve to text; missing upgraded values resolve to text while fresh onboarding
  defaults to swipe.
- Prayer timing, notifications, phone-lock timing, authentication, and emergency override
  logic are outside the implementation surface.
