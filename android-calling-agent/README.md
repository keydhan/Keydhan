# KeyDhan Calling Agent (Android)

A native Android application for customer relationship management and assisted outbound sales calling.

## Project requirements
- Excel CRM import/export
- Customer master and call history
- Manual SIM 1 / SIM 2 calling through Android's dialer
- Hindi/Hinglish sales assistant
- Offline local assistant and local knowledge base
- Optional OpenAI access through a secure backend (no API keys in the APK)
- Navy + Gold interface
- Optimized for Android 16 devices with 6 GB RAM

## Safety and privacy
- Calls are user-initiated; the app does not silently place calls.
- SIM selection and call permissions are handled through Android-supported APIs and system UI.
- Customer data is stored locally by default.
- Optional cloud features require explicit configuration and consent.

## Build
Open this directory in Android Studio and build the `app` module.
GitHub Actions will be added after the initial Gradle project is in place.

## Status
Project scaffold in progress. No APK is considered releasable until CI build succeeds and device testing is completed.
