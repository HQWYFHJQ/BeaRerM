# BeaRerM

A baseband QoS probe for Android. Reads the EPS / 5GS bearer QoS parameters the network actually assigned to each SIM, straight from the modem over an AT channel.

English | [简体中文](README.zh-CN.md)

| Probing | Result |
| --- | --- |
| ![Live probe view](docs/probing.png) | ![Result view](docs/result.png) |

BeaRerM reports, per SIM:

- QCI (or 5QI on 5G SA)
- APN-AMBR downlink and uplink
- APN name
- PDP context id (cid)
- EPS bearer id
- Radio access technology
- Registration state

Each SIM gets one card with a colour-coded QCI badge and a plain-language explanation of what that QCI value means.

## Why

Android's public telephony APIs do not expose QCI.

On MediaTek platforms it is worse. `dumpsys telephony.registry` and `dumpsys phone` contain no QoS fields at all — grepping their output for `qci`, `5qi`, `EpsQos`, `QosBearerSession` and `DefaultQos` returns zero hits.

Popular signal-analysis apps such as Cellular-Z and Cellular Pro get these fields through the Qualcomm DIAG interface, which does not exist on MediaTek chips. On MTK they silently fall back to an API-only mode where the QCI field simply stays empty.

So on a MediaTek phone, the only way to read the real value is to talk to the modem directly.

## How it works

The app declares **no Android permissions** in its manifest. Everything goes through `su`.

### Finding the modem

There is no single AT device path across vendors, so the probe discovers one. It walks a
candidate list, sends a bare `AT` to each node that exists, and keeps the first one that
answers `OK`. The winner is cached in `SharedPreferences`, so later runs skip the scan.

| Vendor | Candidates tried |
| --- | --- |
| MediaTek (CCCI) | `/dev/ttyC0`, `ttyC1`, `ttyC3`, `ttyC5`, `ttyC6` |
| Qualcomm | `/dev/smd7`, `smd8`, `smd11`, `at_usb0`, `at_mdm0` |
| Samsung and USB-CDC | `/dev/ttyACM0`, `ttyACM1`, `ttyACM2` |
| Unisoc | `/dev/stty_lte0`, `stty_lte1` |
| Other | `/dev/ttyUSB0`, `ttyUSB2`, `ttyGS0` |

Nodes already held by the RIL daemon fail to open and are skipped. On the test device
`/dev/ttyC2` is held by `mtkfusionrild`, while `/dev/ttyC0` is free.

