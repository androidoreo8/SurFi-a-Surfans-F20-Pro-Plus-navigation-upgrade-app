# Surfans F20 Pro+ iPod Wheel Remapper

![AI-Generated](https://img.shields.io/badge/Code-100%25%20AI--Generated-6366F1?style=flat-square)

> **AI Disclosure:** This project's code and documentation were generated entirely by AI.

A lightweight, persistent Android 12 Accessibility Service designed specifically for the **Surfans F20 Pro+** DAP. It remaps the physical ALPS volume wheel and media buttons into an iPod-style navigation control scheme—with zero root required.

## Control Scheme

### 1. Navigation Mode (Default when screen turns on)
* **Wheel Scroll Up / Down:** Moves focus highlight Up / Down across UI items (1 physical detent = 1 step with 45ms anti-bounce filter). Falls back to smooth screen scrolling in apps that do not expose focusable lists (e.g., Spotify).
* **Center Button (Short Press):** Clicks / Selects the highlighted item (`OK`).
* **Reverse Button:** Acts as Android **Back / Menu**.
* **Forward Button:** Acts as Android **Home** (or switches focus).
* **Play / Pause Button:** Still toggles **Play / Pause** even in Navigation Mode so you can pause tracks without switching modes.

### 2. Volume & Media Mode
* **Center Button (Long Press ~500ms):** Vibrates briefly and toggles between **Navigation Mode** and **Volume/Media Mode**.
* When in **Volume/Media Mode**, the wheel controls hardware volume and **Reverse / Play-Pause / Forward** act as standard media track controls.
* When the screen is turned **off**, Android automatically routes the wheel to volume control.

## How to Build the APK (No Android Studio Needed)
1. Create a new repository on GitHub and upload all files from this folder.
2. Go to the **Actions** tab in your GitHub repository.
3. Click **Build Android APK** -> **Run workflow** (it also runs automatically on every push).
4. Once finished (~2 minutes), download **`F20-iPod-Wheel-Debug-APK`** from the Artifacts section at the bottom of the workflow run.

## Installation & Making It "Never Killed" on F20 Pro+
1. Install `app-debug.apk` onto your Surfans F20 Pro+.
2. Open the **F20 iPod Wheel** app to verify hardware keycodes using the built-in **Live Keycode Logger** and tap **Open Accessibility Settings**.
3. Enable **F20 iPod Wheel** under Accessibility services.
4. *(Recommended)* Connect your F20 Pro+ via USB with ADB enabled and run:
   ```bash
   adb shell dumpsys deviceidle whitelist +com.surfans.ipodwheel
   ```
   This prevents Android 12's battery saver from ever freezing the service in the background.
   
