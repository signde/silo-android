# Felo

![Felo launcher banner](androidTvApp/src/androidMain/res/drawable/tv_banner.png)

Felo is an unofficial fork of [Silo Android TV v1.2.0-beta.34](https://github.com/Silo-Server/silo-android/releases/tag/v1.2.0-beta.34) for the rooted Fire TV Cube (3rd gen, Gazelle) and onn 4K Pro (jarvis2). It plays the original Dolby Vision Profile 7 FEL stream and supports HDMI audio passthrough.

## What’s new in v0.3.0

- Updates the TV client to Silo Android v1.2.0-beta.34 and keeps native Profile 7 FEL support on Cube 3 and onn 4K Pro (jarvis2).
- Adds optional in-app HD audio packing for seamless branching titles. Felo flushes the packer on seeks and drains the last audio frames at the end of playback.
- Adds optional 4K chroma corrections on Cube 3. The onn keeps its existing FEL path.

## What you need

- A Silo Server and an account with access to your media.
- **Fire TV Cube 3 (Gazelle)** with the [Fire TV AV Magisk module](https://github.com/signde/firetv-passthrough#supported-firmware) active. Check that your exact Fire OS build supports FEL.
- **Alternatively, onn 4K Pro (jarvis2)** with kushmint’s [Dolby Vision FEL module](https://github.com/kushmint/ONN4k-Dolby-Vision-FEL) for video and [lossless audio module](https://github.com/kushmint/ONN4k-Lossless-Audio) for TrueHD passthrough.
- A Dolby Vision display for Dolby Vision playback. For audio passthrough, the entire HDMI chain must support the selected format. If audio goes through the TV to a soundbar, check the TV’s eARC and passthrough settings.

## Install and play

1. Download the signed `armeabi-v7a` APK from [Felo releases](https://github.com/signde/silo-android/releases). Sideload it using adbLink or run `adb install -r Felo-v0.3.0-armeabi-v7a.apk` from the download folder with the player connected.
2. Open **Felo**, enter your Silo Server address, and follow the pairing instructions on the TV. Felo installs alongside the official client and keeps its own settings.
3. Open a Profile 7 FEL title, select the audio track you want, and start playback. To check audio passthrough, look at the input format on the receiver or soundbar.

If the onn transcodes a high-bitrate FEL file on Auto, try **Settings → Playback → Resolution → 4K** and **Maximum Bitrate → No limit**. This kept *Colored Oils* in Direct Play on our wired connection. The in-player **4K High** option caps the stream at 40 Mbps.

## Optional playback settings

- **Direct HD Audio Passthrough** is off by default. Under **Settings → Playback → Advanced**, turn it on to have Felo pack TrueHD and supported DTS tracks for HDMI. Try it if TrueHD cuts out at seamless branching points. Your receiver or soundbar must support the format. Leave it off to use the platform audio path.

### 4K chroma settings

On a Cube 3 with [Fire TV AV v0.2.11 or later](https://github.com/signde/firetv-passthrough#4k-chroma-settings), open **Picture filters**, enable the options you want and reboot the Cube. Both are off by default.

- **Vertical chroma position** follows the placement specified in the video, including the enhancement layer during Dolby Vision FEL playback.
- **Bypass deinterlacing for 4K** preserves fine color detail in progressive SDR and HDR10. It also skips the deinterlacer’s noise reduction and deblocking. Dolby Vision already bypasses this stage.

These options apply to compatible, unencrypted 4K AVC and HEVC video. Playback continues normally if the module doesn’t provide the chroma helper.

## What the fork changes

For compatible Profile 7 playback, Felo requests the original stream from Silo Server. It sends the base and enhancement layers to the device’s native FEL decoder through the module’s shared interface. The playback changes also handle TrueHD and DTS-HD audio buffers and let refresh-rate switching finish before opening the audio output.

In earlier Felo tests on both devices, *Colored Oils* and *Alien: Romulus* Direct Played with native FEL and 48 kHz TrueHD over HDMI. On the onn we also verified the lighter lettering in the red FEL diagnostic.

On Cube 3 with Direct HD Audio Passthrough enabled, *M3GAN 2.0 Unrated* played through the joins at 2:39 and 3:22 without a cut. Dialogue stayed in sync after seeking. *Red Dawn* played with steady DTS-HD Master Audio. We haven’t repeated these tests on the onn with the beta.34 client.

**Experimental. Use at your own risk. If it breaks, you get to keep both pieces.**

## Source and credits

The Silo team maintains the [original client](https://github.com/Silo-Server/silo-android). The Cube playback code comes from [Wholphin FEL](https://github.com/signde/Wholphin), djnice’s VLC FEL work, and signde’s Gazelle port. The onn integration uses [kushmint’s player changes](https://github.com/kushmint/ONN4k-FEL-Players). For licensing and source details, see the [license](LICENSE), [platform exception](PLATFORM-EXCEPTION.md), and [third-party notices](THIRD_PARTY_NOTICES.md).

Build the TV APK with JDK 21 and `./gradlew :androidTvApp:assembleRelease -PsiloVersionName=0.3.0 -PsiloVersionCode=4 -PsiloBuildNumber=4`. The native playback libraries are bundled. To rebuild them, see [the native build script](scripts/build-firetv-fel.sh).
