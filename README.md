# PEQDB Live

i wanted peqdb's Neural Circle to work on whatever i was listening to on my phone, instead of having to upload individual music files. this loads [peqdb](https://peqdb.com/) in an Android app and sends its headphone correction + circle preference filters to Android's audio DSP, live.

music keeps playing in Spotify or another app. moving the circle changes the EQ. the paths actually tested are Spotify over Bluetooth A2DP with Galaxy Buds4 Pro and a Qudelix 5K + Crinear Project Monolith.

this is still a private testing build. **Android playback uses a 128-band magnitude approximation**, so it doesn't reproduce the site's biquad filters exactly. the limitations and actual output checks are below and in [TEST_RESULTS.md](TEST_RESULTS.md).

## using it

1. connect your headphones or DAC, start music, and open **PEQDB Live**.
2. tap **Headphones**, choose PEQDB's Personalized EQ, and select your headphones. for a Qudelix, select the headphones plugged into it, not the DAC.
3. move the circle. **Correction** and **Preference** can be turned on/off separately.
4. **Finalize** opens PEQDB's normal results/downloads screen and applies its finalized combined filters. **Edit circle** takes you back to the editable position. the separate correction and preference filters are kept for the component switches.
5. **Save** is the manual save button. give it a name and it saves an entry in the app, plus a folder under **Internal storage → Download → PEQDB Live**. saving from the circle gets the real PEQDB result without leaving the circle; saving from the results screen uses that result.

## what gets saved

all eight requested exports come from PEQDB's actual result:

- `10-band.txt`, `15-band.txt`, `Wavelet.txt`, `Poweramp.json`
- `Diffuse-field.txt`, `Your-EQ-target.txt`, `Original-response.txt`, `Equalized-response.txt`

there's also `profile.json` with the app state + result, and `manifest.json`. so **10 files per save**. the curve files contain the site's frequency/amplitude pairs.

the exports contain the full PEQDB result. Correction/Preference switch states are saved separately for playback in this app. master pause and output bypass don't change the exported EQ.

**Saved EQs** has search, load, edit circle, rename, duplicate, open exported files, and move to Trash. Trash has Restore. renaming changes the library name; the old export folder keeps its name. duplicate makes a separate entry and folder. Trash keeps the exported files, and the current audio keeps its loaded filters. output rules using a trashed save go back to last-used behavior.

loading a save applies its stored filters locally, then restores the site view. saved playback works without the site; editing the circle and generating new exports need a working connection. if Android can't open an export folder directly, the app shows its location so you can open it in My Files.

moving the circle also saves the current output's last setting automatically. that doesn't add library entries or export files. **Save** does that.

## background EQ and different outputs

**Keep EQ running in background** is on by default. the EQ runs in a foreground service, independently of the web view. closing the UI keeps it running with that option on. turning it off stops the service when the app leaves the foreground. the notification can pause/resume the master EQ.

**Outputs** lets you turn EQ on/off per output and choose **Last used on this output** or a named saved EQ. picking a named EQ applies it immediately on the current output, and again when that output becomes active. phone speaker EQ defaults to off. the top switch is a separate master pause.

outputs are identified by name, so renaming a Bluetooth device can create a new output profile.

**Start automatically after reboot** is optional and off by default. recovery after an app update was tested with Spotify in the foreground. an actual reboot wasn't tested; this Samsung build rejects synthetic boot broadcasts. force-stop and Samsung's background restrictions can still stop automatic operation. after a force-stop, open the app again. startup errors supplied by Android show up in Settings.

the default DSP mode attaches to individual media sessions. playback callbacks and polling find active players; active polling is every three seconds, with less frequent polling while idle. the website doesn't create a silent audio track. global mode is also available under **Settings → Audio engine and limitations → DSP mode**, but coverage depends on the phone and route.

## correction, clipping, and limitations

all supplied PEQDB filters are kept. the tested profiles have **12 headphone-correction filters + 3 circle-preference filters**. the response calculation uses the same peaking and shelving equations as the inspected site.

Android's DynamicsProcessing implementation on this phone accepted at most **128 bands per EQ stage**. the app maps the complete combined magnitude response onto those bands. biquad phase isn't preserved, and low bass, narrow filters, transitions, and behavior near Nyquist can differ. there's no measured maximum approximation error. this is also labeled in the app.

