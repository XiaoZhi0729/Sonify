# Workspace Rules

## Wireless ADB Discovery & APK Installation

When the user asks to install or deploy the app (e.g. "安装", "装到手机/平板") and `adb devices` shows no active connection:

1. Because `run_command` does not keep the adb daemon alive across separate calls, and `adb mdns services` needs a few seconds after `adb start-server` to collect mDNS broadcasts, discover paired wireless debugging devices in one command:
   ```powershell
   adb start-server; Start-Sleep -Seconds 3; adb mdns services
   ```
2. Build the APK first (`.\gradlew.bat assembleDebug`) if not already up to date.
3. In a **single** `run_command` call, start the server, connect to discovered `_adb-tls-connect._tcp` endpoints (`adb connect <ip:port>`), identify each device via `ro.product.model` and `ro.build.characteristics` (never hardcode IPs because DHCP rotates them), and install to the target device(s) (`adb -s <ip:port> install -r <apk_path>`).
4. **Target device default (phone only)**: Do **NOT** install onto tablets (e.g. `OPD2405` or devices whose `ro.build.characteristics` contains `tablet`) unless the user explicitly asks to install on the tablet. Default to installing only on the phone (e.g. `25053RT47C`).
5. **Package ID (`com.sonify.music`, NOT `yos.music.player`)**: Although the Kotlin code `namespace` is `yos.music.player` (legacy Flamingo), Sonify's actual Android `applicationId` is **`com.sonify.music`**. Always use `com.sonify.music` when launching (`monkey -p com.sonify.music`), inspecting `dumpsys package`, or filtering app-specific logs — launching `yos.music.player` opens the separately installed Flamingo app instead.
6. Do not report "no device connected" without first running mDNS discovery (`adb start-server; Start-Sleep -Seconds 3; adb mdns services`).

## Sonify Apple-Style UI Guardrails

When building or refining Compose pages in Sonify:

1. **Buttons (Avoid MD3 Tonal tint)**: Do not use raw `MochiButtonStyle.Tonal` defaults (which pull MD3 `secondaryContainer` purple/tinted fills). For Apple-style secondary buttons, override container to neutral `onBackground.copy(alpha = if (isDark) 0.11f else 0.08f)` with `content = onBackground`; for primary CTAs, use `primary` + `AppAccentColors.onPrimaryFor(primary)` (matching `DonateSupport.kt`).
2. **Search Fields**: Reuse `AppleSearchField` + `SearchFieldRow` + `SearchCancelButton` (`ui/widgets/basic/AppleSearchField.kt`) instead of custom bordered text fields.
3. **Refreshable Subpages**: Wrap with `SettingBackground` and wire `Title(..., onRefresh = ..., refreshing = ..., rightBarIcon = { TitleBarIcon(icon = Icons.Rounded.Refresh, ...) })` (matching `DonateSupport.kt`), placing refresh in the top-right bar with pull-to-refresh and preemptive request cancellation so clicks are never silently dropped.
4. **Grouped List Cards**: Match `SearchPage`'s `MvResultCard` style — grouped continuous rounded corners (`20.dp` outer / `5.dp` inner, `3.5.dp` vertical gap), `onSecondary` surface (or `LocalPageGradient` `cardSurface`), `mochiPressDeform`, and no redundant trailing chevrons; preserve 1:1 square covers for square artwork.
