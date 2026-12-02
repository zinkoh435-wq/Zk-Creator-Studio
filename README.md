# ZK Creator Studio Pro — Android V0.1 source
Open this folder in Android Studio (JDK 17, Android SDK 35, Gradle 8.9). Sync Gradle, then Build > Build APK(s). No Gradle wrapper is included; use Android Studio's Gradle distribution or installed Gradle 8.9 (`gradle :app:assembleDebug`). APK output: app/build/outputs/apk/debug/app-debug.apk.

Implemented source: native Android UI, gallery preview, three Gemini key slots and one FAL slot encrypted with Android Keystore, Gemini text-to-Burmese recap, Android system TTS preview (requires installed Burmese voice), original-ratio MP4 keyframe splitter, script save. Outputs are in app-specific external storage, not public Gallery. Gemini requests send entered text to Google. FAL key is stored only. No ads or app-level quotas. Invalid credential fallback; no quota bypass.

Not implemented: Edge TTS, FAL generation, video-to-script analysis, subtitles, dubbing, smart sync, ratio conversion, blur, overlays, story and Dhamma studios, public gallery export. No Android SDK/Gradle in creation environment; source has not been compiled or device-tested. Use test videos you own. Splitter requires muxer-compatible audio/video codecs and cuts at keyframes, not speech pauses; long files may take time and app must remain open. Do not use real keys until you have reviewed and built the code yourself.

## V0.2 additions (not Android-build tested)
- Gemini inline video recap, maximum 12 MiB raw clip; larger clips need Files API in a future version.
- Estimated SRT export via Android document picker; not speech-aligned.
- Android installed TTS audio file export; Burmese voice depends on device engine. Not Edge TTS.
- FAL FLUX Schnell image generation, saved in app-specific storage; charges may apply.
- Existing key storage and splitter retained. No quota bypass.
- Pending: Edge TTS, full-length video upload, smart sync, video effects, final dubbing render, story assembly, Dhamma studio, APK/device testing.

## V0.3 experimental render module
Media3 Transformer 1.5.1 source integration: local H.264/AAC MP4 export, optional replacement narration from imported audio or generated Android TTS, fit-to-frame aspect ratio and mirror. Export via Android document picker. Audio starts at zero; unequal lengths may extend the composition. No scene-level sync, burned subtitles, Edge TTS or blur yet. Keep app open during rendering. Android SDK/Gradle unavailable in authoring environment: compilation and device testing are pending. GitHub Actions workflow can build after uploading the project root to a repository.
