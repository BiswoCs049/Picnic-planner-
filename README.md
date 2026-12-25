# Picnic Planner

Android app for managing picnic plans, participants, payments, expenses, receipts, and reports.

## Direct APK Download

- **Committed APK (instant access in this repo):** [Download PicnicPlanner.apk](./PicnicPlanner.apk) *(30.3 MB • Updated Dec 25, 2026 — tap **Download raw file** on GitHub)*
- **Latest GitHub Release (direct Android download):** Once you push to `main` or `master`, open **Releases → Latest → `PicnicPlanner.apk`** (the workflow publishes `https://github.com/<owner>/<repo>/releases/latest/download/PicnicPlanner.apk` automatically).
- **Web Download Portal:** Open `./download.html` after enabling **Settings → Pages → Source: GitHub Actions**.

## Latest Updates

- **Smart Map & Low-Toll Route:** Inline ghost-typing autocomplete (Tab / Right Arrow / tap), 300 ms debounced suggestions with cancellation, typo tolerance, pre-typing place predictions, natural language parsing, search along route, automatic off-route rerouting, marker clustering, 3 map layers with bounded offline tile caching, and saved places.
- **Admin Site & CRUD Verification:** Fixed non-super admin visibility and verified admin CRUD operations with unit tests.

## Payment Rules

- **Default amount:** `500`
- **Minimum payment:** `300` *(payments below 300 are blocked in the app UI, domain math, and Firestore security rules)*
- **Flexible payments:** Anyone can pay **any amount ≥ 300** (amounts above the remaining balance are accepted automatically and tagged as an extra contribution on receipts and payment records).

## Building Locally

```bash
./gradlew :app:testDebugUnitTest assembleDebug
```
