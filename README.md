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
  - 內建 **App 生物辨識／裝置密碼鎖（`BiometricPrompt`）**、**防截圖與多工預覽隱藏（`FLAG_SECURE`）**，以及支援 **AES-256-GCM 密碼加密 + Android Keystore 指紋快捷加解密** 的完整 JSON 備份還原與 CSV 報表匯出。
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
│   ├── backup/          # 純 Kotlin 完整 JSON 備份序列化、驗證與 AES-256-GCM 密碼加解密
│   ├── local/           # Room Database、DAO、Entity、台灣銀行目錄
│   ├── remote/          # 證交所/Yahoo 股價服務、GitHub 規則 JSON 同步器
│   └── repository/      # 統一資料存取、交易彙總與備份匯出輔助層
├── domain/
│   ├── calculator/      # 卡片回饋、排除規則、股票估值、圓餅圖、自動分類等純計算引擎
│   └── util/            # 日期與幣別格式化工具
├── notification/        # 每日記帳提醒與 WorkManager 股票損益排程通知
├── security/            # App 生物辨識鎖、Keystore 指紋金鑰箱、FLAG_SECURE 與隱私／免責條款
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

## 版本更新紀錄（Release History）

完整變更紀錄亦維護於 [`CHANGELOG.md`](CHANGELOG.md)。

### `v1.0.9`（2026-12-08，最新）
- **定期定額分批股數精準估值（DB v15）與實驗性截圖辨識（Beta）**：支援逐批零股無條件捨去計算以對齊各券商 App 市值；設定頁可選配開啟純本機離線 OCR（ML Kit）截圖辨識持股（預設關閉，不保證 100% 成功）。
- **帳務計算與資料完整性全面強化**：修正刪除帳戶／信用卡保留對方跨帳戶轉帳餘額、刷卡回饋改用 `BigDecimal` 消除捨去 1 元誤差、鎖定帳戶交易原子性防繞過、固定開支補齊漏月與背景排程、記帳時區固定 `Asia/Taipei`、台股整股最低手續費 NT$20／ETN／TDR 0.1% 稅率、外幣次級單位（`GBp`/`ZAc`/`ILA`）正規化與背景報價部分欄位更新。
- **安全、App 鎖、桌面小工具與測試 CI 升級**：強化 App 鎖防截圖／旋轉不重鎖／無裝置密碼防反鎖、加密備份升至 8 碼與 PBKDF2 600k 迭代、備份金額防溢位鉗制、表單旋轉保存、小工具午夜自動換日、Release 簽章防線，並新增 Room `v1→v15` 遷移與 Repository 整合測試（共 96 項測試全通過）與 CI `lintDebug` + R8 建置檢查。

### `v1.0.8`（2026-12-08）
- **新增新版本更新推播（免 Firebase）**：透過 `WorkManager` 背景每 12 小時（及啟動時）單向 HTTPS 查詢 GitHub Releases 最新正式版；發現新版時自動推播通知，點擊通知直接透過瀏覽器下載最新 `Accounting-<版本號>.apk`（並附「查看更新內容」快捷動作），設定頁亦提供開關與「立即檢查更新」按鈕。
- **修正股票總額偶發少 1 元浮點數精度問題**：台股市值、預估賣出手續費與證交稅、成本與當日漲跌全面改採十進位 `BigDecimal` 精確計算，根治二進位浮點數 `xxx.9999999999995` 經無條件捨去少計 1 元的情況。

### `v1.0.7`（2026-12-08）
- **新增銀行帳戶自動同步與一鍵立即更新**：在資產總覽「帳戶」分頁新增「帳戶自動同步」卡片與「立即更新」按鈕，於 App 啟動、畫面恢復與切入帳戶頁時皆會自動核對並重算所有帳戶餘額與桌面小工具。
- **舊版本帳務資料自動校正**：自動掃描並修復從舊版本升級或還原備份時可能殘留的欄位不一致（包含簽帳卡／信用卡更換綁定帳戶後的歷史明細歸屬、舊版轉帳殘留點數折抵／卡片欄位、非轉帳紀錄殘留轉入帳戶及 `yearMonth` 與日期不符等情況），確保舊版帳本餘額也能順利對齊更新。

