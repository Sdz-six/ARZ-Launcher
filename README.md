<div align="center">

# ARZ Launcher

**A clean, fast, ad-free Frosted Glass launcher for Android TV, Google TV, and Set-Top Boxes (STB).**

<a href="https://github.com/Sdz-six/ARZ-Launcher/releases/latest"><img src="https://img.shields.io/github/v/release/Sdz-six/ARZ-Launcher?style=plastic&label=Latest%20Release&color=brightgreen&labelColor=555555" alt="Latest Release" width="190"/></a>
<a href="https://github.com/Sdz-six/ARZ-Launcher/releases"><img src="https://img.shields.io/github/downloads/Sdz-six/ARZ-Launcher/total?style=plastic&label=Total%20Downloads&color=brightgreen&labelColor=555555" alt="Total Downloads" width="174"/></a>
<a href="https://github.com/Sdz-six/ARZ-Launcher/stargazers"><img src="https://img.shields.io/github/stars/Sdz-six/ARZ-Launcher?style=plastic&label=GitHub%20Stars&color=brightgreen&labelColor=555555" alt="GitHub Stars" width="138"/></a>

If you enjoy **ARZ Launcher**, please consider giving this repository a **⭐ Star** to support future updates!

<br/>

<img src="screenshots/Screenshot_1797341073.png" alt="ARZ Launcher Home Screen" width="100%"/>

</div>

---

## <img src="https://img.icons8.com/dusk/64/camera.png" width="26" align="absmiddle" /> Screenshots

<table>
  <tr>
    <td align="center" width="50%">
      <img src="screenshots/Screenshot_1797341210.png" alt="Frosted Glass Control Panel"/><br/>
      <sub><b>Frosted Glass Control Panel</b></sub>
    </td>
    <td align="center" width="50%">
      <img src="screenshots/Screenshot_1797341197.png" alt="Customization & Language Settings"/><br/>
      <sub><b>Customization &amp; Language Settings</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="screenshots/Screenshot_1797341249.png" alt="Favorites & All Apps Drawer"/><br/>
      <sub><b>Favorites &amp; All Apps Drawer</b></sub>
    </td>
    <td align="center" width="50%">
      <img src="screenshots/Screenshot_1797341228.png" alt="Recent Apps & RAM Monitor"/><br/>
      <sub><b>Recent Apps &amp; RAM Monitor</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center" colspan="2">
      <img src="screenshots/Screenshot_1797340507.png" alt="Ambient Screensaver" width="70%"/><br/>
      <sub><b>Ambient Screensaver</b></sub>
    </td>
  </tr>
</table>

---

## <img src="https://img.icons8.com/dusk/64/star.png" width="26" align="absmiddle" /> Features

- **Frosted Glass & Dynamic Monet UI** — Clean, distraction-free home screen with adaptive colors extracted from your wallpaper or manual accent presets.
- **TV Remote & Touch Friendly** — Smooth D-Pad navigation, double-click OK/Enter on any app icon to open the App Action Menu (Pin, Rename, Hide, Lock with PIN, App Info, Uninstall), plus full touch/mouse support.
- **Home Button Guard (No Accessibility / No ADB Needed)** — Keeps the remote Home button returning to ARZ Launcher even on operator-locked STBs using standard *Notification Access* + *Display Over Other Apps* permissions.
- **Built-in TV / USB Wallpaper Picker** — Browse and apply custom wallpapers directly on your TV/STB from internal folders (`Download`, `Pictures`, `DCIM`) or connected **USB flash drives** with a D-Pad-friendly gallery, safe high-res image downsampling (prevents crashes on 1–2 GB RAM STBs), and optional external File Manager support.
- **Per-App PIN Lock** — Create a 4-digit PIN directly from the App Action Menu to lock and unlock specific apps.
- **Now Playing Music Widget** — Floating vinyl/disc widget on Home and Screensaver with playback controls.
- **Ambient Screensaver** — Customizable clock styles, positions, localized weather info, idle timeout, a dedicated **Screensaver Wallpaper** picker (separate preset or USB/STB image), and instant return to Home on any remote key press (keeping volume/media keys working).
- **Full Backup & Built-in Restore Browser** — **Save Local** exports a complete `.json` backup (including embedded Home & Screensaver wallpapers, app order, favorites, folders, profiles, and all settings) straight to `Downloads`. **Restore** opens a built-in TV/USB folder browser so no external File Manager is required.
- **QR Web Portal** — Scan the QR code from your phone to upload custom wallpapers, transfer/restore `.json` backups, or contact support without typing on TV.
- **In-App Auto-Updater** — Automatically checks GitHub Releases on startup (and manually via **Customize → System → Check for Updates**), displays an **Update Available** pill on Home, and downloads/installs updates inside the app.
- **Multi-Language (English & Indonesia)** — Switch languages anytime in **Customize → Appearance → Language / Bahasa** (defaults to English, including localized weather descriptions).
- **Zero Ads & Lightweight** — Built with Jetpack Compose, optimized for Android 5.0+ and low-RAM STBs/TVs.

---

## <img src="https://img.icons8.com/dusk/64/tv.png" width="26" align="absmiddle" /> Supported Devices

Works on **Android 5.0 (Lollipop), 6, 7, 8, 9, 10, 11, 12, 13, and 14+ (API 21–34)** — all hardware features such as touchscreen, GPS, Wi-Fi, and Bluetooth are optional:

- **Android TV / Google TV:** Sony, TCL, Xiaomi TV, Hisense, Polytron, Coocaa, Sharp, etc.
- **Android STBs & TV Boxes:** ZTE B866F, B860H, Fiberhome HG680P / HG680FJ, Xiaomi Mi Box / TV Stick, Chromecast with Google TV, Onn 4K, Mecool, Tanix, etc.

---

## <img src="https://img.icons8.com/dusk/64/download.png" width="26" align="absmiddle" /> Download & Install

1. Go to the [**Releases**](https://github.com/Sdz-six/ARZ-Launcher/releases/latest) page.
2. Download **`ARZ.Launcher.apk`**.
3. Install it on your Android TV / Google TV / STB (using a file manager, USB drive, or ADB: `adb install -r "ARZ.Launcher.apk"`).
4. Grant the 3 requested permissions (**Location Access**, **Notification Access**, and **Display Over Other Apps**).

---

## <img src="https://img.icons8.com/dusk/64/maintenance.png" width="26" align="absmiddle" /> Build from Source

```bash
git clone https://github.com/Sdz-six/ARZ-Launcher.git
cd ARZ-Launcher
./gradlew assembleRelease
```

The output APK will be generated at `app/build/outputs/apk/release/ARZ Launcher.apk`.

---

## <img src="https://img.icons8.com/dusk/64/like.png" width="26" align="absmiddle" /> Support & Contact

- **Support Development:** [SociaBuzz Tribe](https://sociabuzz.com/sidzsz/tribe)
- **Contact / Bug Report:** [sidzzzjago@gmail.com](https://mail.google.com/mail/?view=cm&to=sidzzzjago@gmail.com)
