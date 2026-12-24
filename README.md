<p align="center">
  <img src="assets/navifonium-icon-squircle.png" alt="Navifonium App Icon" width="128" height="128" />
</p>

# Navifonium — Multiplatform Navidrome & OpenSubsonic Client

Multiplatformní (**Android + Desktop macOS/Windows/Linux + iOS**) audiofilní hudební klient pro **Navidrome** a **OpenSubsonic** s cílem plné funkční parity s placeným **Symfonium**, postavený na **Kotlin Multiplatform + Compose Multiplatform**.

## Stažení (Android APK & macOS DMG)

Hotové instalátory najdeš v sekci [**GitHub Releases**](https://github.com/pepaskopec-blip/Navifonium/releases/latest):
- **Android**: `Navifonium-1.0.2-android.apk`
- **macOS (Apple Silicon)**: `Navifonium-1.0.2-macos-arm64.dmg`

*(Při prvním spuštění nepodepsané macOS aplikace klikni pravým tlačítkem → Otevřít, případně `xattr -cr /Applications/Navifonium.app`.)*

## Moduly projektu

- **`:shared`** — 100 % sdílená logika a Material 3 UI (`commonMain`):
  - **OpenSubsonic v1.16.1+ & Navidrome API** (Ktor Client, multi-server, MD5+salt & API key auth, `getAlbumList2`, `getArtists`, `getPlaylists`, `getInternetRadioStations`, `getLyricsBySongId`, `star`, `setRating`, `scrobble`, `savePlayQueue`, transkódovací profily).
  - **64-bit Float DSP Engine** (`DspPipeline64`, `BiquadFilter64`): 5 / 10 / 15 / 31 pásem + parametrický EQ (Peak, Low/High Shelf, Low/High Pass), živý graf frekvenční charakteristiky, **AutoEQ profily** + import `ParametricEQ.txt` + auto-přepínání dle připojeného výstupu, **ReplayGain**, **Crossfade**, **Crossfeed**, **Skip Silence**, **Mono**, **L/P balance**, **Speed/Pitch**, **Soft Peak Limiter**.
  - **Smart Playlists & Personal Mixes**: vizuální editor pravidel (AND/OR, 17 polí včetně žánru, nálady, BPM, formátu, hodnocení, offline stavu), Instant Mix, Forgotten Gems, Time Capsule, Most Loved, High Energy, Chill Mood.
  - **Synchronizované texty (LRC)** s karaoke zvýrazněním a klepnutím pro přeskok.
  - **Fronta & Záložky**: přerovnávání, Queue Snapshots (uložení/obnovení front), Bookmarks, Sleep Timer s postupným ztišením.
  - **Offline Cache & Auto-pravidla**: stahování s transkódováním, limit cache, Auto-cache pravidla, Force Offline & Auto-offline mimo domácí Wi-Fi.
  - **UPnP / DLNA** protokol (SSDP discovery + AVTransport SOAP).
  - **Vestavěný Demo režim** s polyfonním WAV syntezátorem pro okamžité vyzkoušení bez serveru.
  - **Přizpůsobení UI**: upravitelná domovská obrazovka, motivy (Light / Dark / AMOLED / Material You / barvy z obalů alb), přepínání **CZ / EN**, kompletní **JSON záloha/obnova**.
- **`:androidApp`** — Nativní Android klient:
  - **Media3 ExoPlayer** s vlastním 64-bit `NavifoniumDspAudioProcessor`.
  - **`MediaLibraryService`** pro notifikace, Bluetooth AVRCP a **Android Auto**.
  - **Android 14+ Bit-Perfect USB DAC** detekce & sledování audio výstupů (`AudioDeviceCallback`).
  - **Chromecast** (MediaRouter + Cast Framework) i **UPnP / DLNA**.
  - **WorkManager** pro stahování na pozadí, **MediaStore** lokální skener a **Jetpack Glance** widgety na plochu (kompaktní i velký).
- **`:desktopApp`** — Nativní Desktop klient (**macOS / Windows / Linux**):
  - **Java Sound API** audio engine připojený přímo přes sdílený **64-bit `DspPipeline64`** (+ `ffmpeg` dekódování pro FLAC/MP3/OPUS/HTTP streamy).
  - Lokální skener složky `~/Music`, **UPnP / DLNA** casting, klávesové zkratky (`Space`, `Cmd/Ctrl + ←/→`) a balíčky `.dmg` / `.msi` / `.deb`.
- **`iosApp/` + `shared/src/iosMain/`** — iOS cíl (`AVFoundation` + Ktor Darwin + SwiftUI `NavifoniumApp.swift`, automaticky aktivní na Macu s Xcode nebo přes `-PenableIos=true`).

## Sestavení a spuštění

```bash
# 1. Spustit všechny sdílené KMP unit testy (DSP, MD5, AutoEQ, Lyrics, Smart Playlists, UPnP, WAV)
./gradlew :shared:desktopTest

# 2. Spustit Desktop aplikaci (macOS / Windows / Linux)
./gradlew :desktopApp:run

# 3. Sestavit Android Debug APK
./gradlew :androidApp:assembleDebug
# Výstup: androidApp/build/outputs/apk/debug/androidApp-debug.apk

# 4. Sestavit nativní instalátor pro Desktop (macOS .dmg / Windows .msi / Linux .deb)
./gradlew :desktopApp:packageDistributionForCurrentOS

# 5. Sestavit iOS framework (vyžaduje nainstalovaný Xcode)
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64 -PenableIos=true
```

## Licence

Tento projekt je licencován pod [MIT licencí](LICENSE).
