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
