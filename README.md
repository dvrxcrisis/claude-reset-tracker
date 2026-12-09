# Claude Reset Tracker

A lightweight, native Android app built with **Kotlin** and **Jetpack Compose** to track Anthropic Claude's 5-hour rolling session limits and weekly usage caps, alerting you the exact moment your quota resets.

---

## Features

- **1-Tap 5-Hour Session Timer:** Start a 5-hour countdown immediately with a clear local reset timestamp (e.g., *Resets at 9:30 PM*).
- **Custom Reset Time Input:** Set a countdown by remaining duration (e.g., *2h 15m*) or exact local clock time if you forgot to start the timer on your first message.
- **Weekly Limit Tracker:** Dedicated secondary card to track your weekly usage reset date and time independently.
- **Exact Alarms & Continuous Alarm Mode:** Uses Android's `AlarmManager` (`setExactAndAllowWhileIdle`) and `BootReceiver` to survive app closure, Doze mode, and device reboots. Toggle between a standard notification chime or continuous **Alarm Mode** until dismissed.
- **Persistent State:** Stores active countdown timestamps in Jetpack DataStore so closing and reopening the app keeps the timer accurate.
- **Claude-Inspired Material 3 UI:** Warm parchment/terracotta accents in light mode and deep charcoal/amber in dark mode, paired with a circular `HH:MM:SS` progress ring and `+5 Mins` / `Reset` controls.

---

## Installation

1. Go to the [**Releases**](../../releases/latest) page and download the latest `app-release.apk` (or `ClaudeResetTracker-v1.0.0.apk`) under **Assets**.
2. Open the downloaded `.apk` file on your Android device (**Android 8.0 / API 26+**) and allow **"Install unknown apps"** if prompted.
3. Grant **Notifications** and **Alarms & reminders** permissions on first launch so alerts fire reliably on time.

---

## Tech Stack

- **Language:** Kotlin 2.1
- **UI:** Jetpack Compose (Material 3)
- **Persistence:** Jetpack DataStore Preferences
- **Background Scheduling:** `AlarmManager`, `BroadcastReceiver`, Foreground `Service` (`USAGE_ALARM`), and `BOOT_COMPLETED` recovery
- **CI/CD:** GitHub Actions automated Gradle APK builds
