<div align="center">

<img src="docs/images/banner.jpg" alt="PinMonitor — Theo Dõi Pin Offline Banner" width="100%" />

<br />

<img src="docs/images/app-icon.png" alt="PinMonitor Icon" width="88" />

# Theo Dõi Pin — PinMonitor

**Ứng dụng phân tích pin Android 100% ngoại tuyến • Nhẹ pin • Không quảng cáo • Không quyền Internet**

[![Android](https://img.shields.io/badge/Android-9.0%2B%20(API%2028--37)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Offline](https://img.shields.io/badge/Network-100%25%20Offline-10B981?style=flat-square)](#bao-mat-va-quyen-rieng-tu)
[![Version](https://img.shields.io/badge/Release-v1.0.0-06B6D4?style=flat-square)](https://github.com/TienDat11102k5/PinMonitor)

<br />

[![Tải APK PinMonitor v1.0.0](https://img.shields.io/badge/T%E1%BA%A3i%20APK%20c%C3%A0i%20%C4%91%E1%BA%B7t-PinMonitor--v1.0.0.apk%20(~4.4%20MB)-10B981?style=for-the-badge&logo=android&logoColor=white)](https://github.com/TienDat11102k5/PinMonitor/raw/main/PinMonitor-v1.0.0.apk)

</div>

---

## Tải về & Cài đặt nhanh (Android 9.0+)

Bạn có thể cài trực tiếp ứng dụng lên điện thoại Android mà không cần tự build từ mã nguồn:

1. Tải file APK bản chính thức đã ký chữ ký số release: **[PinMonitor-v1.0.0.apk](https://github.com/TienDat11102k5/PinMonitor/raw/main/PinMonitor-v1.0.0.apk)** (khoảng 4.4 MB, hỗ trợ Android 9.0 / API 28 trở lên).
2. Mở file `.apk` vừa tải và chọn **Cho phép cài đặt ứng dụng từ nguồn này** (nếu trình duyệt/trình quản lý tệp hỏi lần đầu).
3. Vào ứng dụng → cấp quyền **Truy cập sử dụng (Usage Access)** nếu muốn thống kê Top ứng dụng tiêu hao pin, và quyền **Thông báo** (Android 13+) nếu muốn bật cảnh báo pin/nhiệt độ.

---

## Giới thiệu

**Theo Dõi Pin (`PinMonitor`)** là ứng dụng Android viết bằng **Kotlin + Jetpack Compose (Material Design 3)** giúp bạn theo dõi tình trạng pin, chu kỳ sạc, độ chai pin ước tính, mức tiêu hao theo từng ứng dụng và cảnh báo nhiệt độ/pin — **hoàn toàn ngoại tuyến trên thiết bị**.

Điểm khác biệt cốt lõi của dự án:
- **Không khai báo quyền `INTERNET`:** Toàn bộ dữ liệu được lưu cục bộ bằng Room & DataStore Preferences, không gửi telemetry, không quảng cáo (có unit test [`OfflineComplianceTest.kt`](app/src/test/java/com/theodoipin/app/OfflineComplianceTest.kt) kiểm chứng).
- **Trung thực với dữ liệu hệ thống:** Phân biệt rõ chỉ số đọc trực tiếp từ phần cứng với chỉ số ước tính (kèm huy hiệu `Ước tính` và mức độ tin cậy), hiển thị `Máy không hỗ trợ` hoặc `Không đủ dữ liệu` thay vì bịa số.
- **Tối ưu không gây hao pin:** Không dùng `WakeLock`, không đặt `AlarmManager` chính xác, tự ngừng lấy mẫu định kỳ khi tắt màn hình hoặc đang cắm sạc.

---

## Minh họa giao diện

<div align="center">
  <img src="docs/images/app-showcase.jpg" alt="PinMonitor UI Showcase" width="100%" />
  <br />
  <sub><i>Ảnh minh họa ý tưởng giao diện 3 nhóm tính năng chính của PinMonitor (Tổng quan • Lần sạc & Thống kê • Ứng dụng & Cảnh báo).</i></sub>
</div>

---

## Tính năng nổi bật (5 màn hình chính)

| Màn hình | Chức năng chính | Chi tiết kỹ thuật |
| :--- | :--- | :--- |
| **1. Tổng quan** | Theo dõi thông số pin tức thời, độ chai pin & biểu đồ 24 giờ | Hiển thị `% pin`, trạng thái sạc/xả, nhiệt độ (`°C`), điện áp (`mV`), dòng điện (`µA`), `chargeCounter` (CHIP), dung lượng đầy (trung vị tự ước tính hoặc nhập tay), số chu kỳ hệ thống, **Độ chai pin (`% đã chai` / `% còn lại`)** so với dung lượng thiết kế ban đầu (`4000`–`6000 mAh` preset hoặc nhập tay), biểu đồ đường 24h đánh dấu vùng đang sạc & khoảng mất dữ liệu. |
| **2. Lần sạc** | Thống kê chu kỳ & lịch sử cắm sạc | Bộ lọc `Hôm nay` / `7 ngày` / `30 ngày` / `Toàn thời gian`. Tự động gộp các lần cắm/rút chập chờn trong 60 giây (`ChargingSessionMerger`), phân loại nguồn sạc (`AC` / `USB` / `Không dây`), biểu đồ cột **Số lần sạc & Thời gian màn hình sáng**. |
| **3. Ứng dụng** | Ước tính tiêu hao pin theo từng ứng dụng | Đồng bộ `UsageEvents` (khi cấp quyền `PACKAGE_USAGE_STATS`). Biểu đồ thanh ngang **Top 10 ứng dụng** hỗ trợ chuyển đổi đơn vị `mAh` / `% pin` / `Thời gian`, kèm huy hiệu mức tin cậy (`Cao` / `Trung bình` / `Thấp`). |
| **4. Cảnh báo** | Nhắc nhở thông minh & Giờ yên lặng | Hỗ trợ 5 loại cảnh báo: **Pin yếu**, **Sạc đạt mức**, **Nhiệt độ cao**, **Tụt pin nhanh (`%/giờ`)**, **Ứng dụng tiêu thụ cao (`%/ngày`)**. Có **Giờ yên lặng (Quiet Hours)**, cơ chế chống lặp (cooldown) và lịch sử cảnh báo. |
| **5. Cài đặt** | Tùy chỉnh chế độ chạy nền & giao diện | Chuyển đổi **Theo dõi chính xác** / **Siêu tiết kiệm**, chu kỳ lấy mẫu (`15s`–`300s`, tối đa `600s`), song ngữ **Tiếng Việt / English**, giao diện **Theo hệ thống / Sáng / Tối**, tùy chỉnh dung lượng pin & xóa toàn bộ dữ liệu. |

---

## Hai chế độ theo dõi & Cơ chế tiết kiệm pin

Ứng dụng cung cấp 2 chế độ theo dõi phù hợp cho nhu cầu thực tế:

| Tiêu chí | Theo dõi chính xác (`ACCURATE` — Mặc định) | Siêu tiết kiệm (`ULTRA_SAVER`) |
| :--- | :--- | :--- |
| **Thành phần chạy nền** | Foreground Service nhẹ (`specialUse`) không WakeLock | Không chạy service liên tục; dùng `WorkManager` |
| **Lấy mẫu định kỳ** | **Chỉ chạy khi màn hình sáng VÀ không sạc** (mặc định `60s/lần`) | Đồng bộ định kỳ mỗi `>= 15 phút` và khi mở app |
| **Khi tắt màn hình / cắm sạc** | Dừng bộ đếm lấy mẫu ngay lập tức, chỉ chờ broadcast hệ thống | Không giữ listener liên tục |
| **Ghi dữ liệu** | Gom mẫu vào RAM (`5 mẫu` hoặc `5 phút`) rồi ghi Room theo lô | Ghi snapshot mỗi chu kỳ WorkManager |
| **Độ chính xác** | Cao — bắt đủ lần sạc ngắn và cảnh báo kịp thời | Thấp hơn — có thể bỏ sót lần sạc ngắn hoặc trễ cảnh báo |

---

## Kiến trúc & Luồng dữ liệu

Dự án sử dụng kiến trúc **Single-module Clean MVVM + Manual DI** (`AppContainer`) để giữ kích thước APK gọn nhẹ (~4.6 MB bản release):

```mermaid
flowchart LR
    subgraph System["Android System APIs"]
        BM["BatteryManager / Broadcasts"]
        USM["UsageStatsManager (UsageEvents)"]
    end

    subgraph Background["Background Tracking"]
        FGS["PinMonitorService\n(specialUse FGS, No WakeLock)"]
        WM["WorkManager\n(UltraSaverSyncWorker / RetentionCleanupWorker)"]
    end

    subgraph Data["Offline Storage (Local Only)"]
        ROOM["Room DB (PinDatabase)\nChi tiết 7 ngày • Tổng hợp 12 tháng"]
        PREFS["DataStore Preferences\nCấu hình & Cooldown cảnh báo"]
    end

    subgraph DomainUI["Domain & Compose UI"]
        EST["Estimators & Aggregators\n(AppDrainAllocator, ChargingSessionMerger, ChartDataAggregator)"]
        VM["PinMainViewModel + AlertCheckCoordinator"]
        UI["5 Screens (Material 3 + Canvas Charts)"]
    end

    BM --> FGS
    BM --> WM
    USM --> VM
    FGS -->|"Batch write"| ROOM
    WM --> ROOM
    ROOM --> EST
    PREFS --> VM
    EST --> VM
    VM --> UI
```

---

## Bảo mật và quyền riêng tư

Danh sách quyền trong [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml):

| Quyền | Trạng thái | Mục đích |
| :--- | :---: | :--- |
| `INTERNET` | **Không sử dụng** | Cam kết ngoại tuyến 100%, không thu thập hay gửi dữ liệu ra ngoài. |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Bắt buộc ở chế độ Chính xác | Giữ dynamic broadcast receiver nhận sự kiện bật/tắt màn hình và cắm/rút sạc. |
| `PACKAGE_USAGE_STATS` | Tùy chọn | Thống kê thời gian màn hình sáng & ước tính pin theo từng ứng dụng. |
| `POST_NOTIFICATIONS` | Tùy chọn (Android 13+) | Hiển thị thông báo trạng thái nhẹ và cảnh báo pin/nhiệt độ. |
| `RECEIVE_BOOT_COMPLETED` | Tự động | Khôi phục chế độ theo dõi và đánh dấu khoảng thời gian tắt máy (`TrackingGap`). |
| `<queries>` (`LAUNCHER`) | Giới hạn | Chỉ truy vấn tên/icon các ứng dụng có launcher, **không dùng `QUERY_ALL_PACKAGES`**. |

---

## Tech Stack

- **Ngôn ngữ:** Kotlin `2.2.10` (JVM target 17)
- **UI:** Jetpack Compose BOM `2026.09.00`, Material Design 3, Navigation Compose `2.10.2`, Custom Canvas Charts
- **Lưu trữ cục bộ:** Room `2.8.5` (KSP `2.3.14`), Jetpack DataStore Preferences `1.3.0`
- **Tác vụ nền:** WorkManager `2.12.0`, Kotlin Coroutines `1.11.0`
- **Build & SDK:** AGP `9.5.3`, `minSdk = 28` (Android 9.0), `compileSdk = 37`, `targetSdk = 37`
- **Kiểm thử:** 9 bộ unit test (`JUnit 4.13.2`, `kotlinx-coroutines-test`, `room-testing`) bao phủ chia sẻ tiêu hao app, gộp phiên sạc, chuẩn hóa đơn vị mAh, cảnh báo, khoảng mất dữ liệu và kiểm tra tuân thủ offline.

---

## Cấu trúc thư mục

```text
app/src/main/java/com/theodoipin/app/
├── alert/                  # AlertCheckCoordinator & AlertNotifier
├── data/
│   ├── local/db/           # Room Database, DAOs, Entities (Retention 7 ngày / 12 tháng)
│   ├── local/prefs/        # DataStore Preferences & LanguageManager
│   ├── repository/         # BatteryTrackingRepository & AppUsageDrainRepository
│   └── system/             # BatteryReader, UsageEventsReader, AppInfoResolver
├── di/                     # Manual DI (AppContainer)
├── domain/
│   ├── alert/              # BatteryAlertEvaluator
│   ├── estimator/          # AppDrainAllocator, UnitNormalizer
│   ├── model/              # Domain models (BatteryReading, ChargingSession, StatsPeriod...)
│   └── session/            # ChargingSessionMerger, ChartDataAggregator, ScreenSessionBuilder, TrackingGapDetector
├── service/                # PinMonitorService, TrackingCoordinator, BootCompletedReceiver
├── ui/
│   ├── components/         # Battery24hLineChart, ChargingAndScreenBarChart, TopAppsHorizontalBarChart
│   ├── navigation/         # 5 PinDestination routes
│   ├── screens/            # Overview, Charging, Apps, Alerts & Settings screens
│   └── theme/              # Material 3 theming & typography
└── worker/                 # UltraSaverSyncWorker & RetentionCleanupWorker
```

---

## Hướng dẫn Build & Chạy Unit Test

### Yêu cầu môi trường
- Android Studio mới (hỗ trợ AGP `9.5.3` và `compileSdk 37`)
- JDK 17 hoặc JDK 21 (khuyến nghị đặt `org.gradle.java.home` trỏ tới JDK 21 nếu máy cài nhiều bản Java)
- Android SDK Platform 37

### Các lệnh Gradle phổ biến

```bash
# 1. Chạy toàn bộ Unit Test (9 test suites)
./gradlew testDebugUnitTest

# 2. Build APK Debug để cài thử
./gradlew assembleDebug

# 3. Build APK Release (đã bật R8/ProGuard & shrinkResources)
./gradlew assembleRelease
```

*(Trên Windows PowerShell, thay `./gradlew` bằng `.\gradlew.bat` và thêm `"-Dorg.gradle.java.home=C:\Program Files\Java\jdk-21"` nếu cần chỉ định JDK).*

---

## Đóng góp

Mọi ý kiến đóng góp, báo lỗi hoặc đề xuất tính năng đều được hoan nghênh thông qua **Issues** và **Pull Requests** trên repository này.
