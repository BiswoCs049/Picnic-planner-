# Picnic Planner

Android app for managing picnic plans, participants, payments, expenses, receipts, and reports.

## Direct APK Download

- **Committed APK (instant access in this repo):** [Download PicnicPlanner.apk](./PicnicPlanner.apk) *(30.4 MB • Updated Dec 25, 2026 — tap **Download raw file** on GitHub)*
- **Latest GitHub Release (direct Android download):** Once you push to `main` or `master`, open **Releases → Latest → `PicnicPlanner.apk`** (the workflow publishes `https://github.com/<owner>/<repo>/releases/latest/download/PicnicPlanner.apk` automatically).
- **Web Download Portal:** Open `./download.html` after enabling **Settings → Pages → Source: GitHub Actions**.

## Latest Updates

- **Odisha-Only Smart Map & Low-Toll Route:** Scoped search, routing, map clamping, and quick destination chips exclusively to Odisha (Puri, Konark, Chilika, Bhubaneswar, Cuttack, Daringbadi, Similipal, Gopalpur, Hirakud, and more) with ghost-typing autocomplete, 300 ms debounced suggestions, typo tolerance, pre-typing predictions, natural language parsing, search along route, automatic rerouting, marker clustering, and bounded offline caching.
- **Themes & Hardware Trusted Device Lock:** Choose from Forest, Rose, Lavender, and Tulip themes (with optional subtle petal rain) and enroll a hardware-backed trusted device so your device opens without password re-entry while unknown devices require Admin ID + password.
- **Admin Governance & White-Box Test Suite:** Full 105-test unit/Robolectric/white-box and 13-test Firestore security rules coverage across security hashing, RBAC, legacy admin recovery, financial invariants, QR/export generation, and Odisha map boundaries.

## Payment Rules

- **Default amount:** `500`
- **Minimum payment:** `300` *(payments below 300 are blocked in the app UI, domain math, and Firestore security rules)*
- **Flexible payments:** Anyone can pay **any amount ≥ 300** (amounts above the remaining balance are accepted automatically and tagged as an extra contribution on receipts and payment records).

## Building Locally

```bash
./gradlew :app:testDebugUnitTest assembleDebug
```
