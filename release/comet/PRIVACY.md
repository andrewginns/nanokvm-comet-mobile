# Comet Mobile privacy notice

Comet Mobile connects to the GL.iNet Comet address selected by the operator. Login, control, pointer-mode selection, and Direct H.264 use the same HTTPS origin. Local connections and connections over an existing VPN use the same trust checks.

## Profiles and sign-in

The app stores profile names, addresses, ports, usernames, the verification-code preference, and approved certificate fingerprints in its private Android DataStore. The same store remembers the last successful profile ID and your reconnect-on-launch preference. With **Reconnect on launch** enabled, opening the app starts a connection to that profile. The app shows the leaf certificate before first login. Trusting a certificate for a profile allows that exact leaf at that endpoint, including stock certificates that name localhost. A change requires fresh review.

Saving a password is optional. Android Keystore protects it with an authentication-bound AES-GCM key, and the encrypted record is bound to the profile and login identity. Enter the current six-digit TOTP separately when enabled. Codes and session cookies stay in memory. Android text fields, the IME, and HTTP serialization can create transient copies of entered text.

Profiles, pins and encrypted passwords are excluded from Android backup. Removing a profile also removes its protected password. Clearing app data or uninstalling removes the installation’s private records. Comet Mobile and NanoKVM Mobile have distinct Android application IDs.

## Optional host audio

Turn on **Controls → Host audio** to hear the connected computer through Android’s current media output. People near your phone may hear it. The app requests an encrypted, receive-only WebRTC stream from the selected Comet. It exchanges connection addresses with the appliance over the same authenticated origin, uses no external STUN or TURN servers and saves no audio. Listening never requests microphone access or changes USB devices.

Host audio starts off. Stop it with the speaker button or the same switch. The app keeps the display awake while listening. Leaving the app, disconnecting, losing audio focus or receiving Android’s headphone-disconnect warning stops playback. Reconnecting leaves it off. If you also share the microphone, use headphones to keep the computer’s sound out of the microphone.

## Optional microphone sharing

Tap the mic beside the keyboard shortcut or choose **Controls → Send microphone**. Hold either control to start in minimal mode. Both modes use the same confirmation and permission checks. By default, the app asks you to confirm the destination. It checks the Comet USB microphone setting and requests Android microphone permission only when needed. It leaves the USB layout unchanged. A permission grant alone never starts sharing.

Check **Don’t show again for this Comet** and choose **Start sharing** to skip the app prompt on future taps. The app stores this choice locally for the profile, server address, username and certificate. To restore the prompt, turn on **Controls → Confirm before sharing microphone**. This choice does not grant Android microphone permission or start sharing automatically.

Comet Mobile negotiates a separate encrypted, send-only WebRTC microphone connection using the same approved HTTPS origin as the console. WebRTC exchanges network addresses with the appliance to establish a direct connection. The app configures no external STUN or TURN servers and saves no audio. Applications using the computer’s Comet microphone input may record or forward the audio.

The app keeps the screen awake while the microphone is active. It computes the waveform locally from outgoing microphone levels and keeps these levels in memory only while sharing. Tap the red stop button to end sharing. In minimal mode, tap the small waveform to stop sharing. Back or Escape restores the controls and leaves the mic on. Sharing ends when the app enters the background, the session disconnects or the audio connection fails. Reconnecting leaves the microphone off.

Entering minimal mode sends **Ctrl+Shift+Space** to the focused window on the computer once the mic is live. Tapping the waveform or pressing **Back** or **Esc** in minimal mode sends **Esc** twice. You can edit or disable each sequence under **Controls → Minimal mode shortcuts**. Comet Mobile stores the key names in its private profile preferences for the approved address, login and certificate. Removing the profile clears them. The app sends no automatic shortcut on normal microphone use, rotation, cancelled setup, backgrounding or disconnection.

While the mic is live, the **Backspace** and **Enter** buttons beside Stop send keyboard input to the connected computer. Use them with the same care as the remote keyboard. Enter can submit a message or run a command in the focused window.

## Quick Open

The app saves the selected launcher, gesture choice and custom directions, including labels, key sequences and app names, in private DataStore for this connection. The app discards the search field when the panel closes. Choosing an action sends its keys to the connected computer via Comet. Choosing a named app also sends Enter to accept the first launcher result. The computer and its search provider may record what you send.

## Console and shared text

The app decodes remote video for display. Keyboard, pointer and approved text input go to the selected appliance. Clipboard reads are initiated by the user. Android shared text and clipboard text open a local editor for preview and confirmation. The app keeps pending text in memory and discards it when the target or session changes. Disconnecting ends the local transport and forgets its cookie. The appliance controls its server-side session lifetime.

If you choose **Copy via remote browser**, the app prepares a plain-text address containing the entire draft. **Send address** types it into the focused remote field. The browser may store the address or send it to a search provider. Avoid private text. Clips Android marks sensitive never offer this option.

Android keyboards and accessibility services process interactions under their own settings. Screenshots and screen sharing can include the remote console. On Android 13 and later the app disables saved Recents snapshots when it stops.

The app has no developer-operated cloud service, analytics or automatic crash reporting. Redact hosts, certificate identifiers, credentials, typed text and remote screen contents from voluntary issue reports.