### `v1.0.6`（2026-12-08）
- **記帳刪除與異動即時同步銀行／帳戶資料**：在記帳頁刪除、新增或編輯交易後，銀行帳戶餘額、交易筆數、簽帳卡連結餘額、信用卡額度／回饋與總資產皆會立即同步更新，消除切換分頁時的延遲或舊餘額殘留。
- **帳戶與卡片對話框即時狀態綁定**：校正餘額、刪除帳戶／卡片與繳納卡費對話框全面改為依 ID 即時讀取最新資料，並於畫面恢復時自動同步當前月份。

### `v1.0.5`（2026-12-08）
- **修正轉帳介面點數選項**：在記帳「轉帳」（含帳戶互轉、轉給他人、他人轉入）模式下移除「使用點數／折扣折抵」顯示與計算，僅於一般「支出」提供點數折抵功能。
- **優化 Release APK 命名**：正式版建置與 GitHub Releases 自動輸出為 `Accounting-<版本號>.apk`（例：`Accounting-1.0.5.apk`），方便辨識與保存不同版本安裝檔。

### `v1.0.4`（2026-12-08）
- **圖表支出／收入總表大分類下鑽小分類**：在「支出總表」與「收入總表」點選大分類列（或點選圓餅圖扇區）皆可展開該大分類的小分類佔比與明細，並支援一鍵返回總表與系統返回鍵。

### `v1.0.3`（2026-12-08）
- **新增 App 生物辨識／裝置密碼鎖**：透過 `BiometricPrompt` 支援指紋、臉部辨識與系統 PIN／圖形／密碼，於啟動 App 或切換背景超過 5 秒後自動鎖定。
- **新增 JSON 完整備份 AES-256-GCM 密碼加密與指紋快捷加解密**：
  - 匯出備份可選「密碼加密（AES-256-GCM + PBKDF2）」或「一般明文 JSON」，還原時自動偵測格式且相容既有明文檔。
  - 支援以 **Android Keystore 硬體安全金鑰** 綁定指紋安全記憶備份密碼，同支手機按一下指紋即可一鍵加解密，換新手機時仍可輸入原密碼跨裝置還原。
- **新增底部導覽列自動縮起設定**：設定頁可自由選擇 `不縮起`、`2 秒`、`3.5 秒`、`5 秒` 或 `10 秒`；選擇「不縮起」時向下捲動也不會自動收合。
- **大型程式碼模組化重構**：拆分 `PaymentCardComponents`、`AccountScreen`、`SettingsScreen` 與 `AccountingRepository` 四個大型檔案為子模組，並擴充加密與偏好設定單元測試。

### `v1.0.2`（2026-12-08）
- **背景推播穩定性升級**：每日股票損益推播改採 `WorkManager`（`StockPnlReportWorker`）背景更新報價，消除廣播接收器逾時（ANR）風險。
- **冷啟動效能優化**：將規則與卡片快取 JSON 載入移出主執行緒，提升 App 啟動流暢度。
- **鎖定畫面隱私與法遵補強**：推播通知預設套用 `VISIBILITY_PRIVATE` 隱藏未解鎖金額與個股明細；新增獨立 [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)、補齊 Gemini 圖示來源聲明，並啟用 Room Database Schema 匯出追蹤（`app/schemas/`）。

### `v1.0.1`（2026-12-07）
- **首次啟動通知授權**：Android 13 以上首次同意隱私條款後，自動引導詢問系統通知權限（僅詢問一次）。
- **卡片回饋排版修正**：優化回饋專區與卡片回饋自適應排版（分層與 `FlowRow` 自動換行），修正小螢幕或大字體下長點數名稱（如 `LINE POINTS`）重疊或異常斷行問題。

### `v1.0.0`（2026-12-07）
- **首版正式發布**：建立純本機 Room 記帳架構、莫蘭迪多主題 UI 與圓餅圖表、桌面小工具（Widget）、台灣銀行信用卡／簽帳卡回饋與不回饋自動排除引擎、台美股損益追蹤、JSON／CSV 備份匯出、防截圖（`FLAG_SECURE`）與內建隱私及金融免責條款。

---

## 貢獻與授權

- 歡迎透過 [Issues](../../issues) 回報問題或更新銀行卡片規則，詳見 [`CONTRIBUTING.md`](CONTRIBUTING.md)。
- 本 App 的應用程式圖示（Icon）係由 **Gemini** 生成。
- 本專案採用 **GNU General Public License v3.0 (GPL-3.0)** 開源授權，詳見 `LICENSE`。
