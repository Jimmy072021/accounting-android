# 第三方開源元件與服務條款聲明（Third-Party Notices）

**最後核對日期**：2026-12-09  
**對應版本**：`v1.1.3`（依 [`gradle/libs.versions.toml`](gradle/libs.versions.toml) 與 [`app/build.gradle.kts`](app/build.gradle.kts) 編製）

本文件列出「記帳app」（`io.github.jimmy072021.accounting`）打包進正式版 APK 之所有直接相依套件、精確版本號、授權類型與來源，並將**非開源之 Google ML Kit / Google Play Services 條款**獨立區隔揭露。

---

## 1. 本專案主授權與 GPL-3.0 §7 附加許可

- **記帳app（`Jimmy072021/accounting-android`）**
  - 授權：**GNU General Public License v3.0（GPL-3.0）**
  - 完整條文：[`LICENSE`](LICENSE)
  - 原始碼與建置腳本：https://github.com/Jimmy072021/accounting-android
- **建置變體（Build Flavors）**：
  - **`foss` 變體**：100% 純開源相依（不含任何 `com.google.android.gms` 專有二進位），完全符合 GPL-3.0 與 F-Droid 純自由軟體分發規範。
  - **`gms` 變體（附加 GPL-3.0 §7 連結例外）**：除 GPL-3.0 條款外，版權持有人依 GNU GPL v3.0 第 7 條（Additional Permissions）明確授予連結與散佈本程式 `gms` 變體與選配 `com.google.android.gms:play-services-mlkit-text-recognition-chinese` 程式庫之附加許可（第三方再散佈者可依 GPL-3.0 §7 移除此附加許可並改以 `foss` 變體建置）。

---

## 2. 正式版 APK 直接相依之開源元件（Open-Source Dependencies）

| 元件名稱（Group:Artifact） | 版本 | 授權條款 | 專案／授權來源 |
| :--- | :--- | :--- | :--- |
| `androidx.core:core-ktx` | `1.15.0` | Apache-2.0 | https://developer.android.com/jetpack/androidx |
| `androidx.activity:activity-compose` | `1.13.0` | Apache-2.0 | https://developer.android.com/jetpack/androidx |
| `androidx.lifecycle:lifecycle-runtime-ktx` | `2.11.1` | Apache-2.0 | https://developer.android.com/jetpack/androidx |
| `androidx.lifecycle:lifecycle-runtime-compose` | `2.11.1` | Apache-2.0 | https://developer.android.com/jetpack/androidx |
| `androidx.lifecycle:lifecycle-viewmodel-compose` | `2.11.1` | Apache-2.0 | https://developer.android.com/jetpack/androidx |
| `androidx.navigation:navigation-compose` | `2.10.2` | Apache-2.0 | https://developer.android.com/jetpack/androidx |
| `androidx.compose:compose-bom`（`ui`, `ui-graphics`, `ui-tooling-preview`, `material3`, `material-icons-extended`） | `2026.05.00` | Apache-2.0 | https://developer.android.com/jetpack/compose |
| `androidx.room:room-runtime` / `room-ktx` | `2.8.5` | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/room |
| `androidx.work:work-runtime-ktx` | `2.12.0` | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/work |
| `androidx.biometric:biometric` | `1.4.0` | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/biometric |
| `androidx.sqlite:sqlite-ktx` | `2.7.1` | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/sqlite |
| `com.google.android.material:material` | `1.12.0` | Apache-2.0 | https://github.com/material-components/material-components-android |
| `org.jetbrains.kotlin:kotlin-stdlib` & `kotlinx.coroutines` | `2.5.0` | Apache-2.0 | https://github.com/JetBrains/kotlin |
| `net.zetetic:sqlcipher-android` | `4.21.0` | BSD-3-Clause | https://github.com/sqlcipher/sqlcipher-android |
| `com.android.tools:desugar_jdk_libs` | `2.1.5` | GPL-2.0 with Classpath Exception | https://github.com/google/desugar_jdk_libs |

> **GPL-3.0 相容性說明**：上述開源元件採 Apache-2.0、BSD-3-Clause 與 GPL-2.0 with Classpath Exception，依 Free Software Foundation 授權相容指引均與 GPL-3.0 相容。完整傳遞相依樹可透過 `./gradlew :app:dependencies --configuration fossReleaseRuntimeClasspath` 重現檢視。

---

## 3. 非開源第三方專有套件與服務條款（僅限 `gms` 變體）

以下元件**不屬於 OSI 開源授權**，受 Google 專有服務條款規範，僅納入 `gms` 變體並獨立於上述開源清單揭露（`foss` 變體完全不包含）：

| 元件名稱（Group:Artifact） | 版本 | 交付模式 | 適用條款 | 用途與停用方式 |
| :--- | :--- | :--- | :--- | :--- |
| `com.google.android.gms:play-services-mlkit-text-recognition-chinese` | `16.0.2` | **Unbundled 按需下載**（已移除安裝期預載 meta-data，僅於使用者手動開啟 Beta 並實際執行截圖辨識時，才由 Google Play 服務交付離線中文模型） | [Google APIs Terms of Service](https://developers.google.com/terms) ／ [ML Kit Terms](https://developers.google.com/ml-kit/terms) ／ [Google Privacy Policy](https://policies.google.com/privacy) | 僅用於「設定 → 股票截圖自動辨識（Beta）」選配功能（**預設關閉**）。使用者未手動開啟時不會下載模型或呼叫辨識流程。 |

> **純開源建置指令**：任何第三方均可直接執行 `./gradlew :app:assembleFossRelease` 建置不含 Google Play Services 之 100% 自由軟體 APK，完全保留核心記帳、SQLCipher 加密資料庫、信用卡回饋與台美股損益功能。

---

## 4. 僅用於開發與自動化測試之相依套件（不打包至正式版 APK）

| 元件 | 版本 | 授權 |
| :--- | :--- | :--- |
| `junit:junit` | `4.13.2` | Eclipse Public License 1.0 |
| `org.robolectric:robolectric` | `4.18.1` | MIT License |
| `androidx.test:core` / `androidx.test.ext:junit` / `androidx.test.espresso:espresso-core` | `1.7.0` / `1.2.1` / `3.6.1` | Apache-2.0 |
| `androidx.room:room-testing` | `2.8.5` | Apache-2.0 |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | `1.11.0` | Apache-2.0 |

---

## 5. 應用程式圖示與外部資料來源

- **應用程式圖示（Icon）**：由 Google Gemini 生成。
- **公開報價與匯率資料來源**：臺灣證券交易所（TWSE / OTC）與 Yahoo Finance（僅供個人記帳輔助試算，非商業再分發）。
