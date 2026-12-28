# MY MuSiC 3D 🎧 — Futuristic 3D Android Music Player

Kotlin • Jetpack Compose • Media3/ExoPlayer • OpenGL ES 2.0 • Room • Lottie • MediaSession

## GitHub দিয়ে APK বানানোর ধাপ
1. GitHub-এ নতুন repository খুলুন (যেমন `MyMusic3D`).
2. এই zip এক্সট্রাক্ট করে সব ফাইল (`.github` ফোল্ডারসহ) repository-তে আপলোড/push করুন।
3. **Actions** ট্যাব → *Build MY MuSiC 3D APK* → (অটো চলবে, না চললে *Run workflow*)।
4. শেষ হলে রান পেজের নিচে **Artifacts → MyMusic3D-APK** ডাউনলোড করুন; ভেতরে debug ও release APK থাকবে।
5. ফোনে APK install করে প্রথমবার Music + Mic (visualizer) + Notification permission দিন।

## ফিচার
- 3D Home: ভাসমান reflective album cover ring, গান অনুযায়ী pulse, dynamic gradient, glass UI, spectrum visualizer
- Now Playing: ঘুরন্ত 3D vinyl + tonearm (label-এ album art), 3D play button + circular progress, synced lyrics
- Lyrics: গানের পাশে একই নামে `.lrc` ফাইল রাখুন (যেমন `song.mp3` + `song.lrc`)
- Equalizer: 10-band UI, Bass Boost, Virtualizer, Reverb, built-in + custom presets
- Library: Songs (search+sort), Albums, Artists, Folders, Playlists, Recent, Favorites
- Queue, Sleep timer, Mini player, 5টি theme (Album Auto সহ), Shuffle/Repeat
- Background playback, lock screen/notification/headphone controls, audio focus

## ফাইল ম্যাপ
- `gl/SceneRenderer.kt` — সব OpenGL 3D দৃশ্য
- `playback/` — AppPlayer, PlaybackService (MediaSession), PlayerViewModel
- `audio/AudioFx.kt` — EQ/Bass/Virtualizer/Reverb/Visualizer
- `data/` — MediaStore scan, Room DB, artwork, lyrics
- `ui/` — Compose screens

## নোট
- Release APK এখানে debug key দিয়ে sign করা (সরাসরি install হয়)। Play Store-এর জন্য নিজের keystore লাগবে।
- Hardware EQ-তে সাধারণত ৫টি band থাকে; ১০টি slider সেগুলোতে interpolate হয়।
- Gradle wrapper লাগে না — workflow `gradle 8.9` নিজেই সেটআপ করে।

## v1.1 নতুন
- 3D circular spectrum bars + floating glow particles + screen crossfade
- Lyrics: "Load .lrc" দিয়ে নিজে ফাইল বাছাই; Now Playing-এর lyrics কার্ডে ট্যাপ করলে fullscreen lyrics (লাইনে ট্যাপ করলে সেখানে seek)
- গানের মেনু (⋮): Edit info (শুধু অ্যাপে নাম বদল), Hide from library, Delete from device (Android 11+)
- Home screen widget (prev / play-pause / next)
- Settings → Backup / Restore (playlist, favorites, hidden, tags, lyrics link, EQ presets)

## v1.2
- নতুন অ্যাপ আইকন (REZWAN artwork) + permission স্ক্রিনে লোগো
- অ্যাপ আবার খুললে শেষ queue/গান/সময় থেকে প্রস্তুত (pause অবস্থায়, Play চাপলেই চলবে)
- Home ও Now Playing-এ Previous / Next গানের কার্ড
- Library খুললে চলতি গানে স্ক্রল + "◎ Now playing" বাটন
- Neon glass UI, gradient শিরোনাম, 3D tilt কার্ড, pulsing 3D play button, নতুন ২টি থিম

## v1.3
- Home background: floating album ring-এর জায়গায় আপনার ছবি ঘুরন্ত 3D hologram (scanline, glitch, চলমান আলো, ghost layer, energy ring) + "Developed by Md. Rezwanul Islam"
- ছবি বদলাতে: `app/src/main/res/drawable-nodpi/holo.jpg` replace করুন (1024x1024 ভালো)

