# Felo

![Felo launcher banner](androidTvApp/src/androidMain/res/drawable/tv_banner.png)

Felo is an unofficial fork of the [Silo Android TV client](https://github.com/Silo-Server/silo-android) for the rooted **Fire TV Cube (3rd gen, Gazelle)**. It plays the original Dolby Vision Profile 7 stream through Fire TV AV and passes the selected audio track to a compatible HDMI receiver or soundbar.

## What you need

- A Silo Server and an account with access to your media.
- A rooted Cube 3 with the [Fire TV AV Magisk module](https://github.com/signde/firetv-passthrough#supported-firmware) active. Check your exact Fire OS build in the module’s firmware table. Native FEL playback needs a build with FEL support.
- A Dolby Vision display for Dolby Vision playback. For audio passthrough, the entire HDMI chain must support the selected format. If audio goes through the TV to a soundbar, check the TV’s eARC and passthrough settings.

## Install and play

1. Download the signed `armeabi-v7a` APK from [Felo releases](https://github.com/signde/silo-android/releases). Sideload it using adbLink or run `adb install -r Felo-v0.1.0-armeabi-v7a.apk` from the download folder with the Cube connected.
2. Open **Felo**, enter your Silo Server address, and follow the pairing instructions on the TV. Felo installs alongside the official client and keeps its own settings.
3. Open a Profile 7 FEL title, select the audio track you want, and start playback. To check audio passthrough, look at the input format on the receiver or soundbar.

## What the fork changes

For compatible Profile 7 playback, Felo requests the original stream from Silo Server. It sends the base and enhancement layers to the Cube’s native FEL decoder through the module’s shared interface. The playback changes also handle TrueHD and DTS-HD audio buffers and let refresh-rate switching finish before opening the audio output.

On Cube 3 we checked the red FEL diagnostic after a seek and direct-played the Colored Oils sample. Audio tests covered TrueHD at 48 and 96 kHz, Dolby Digital Plus, Dolby Digital Plus with Atmos, and DTS-HD Master Audio. A Hisense soundbar confirmed Atmos on the DD+ sample.

**Experimental. Use at your own risk. If it breaks, you get to keep both pieces.**

## Source and credits

The Silo team maintains the [original client](https://github.com/Silo-Server/silo-android). The Cube playback code comes from [Wholphin FEL](https://github.com/signde/Wholphin), djnice’s VLC FEL work, and signde’s Gazelle port. For licensing and source details, see the [license](LICENSE), [platform exception](PLATFORM-EXCEPTION.md), and [third-party notices](THIRD_PARTY_NOTICES.md).

Build the TV APK with JDK 21 and `./gradlew :androidTvApp:assembleRelease -PsiloVersionName=0.1.0 -PsiloVersionCode=1 -PsiloBuildNumber=1`. The Cube’s native libraries are bundled. To rebuild them, see [the native build script](scripts/build-firetv-fel.sh).
