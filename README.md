# 🎬 XtreamGO — Modern Cinematic Streaming & Live TV

<div align="center">

[![Android Build & Publish APK](https://github.com/actions/workflows/Build-apk.yml/badge.svg)](../../actions/workflows/Build-apk.yml)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Android%20TV-3DDC84?style=flat&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0+-7F52FF?style=flat&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2F%20Material%203-4285F4?style=flat&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Firebase](https://img.shields.io/badge/Backend-Firebase%20Auth%20%26%20Firestore-FFCA28?style=flat&logo=firebase&logoColor=black)](https://firebase.google.com)
[![Monetization](https://img.shields.io/badge/Model-100%25%20Free%20%E2%80%A2%20No%20Ads-00E676?style=flat)](#monetization-model)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

<br/>

**XtreamGO** is a premium, cinematic streaming application engineered for high-performance viewing of Movies, Web Series, Anime, and Free Live TV on Android devices. Built with **100% Kotlin**, **Jetpack Compose (Material 3)**, and **ExoPlayer / Media3**.

</div>

---

## 🌟 Key Features

### 🎬 1. Discovery & Cinematic Carousels
- **Curated Home Hub**: Features trending hero banners, recently added movies, critically acclaimed web series, and anime.
- **Dark Mode First**: Rich obsidian backgrounds (`#0B0B0E`), frosted glassmorphic containers, and glowing amber/gold accents (`#FFB800`).
- **Smart Global Search**: Instant real-time search with tags, content ratings, and genre filters.

### 📡 2. Free Live TV (Indian & Nepali Broadcasts)
- **Live Broadcasting**: Direct HLS/M3U8 stream integration with live IPTV channels parsed from verified feeds.
- **Category Filters**:
  - 🎭 **Entertainment**
  - 🍿 **Movies**
  - 🧸 **Kids**
  - 🎨 **Animation**
  - 🕉️ **Devotional**
  - 🌦️ **Weather**
  - 📚 **Education**
  - 📰 **News**
  - ⚽ **Sports**
- **Live Search & Status**: Real-time channel search bar with channel logo thumbnails, genre tags, and live stream indicators.

### 📺 3. Immersive Landscape Video Player
- **Forced Landscape Mode**: Automatically locks video playback to landscape orientation for optimal cinema viewing.
- **Streaming Engine**: Powered by ExoPlayer/Media3 for seamless HLS playback with dynamic buffer management.
- **Player Controls**:
  - Stream quality selector (Auto, 1080p, 720p, 480p).
  - Quick audio track & subtitle toggling.
  - Forward/rewind double-tap gesture controls.
  - Aspect ratio switcher (Fit, Fill, 16:9, Zoom).

### 🔒 4. Strict & Secure Authentication
- **Firebase Authentication**:
  - Robust validation detecting wrong passwords, non-existent accounts, and malformed emails with explicit feedback.
  - Brute-force throttling and rate-limit error detection.
- **Google Sign-In**: Integrated via Jetpack `CredentialManager` — triggered strictly on user intent without automatic popups.
- **Admin Control Panel**:
  - Gated exclusively via master credentials (`admin.xtreamgo@secure.com`).
  - Zero visible shortcut buttons on the UI for complete discretion.
  - Real-time system metrics, stream health monitoring, and broadcast announcements.

### 👤 5. Profile & Cloud Watchlists
- **XtreamGO Elite Hub**: Frosted glass user profile card with watch history and resume playback timestamps.
- **Cloud Favorites**: Syncs bookmarked movies and channels across devices via Firebase Firestore.
- **Parental Controls**: Secure PIN-gated restrictions for age-sensitive content.

---

## 🛠️ Technology Stack

| Layer | Technologies |
|---|---|
| **Language** | Kotlin 2.0+ (100%) |
| **UI Framework** | Jetpack Compose + Material Design 3 (M3) |
| **Media Player** | AndroidX Media3 / ExoPlayer (HLS & M3U8 streaming) |
| **Cloud Backend** | Firebase Firestore (Real-time DB) & Firebase Authentication |
| **Identity** | Jetpack Credential Manager + Google Identity Services |
| **Networking & Images** | Retrofit 2, OkHttp 3, Coil (Async image loading) |
| **Async & Concurrency** | Kotlin Coroutines, StateFlow, Flow |
| **Build & CI/CD** | Gradle 9.3.1, Java 21, GitHub Actions Workflow |

---

## 📱 Application Architecture

```
app/src/main/java/com/example/
├── MainActivity.kt                # Root activity and edge-to-edge container
├── data/
│   ├── model/
│   │   └── MediaModels.kt         # Data models for Channels, Movies, User Profiles
│   └── repository/
│       ├── AuthRepository.kt      # Firebase Auth & Credential Manager integration
│       ├── FirestoreRepository.kt # Cloud persistence for Favorites, History, Metrics
│       └── MediaRepository.kt     # IPTV stream feeds, movies & anime catalogs
└── ui/
    ├── MainViewModel.kt           # Central state management (MVVM)
    ├── admin/
    │   └── AdminComponents.kt     # System diagnostics & admin control panel
    ├── auth/
    │   └── AuthScreen.kt          # Cinematic login, signup & Google authentication
    ├── components/
    │   └── XtreamComponents.kt    # Reusable glassmorphic cards, badges, and carousels
    ├── detail/
    │   └── ContentDetailScreen.kt # Movie/Show detail view with synopsis & cast
    ├── favorites/
    │   └── FavoritesScreen.kt     # Bookmarked titles & watchlists
    ├── home/
    │   └── HomeScreen.kt          # Discovery feed with hero spotlights
    ├── livetv/
    │   └── LiveTvScreen.kt        # Indian/Nepali live TV directory & category filter
    ├── player/
    │   └── VideoPlayerScreen.kt   # Forced landscape streaming video player
    ├── profile/
    │   └── ProfileScreen.kt       # Profile management, stream settings & parental controls
    ├── search/
    │   └── SearchScreen.kt        # Instant multi-criteria search
    └── theme/
        ├── Color.kt               # Charcoal (#0B0B0E) & Amber Gold (#FFB800) palette
        ├── Theme.kt               # Material 3 dark color scheme
        └── Type.kt                # Typography definitions
```

---

## 🚀 Building from Source

### Prerequisites
1. **Java Development Kit (JDK)**: Java 21 or newer
2. **Android SDK**: API Level 35 (compileSdk), minSdk 24 (Android 7.0+)
3. **Gradle**: Version 9.3.1 (or use the installed CLI)

### Build Commands

```bash
# Clone the repository
git clone https://github.com/your-username/xtreamgo.git
cd xtreamgo

# Copy configuration template
cp .env.example .env

# Compile and run unit tests
gradle :app:testDebugUnitTest

# Assemble the Debug APK
gradle :app:assembleDebug --stacktrace --no-daemon
```

The compiled APK will be generated at:
```
app/build/outputs/apk/debug/app-debug.apk
```

---

## 🔄 Automated CI/CD (GitHub Actions)

This repository includes a production-grade GitHub Actions workflow in `.github/workflows/Build-apk.yml`:

- **Triggers**: Automatic on pushes to `main` / `master` or manually via `workflow_dispatch`.
- **Environment**: JDK 21 (Temurin), Gradle 9.3.1, dynamic debug keystore provisioning.
- **Artifacts**: Automatically uploads `XtreamGO-APK` (`XtreamGO-v1.0-build-<run_number>.apk`).
- **Release Deployment**: Auto-publishes GitHub Releases with release notes and downloadable assets.

### 📥 Downloading Pre-built Releases
1. Navigate to the **Releases** section on this GitHub repository.
2. Download the latest `XtreamGO-v1.0-build-*.apk`.
3. Enable *"Install from unknown sources"* in your Android security settings.
4. Open the APK file to install and start streaming immediately!

---

## 🛡️ Security & Privacy

- **No Third-Party Trackers**: 100% clean application with zero background ad SDKs.
- **Strict Role-Based Admin Panel**: Protected by hardened credential verification.
- **Parental Controls**: Built-in 4-digit PIN protection for family-friendly environments.

---

## 📄 License

Distributed under the **MIT License**. See `LICENSE` for more information.

> **Disclaimer**: *XtreamGO indexes publicly available M3U/HLS live feeds provided by [IPTV-org](https://github.com/iptv-org/iptv) and public catalog metadata. XtreamGO does not host, broadcast, or store copyrighted media on its own servers.*