## v1.4
- Hologram ছবি এখন স্থির; plate থেকে আলোর রশ্মি উঠে শরীরের চারপাশে ঘোরে (দুই স্তর, উল্টো দিকে), উঠন্ত scan ring, plate-এ glow ও energy ring

## v1.5
- Settings → Hologram photo: যেকোনো ছবি বেছে "Auto hologram" চাপুন — অ্যাপ মানুষটিকে আলাদা করে (ML Kit, অফলাইনে) একই নীল hologram design বানায়
- "Use image as is": তৈরি করা hologram ছবি যেমন আছে তেমন বসায়; plate-এর নাম বদলানো ও default ছবিতে ফেরা যায়

## v1.6
- Home: compact layout, Repeat song shortcut, credit under the photo (frosted panel), hologram back to rotating-photo + rings
- Library: bigger rotating hologram in the background
- EQ tab -> Settings (Equalizer, Song library filters, Themes, Hologram photo, Backup)
- Song library filters: minimum duration, hide recorded audio, hide WhatsApp/chat voice notes
- Every page: "Developed by Md. Rezwanul Islam" + "Continuous Playing Time" at top right

## v1.7 — Sound & Clean Holographic Edition

- **BOOM Bass:** independent on/off and 0–100% intensity with Deep, Punch and BOOM presets. The bass target adds up to a 12 dB *relative* low-frequency emphasis (31–62 Hz) with a gradual roll-off; the actual curve is mapped to device EQ bands and combined with native BassBoost when supported. EQ headroom offsets positive gains and adds a reserve; it is not a guarantee against clipping at the hardware output.
- **3D Sound:** independent native Android virtual surround with width control where adjustable; fixed-strength virtualizers can also be enabled. BOOM Bass and 3D Sound can run together. The Audio Lab reports session effect availability/enabled state; speaker/headphone routing and the audio driver determine the audible result.
- **Pure Audio:** disables the app's EQ, BassBoost, Virtualizer and Reverb without deleting settings. Re-enable effects to restore the previous configuration. Files are decoded directly via Media3; 32-bit floating-point PCM output is requested on Android 10+ where supported, with standard output on older devices. This is not a conversion of MP3 to lossless and does not guarantee bit-perfect hardware output. High-resolution output, native effects, Bluetooth codecs, source codec support and sample-rate conversion depend on Android, the decoder and the output route.
- **Source detail:** Now Playing reports the selected source codec, sample rate and channel count if known; only recognized lossless source codecs / raw PCM receive a lossless or uncompressed source label. This is not an actual DAC output meter.
- **Cleaner 3D UI:** keeps the developer hologram and rotating vinyl, but removes duplicate track cards and the overlapping legacy credit, replaces the home controls with a compact player and quick audio controls, simplifies the bottom navigation and keeps other pages on a calmer dark glass background. Lyrics, repeat, shuffle, previous/next, queue, timer, themes, library and backup remain accessible.
- **Performance:** reduced glow/particle counts and background motion; GL rendering is limited to approximately 30 fps when Home or Now Playing is visible/resumed. EQ, library and settings use a static background.
- Existing music library, Room database, application ID and preferences are preserved. Old bass/virtualizer values migrate to the new independent switches; backups include the added switches.

### Deploy / test
Read this file from the extracted project directory, then upload **the contents of MyMusic3D** to the existing repository root (including hidden .github). GitHub Actions now runs the SoundProfile unit tests before generating APKs. Install only an APK signed with the same key as the installed version for an in-place update. Back up app data before changing APK signatures; the ZIP does not include a new signing key.

Suggested device checks:
1. Play a local FLAC or WAV and a local MP3; confirm accurate source details and no playback interruption.
2. With headphones, try Deep, Punch and BOOM at moderate volume; confirm intensity changes and switch off. Repeat with 3D Sound; if unsupported, the UI reports it rather than claiming it is active.
3. Enable Pure Audio, then turn it off; verify previous effects return. Test both options after restart, background/lock-screen playback and backup/restore.
4. Inspect Home and Now Playing on small screens, open Lyrics, Queue, Library and Settings; confirm no overlay text blocks controls.
5. Check high-resolution tracks and Bluetooth/wired routing on actual devices. Android's mixer and connection may change the final signal even in Pure Audio.

