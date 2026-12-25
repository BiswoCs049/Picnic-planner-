# Picnic Planner

Android app for managing picnic plans, participants, payments, expenses, receipts, and reports.

## Direct APK Download

- **Committed APK (instant access in this repo):** [Download PicnicPlanner.apk](./PicnicPlanner.apk) *(tap **Download raw file** on GitHub)*
- **Latest GitHub Release (direct Android download):** Once you push to `main` or `master`, open **Releases → Latest → `PicnicPlanner.apk`** (the workflow publishes `https://github.com/<owner>/<repo>/releases/latest/download/PicnicPlanner.apk` automatically).
- **Web Download Portal:** Open `./download.html` after enabling **Settings → Pages → Source: GitHub Actions**.

## Payment Rules

- **Default amount:** `500`
- **Minimum payment:** `300` *(payments below 300 are blocked in the app UI, domain math, and Firestore security rules)*
- **Flexible payments:** Anyone can pay **any amount ≥ 300** (amounts above the remaining balance are accepted automatically and tagged as an extra contribution on receipts and payment records).

## Building Locally

```bash
./gradlew :app:testDebugUnitTest assembleDebug
```
