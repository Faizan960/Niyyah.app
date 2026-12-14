# Immersive onboarding V1 — test candidate

Base: remote main. Do not merge until reviewed against the local Phase 12.5 checkpoint. BM-030 remains open; public release NO-GO.

## Windows build

```powershell
 git fetch origin
 git switch feature/immersive-onboarding-v1
 .\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

Use a disposable emulator or test device. Do not clear production prayer data.

## Acceptance checklist (not yet executed)

- [ ] Fresh install displays all six chapters in order.
- [ ] Swipe up/down and Continue/Back work; rapid taps do not exit early.
- [ ] Skip and final CTA enter existing setup; notification denial still advances.
- [ ] Rotation and activity recreation preserve chapter; returning users bypass onboarding.
- [ ] Test compact portrait, landscape, large font, TalkBack and disabled animator scale.
- [ ] Verify offline operation and no clipped text or inaccessible buttons.
- [ ] Existing location, permissions, app selection, schedule and verification setup still work.
- [ ] Verify no prayer engine, lock logic, database or release checkpoint changes.

## Known limitations

Canvas illustrations are procedural 2.5D placeholders, not authored 3D models. Page motion is pager-driven parallax, not a continuous rendered 3D scene. System animation scale disables extra parallax and button-driven animated paging, not direct finger scrolling. Existing mandatory usage/overlay permission policy is preserved. No build, instrumentation, physical performance or visual acceptance evidence yet.