The source archive was checked for structure and file integrity. The Android SDK/Gradle and a physical device are not available in the editing environment, so compilation, effect audibility, rendering and real output precision must be verified via GitHub Actions and device testing.

## v1.7.1 — Green Developer Credit
- Shared top-right developer credit on all main player screens: two lines, fixed luminous green, bold name, subtle soft green glow.
- Removed the old footer credit and duplicate Home title row to avoid overlap; played time is retained below the app title. Library remains available through the bottom navigation. Audio engine and existing V1.7 features unchanged.
- Source ZIP and structure verified; Android APK compilation/device preview not available locally.

## v1.8 — Prism Holographic + Clean Sound Edition
- Colorful prismatic glassmorphism: translucent colored surfaces, soft dual-tone highlights, reflective inner bevels, gradient rims, theme-aware aurora backgrounds, tinted navigation, album frames and distinct color-coded audio cards (amber bass, violet surround, mint Pure Audio/Comfort).
- Existing 3D hologram has a glowing pedestal and two slow colored rings; the rotating vinyl has a baked prismatic rim and light halo. The beat-related spectrum remains visual only. No sound is generated by the animation. Rendering still uses the previous approximately 30 fps cap, Home / Playing only; other screens use size/theme-cached static gradients (no expensive live backdrop blur).
- Green two-line developer credit stays in the header, and controls retain their compact layout.
- **Sound:** default Pure Audio on clean install and when upgrading from an older audio profile. One-time migration saves any previously active non-flat EQ as a separate "Previous EQ" preset and keeps existing named presets. Manual choices in v1.8 are persisted. Existing older backup imports undergo the same migration.
- Comfort preset is accessible in Audio Lab: mild low-end shaping and gentle upper-treble reduction, with bass and spatial effect switches off.
- Removed artificial reverb entirely. No automatic loudness boost, EQ/BassBoost stacking, or fixed-strength virtualizer activation. BOOM remains optional (moderate default and bounded relative EQ curve); native BassBoost is an adjustable-only fallback with a conservative strength ceiling. Optional 3D width is also capped at a moderated platform strength. The hardware EQ is still mapped with gain headroom. Pure Audio bypasses all of the app's playback effects (FFT visualization remains read-only).
- Original Media3 playback, codec handling, source information, queue/library, backup and high-resolution PCM request are unchanged. Audible effect strength and final output precision still depend on the device and output path. Comfort settings cannot guarantee prevention of headaches or listening fatigue.
- In GitHub Actions, the audio profile unit suite verifies the curve, headroom, bounded native strengths and fallback selection. Locally verified source structure, preserved assets and ZIP integrity; Android compilation, visual rendering and audible output still need device testing.

## V1.9 Classic Holographic Edition
Restores classic Home/Playing layouts, multicolor navigation, translucent neon glass and classic OpenGL scene. Keeps V1.8 audio engine, quick sound controls, source format and Audio Lab. Fast hologram flicker remains disabled; 30 fps scheduling retained. Android build/device verification pending.

## V2.0 — Refined Prism & Signature Sound
- Preserves the V1.9 Home, Playing, Library, navigation, Settings, and green glowing developer credit. Refined colored glass panel bevels and controlled highlights; bright selected controls, active track, queue and navigation. The existing OpenGL vinyl and hologram have calmer lighting, less visual noise, and steadier rotation.
- Audio Lab: presets are visible without opening the manual EQ. Selecting one enables its equalizer immediately; BOOM and 3D remain independent. Comfort clears both optional effects. Pure Audio bypasses app EQ and effects, retaining the settings for later.
- Thirteen built-in profiles (including Hip-Hop, Acoustic and Bangla Folk). Distinct ten-band target shapes map to actual device bands. BOOM reaches up to 12 dB **relative** sub-bass emphasis at the target frequencies. Headroom adapts to the device's EQ limits; the app does not deliberately stack native BassBoost and EQ. Adjustable native effects remain dependent on the audio session/device. Fixed-strength native effects are skipped.
- 3D Sound: Natural/Wide/Immersive levels, with native binaural mode for recognized compatible headphone routes and automatic adaptation for other routes. App virtualizer is skipped when the OS spatializer is available and enabled, to avoid intentional double spatial processing. This is stereo virtualization, not original multichannel remastering or head tracking.
- Audio quality: local FLAC/ALAC/PCM metadata is labelled as source quality; float PCM requested on supported devices. Audio Lab reports anticipated media route on Android 13+ or connection information on older versions. TWS transmission, final codec/rate/bit depth and bit-perfect playback depend on OS, phone, earbuds and source. The app cannot force lossless Bluetooth or turn lossy files into lossless originals. Engaged sound effects intentionally alter the decoded signal.
- Installation: application ID unchanged; version code 6. Run the repository's existing CI workflow to build and run JUnit tests. Physical headset listening, rendering and codec negotiation must be verified on an actual Android device.

