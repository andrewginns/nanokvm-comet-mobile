# NanoKVM Mobile and Comet Mobile

Control a computer from your Android phone or tablet. Install **NanoKVM Mobile** for a Sipeed NanoKVM, or **Comet Mobile** for the original GL.iNet Comet. Both apps connect directly to your appliance over your local network or an existing VPN. They are open source and developed independently of Sipeed and GL.iNet.

| Your appliance | Signed Android APK and checksum |
| --- | --- |
| **Sipeed NanoKVM** Cube or PCIe, appliance application 2.3.2 or later | **[Download NanoKVM Mobile 0.3.35](https://github.com/andrewginns/nanokvm-comet-mobile/releases/download/v0.3.35/NanoKVM-Mobile-0.3.35-v45.apk)** · [SHA-256](https://github.com/andrewginns/nanokvm-comet-mobile/releases/download/v0.3.35/NanoKVM-Mobile-0.3.35-v45-SHA256SUMS.txt) · [Release notes](https://github.com/andrewginns/nanokvm-comet-mobile/releases/tag/v0.3.35) |
| **GL.iNet Comet** (GL-RM1), initial stock firmware target 1.10.3 release1 | **[Download Comet Mobile 0.1.21](https://github.com/andrewginns/nanokvm-comet-mobile/releases/download/comet-v0.1.21/Comet-Mobile-0.1.21-v24.apk)** · [SHA-256](https://github.com/andrewginns/nanokvm-comet-mobile/releases/download/comet-v0.1.21/Comet-Mobile-0.1.21-v24-SHA256SUMS.txt) · [Release notes](https://github.com/andrewginns/nanokvm-comet-mobile/releases/tag/comet-v0.1.21) |

![NanoKVM Full beside the NanoKVM Mobile console, and GL.iNet Comet GL-RM1 beside the Comet Mobile console.](docs/images/readme/android-consoles.png)

## What you can do

See the remote display in landscape or portrait, zoom and pan, tap directly or switch to trackpad mode. Use the Android keyboard, a physical keyboard or an external mouse. Use the [clipboard button](#copy-and-paste-on-the-host) to copy and paste on the host. Tap it to review text from your phone before sending it. Both apps support named profiles, per-profile HTTPS certificate pinning, optional Android-protected passwords and reconnect.

| | NanoKVM Mobile | Comet Mobile |
| --- | --- | --- |
| Video | Auto tries Direct H.264 and can fall back to MJPEG. Optional WebRTC requires hardware decoding and may contact appliance-supplied ICE servers. | Direct H.264 over the connection to your GL-RM1. |
| Sign-in | NanoKVM username and password. | Comet username and password, plus a fresh six-digit verification code when enabled. |
| Device controls | Supported appliances expose guarded power and reset, virtual media, Wake-on-LAN, network and update controls. Terminal, scripts, shortcuts, autostart and PicoClaw depend on the appliance. | Direct H.264 video, keyboard, pointer, clipboard typing, optional host audio, microphone sharing and reconnect. GL cloud pairing, virtual media and appliance administration are outside this release's scope. |

In Direct mode, each tap goes straight to its own position. Start drags inside the picture. When typing in landscape, use **Extra keys** for Ctrl, Alt and the arrow keys. Open **Controls** for **Fit view**, full screen and session details.

NanoKVM uses Shift+wheel for horizontal scrolling. Comet supports both wheel axes. Review the active target before sending shortcuts, typing clipboard contents or using a power control. See the model-specific details in the [NanoKVM compatibility ledger](https://github.com/andrewginns/nanokvm-comet-mobile/blob/v0.3.35/docs/WEBUI_PARITY.md) and the [Comet release notes](https://github.com/andrewginns/nanokvm-comet-mobile/releases/tag/comet-v0.1.21).

## Install and update

1. Use the download for your appliance above. Both apps require Android 8.0 or later. On Android 17, grant **Local network** access when prompted.
2. Use the **SHA-256** link in the same row to download the matching checksum file. Compare the APK's SHA-256 with its entry. Use `Get-FileHash -Algorithm SHA256 <apk>` in PowerShell, `sha256sum <apk>` on Linux or `shasum -a 256 <apk>` on macOS. Each release also includes its signing-certificate fingerprint and exact source.
3. Open the verified APK and allow installation from that source if Android prompts. Choose **Update** to upgrade an existing installation of the same production app. GitHub APK updates are manual.

You can install both apps side by side. Each has its own Android package, signing certificate, profiles, pins and protected passwords. A signature mismatch means Android cannot install that APK as an update. Uninstalling removes the app's saved profiles, certificate pins and protected credentials.

## Connect to your device

Tap **Add connection** for your first device, or **Add** above the list for another one. If you paste an HTTPS address into **Host or IP address**, review the suggestion and tap **Fill host and port** to use it.

**NanoKVM Mobile**

1. Enter a profile name, the NanoKVM hostname or IP address, HTTPS port and username, then choose **Save connection**.
2. Choose **Connect**. If the app asks you to trust a certificate, compare its fingerprint with your appliance through a trusted channel before accepting it. Enter your NanoKVM password.
3. Tap the keyboard button to type, or open the console controls with the gear button. Choose **Video settings** to select a transport. Additional appliance controls appear under **More actions** when available.

**Comet Mobile**

1. Enter a profile name, your GL-RM1 hostname or IP address, HTTPS port and username. Enable **Ask for a verification code at sign-in** if your Comet uses two-factor authentication, then choose **Save connection**.
2. Choose **Connect**, review the appliance certificate and enter your Comet password. Enter the current six-digit code in its separate prompt when asked.
3. The Direct H.264 console opens when the appliance supplies a picture. Use direct touch for pointing or the trackpad for relative mouse input. Use reconnect if the session drops.

Saving a password is optional in both apps and requires Android biometrics or the device screen lock. Each app asks you to review a changed certificate before connecting again.

To reconnect to your last successful connection when you open either app, enable **Reconnect on launch** in Settings on the connections screen.

### Scroll continuously

Hold the four-way scroll pad on the floating bar until it turns into a joystick. Drag up or down, then hold still to keep scrolling. The knob and pulsing rim stay inside the pad.

Pull farther to speed up or ease back to slow down. Return to the starting point to pause, cross it to reverse, or lift your finger to stop. Quick swipes still scroll in all four directions.

### Quick Open and window controls

In either app, pinch in from opposite edges of the main touch area and lift, or hold the keyboard button. **Quick Open** lets you find actions, search the connected computer and type into the focused window. Tapping the keyboard button still opens the keyboard.

- **Arrange a window.** Hold the pinch until the grid appears. Slide both fingers left or right and lift to snap the window. Spread back out to cancel. For one-handed use, choose **Arrange** in Quick Open.
- **Search the PC.** Choose **Search PC** to open Windows Search. A text search leaves results open for you to review. Picking a named app types its name and presses Enter on the first result.
- **Customise gestures.** Open Quick Open settings to change any of the eight directions, choose a launcher or turn off desktop gestures. Windows Search is the default. PowerToys Command Palette, PowerToys Run and macOS Spotlight are also available.

See the [gesture map and shortcut guide](https://github.com/andrewginns/nanokvm-comet-mobile/blob/v0.3.35/docs/QUICK_OPEN.md) for three-finger gestures and platform requirements.

### Listen to the computer through Comet

In Comet Mobile, open **Controls → Host audio**. On wider screens you can also tap the speaker on the floating toolbar. Select **GLKVM** as the computer’s sound output and play a test sound. Use your phone’s media volume. If the app is waiting for audio, check the [HDMI output and Speaker setting](https://docs.gl-inet.com/kvm/en/faq/no_audio_from_the_controlled_device/). The web console and app each start their own audio session.

Listening uses a receive-only WebRTC connection alongside Direct video. It works without microphone permission. Tap the speaker again or turn off **Host audio** to stop. Leaving the app or disconnecting also stops playback. Use headphones if you share your mic at the same time.

The [stock NanoKVM Cube (Lite and Full) and PCIe](https://github.com/sipeed/NanoKVM#%EF%B8%8F-technical-specifications) provide no audio stream. The Pro uses a different protocol outside NanoKVM Mobile’s current device support.

### Share your microphone with Comet

Enable **Settings → USB Devices → Microphone** on the Comet and select **Comet Microphone** as the computer’s input. Tap **Mic** for the usual controls, or hold **Mic** for minimal mode. Check the destination, tap **Start sharing** and allow microphone access when prompted.

The screen stays awake while you share. Both views show a live waveform of your phone’s input. Check the input meter on the computer to confirm it’s receiving audio. If you’re already sharing, hold **Stop** to switch to minimal mode.

**Minimal mode** hides the controls except for the small waveform. It works in portrait and landscape.

By default, minimal mode sends **Ctrl+Shift+Space** to the computer when the microphone goes live and **Esc** twice when you exit with Back, Esc or the waveform. Change or clear these shortcuts under **Controls → Minimal mode shortcuts**. Standard microphone mode sends no automatic keys.

- Slide one finger anywhere to move the pointer. A quick tap leaves the pointer alone.
- Hold one finger on the video to click there. Hold two fingers to right-click between them.
- Pinch to zoom or move two fingers together to pan the picture.
- Tap the waveform to stop sharing. Press **Back** or **Esc** to restore the controls and keep sharing.

In the standard view, tap the red stop button to end sharing. Leaving the app or disconnecting also stops the mic. Reconnecting leaves it off.

If you selected **Don’t show again for this Comet**, turn on **Controls → Confirm before sharing microphone** to restore the prompt for that connection.

### Use the floating keys

In either app, the teal toolbar works with the phone keyboard open or closed. Tap **Tab**, **Backspace** or **Enter** to send the key once.

- Hold **Backspace** to keep deleting. Lift your finger to stop.
- Hold **Enter** to send **Shift+Enter** once. In many chat apps this starts a new line. The remote app decides what the shortcut does.

The keys stay visible when you hide the pan bar. They pause while the app types clipboard text. On narrow screens, choose **Controls → Type phone clipboard** to open the clipboard editor.

Opening the Android keyboard keeps your zoom level. Double-tap the dotted pan bar to zoom in to the same level whether the keyboard is open or closed. Double-tap again or tap **Fit** to see the whole picture in the available space. Adjust **Double-tap zoom** in Settings or the console controls.

### Copy and paste on the host

| Clipboard button | What happens |
| --- | --- |
| Swipe up and release | Sends **Ctrl+C** to the focused host app. |
| Hold and release | Sends **Ctrl+V** to the focused host app. |
| Tap | Opens the phone clipboard editor for review. While the app is typing, tap **Stop** to cancel the transfer. |

A hint and a haptic tick tell you which shortcut is ready. To cancel a swipe, slide back to the button. To cancel a hold, drag away before lifting your finger. You can also choose **Host copy** or **Host paste** in **Controls**.

The shortcuts send Ctrl even on a Mac. They do not transfer text between devices. **Ctrl+C can interrupt a running command in a terminal.** Text shared from Android opens in the same review editor as a tap.

### When the keyboard can’t type a character

The clipboard editor checks the entire draft against the selected US or UK keyboard. You can edit the first unsupported character at the position shown. For a copied file reference, keeping just the path may be enough.

To preserve unsupported characters in non-private text, focus an empty address bar in the remote browser first. In the phone clipboard preview, choose **Copy via remote browser**, review the address and tap **Send address**. Wait for typing to finish, then press Enter on the remote computer. Select and copy the page text and paste it where you need it.

The address contains the text. The browser may save it or send it to a search provider. This option is unavailable for Android-marked sensitive clips and for text that cannot be represented faithfully within the 65,536-byte address limit.

## Screenshots

These screenshots show earlier releases with synthetic remote displays. In the current versions, **Add** sits above your saved connections and the console controls have a new layout. Select a thumbnail to see it at full size.

### NanoKVM Mobile

[![NanoKVM Mobile landscape console showing the remote system dashboard and input controls.](docs/images/readme/nano/console.png)](docs/images/readme/nano/console.png)

<a href="docs/images/readme/nano/connections.png"><img src="docs/images/readme/nano/connections.png" width="230" alt="NanoKVM Mobile saved connections with a named example appliance."></a>
<a href="docs/images/readme/nano/video-settings.png"><img src="docs/images/readme/nano/video-settings.png" width="230" alt="NanoKVM Mobile video settings showing the transport choices."></a>

*NanoKVM Mobile showing saved connections and the video transport settings.*

### Comet Mobile

[![Comet Mobile landscape console showing an HDMI colour-bar pattern and the GL-RM1 console controls.](docs/images/readme/comet/console.png)](docs/images/readme/comet/console.png)

<a href="docs/images/readme/comet/connections.png"><img src="docs/images/readme/comet/connections.png" width="230" alt="Comet Mobile saved connections with a named GL-RM1 example appliance."></a>
<a href="docs/images/readme/comet/profile-editor.png"><img src="docs/images/readme/comet/profile-editor.png" width="230" alt="Comet Mobile profile editor showing the option to request a verification code at sign-in."></a>

*Comet Mobile showing saved connections and the optional two-factor sign-in setting.*

## Build from source

Install JDK 21 and Android SDK platform 37, accept the SDK licences, and configure the SDK in Android Studio, `ANDROID_HOME` or an untracked `local.properties` file. Clone the repository, then check out the tag for the app you want to build. These public tags contain both Gradle flavours.

```shell
git clone https://github.com/andrewginns/nanokvm-comet-mobile.git
cd nanokvm-comet-mobile
```

| | NanoKVM Mobile | Comet Mobile |
| --- | --- | --- |
| Published source | `git switch --detach v0.3.35` | `git switch --detach comet-v0.1.21` |
| Build on macOS or Linux | `./gradlew --dependency-verification=strict :app:assembleNanoDebug` | `./gradlew --dependency-verification=strict :app:assembleCometDebug` |
| Debug APK directory | `app/build/outputs/apk/nano/debug/` | `app/build/outputs/apk/comet/debug/` |

On Windows use `.\gradlew.bat` in place of `./gradlew`. Local debug builds use the build machine's debug certificate. Use your app's signed GitHub release for an in-place production update. Maintainers can find the per-product verification and signing procedures in the [shared build's distribution guide](https://github.com/andrewginns/nanokvm-comet-mobile/blob/v0.3.35/docs/DISTRIBUTION.md).

## Privacy, support and licence

Profiles and protected credentials stay on your Android device. Neither app uses a developer-operated service, advertising, analytics or automatic crash reporting. Read the notice for your app for details about credentials, console contents and network traffic. [NanoKVM privacy](https://github.com/andrewginns/nanokvm-comet-mobile/blob/v0.3.35/PRIVACY.md) · [Comet privacy](https://github.com/andrewginns/nanokvm-comet-mobile/blob/comet-v0.1.21/release/comet/PRIVACY.md)

Report bugs or request features through the shared issue tracker. Include the app name and version, appliance model and firmware. Keep credentials, private addresses, certificate fingerprints and remote-screen contents out of public reports. Report vulnerabilities privately. [GitHub Issues](https://github.com/andrewginns/nanokvm-comet-mobile/issues/new/choose) · [Security reporting](SECURITY.md) · [Comet security](https://github.com/andrewginns/nanokvm-comet-mobile/blob/comet-v0.1.21/release/comet/SECURITY.md)

Both apps are licensed under GPL-3.0-or-later. Product-specific release notes accompany every APK. [Contributing](CONTRIBUTING.md) · [Releases](https://github.com/andrewginns/nanokvm-comet-mobile/releases) · [Licence](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md)