headroom updates with the EQ: the preamp is the negative sampled maximum boost, with another 0.7 dB of attenuation. **there's no true-peak or brickwall limiter.** this accounts for the app's modeled EQ, not unknown Samsung/Qudelix EQ, intersample peaks, codec behavior, or the entire playback chain. it doesn't guarantee clipping can never happen.

for Buds4 Pro, the selected measurement is **DHRME / SSC / ANC Max / EQ Balanced**. use Samsung's Balanced EQ and ANC maximum to match it. i had a custom Samsung EQ enabled during the original tests, so the audible changes and digital output checks still count, but they don't prove the acoustic correction matches that reference.

Qudelix was tested with **Crinear Project Monolith / Super Review**. it works as a Bluetooth DAC here; the app doesn't program its hardware PEQ. existing Qudelix or Samsung EQ can stack with this. applying the same correction in both places doubles it.

the inspected Android routes used 48 kHz for the Buds and 44.1 kHz for Qudelix, and the DSP mapping follows the output rate. the requested 85.333 ms processing duration gives an estimated 4096-point FFT window: 85.33 ms at 48 kHz or 92.88 ms at 44.1 kHz. end-to-end latency wasn't measured.

the verified path is **Spotify → Android session DSP → Bluetooth A2DP → headphones**. other devices using a processable route may work, but this doesn't verify every app, codec, calls, alarms, USB, LE Audio, or direct/offloaded playback. just seeing an enabled effect isn't proof that audio went through it.

PEQDB's per-song loudness matching isn't implemented. the app doesn't inspect or upload Spotify audio. 3-Square, the L/R balancer, Studio, and speaker calibration are also outside this bridge's scope.

the adapter checks the inspected site's script hash and patch markers. if the site changes, the web integration stops with a visible error until it's reviewed. the native service can keep using saved filters. the APK doesn't bundle PEQDB's site, model, or headphone database.

## building and installing

phone: Android 10 or newer. build machine: Linux, a Java runtime with `keytool`, Python 3, Node.js, `zip`, and ADB. the build uses Eclipse JDT and the official Android SDK tools, kept locally in `.tools/`.

```bash
python3 scripts/setup-sdk.py
python3 scripts/fetch-reference.py
bash scripts/test.sh
bash build.sh
adb devices -l
ANDROID_SERIAL=YOUR_PHONE_SERIAL bash scripts/install.sh
```

the APK builds to `dist/peqdb-live.apk`; package name is `app.peqdblive`. downloaded tools, build output, APKs, and signing keys are kept out of git. downloads are checksum-checked. **keep your local `.tools/development.keystore` if you want future builds to update the existing install.** a fresh checkout creates a different signing key unless you restore yours.

the install script grants `DUMP` for local media-session discovery and notification permission. normal audio processing uses `MODIFY_AUDIO_SETTINGS`. there's no microphone permission, phone root, bootloader change, Spotify patch, or Qudelix firmware change. this 0.2-library build has WebView debugging enabled for ADB checks. the JSON library downloaded by the tests is only a test dependency.

## checking real audio output

[saved test results](TEST_RESULTS.md) and [verification data](verification/) include downstream Spotify measurements. the ADB helper saves aggregate spectrum and RMS/peak statistics, not music PCM.

```bash
export ANDROID_SERIAL=YOUR_PHONE_SERIAL
bash scripts/build-probe.sh
# use this app's current WebView process ID
adb forward tcp:9223 localabstract:webview_devtools_remote_APP_PID
python3 scripts/verify-spotify.py device-name
python3 scripts/summarize-measurements.py buds qudelix-final
```

run the comparison in circle mode. it seeks Spotify to 45 seconds and repeats an eight-second passage with different circle/component settings, then returns both components to on. it changes the circle during the test, so save your tuning first.

on this phone, the output-mix Visualizer sits before a global EQ. the tested setup uses **session DSP**, which puts that meter downstream of the EQ and before Bluetooth encoding. a meter placed before the effect can't prove what the EQ did.

## references

- [PEQDB](https://peqdb.com/)
- [Android DynamicsProcessing](https://developer.android.com/reference/android/media/audiofx/DynamicsProcessing) and [EqBand](https://developer.android.com/reference/android/media/audiofx/DynamicsProcessing.EqBand)
- [AOSP frequency-domain implementation](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/libeffects/dynamicsproc/dsp/DPFrequency.cpp)

this is an unofficial personal project, not an official PEQDB, Samsung, Spotify, or Qudelix app.
