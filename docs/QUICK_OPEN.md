# Quick Open for NanoKVM Mobile and Comet Mobile

Quick Open uses the keyboard connection to your KVM to search the connected computer, arrange windows and run shortcuts. It is available in NanoKVM Mobile 0.3.32 and Comet Mobile 0.1.17. The existing keyboard button still opens the keyboard with a tap.

## Try it in a minute

1. Connect to a PC with a live picture. Open a normal, resizable window.
2. In the main touch area, start with two fingers near opposite sides at about the same height. Pinch inwards and lift. **Quick Open** appears with the phone keyboard. You can also hold the existing keyboard button, or choose **Quick Open and arrange windows** in console controls. A short tap still opens the normal remote keyboard.
3. Type `snap left` and tap **Left half**. On the PC, Windows receives **Win+←**. If Snap Assist offers another window, pick one or press Escape on the PC.
4. Pinch again and keep both fingers down for about a quarter of a second. When the small grid appears, slide both fingers together to the right. Check the highlighted choice, then lift to apply it. Spread your fingers back apart before lifting to cancel.
5. Open Quick Open and select **Arrange** to use the same actions with one finger. Hold any outer tile to change it, or use **Quick Open settings → Customise directions**. Try a shortcut named `Focus` with the keys `Ctrl+Shift+P`, or an app name such as `Calculator`. **Reset this direction** restores the default.

## Gesture map

The three rows below follow the grid on screen. Move relative to where the pinch stopped. You do not need to reach the icon. The centre always opens search.

| Left | Centre | Right |
| --- | --- | --- |
| Task view · Win+Tab | Maximise · Win+↑ | Switch app · Alt+Tab |
| **Left half · Win+←** | **Quick Open** | **Right half · Win+→** |
| Previous desktop · Ctrl+Win+← | Restore · Win+↓ | Next desktop · Ctrl+Win+→ |

- Slide further up past Maximise to toggle **F11** in apps that support full screen. Reassigning the up direction turns off this extension. Full screen is still available in Arrange.
- Swipe three fingers up for Task view, down to show the desktop, left for the next virtual desktop or right for the previous one. Switching requires another virtual desktop.
- Use two parallel fingers to scroll. The dotted navigation pad keeps its original pan and zoom gestures. On Comet, minimal microphone mode keeps its own zoom and hold gestures.
- In **Quick Open settings**, turn off **Desktop gestures** to keep the keyboard hold and controls menu as the only ways in.

[Windows keyboard shortcuts](https://support.microsoft.com/en-us/accessibility/windows/keyboard-shortcuts-in-windows) operate on the active window. Win+↓ can minimise a window that is already restored. Some [Snap features](https://support.microsoft.com/en-us/windows/experience/snap-your-windows), including the Win+Z layout chooser and the upper and lower halves, require Windows 11.

## Search, launch or insert

The search field filters suggestions on the phone. Typing there sends nothing to the computer until you choose an action. The keyboard’s Go key runs the highlighted choice. On a physical keyboard, use Up and Down to choose a result, Enter to run it and Escape to go back.

| Choice | What happens on the PC |
| --- | --- |
| Search PC | Opens Windows Search with Win+S and brings up the remote keyboard. |
| Windows Search with a query | Opens search and types the query. You choose whether to press Enter. |
| Named app, such as Notepad | Opens the selected launcher, types the name and presses Enter to accept its first result. |
| Command, such as New tab | Sends its shortcut to the foreground app. |
| Insert text | Types the original text into the focused field. |
| Insert and press Enter | Types the original text, then sends Enter. |

The app cannot inspect the computer’s installed apps, menu items, window state or search results. Suggested apps are examples. Check the first result with **Windows Search** before pinning an app, especially on a slow PC. Use a manual search when the first result is uncertain. To type into the active program, select **Insert text** explicitly.

Quick Open takes a single line of up to 256 characters supported by the selected US or UK keyboard layout. Use the clipboard preview for longer or multiline content. The app saves launcher, gesture and direction choices for this connection. It discards the query on dismissal or interruption.

Windows Search is the default. **Quick Open settings** also supports [PowerToys Command Palette](https://learn.microsoft.com/en-us/windows/powertoys/command-palette/overview) and [PowerToys Run](https://learn.microsoft.com/en-us/windows/powertoys/run) when installed with their default shortcuts. **Spotlight** switches to Mac shortcuts. Mac tiling needs matching Control+Option bindings, for example in Rectangle, because the KVM keyboard cannot send the [Apple Fn modifier](https://support.apple.com/en-gb/guide/mac-help/mchl9674d0b0/26/mac/26).

## Interaction references

Adapted for the two KVMs from Beto Moedano’s [Quick Open and pinch menu demo](https://x.com/betomoedano/status/2135776104942064007), [microphone and controls video](https://x.com/betomoedano/status/2134851900025512419), [remote desktop demo](https://x.com/betomoedano/status/2131427572252660073) and [Nimvo trackpad walkthrough](https://nimvo.cwb.sh/assets/demos/screen-as-trackpad-v1.mp4).
