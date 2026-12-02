# APTV Ultimate — Project status

- Application ID: `com.aptv.app`
- Version: `2.1.0` (versionCode 3)
- Main branch: `main`
- Minimum Android: API 23
- Target Android: API 36
- Compile SDK: 37

## Implemented foundation

- Kotlin / Jetpack Compose application.
- Embedded WebView browser with address/search, back/forward, reload and local home.
- Detection of exposed HLS, DASH, MP4, WebM, M4V and MOV media URLs.
- Media3 / ExoPlayer playback for supported streams.
- Local browsing history and favorites.
- Playback profiles, buffering configuration and diagnostics export.
- Playback service and Picture-in-Picture support.
- GitHub Actions workflow for Android APK builds.

## Security work in 2.1.0

- Cleartext HTTP traffic disabled at application level.
- Mixed HTTP content blocked inside HTTPS pages.
- WebView Safe Browsing enabled on Android 8.0+.
- History/favorites now accept only explicit HTTP or HTTPS URLs.

## Roadmap — not yet implemented or not yet verified

- More robust stream detection across dynamic websites.
- Automated validation of candidate stream URLs and clearer failure reasons.
- Playback recovery and adaptive buffering based on measured network conditions.
- Full Android TV remote-navigation and large-screen testing.
- Picture-in-Picture lifecycle and device compatibility tests.
- Google Cast integration.
- Automated UI, unit and instrumentation tests.
- Accessibility, localization and release signing/release publication workflow.

## Known limitations

Media detection depends on how websites expose their media. Some sites use encrypted manifests, DRM, authentication, expiring URLs, custom players or access restrictions. APTV does not bypass DRM, authentication or provider restrictions. An exposed URL is not necessarily a playable stream.

## Release checklist

- [ ] Verify the GitHub Actions build succeeds on the current commit.
- [ ] Test navigation and playback on a physical Android phone.
- [ ] Test HLS and DASH streams that the user is authorized to play.
- [ ] Test pause/resume, screen rotation, background playback and PiP.
- [ ] Confirm the existing signing key is used for upgrade-compatible APKs.
- [ ] Publish a tagged release and attach the tested APK.