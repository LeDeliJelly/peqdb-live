# PEQDB Live verification — 2026-11-11

The app changes Spotify's digital output on both tested Bluetooth routes. All 12 PEQDB headphone-correction filters remain identical while the 3 Neural Circle preference filters change. The user confirmed hearing circle changes on both devices and confirmed the Buds test after being asked about both circle and Correction controls.

This establishes functional processing and route support. It does not certify an exact acoustic headphone response or a universally clip-free signal chain.

## Devices and paths

| Phone / output | Active path | Android mixer | PEQDB selection |
| --- | --- | --- | --- |
| Samsung S25 Edge SM-S937U1, Android 17 / Galaxy Buds4 Pro | Bluetooth A2DP, Samsung SSC | 48,000 Hz | SAMSUNG GALAXY BUDS4 PRO / DHRME / Codec SSC, ANC Max, EQ Balanced |
| Same phone / Qudelix 5K + Crinear Project Monolith | Bluetooth A2DP, LDAC | 44,100 Hz | CRINEAR PROJECT MONOLITH / Super Review |

The Qudelix is used as a Bluetooth DAC. The app applies EQ inside Android before encoding audio for Bluetooth. It does not write hardware PEQ coefficients into Qudelix.

**Samsung custom EQ disclosure:** after the tests, the user reported that a custom Samsung/Buds EQ had been enabled throughout. That additional curve was not part of PEQDB's reference measurement or this app's headroom model. The audible-change and digital-routing results remain valid, but the Buds' acoustic tonal correction was not verified against the Balanced reference. Select Samsung's Balanced EQ and ANC maximum to match the chosen PEQDB measurement. No code rebuild is needed. Hardware-side EQ is outside the digital measurement point; its storage and processing location were not independently inspected.

## Original audio verification (0.1)

The following six-setting comparison was recorded before the library upgrade. The 0.2 checks below exercise the new results, library and output-rule paths on the same devices.

## Method

Spotify was left playing. For each device, an ADB-only test helper sought the same track to 45 seconds and gathered eight seconds of output spectrum and peak/RMS statistics at each setting:

1. Circle center, both filter groups enabled.
2. Circle at x=1.2, y=0, both groups enabled.
3. Correction only.
4. Preference only.
5. Both groups disabled.
6. Return to the reference setting.

The test asserts that correction parameters are byte-for-byte equal between positions 1 and 2, while the preference parameters differ. Each capture contains 80 successful spectrum polls. The helper stores aggregate spectral power and RMS levels; it does not record or save music PCM.

AudioFlinger inspection established the processing order. On this phone the output-mix Visualizer is inserted **before a global DynamicsProcessing effect**, so it cannot validate the result of global EQ. The validated configuration instead attaches DynamicsProcessing to Spotify's audio session. The output-mix Visualizer is then downstream of Spotify's session DSP and upstream of Bluetooth encoding. The app's global DSP was disabled throughout the measured comparisons.

The effect chain carrying Spotify was active and enabled on the Bluetooth output, at 48 kHz for the Buds and 44.1 kHz for Qudelix. Bluetooth state inspection confirmed SSC and LDAC respectively.

## Results

| Check | Buds4 Pro | Qudelix / Project Monolith |
| --- | --- | --- |
| Combined correction + preference | 12 + 3 filters | 12 + 3 filters |
| Correction unchanged when circle moves | Passed | Passed |
| Preference changes when circle moves | Passed | Passed |
| Different downstream Spotify spectrum | Passed | Passed |
| Correction-only vs preference-only vs bypass | Distinct measured outputs | Distinct measured outputs |
| Reference/repeat RMS difference | −0.0118 dB | −0.0049 dB |
| Example circle-induced band change | −1.50 dB at 300 Hz–1 kHz | −1.77 dB at 50–300 Hz; +1.24 dB at 1–3 kHz |
| Audible circle change | Confirmed by user | Confirmed by user |

The repeated passage and finite 8-bit Visualizer FFT introduce variation in individual frequency bands. In the reference repeats the largest observed band differences were approximately 0.48 dB for the Buds and 0.53 dB for Qudelix. These measurements show signal changes; they are not precision acoustic response measurements or a quantified fidelity certification.

The complete per-setting filter and meter JSON files are in [verification](verification/). The consolidated numbers are in [summary.json](verification/summary.json), with a [comparison chart](verification/spotify-output-checks.png).

On returning from Qudelix to the Buds, the final build selected the Buds profile and returned to 48 kHz. A stable saved-profile reload reproduced the correction parameters, preference parameters, headphone/source selection, circle coordinates, rotation, and mirroring exactly. With Spotify in the foreground and PEQDB Live in the background, a further five-second downstream measurement had 50 successful polls and nonzero signal, with the session DSP still active. Evidence: `buds-stable-restored-state.json` and `buds-background-meter.json` in `verification/`.

## Fidelity and clipping limits

The bridge passes all supplied correction and preference filters into its response calculation. An independent test compared 600 randomized coefficient sets against the actual inspected PEQDB site's peaking and shelving functions. Maximum absolute coefficient difference was **1.78 × 10⁻¹⁵**. Additional checks cover filter-group retention, route binding, bypass, unsupported grouping rejection, and the adapted Neural Circle inference path.

The native playback engine uses **128 frequency bands**, the maximum accepted per EQ stage by this phone's standard DynamicsProcessing implementation. A 512-band probe was rejected by the platform; the app reports the 128-band approximation explicitly. Full combined magnitude response is mapped to those bands. This does not preserve the site's biquad phase response, and low bass or narrow filters can differ. The output tests do not establish a maximum frequency-response approximation error.

