<p align="center">
  <img src="assets/banner.svg" alt="DropRoom — Instant Offline Event Photo Wall" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/shasantx/DropRoom/releases/latest">
    <img src="https://img.shields.io/github/v/release/shasantx/DropRoom?style=for-the-badge&color=FFB800&labelColor=0B0C10" alt="Latest Release" />
  </a>
  <a href="https://github.com/shasantx/DropRoom/actions">
    <img src="https://img.shields.io/github/actions/workflow/status/shasantx/DropRoom/release.yml?style=for-the-badge&label=Build&color=30D158&labelColor=0B0C10" alt="Build Status" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-FFB800?style=for-the-badge&labelColor=0B0C10" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Guests-Zero%20App%20Needed-2E2200?style=for-the-badge&labelColor=0B0C10" alt="Zero App Needed" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-2C2C2E?style=for-the-badge&labelColor=0B0C10" alt="MIT License" />
  </a>
</p>

<p align="center">
  <strong>One QR. Everyone's photos. Full quality.</strong><br/>
  Host an instant offline shared photo &amp; video wall on your Android phone for trips, hangouts, parties, and events — guests on iPhone or Android just scan the QR code in their browser.
</p>

---

## Why DropRoom?

After every trip or hangout, everyone took photos on different iPhones and Androids. WhatsApp crushes quality, AirDrop doesn't work with Android, and nobody wants to upload gigabytes to Google Drive.

- **Pure Obsidian + Shutter Amber UI** — Leica / Apple Camera darkroom aesthetic with crisp `1px` hairlines, viewfinder framing, and live photo/people counters.
- **Zero App for Guests** — iPhone, Android, iPad, and laptop guests simply scan your QR code with their stock Camera → Safari/Chrome opens the live photo wall.
- **Live Multi-Person Photo Wall** — Everyone drops original-quality HEIC/JPEG photos and 4K videos simultaneously (3x parallel upload pipeline) and watches the gallery update live.
- **Filter by Person & Star Favorites** — Tap any friend's name chip to view just their shots, or tap **★ Star** in the full-screen lightbox to highlight the best photos.
- **One-Tap Download All (`.zip`)** — Guests download the entire album (or one person's photos) as a zero-recompression `.zip` streamed at full local Wi-Fi speed. The Android host taps **Save All** to export straight to `Pictures/DropRoom/<RoomName>`.
- **100% Offline & Private** — Runs right on your Android phone over shared Wi-Fi or Mobile Hotspot (with mobile data OFF). Close the room and nothing ever touched the cloud.

---

## Quick Start Tutorial

### 1. Install DropRoom on Android (Host)
1. Download **`DropRoom-v1.0.0.apk`** from [**Releases**](https://github.com/shasantx/DropRoom/releases/latest).
2. Tap to install on your Android phone (Android 8.0+).
3. Open **DropRoom** and tap the title at the top to name your room (e.g., *Pokhara Trip* or *Birthday Night*).

### 2. Connect Everyone (Wi-Fi or Hotspot)
- **Indoors:** Connect your phone and friends' phones to the **same Wi-Fi** (prefer **5 GHz**).
- **Outdoors / road trip:** Turn on your Android's **Mobile Hotspot** (5 GHz if available) and let friends join. *Mobile data can stay OFF — zero data is used.*

### 3. Scan & Drop Together
1. Friends point their normal **iPhone / Android Camera** at the QR code on your screen and tap the browser link.
2. They type their name once (e.g., *Maya*), tap **+ Drop Photos**, and select as many photos & 4K videos as they want.
3. Everyone sees the live 3-column photo wall update in real time — tap any photo to preview full-screen, **★ Star**, or **Save Original**.
4. Tap **Download All** on any phone to grab the entire album in one tap!

---

## How It Works Under the Hood

```mermaid
flowchart LR
    G1["Friend 1 (iPhone Safari)"] -- "3x Parallel Uploads<br/>POST /api/upload" --> Host["Android Host<br/>DropRoomServer (Ktor CIO :8780)"]
    G2["Friend 2 (Android Chrome)"] -- "3x Parallel Uploads<br/>POST /api/upload" --> Host
    Host -- "Live Grid + Fast Thumbs<br/>GET /api/room & /thumb" --> G1
    Host -- "Zero-Recompression ZIP<br/>GET /api/album.zip" --> G2
    Host -- "One-Tap Save All<br/>MediaStore" --> Gallery["Android Gallery<br/>Pictures/DropRoom"]
```

---

## Build from Source

```bash
# Run unit & end-to-end HTTP integration tests (multi-guest parallel uploads + ZIP verification)
./gradlew testDebugUnitTest

# Build signed release APK
./gradlew assembleRelease
```

The signed release APK is output to:
```text
app/build/outputs/apk/release/app-release.apk
```

---

## License

Released under the [MIT License](LICENSE). Built by [@shasantx](https://github.com/shasantx) — companion project to [Androp](https://github.com/shasantx/Androp).
