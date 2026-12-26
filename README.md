# Picnic Planner

Android app for managing picnic plans, participants, payments, expenses, receipts, and reports.

## Direct APK Download

- **Committed APK (instant access in this repo):** [Download PicnicPlanner.apk](./PicnicPlanner.apk) *(30.9 MB • Updated Dec 26, 2026 — tap **Download raw file** on GitHub)*
- **Latest GitHub Release (direct Android download):** Once you push to `main` or `master`, open **Releases → Latest → `PicnicPlanner.apk`** (the workflow publishes `https://github.com/<owner>/<repo>/releases/latest/download/PicnicPlanner.apk` automatically).
- **Web Download Portal:** Open `./download.html` after enabling **Settings → Pages → Source: GitHub Actions**.

## Latest Updates

- **16 Distinct Themes & Bundled Google Fonts:** All 16 themes now apply unique color palettes, local font pairings, shapes, and theme-aware reduced-motion ambient effects with live preview, apply/cancel, and reset support.
- **Admin Site Hardening & Test Verification:** Aligned case-insensitive email checks across `firestore.rules` and auth session handling, balanced dashboard status counters, fixed legacy `active` defaults, and verified 97/97 passing unit, white-box, black-box, regression, beta acceptance, and SDK 34 UI tests.
- **Odisha-Only Smart Map & Low-Toll Route:** Scoped search, routing, map clamping, and quick destination chips exclusively to Odisha (Puri, Konark, Chilika, Bhubaneswar, Cuttack, Daringbadi, Similipal, Gopalpur, Hirakud, and more) with ghost-typing autocomplete, 300 ms debounced suggestions, typo tolerance, pre-typing predictions, natural language parsing, search along route, automatic rerouting, marker clustering, and bounded offline caching.
- **Hardware Trusted Device Lock:** Enroll a hardware-backed trusted device so your device opens without password re-entry while unknown devices require Admin ID + password.

## Payment Rules

- **Default amount:** `500`
- **Minimum payment:** `300` *(payments below 300 are blocked in the app UI, domain math, and Firestore security rules)*
- **Flexible payments:** Anyone can pay **any amount ≥ 300** (amounts above the remaining balance are accepted automatically and tagged as an extra contribution on receipts and payment records).

## Building Locally

```bash
./gradlew :app:testDebugUnitTest assembleDebug
```
