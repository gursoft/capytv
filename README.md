# CapyTV

Android ve iOS için IPTV oynatıcısı. Kotlin Multiplatform + Compose Multiplatform.

- `composeApp/src/commonMain`: bütün ekranlar, listeler (Xtream, M3U, dosya, portal), yayın akışı, kayıt
- `composeApp/src/androidMain`: ExoPlayer ve Android işleri
- `composeApp/src/iosMain`, `iosApp/`: iOS köprüsü, AVPlayer + VLC oynatıcı

## GitHub Actions
- **Derle ve sına**: her gönderimde testler, APK, iOS simülatör derlemesi ve ekran görüntüleri
- **iOS - IPA derle**: elle çalıştırılır. Gereken gizli değerler (Settings > Secrets and variables > Actions):
  `APPLE_TEAM_ID`, `APPSTORE_API_KEY_ID`, `APPSTORE_API_ISSUER_ID`, `APPSTORE_API_KEY_P8`

## Android Studio
Projeyi açıp `composeApp` yapılandırmasını çalıştırın. iOS için Mac'te: `cd iosApp && xcodegen && pod install`.
