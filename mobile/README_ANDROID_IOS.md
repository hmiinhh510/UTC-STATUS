# UTH STATUS Mobile – Cross-Platform Android & iOS (Capacitor + Web App / WebClip)

Dự án hỗ trợ người dùng sử dụng **UTH STATUS** trên cả **Android** và **iOS** qua 2 giải pháp đồng bộ:

## 1. Cổng Tải & Cài Đặt Trực Tiếp Trên Web Mobile (`download_app.php`)
- **Android**: Tải và cài đặt trực tiếp ứng dụng gốc Kotlin/Jetpack Compose `downloads/UTH-STATUS-native.apk` (hoặc cài qua trình duyệt Chrome PWA).
- **iOS (iPhone / iPad)**: Tải hồ sơ WebClip Apple (`download_app.php?download=ios_profile` -> `UTH-STATUS-iOS.mobileconfig`) hoặc cài qua Safari (*Chia sẻ -> Thêm vào Màn hình chính*) để chạy toàn màn hình (`display: standalone`) với icon UTH riêng.

## 2. Project Capacitor Đa Nền Tảng (`mobile/`)
Thư mục `mobile/` cấu hình sẵn `@capacitor/core`, `@capacitor/android` và `@capacitor/ios` trỏ tới backend hợp nhất:

```bash
cd mobile
npm install
npx cap sync android
npx cap sync ios
```

- **Build Android APK**: mở `mobile/android` trong Android Studio hoặc chạy `cd mobile/android && ./gradlew assembleDebug` (hoặc sử dụng bản Kotlin Native tại `android-native/`).
- **Build iOS IPA (yêu cầu macOS + Xcode 15+ hoặc CI/CD macOS như Codemagic/GitHub Actions)**:
  1. Trên macOS: `cd mobile && npx cap open ios`
  2. Chọn Team / Provisioning Profile trong Xcode -> `Product -> Archive` -> xuất file `.ipa` để cài qua TestFlight / App Store.
