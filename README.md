# Morandi Accounting（台灣個人記帳與資產管理 App）

[![Android CI](https://github.com/Jimmy072021/accounting-android/actions/workflows/android-ci.yml/badge.svg)](https://github.com/Jimmy072021/accounting-android/actions/workflows/android-ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![Android Min SDK](https://img.shields.io/badge/Min%20SDK-24%20(Android%207.0)-3DDC84.svg)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF.svg)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-4285F4.svg)](https://developer.android.com/compose)

一款專為台灣使用情境打造的 **純本機優先（Local-First）** Android 個人記帳、信用卡回饋試算與台美股損益管理 App。採用柔和莫蘭迪色系與 Jetpack Compose Material 3 介面，無帳號系統、無廣告、無追蹤 SDK，所有財務資料完全保存在你的手機本機。

> **English Summary**: A local-first personal finance, Taiwan credit card reward calculator, and TW/US stock P&L tracker for Android built with Jetpack Compose, Material 3, and Room. Zero backend servers, zero tracking SDKs, full JSON/CSV backup ownership.

---

## 核心特色

- **純本機隱私架構（Local-First）**
  - 所有交易、帳戶餘額、卡片設定與股票持股皆存放於本機 Room 資料庫，停用 Android 自動雲端資料庫備份。
  - 內建防截圖與多工預覽隱藏（`FLAG_SECURE`）、完整 JSON 備份還原與 CSV 報表匯出。
- **台灣銀行信用卡／簽帳卡回饋引擎**
  - 內建全台灣主要發卡銀行（民營、公股、外商、純網銀、郵局）卡片回饋範本。
  - 支援百分比回饋、滿額給點、單筆／整月計算、四捨五入／無條件捨去、門檻條件與點數折抵實付試算。
  - 內建 **不回饋自動排除偵測**（四大超商、全聯／大全聯、電信費、公用事業、稅費、小額支付等），並可透過 HTTPS 單向同步公開 GitHub 規則檔（[`accounting-rules`](https://github.com/Jimmy072021/accounting-rules)）。
- **台股與美股損益追蹤**
  - 整合臺灣證券交易所（TWSE／OTC）與 Yahoo Finance 公開報價與即時匯率，支援未實現損益圖表、手續費／證交稅試算與每日損益通知。
- **莫蘭迪視覺圖表與桌面小工具**
  - 自訂莫蘭迪圓餅圖、大分類與子分類自動歸類、固定開支自動入帳排程、每日記帳提醒。
  - 提供多款配色的桌面迷你總覽 Widget，一眼查看本月支出、本日支出與可用結餘，支援一鍵快速記帳。

---

## 介面預覽（Screenshots）

以下畫面皆以專案內建的匿名示範帳務檔 [`samples/demo_backup.json`](samples/demo_backup.json) 實際截圖呈現：

| 首頁與收支總覽 | 莫蘭迪圓餅圖表 | 帳戶、卡片與回饋 | 台美股損益追蹤 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" width="210" alt="首頁與收支總覽" /> | <img src="docs/screenshots/chart.png" width="210" alt="莫蘭迪圓餅圖表" /> | <img src="docs/screenshots/account.png" width="210" alt="帳戶、卡片與回饋" /> | <img src="docs/screenshots/stock.png" width="210" alt="台美股損益追蹤" /> |

---

## 5 秒快速體驗示範資料（Demo Mode）

不想從空白畫面開始？本專案已內附一份**完全匿名的台灣情境示範帳務檔**：[`samples/demo_backup.json`](samples/demo_backup.json)，內含：
- 現金、國泰世華、台新 Richart、中國信託與 3 張常見台灣卡片（國泰 CUBE、台新 @GoGo、中信 LINE Pay 簽帳金融卡）
- 橫跨兩個月的日常收支、固定支出（房租／串流訂閱／電信費）、超商／全聯不回饋案例與點數折抵案例
- 台美股範例持股（`0050`、`2330`、`AAPL`）

**載入方式：**
1. 將 [`samples/demo_backup.json`](samples/demo_backup.json) 存到手機或模擬器的下載資料夾。
2. 開啟 App → 前往 **設定** → **從備份檔還原 (JSON)** → 選擇 `demo_backup.json`。
3. 即可立即體驗圓餅圖、卡片回饋試算、股票損益與桌面小工具！

---

## 技術架構與目錄說明

- **語言與 UI**：Kotlin、Jetpack Compose、Material 3、Navigation Compose
- **架構模式**：單向資料流（UDF）+ MVVM（`ViewModel` + `StateFlow`）+ Repository Pattern
- **本機儲存**：Room Database（支援完整 Migration 鏈）、SharedPreferences
- **核心領域層**：純 Kotlin 計算引擎（不依賴 Android Framework，具備完整 JVM 單元測試）

```text
app/src/main/java/com/example/accounting/
├── data/
│   ├── backup/          # 純 Kotlin 完整 JSON 備份序列化與驗證
│   ├── local/           # Room Database、DAO、Entity、台灣銀行目錄
│   ├── remote/          # 證交所/Yahoo 股價服務、GitHub 規則 JSON 同步器
│   └── repository/      # 統一資料存取與交易彙總層
├── domain/
│   ├── calculator/      # 卡片回饋、排除規則、股票估值、圓餅圖、自動分類等純計算引擎
│   └── util/            # 日期與幣別格式化工具
├── notification/        # 每日記帳提醒與股票損益排程通知
├── security/            # FLAG_SECURE 偏好設定與隱私／免責條款
├── ui/                  # Home、Chart、Account、Recurring、Settings Compose 畫面
└── widget/              # 莫蘭迪桌面小工具（AppWidgetProvider）
```

---

## 本機建置與執行測試

### 環境需求
- **Android Studio**：支援 AGP `9.5.3` 與 Android SDK `37`（`compileSdk = 37`）之版本
- **JDK**：JDK `25`（已配置於 `gradle/gradle-daemon-jvm.properties` 與 Gradle Foojay Toolchain）
- **Gradle**：使用專案內建 Wrapper（`9.6.0`）

### 常用指令

```bash
# 1. 取得程式碼
git clone https://github.com/Jimmy072021/accounting-android.git
cd accounting-android

# 2. 執行所有 JVM 單元測試（含計算引擎、備份還原、範例 JSON 驗證）
./gradlew testDebugUnitTest

# 3. 編譯 Debug APK
./gradlew assembleDebug

# 4. 編譯 Release APK（選配：先複製 keystore.properties.example 為 keystore.properties 並填入簽章資訊）
./gradlew assembleRelease
```

> **提示**：未設定 `keystore.properties` 時，`assembleRelease` 會自動退回使用 Debug 金鑰簽章以便本機測試，不會阻擋外部貢獻者編譯。若您計畫自行上架 Google Play，請先於 `app/build.gradle.kts` 更換專屬的 `applicationId`。

---

## 遠端規則檔格式範例

本專案支援從 GitHub 單向更新卡片回饋範本與不回饋排除清單。若想自建或協助維護規則庫，可參考：
- [`samples/card_presets.sample.json`](samples/card_presets.sample.json)
- [`samples/reward_exclusions.sample.json`](samples/reward_exclusions.sample.json)

---

## 免責聲明與隱私原則

- 本程式僅為個人日常收支紀錄與資產試算輔助工具，**不構成任何投資建議、稅務或會計憑證**。
- 股價、匯率、稅費與信用卡回饋金額均為輔助試算值，實際金額請一律以各證券商與發卡銀行之正式帳單為準。
- 完整隱私權政策與安全說明請參閱 [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)、[`SECURITY.md`](SECURITY.md) 及 App 內建之 [`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt)。

---

## 貢獻與授權

- 歡迎透過 [Issues](../../issues) 回報問題或更新銀行卡片規則，詳見 [`CONTRIBUTING.md`](CONTRIBUTING.md)。
- 本 App 的應用程式圖示（Icon）係由 **Gemini** 生成。
- 本專案採用 **GNU General Public License v3.0 (GPL-3.0)** 開源授權，詳見 `LICENSE`。