The requested processing duration is 85.333 ms. The code estimates a 4096-sample FFT window on these routes: 85.33 ms at 48 kHz and 92.88 ms at 44.1 kHz. These are processing-window estimates, not measured end-to-end latency.

The preamp is recomputed from the combined curve's sampled maximum boost with another 0.7 dB of attenuation. It reserves digital headroom for this app's modeled EQ. There is **no true-peak or brickwall limiter**. The sampled maximum is finite-resolution; transient/intersample peaks, codec behavior, external EQ, and headphone/DAC DSP or amplification are not covered by a whole-chain clipping guarantee. Samsung custom EQ was disclosed only after the functional tests. The Project Monolith profile's underlying Qudelix hardware-EQ settings were not independently inspected.

## Scope and retained limitations

- Verified media source: Spotify. Other apps using processable media sessions are expected to work, but each app/route needs checking.
- Verified Bluetooth paths: A2DP/SSC and A2DP/LDAC. Bluetooth LE Audio, calls/SCO, USB playback, exclusive/direct/offloaded paths, and other codecs were not separately certified.
- Media-session discovery uses the ADB-granted DUMP permission and polls every three seconds. Starting a new player can therefore have a detection delay.
- PEQDB per-song loudness matching is omitted. Its 3-Square, speaker calibration, Studio, and L/R balancing tools are outside this bridge's supported scope.
- Settings are saved by output name. Renaming devices can create a new profile. Version 0.2 adds optional startup after reboot, disabled by default. Actual reboot startup remains unverified; app-replacement recovery was tested. OEM background-process management can affect persistence.
- Website changes deliberately block the adapter until it is reviewed. Saved native EQ remains available.
- The APK is a local testing build with WebView debugging enabled. No phone root, bootloader change, Spotify patch, microphone permission, or firmware modification was used.

## Library and output controls verification (0.2)

- **Finalize:** the original PEQDB results screen appeared with the 10/15-band, Wavelet/Poweramp and response downloads. Native playback used its actual finalized 15-filter result while retaining the 12/3 component groups. Edit circle restored the editable coordinates.
- **Manual Save:** saving from the live circle left it editable. Both circle and finalized saves created a private reloadable library entry and 10 actual public files under `Download/PEQDB Live/`.
- **Export integrity:** six folders were pulled from the phone. Every 10-band, 15-band, Wavelet and Poweramp export exactly matched the captured PEQDB result text. All 384 frequency/amplitude pairs matched in each of the four response curves. Both headphone models were covered. See [device-export-validation.json](verification/v02/device-export-validation.json).
- **Library management:** load, rename, duplicate, Trash, Restore and a search for Monolith were exercised on the phone. Open exported files opened the actual Qudelix export folder in Android’s file browser; an exact-path fallback is also provided. Rename preserves the original public folder name; Trash preserves all exports and supports recovery. Three temporary QA entries were subsequently moved to Trash.
- **Original downloads:** the actual Finalize screen’s Download 10-Band EQ button wrote a public individual export whose contents exactly matched PEQDB’s result.
- **Final installed-build audio regression:** all six Spotify settings were measured again on the Buds, with 80 successful downstream polls per setting. Correction remained identical while the circle changed preference. The 50–300 Hz band changed by +1.19 dB after circle movement, versus −0.44 dB on the reference repeat; repeat RMS differed by −0.0433 dB. Correction-only, preference-only and bypass produced distinct spectra. The bypass status correctly reported both components bypassed. The original pre-test Buds circle/filter state was restored afterward. See [final-buds-audio-summary.json](verification/v02/final-buds-audio-summary.json).
- **Output bypass:** Buds playback was measured after session DSP with the output rule off and on. The same Spotify passage measured −18.1288 dB RMS bypassed and −23.5136 dB RMS enabled. This is evidence of signal processing, not a loudness target or acoustic response measurement.
- **Named Qudelix load:** selecting `Qudelix - Project Monolith` activated the saved 12 correction and 3 preference filters at 44.1 kHz on Spotify session 6129. A downstream five-second capture produced 50 successful polls and nonzero output.
- **Automatic return to Buds:** after the user switched outputs, the Buds named result was selected automatically, the finalized 15-filter result was restored and mapping returned to 48 kHz. A downstream five-second capture again produced 50 successful polls. See [buds-named-autoswitch-state.json](verification/v02/buds-named-autoswitch-state.json).
- **Persistence:** a real APK replacement recovered the foreground EQ service while Spotify was foreground and the startup option was enabled. A subsequent update preserved the entire saved library. Synthetic boot broadcasts were rejected by Samsung; an actual phone reboot was not performed. Startup was returned to its default off setting.
- **Host checks:** 600 original-site coefficient comparisons, correction/preference grouping and bypass, finalized-result application, all eight actual exports, adapted circle inference and all 21 strict patch markers passed. See [host-tests.txt](verification/v02/host-tests.txt).

The temporary named reconnect rules were returned to **Last used on this output** after testing. Bluetooth EQ remains enabled; the phone speaker rule is disabled. Background service operation remains enabled. Saved playback is local; website rendering/editing and generation of new exports require PEQDB availability. Library/index and diagnostic writes use atomic replacement.

The 128-band approximation and clipping limitations described above continue to apply. The library upgrade does not program Qudelix hardware EQ or measure Samsung's device-side EQ. Evidence for the 0.2 checks is in [verification/v02](verification/v02/).

## Artifacts

- local APK build: `dist/peqdb-live.apk` (build output, kept out of git)
- SHA-256: `fd82f22ac7d30831e27b843989dc00397fa111e537c0663ad3f72983cc453be7`
- local archived 0.1 audio-tested build: `dist/peqdb-live-v0.1-tested.apk` (also kept out of git).
- Android package: `app.peqdblive`.
- Build, install, test instructions, and primary technical sources: [README.md](README.md).