## V2.1 — Unified Holographic Player
- Single Home player replaces the separate Playing destination. The top-right green header is now the only developer credit; the redundant hologram credit is removed. All existing tools remain accessible: source format, album/artist, seekable playback with elapsed and duration times, playback controls, repeat modes, shuffle, favorite, song actions, prior/next track previews, lyrics, queue, sleep timer, Audio Lab and recent tracks.
- Home switches between the original developer hologram and the rotating album vinyl. OpenGL clips its objects to the measured Home visual region and the controls can scroll separately on small screens. Three bottom tabs (Home, Library, Settings); all mini-player taps and lyric/queue back actions lead to Home.
- Library search and filter apply to tracks in all categories and inside collection details. File-extension type, track duration, favorite-only and order options combine; active filters can be removed individually or all at once. Play all / shuffle / track taps use the filtered list. Default order preserves the order of playlists and recent history. Filename extensions are not a claim about decoder codec. New unit tests cover combined filters, edge cases, extension parsing and sequence order.
- Refined prismatic glass depth, gradient lighting, selected navigation, track rows, lyrics, queue, album tiles and filter controls. No new media, no changes to V2.0 sound profiles, Android permissions, app ID or signing.
- Version code 7. Existing GitHub Actions build remains the APK and JUnit gate. Actual OpenGL rendering, seeking and filtering must be verified on Android after deployment.

## V2.2 — Split Home / Single-Screen Dashboard
- Home has a bounded, weighted layout without vertical or horizontal page scrolling. The upper area is split: hologram/vinyl on the left, BOOM Bass, 3D Sound, Pure Audio and Equalizer on the right.
- The GL viewport is measured only inside the left visual area. Both visual modes and all previous audio controls remain available.
- Compact now-playing details, seek/times, playback, favorite/menu, previous/next, lyrics, queue, sleep and recent preview fit the portrait dashboard. Two recent tracks are displayed directly; tap Recent for the complete list (including shuffle-all) in a dialog.
- Layout proportions adapt to the available Home height. The V2.1 audio engine, filters, header credit, app ID and signing remain unchanged. Version code 8; physical-device rendering/build verification remains the deployment check.

## V2.2.1 — Kotlin build hotfix
- Fixes the reported compileDebugKotlin and compileReleaseKotlin error at Screens1.kt:259. The Home height and derived spectrum visibility are captured in the outer BoxWithConstraints scope, before nested Column/Row/Glass scopes.
- No visual design, playback, EQ, filters, data storage, permissions or signing changes.
- Version code 9. Re-run the existing GitHub Actions build.

## V2.3 — Visual & Playback Refinement
- Distinct, immediate Home visual mode switching: enlarged hologram portrait with gentle yaw (never edge-on), versus a dark 3D turntable, spinning black vinyl, visible groove highlights, larger album label and tonearm. Scene remains clipped to its original left-hand box.
- Recent moved above Lyrics / Queue / Sleep. Five most recent tracks appear as individual artwork-and-title tiles when available, with the full history still accessible from the Recent heading. The dashboard stays bounded and does not scroll.
- Repeat button cycles Off → All → 1 → Off, with the current mode printed on the button and no popup. Shuffle is a direct highlighted toggle and does not start playback by itself. First start after the upgrade (or fresh install) sets Repeat All and Shuffle Off; subsequent explicit choices are saved. Play with an empty queue respects shuffle.
- Library/current-song rows have a bright cyan edge, contrasting glass surface and current-track indicator. Existing audio profiles, application ID, developer credit, original assets, filters, permissions and signing configuration are retained.
- Version code 10. Source and archive integrity checks completed; Android build and on-device visual/playback verification remain required.