If nothing answers, the app says so and lists every path it tried instead of showing an
empty screen. See [Compatibility](#compatibility-and-limitations) for why that outcome is
expected on some hardware.

### Queries

All standard 3GPP TS 27.007, so they work on any modem that speaks AT:

| Command | Purpose |
| --- | --- |
| `+COPS?` | Registered PLMN and access technology code |
| `+CEREG?` | Registration state |
| `+CGDCONT?` | Defined PDP contexts, gives the cid list |
| `+CGCONTRDP` | Dynamic context parameters, includes the EPS bearer id |
| `+CGEQOSRDP=<cid>` | Network-assigned EPS QoS: QCI/5QI plus GBR/MBR/APN-AMBR |

### Reaching the second SIM

| Command | Purpose |
| --- | --- |
| `+ESUO=<n>` | MediaTek-proprietary. Binds the AT channel to a protocol stack; 4 = SIM1, 5 = SIM2. Query form is `+ESUO?`; the test form reports the range `(4-5)`. |

This one is vendor specific, so it is treated as optional. The probe first sends
`AT+ESUO=?`; if the modem recognises it, both stacks are read, and if it does not, the
modem is queried once as a single stack. Either way the rest of the tool behaves the same.

### Implementation notes

These were non-obvious and cost real debugging time:

- **`+ESUO` is session-scoped.** It must be sent inside the same `exec 3<>` session as the
  queries that follow. Issuing it in a separate invocation has no effect, because each
  open is a fresh session.
- **cid numbering is not stable.** The same SIM had cid 2 for its internet APN when alone
  in the phone, and cid 0 once a second SIM was inserted. Always enumerate with
  `+CGDCONT?`; never hardcode.
- **`+CGEQOSRDP` needs an argument.** With no argument it returns an empty `OK` on this
  channel. A cid must be supplied.
- The probe restores `+ESUO=4` when finished, so the modem is left as it was found.
- Only read-only queries are used. Nothing on the modem is modified. Nodes are opened
  read/write because that is required to write a command, but no command changes state.

## Requirements

- Rooted Android with a working `su` (developed against Magisk).
- A modem that exposes an AT character device to the application processor. This is the
  real constraint, and it is not universal; see
  [Compatibility](#compatibility-and-limitations).
- Android 8.0 (API 26) or newer.

## Build

No Gradle, no androidx, no third-party dependencies at all — it links only against `android.jar`.

```sh
./build.sh
```

You need the Android SDK (build-tools plus one platform's `android.jar`) and a JDK. The pipeline is: `aapt2 compile`, `aapt2 link`, `javac`, `d8`, `zipalign`, `apksigner`.

On first run the script generates a signing keystore at `.keystore.jks`. Keep that file — you need the same key to install upgrades over the top. Do not commit it.

Output is `BeaRerM.apk`, under 30 KB.

GitHub Actions also builds on pushes and pull requests to `main`, and can be run manually from the Actions tab. Download the `BeaRerM-android-apks` artifact from the completed run. It contains `BeaRerM-armv7.apk`, `BeaRerM-arm64-v8a.apk`, and `BeaRerM-universal.apk`; these are identical copies because the app has no native libraries, so any of them works on both ARMv7 and ARM64. CI creates a temporary signing key for each run, so CI APKs cannot upgrade an installation signed by a previous run.

## Install

```sh
adb push BeaRerM.apk /data/local/tmp/
adb shell "su 0 sh -c 'pm install -r -t /data/local/tmp/BeaRerM.apk'"
```

## Interpreting the output

- **QCI 6, 8 and 9** are all default-bearer classes for internet access. They share the same packet delay budget (300 ms) and the same packet error loss rate (1e-6). The only difference is scheduling priority, which matters solely when the cell is congested. 9 is the baseline tier, 8 is mid, 6 is high.
- **QCI 5** is IMS signalling. It is unrelated to data speed.
- **QCI 1** is conversational voice, a GBR bearer. It only appears while a VoLTE call is up.
- **Empty GBR and MBR fields** mean the bearer is non-GBR (best effort).
- **APN-AMBR** is a hard aggregate rate cap for that APN. When the network is not congested it constrains peak throughput more than QCI does.
- **QCI and AMBR are subscription data** held in the core network (HSS on EPC, UDM on 5GC). A handset can read them, but cannot change them.

Access technology codes from `+COPS?`:

| Code | Meaning |
| --- | --- |
| 7 | LTE |
| 11 | NR connected to a 5G core (true 5G SA) |
| 13 | E-UTRA-NR dual connectivity (5G NSA; the core is still EPC) |

On SA, the QoS parameter is properly called 5QI rather than QCI.

## Troubleshooting

**`java.io.IOException: Cannot run program "su": error=13, Permission denied`, with no SELinux avc denial in the log.**

This usually means Magisk Delta / Kitsune is running in SuList mode (`sulist=1` in the Magisk settings table). In SuList mode, only whitelisted apps can see `su`. Fix: add the app in the Magisk app's superuser screen. Writing the row directly into the `sulist` table with `magisk --sqlite` also works, but the daemon caches the list in memory, so it only takes effect after a reboot.

**`INSTALL_FAILED_USER_RESTRICTED` on MIUI / HyperOS.**

MIUI and HyperOS may refuse `adb install`. Push the APK to `/data/local/tmp` and install it as root instead:

```sh
adb shell "su 0 sh -c 'pm install -r -t /data/local/tmp/BeaRerM.apk'"
```

**`/dev/ttyC0` cannot be opened.**

List every serial node the device actually has:

```sh
adb shell "su 0 sh -c 'ls /dev/ | grep -E \"^(tty|smd|at_|stty)\"'"
```

If a node shows up that the app does not try, open an issue with that listing and the
chipset. Note that MagiskSU consumes option-looking arguments anywhere in the command
line, so always wrap the whole command in `sh -c`.

## Compatibility and limitations

Read this before filing a bug: **whether this tool works is decided by your modem, not by
the app.** It needs an AT character device exposed to the application processor, and not
every phone has one.

| Platform | Expectation |
| --- | --- |
| MediaTek | Works. Verified on MT6895, including dual SIM via `+ESUO`. |
| Unisoc, older Qualcomm, some Samsung | Plausible. These platforms have historically exposed AT nodes, and the candidate list covers the usual paths, but none of it is verified here. |
| Recent Qualcomm | Likely will not work. Many modern Snapdragon devices expose no raw AT interface to the AP at all; the modem is reached over QMI/QRTR or DIAG instead. If nothing answers, this is almost certainly why, and no amount of node guessing will fix it. |

Verified configuration: Xiaomi device, board/codename `rubens`, MediaTek MT6895
(Dimensity 7200-Ultra), Android 13, MIUI 14 (`V14.0.10.0.TLNCNXM`), Magisk Delta 26401,
dual SIM with China Mobile and China Unicom. Everything outside that row is unverified.

Other limits:

- **Root is mandatory.** There is no permission-based fallback, because the values are not
  exposed by any Android API on this platform. Android 12 added `QosCallback` with
  `EpsBearerQosSessionAttributes.getQosIdentifier()`, but it requires a socket bound to a
  cellular network and adequate HAL support, and it is not implemented widely enough to
  rely on. It is not used here.
- **Dual SIM depends on `+ESUO`,** which is MediaTek-proprietary. On other platforms the
  probe falls back to reading a single stack, which normally means SIM1 only.
- **QCI and AMBR are read-only by nature.** They are subscription data held in the core
  network. Nothing here can change your tier.
- Reports from other chipsets are welcome, especially the paths that did or did not answer.

## License

[MIT + NO CLAUDE License (MITNC-1.0)](LICENSE).
