# 記帳app（台灣個人記帳與資產管理 App）

[![Android CI](https://github.com/Jimmy072021/accounting-android/actions/workflows/android-ci.yml/badge.svg)](https://github.com/Jimmy072021/accounting-android/actions/workflows/android-ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![Android Min SDK](https://img.shields.io/badge/Min%20SDK-24%20(Android%207.0)-3DDC84.svg)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF.svg)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-4285F4.svg)](https://developer.android.com/compose)

一款專為台灣使用情境打造的 **本機優先（Local-First）** Android 個人記帳、信用卡回饋試算與台美股損益管理輔助工具。採用柔和莫蘭迪色系（支援深色／淺色與跟隨系統夜間模式，並以 WCAG AA ≥ 4.5:1 對比度為設計目標）與 Jetpack Compose Material 3 介面，無帳號系統、無廣告、無追蹤 SDK，帳務資料加密保存於本機（使用外部公開報價／規則查詢功能時，裝置將直接連線至所列第三方服務，詳見 [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)）。

> **English Summary**: A local-first personal finance, Taiwan credit card reward calculator, and TW/US stock P&L tracker for Android built with Jetpack Compose, Material 3, Room, and SQLCipher. No developer backend servers or tracking SDKs; optional public-data features connect directly to listed third-party endpoints under their own privacy policies.

---

## ⚠️ 舊版（`v1.0.9` 及以前）與新版（`v1.1.0` 起）差異與不相容說明

自 `v1.1.0` 起，本 App 進行了正式套件識別碼遷移與深度安全架構升級，**與 `v1.0.9` 及更早版本之間存在以下不相容項目，請既有使用者升級前務必詳閱**：

| 項目 | 舊版（`v1.0.9` 及更早） | 新版（`v1.1.0` 起） | 相容性與注意事項 |
| :--- | :--- | :--- | :--- |
| **Android `applicationId`** | `com.example.accounting` | `io.github.jimmy072021.accounting` | **無法直接覆蓋安裝升級**；Android 會視為兩個獨立 App（手機上可同時並存），必須透過 JSON 備份還原移轉資料。（註：Kotlin 程式碼 `namespace` 維持 `com.example.accounting`，不影響正式安裝套件 ID。） |
| **本機資料庫儲存** | 明文 Room SQLite（Schema v15，`REAL` 浮點持股） | **SQLCipher 256-bit 全庫加密**（Schema v16，`TEXT` / `BigDecimal` 持股精度） | **無法降版還原 `.db` 檔**，外部工具亦無法直接讀取加密資料庫；跨版本移轉請一律使用內建 JSON 備份還原。 |
| **加密備份格式（JSON）** | 明文 JSON 或 `v1` 加密格式（最低 8 碼密碼） | 明文 JSON 或 **`v2` 加密格式（含 GCM AAD，最低 10 碼密碼）** | **單向相容**：新版**可以**正常還原舊版的明文與 `v1` 加密備份；但新版匯出的 **`v2` 加密備份無法被舊版（`v1.0.9` 及以前）解密還原**。 |
| **本機偏好設定與桌面小工具** | 綁定舊版套件空間 | 獨立於新版套件空間，新增深色模式與「隱藏小工具金額」 | **不會自動繼承**：安裝新版後需重新設定 App 鎖、防截圖、每日提醒時間、深色模式、股票 OCR Beta 開關，並**從桌面小工具清單重新加入小工具**。 |
| **App 鎖定生物辨識** | `BiometricPrompt` 一般驗證、解鎖狀態寫入 Bundle | 預設採 **`BIOMETRIC_STRONG + CryptoObject`**（Class 3 指紋／硬體臉部辨識）或裝置密碼；設定頁可選配開啟「允許 2D 臉部辨識（較低安全性）」，解鎖狀態僅存行程記憶體；備份快捷金鑰箱獨立採 `BIOMETRIC_STRONG + CryptoObject` | App 被系統背景回收後將重新要求解鎖，裝置未設螢幕鎖時會自動關閉 App 鎖防止反鎖（威脅邊界詳見 [`SECURITY.md`](SECURITY.md)）。 |
| **信用卡整月回饋四捨五入** | `ROUND` 模式整月試算採進位 | 改為 `BigDecimal` `HALF_UP` 四捨五入 | 若有設定「整月計算 + 四捨五入」的卡片，新版試算金額可能與舊版相差 1 元；實際取整與捨去規則仍請以各發卡銀行最新官方公告為準。 |

### 從舊版安全移轉至 `v1.1.0` 的標準步驟

1. **先保留舊版不要移除**：開啟舊版「記帳app」→ **設定 → 匯出完整備份 (JSON)**（明文或加密皆可，新版皆支援還原），並存到手機下載資料夾。
2. **安裝新版 `v1.1.0` APK**：此時手機會同時看到舊版與新版兩個 App（正常現象）。
3. **於新版還原帳務**：開啟新版「記帳app」→ **設定 → 從備份檔還原 (JSON)** → 選取剛匯出的舊版備份檔（還原完成後所有帳戶、交易、卡片、分類與股票持股皆會完整匯入）。
4. **重新調整個人化設定**：依需求重新開啟 App 鎖、防截圖、隱藏小工具金額、每日記帳／股票通知、深色模式，並重新放置桌面小工具。
5. **確認無誤後移除舊版**：核對餘額與持股無誤後，即可安全解除安裝舊版 App。

---

## 核心特色

- **純本機隱私與多層加密架構（Local-First & Defense-in-Depth）**
  - **SQLCipher 資料庫靜態加密（嚴格 Fail-Closed）**：本機 Room 資料庫（`morandi_accounting.db`）採用 SQLCipher 256-bit 全庫加密，主金鑰透過 Android Keystore AES-GCM 硬體保護；正式建置若原生加密元件載入失敗一律中止開啟，絕不靜默退回明文 SQLite，且已停用 Android 自動雲端資料庫備份。
  - **App 生物辨識／裝置密碼鎖**：預設採 **`BIOMETRIC_STRONG + Android Keystore CryptoObject`**（Class 3 指紋／硬體臉部辨識或裝置密碼）驗證每次解鎖，並於設定頁提供需確認風險的「允許 2D 臉部辨識（較低安全性）」相容開關；解鎖狀態僅存於行程記憶體，離開前景即時啟用隱私遮罩，並可獨立開關 `FLAG_SECURE` 防截圖。
  - **AES-256-GCM 加密 JSON 備份（v2 + AAD）與 CSV 匯出**：支援 10 碼以上密碼加密（PBKDF2-HMAC-SHA256 600,000 次迭代 + GCM AAD 防降級防竄改）、Android Keystore 指紋快捷加解密（A/B 雙槽安全金鑰輪換），以及還原前自動本機快照備份保護；改選明文 JSON 時需通過二次風險確認。
  - **SAF 本機資料夾自動加密備份（WorkManager）**：可授權指定本機資料夾（建議新建獨立子資料夾，如 `Documents/AccountingBackups`）並設定 ≥ 10 碼獨立密碼（由隔離的 Android Keystore AES-256-GCM 金鑰封裝），背景定期（每天／每週，帳本無異動時自動略過）產出與手動還原 100% 相容之標準 `v2` 加密備份檔，支援 7／14／30 份自動輪替（嚴格過濾檔名不誤刪他檔）、一鍵立即備份、授權失效偵測與連續失敗隱私提醒；完全離線、零新增第三方依賴（`gms`／`foss` 雙版通用，可自行搭配 Syncthing／Nextcloud 同步）。
  - **桌面小工具隱私遮罩與背景同步控制**：設定頁「隱藏小工具金額」**預設開啟**（預設顯示 `NT$ ••••`），並提供「背景自動更新股價與公開規則」開關，關閉即取消 12 小時背景網路排程。
- **台灣銀行信用卡／簽帳卡回饋引擎**
  - 內建全台灣主要發卡銀行（民營、公股、外商、純網銀、郵局）卡片回饋範本。
  - 支援百分比回饋、滿額給點、單筆／整月計算、`BigDecimal` 精確四捨五入／無條件捨去、門檻條件與點數折抵實付試算。
  - 內建 **不回饋自動排除偵測**（四大超商、全聯／大全聯、電信費、公用事業、稅費、小額支付等），並支援 HTTPS 單向同步公開規則檔（保留完整 commit SHA 釘選與 `#sha256=` 雜湊驗證）。
- **台股與美股損益追蹤（含定期定額零股、除權息日曆與含息總報酬）**
  - 資料庫層採用 `BigDecimal` 儲存持股股數與均價，消除二進位浮點誤差；支援逐批定期定額零股試算與具生效日期之台股證交稅規則引擎（區分一般股、被動式／主動式／槓反型債券 ETF 與法定停徵期限），並可於持股設定保管銀行、配息頻率與資產類別覆寫。
  - **除權息／配息日曆與跨行匯費**：帳戶股票頁內建配息日曆與年度股利總覽，依入帳銀行與保管銀行比對自動帶入跨行匯費建議（預設 `0` 或 `10` 元）與二代健保試算；支援標記已入帳並選擇同步產生收入明細、取消入帳回滾、股利再投入更新持股加權平均成本，以及於持股總覽／明細卡同步顯示含息總報酬。
  - 整合臺灣證券交易所（TWSE／OTC）與 Yahoo Finance 公開報價與即時匯率，支援未實現損益圖表與每日損益通知（含累計含息總報酬與 7 日內即將除息／發放提醒；若僅持有台股，週六、週日休市期間自動免打擾）。
  - 設定頁另提供選配的 **實驗性截圖辨識持股（Beta，預設關閉）**，以本機離線 ML Kit 中文 OCR 解析券商截圖（註：因各家券商排版差異，不一定會成功，建議辨識後手動覆核）。
- **資產配置目標與再平衡試算（Asset Allocation & Rebalancing）**
  - 圖表頁新增第 4 分頁「**資產配置**」，以莫蘭迪甜甜圈圖整合呈現現金／存款、個股與 ETF 配置現況；目前佔比與再平衡分母嚴格以正向總資產（`現金 + 個股 + ETF`）計算，負債（信用卡未繳）獨立呈現於「淨資產 = 總資產 − 負債」摘要列，避免負債稀釋投資部位佔比。
  - 支援自訂目標權重（加總 100%）與偏離警示門檻，並提供 **僅加碼投入**（採最大餘額法確保各類別建議金額加總精準等於新投入本金）與 **完全對齊**（顯示買進／賣出建議）雙模式再平衡試算。
- **拆分記帳與應收代墊追蹤（Split Transaction & Reimbursement）**
  - 單筆支出（如聚餐代墊、大賣場混買）可拆分為多個大分類／小分類與個別備註，即時檢核已分配與剩餘未分配金額並提供「填入剩餘」快捷鍵。
  - 支援將拆分項目獨立標記為「應收代墊款」並記錄對象名稱：自動排除於個人實際消費圓餅圖與月度個人支出統計，同時維持帳戶扣款與信用卡回饋依母筆總刷卡額計算。
  - 帳戶頁內建「待收回代墊追蹤」摘要卡片，支援一鍵結清並可選同步產生「代墊沖銷」入帳紀錄回補帳戶餘額（標記為不計入個人月度收入）；另提供「取消結清」回滾與已結清子項防呆編輯鎖定，避免產生孤兒沖銷帳。
- **柔和莫蘭迪深淺主題、內建記帳計算機鍵盤與桌面小工具**
  - **記帳表單內建緊湊 5×4 計算機鍵盤**：點擊金額、消費原價、點數折抵金額或拆分明細金額欄即可從底部滑出內建計算機，全程採 `BigDecimal` 精確執行先乘除後加減四則運算（支援小數與 `00` 快捷鍵），單列即時預覽千分位算式與試算結果並一鍵「填入」四捨五入後之新台幣整數，且自動與系統文字鍵盤互斥。
  - 支援多款莫蘭迪主題與深色／淺色／跟隨系統模式，文字對比度符合 WCAG AA ≥ 4.5:1，互動元件符合 48dp 最小觸控目標與 TalkBack 語意標籤。
  - 自訂莫蘭迪圓餅圖（`drawWithCache` 最佳化，支援拆分感知與收支「大分類 → 小分類 → 依日期分組之全部消費／收入明細」三層下鑽與點選直接編輯）、大分類與子分類自動歸類、固定開支自動入帳排程、每日記帳提醒與午夜自動換日桌面小工具。

---

## 介面預覽（Screenshots）

以下畫面皆於 `v1.1.8` 實機模擬器以專案內建匿名示範帳務檔 [`samples/demo_backup.json`](samples/demo_backup.json) 全新擷取，完整展示最新莫蘭迪深淺主題、結餘可動用／鎖定資金摘要、拆分記帳與代墊追蹤、除權息日曆、資產配置再平衡、卡片回饋試算與主題設定：

| 首頁與結餘總覽 | 莫蘭迪圓餅圖表 | 資產配置與再平衡 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" width="230" alt="首頁與結餘總覽" /> | <img src="docs/screenshots/chart.png" width="230" alt="莫蘭迪圓餅圖表" /> | <img src="docs/screenshots/allocation.png" width="230" alt="資產配置與再平衡" /> |

| 帳戶與代墊追蹤 | 台灣卡片與回饋試算 | 台美股損益與配息日曆 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/account.png" width="230" alt="帳戶與代墊追蹤" /> | <img src="docs/screenshots/cards.png" width="230" alt="台灣卡片與回饋試算" /> | <img src="docs/screenshots/stock.png" width="230" alt="台美股損益與配息日曆" /> |

| 台股券商算法設定 | 莫蘭迪深色模式 | 主題配色與深淺外觀 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/stock_config.png" width="230" alt="台股券商算法設定" /> | <img src="docs/screenshots/dark_mode.png" width="230" alt="莫蘭迪深色模式" /> | <img src="docs/screenshots/settings.png" width="230" alt="主題配色與深淺外觀" /> |

---

## 5 秒快速體驗示範資料（Demo Mode）

專案內附一份**完全匿名的台灣情境示範帳務檔（v3）**：[`samples/demo_backup.json`](samples/demo_backup.json)，內含：
- 現金、國泰世華、台新 Richart（預設示範為「已鎖定」緊急預備金帳戶）、中國信託與 3 張常見台灣卡片（國泰 CUBE、台新 @GoGo、中信 LINE Pay 簽帳金融卡）
- 橫跨兩個月的日常收支、固定支出（房租／串流訂閱／電信費）、超商／全聯不回饋案例、點數折抵案例與「部門聚餐代墊」拆分記帳範例
- 台美股範例持股（`0050`、`2330`、`AAPL`）、除權息／配息紀錄（含已入帳與預估配息）與資產配置目標權重

**載入方式：**
1. 將 [`samples/demo_backup.json`](samples/demo_backup.json) 存到手機或模擬器的下載資料夾。
2. 開啟 App → 前往 **設定** → **從備份檔還原 (JSON)** → 選擇 `demo_backup.json`。
3. 即可立即體驗結餘可動用／鎖定拆分、圓餅圖、資產配置再平衡、拆分代墊追蹤、卡片回饋試算、股票配息與桌面小工具！

---

## 技術架構與目錄說明

- **語言與 UI**：Kotlin、Jetpack Compose、Material 3、Navigation Compose
- **架構模式**：單向資料流（UDF）+ MVVM（`ViewModel` + `StateFlow`）+ Repository Pattern
- **本機儲存**：Room Database（v1 → v18 完整 Migration 鏈 + Schema JSON 匯出）+ SQLCipher 全庫加密
- **核心領域層**：純 Kotlin 計算引擎與解耦領域列舉（`domain/model/DomainEnums.kt`）

```text
app/src/main/java/com/example/accounting/
├── data/
│   ├── backup/          # 完整 JSON 備份序列化（v3，含拆分、配息、資產配置目標與 v1/v2 向下相容）、防溢位驗證、AES-256-GCM 加解密與 SAF 自動加密備份
│   ├── local/           # Room Database (v18)、SQLCipher 加密遷移、DAO、Entity（含 transaction_splits、stock_dividends）、台灣銀行目錄
│   ├── ocr/             # 純本機離線 ML Kit 持股截圖 OCR 引擎（Beta，預設關閉）
│   ├── remote/          # 證交所/Yahoo 股價服務、GitHub 規則 JSON（含 SHA-256 驗證）與版本檢查
│   └── repository/      # 模組化資料存取與輔助類別（交易、卡片、持股、配息、固定開支、分類、備份匯出）
├── domain/
│   ├── calculator/      # 內建計算機引擎、卡片回饋、排除規則、股票估值、除權息試算、資產配置再平衡、圓餅圖、自動分類等純計算引擎
│   ├── model/           # 獨立於 Room 的領域列舉（DomainEnums）
│   ├── ocr/             # 券商庫存截圖解析與分批零股演算法
│   └── util/            # 固定 Asia/Taipei 日期格式化與 runCatchingCancellable 工具
├── notification/        # 每日記帳提醒、固定開支、背景同步、自動加密備份與股票損益／除權息 WorkManager 排程
├── security/            # 生物辨識／裝置密碼 App 鎖、SQLCipher 密鑰管理、指紋／自動備份金鑰箱、資產配置偏好與法律條款
├── ui/                  # Home、Chart（含資產配置）、Account（含代墊與配息日曆）、Recurring、Settings Compose 畫面與莫蘭迪深淺主題
└── widget/              # 莫蘭迪桌面小工具（AppWidgetProvider + 午夜換日 Worker）
```

---

## 本機建置與測試說明

### 環境需求
- **Android Studio**：支援 AGP `9.5.3` 與 Android SDK `37`（`compileSdk = 37`）之版本
- **JDK**：JDK `25`（已配置於 `gradle/gradle-daemon-jvm.properties`）
- **Gradle**：使用專案內建 Wrapper（`9.6.0`）

### 常用指令

```bash
# 1. 取得程式碼
git clone https://github.com/Jimmy072021/accounting-android.git
cd accounting-android

# 2. 執行所有 JVM / Robolectric 單元與整合測試（涵蓋 gms 與 foss 雙變體）
./gradlew testGmsDebugUnitTest testFossDebugUnitTest

# 3. 執行 Android Lint 靜態檢查（涵蓋 gms 與 foss 雙變體）
./gradlew lintGmsDebug lintFossDebug

# 4. 編譯 Debug APK（gms 標準版 / foss 純開源版）
./gradlew assembleGmsDebug assembleFossDebug

# 5. 編譯正式簽章 Release APK（須先複製 keystore.properties.example 為 keystore.properties）
./gradlew assembleGmsRelease assembleFossRelease

# 6. 本機測試 R8 Release 建置（無正式 keystore 時明確允許以 Debug 憑證簽章）
./gradlew assembleGmsRelease assembleFossRelease -PallowDebugReleaseSigning=true
```

> **測試覆蓋範圍與專案成熟度透明說明**：
> - **JVM 單元測試與 Robolectric 本機整合測試**（`./gradlew testGmsDebugUnitTest testFossDebugUnitTest`）於每次 CI 自動執行，涵蓋核心計算引擎（卡片回饋、帶生效日之台股證交稅規則、股票估值與含息總報酬、除權息與跨行匯費、資產配置與再平衡、拆分感知圓餅圖、定期開支）、`BackupCrypto` 加解密、`FullBackupSerializer`（v3 與 v1/v2 相容）、Room `MigrationTestHelper`（v1 → v18 與 schema 升級）、DAO 餘額與代墊沖銷 SQL、ViewModel 狀態流與安全規則驗證。
> - **真機／模擬器 Instrumentation 與 Compose UI 測試**（`app/src/androidTest/`）涵蓋正式 `applicationId`、真實 SQLCipher WAL 遷移／中斷恢復／Fail-Closed、加密備份還原往返及核心 Compose UI 互動測試，於非 Dependabot PR、每週排程與手動 CI 自動於 Android 模擬器執行；完整跨廠牌真機回歸與公開測試版穩定化流程請見 [`RELEASING.md`](RELEASING.md)。
> - **成熟度與備份建議**：本專案目前為單人維護之積極演進階段，雖已建立自動化測試與還原前加密快照保護，仍強烈建議日常使用時定期透過「設定 → 匯出完整備份檔 (JSON)」留存外部備份。

---

## 遠端規則檔格式、簽章驗證與發行流程

- 卡片回饋範本、不回饋排除清單與台股證交稅規則範例：
  - [`samples/card_presets.sample.json`](samples/card_presets.sample.json)
  - [`samples/reward_exclusions.sample.json`](samples/reward_exclusions.sample.json)
  - [`samples/stock_tax_rules.sample.json`](samples/stock_tax_rules.sample.json)
- 預設遠端規則檔網址均以 **40 碼 commit SHA 與 `#sha256=` 內容雜湊雙重釘選**，並支援自訂來源延續相同完整性驗證。
- **官方 APK 簽章憑證指紋與建置來源驗證（Build Provenance）**：
  - 官方簽章憑證 SHA-256 指紋：
    `B5:F7:AE:C1:A8:4E:E8:57:4B:29:29:96:79:A6:40:46:41:FC:FD:62:51:71:ED:B9:8C:38:4F:AD:01:9E:48:1E`
  - 驗證 APK 簽章與 GitHub Actions 建置來源證明：
    ```bash
    apksigner verify --print-certs Accounting-<version>.apk
    gh attestation verify Accounting-<version>.apk --repo Jimmy072021/accounting-android
    ```
- 正式版本打包、Gradle 依賴雜湊驗證（`gradle/verification-metadata.xml`）、公開測試版（Pre-release）與跨廠牌真機遷移測試矩陣請參閱 [`RELEASING.md`](RELEASING.md)。

---

## 免責聲明、隱私原則與開源授權

- 本程式僅為個人日常收支紀錄與資產試算輔助工具，**不構成任何投資建議、稅務或會計憑證**。
- 股價、匯率、稅費與信用卡回饋金額均為輔助試算值，實際金額請一律以各證券商與發卡銀行之正式帳單為準。
- 完整法律與法遵文件：
  - 隱私權與第三方連線揭露：[`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)
  - 使用條款與責任邊界：[`TERMS_OF_USE.md`](TERMS_OF_USE.md)
  - 開源授權與第三方元件（含 Google ML Kit 專有條款）：[`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)
  - 安全性政策與漏洞回報：[`SECURITY.md`](SECURITY.md)
  - App 內建同步條款文本（`v3`）：[`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt)
- 歡迎透過 [Issues](../../issues) 回報問題或更新銀行卡片規則，詳見 [`CONTRIBUTING.md`](CONTRIBUTING.md)。
- 本 App 的應用程式圖示（Icon）係由 **Gemini** 生成。
- 本專案採用 **GNU General Public License v3.0 (GPL-3.0)** 開源授權，詳見 [`LICENSE`](LICENSE) 與 App 內「設定 → 安全隱私與法律條款 → 開源授權（GPL-3.0）」。

### AI 輔助開發聲明

本專案在開發過程中大量使用生成式人工智慧工具協助產生程式碼、設計功能及進行除錯。

專案維護者負責需求規劃、功能整合、測試及版本發布。部分程式碼可能由 AI 工具直接生成，其著作權保護狀態應依適用法律及實際創作過程判斷。

本專案依 LICENSE 所載之 GPL-3.0 條款發布。該授權不代表專案維護者對所有 AI 生成內容或第三方內容均享有專有著作權。

第三方函式庫、SDK、圖片、字型及其他素材仍依各自適用的授權條款處理。

---

## 版本更新紀錄（Release History）

完整變更紀錄維護於 [`CHANGELOG.md`](CHANGELOG.md)。

### `v1.1.9`（2027-01-02，穩定版）
- **記帳表單新增「內建 5×4 計算機鍵盤」**：
  - 新增 [`AmountCalculatorEngine.kt`](app/src/main/java/com/example/accounting/domain/calculator/AmountCalculatorEngine.kt)，全程採 `BigDecimal` 執行先乘除後加減四則運算（支援小數、`00` 快捷鍵、連續 `=` 結算、除以 0／負數／上限防呆與千分位算式格式化），套用時以 `RoundingMode.HALF_UP` 轉為新台幣整數 `Long`。
  - 新增 [`CalculatorKeyboardPanel.kt`](app/src/main/java/com/example/accounting/ui/components/CalculatorKeyboardPanel.kt)（緊湊 5×4 鍵盤比例＋單列目標標籤／算式／即時預覽欄，適配莫蘭迪深淺色主題與觸覺回饋）與 [`CalculatorAmountInputBox`](app/src/main/java/com/example/accounting/ui/components/CalculatorKeyboardPanel.kt)。
  - 完整整合至 [`AddEditTransactionSheet.kt`](app/src/main/java/com/example/accounting/ui/components/AddEditTransactionSheet.kt) 主金額／消費原價、[`TransactionRewardAndDiscountSection.kt`](app/src/main/java/com/example/accounting/ui/components/TransactionRewardAndDiscountSection.kt) 折抵金額與 [`TransactionSplitEditorSection.kt`](app/src/main/java/com/example/accounting/ui/components/TransactionSplitEditorSection.kt) 各筆拆分明細金額，支援自動帶入既有金額加減試算、與系統文字鍵盤（IME）自動互斥，以及展開時按返回鍵優先收起計算機。
  - 新增 [`AmountCalculatorEngineTest.kt`](app/src/test/java/com/example/accounting/domain/calculator/AmountCalculatorEngineTest.kt) 11 項測試案例，並鎖定 [`AccountingCalculatorsTest.kt`](app/src/test/java/com/example/accounting/AccountingCalculatorsTest.kt) 債券 ETF 跨年稅率測試日期（單元測試達 **208 項**，GMS 與 FOSS 雙變體與 Lint 全數通過）。

### `v1.1.8`（2026-12-30，穩定版）
- **本月累積可用結餘與資產總覽新增「可動用／已鎖定」金額小字提示**：
  - 於 [`TransactionDao.kt`](app/src/main/java/com/example/accounting/data/local/dao/TransactionDao.kt)、[`AccountingRepository.kt`](app/src/main/java/com/example/accounting/data/repository/AccountingRepository.kt) 與 [`RolloverBalanceCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/RolloverBalanceCalculator.kt) 新增 `observeLockedNetFlowUpTo` 與 `MonthlyBalanceSummary` 鎖定拆分欄位，僅針對**本月累積可用結餘內部**實際流向已鎖定常規帳戶的資金計算（不含帳戶期初餘額），保證 `可動用 + 已鎖定 == 本月累積可用結餘`，若結餘中無鎖定資金或透支則完全隱藏。
  - 首頁「本月累積可用結餘」下方（[`HomeScreen.kt`](app/src/main/java/com/example/accounting/ui/home/HomeScreen.kt)）與圖表頁「結餘佔比」摘要下方（[`ChartScreen.kt`](app/src/main/java/com/example/accounting/ui/chart/ChartScreen.kt)）即時呈現 `🔒 可動用 NT$ ... · 已鎖定 NT$ ...`；帳戶頁頂部「總資產淨值」卡片（[`AccountScreen.kt`](app/src/main/java/com/example/accounting/ui/account/AccountScreen.kt)）同步提供全帳戶 `總可動用 · 已鎖定` 彙總。
  - 補齊 [`HomeViewModelTest.kt`](app/src/test/java/com/example/accounting/ui/home/HomeViewModelTest.kt) 完整測試（單元測試達 **197 項**，GMS 與 FOSS 雙變體與 Lint 全數通過）。
- **資產配置環狀圖中心對齊與介面文案精簡**：修正 [`MorandiPieChart.kt`](app/src/main/java/com/example/accounting/ui/components/MorandiPieChart.kt) 中心文字寬度未隨實際圓環內徑收斂的問題，並精簡 [`AssetAllocationCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/AssetAllocationCalculator.kt) 圓心標題為 `總資產` 及 [`AssetAllocationSection.kt`](app/src/main/java/com/example/accounting/ui/chart/AssetAllocationSection.kt) 摘要卡片文案，確保圓環中心嚴格置中、不碰觸圓弧。
- **全面翻新 `README.md` 最新版介面預覽截圖與 v3 示範帳務檔**：升級 [`samples/demo_backup.json`](samples/demo_backup.json) 至備份格式 v3（新增鎖定預備金轉存範例、拆分代墊聚餐交易、台股除權息紀錄與資產配置目標），並以實機模擬器重新擷取全部 9 張最新版介面預覽（新增資產配置與再平衡頁面）。

### `v1.1.7`（2026-12-30，穩定版）
- **新增「拆分記帳與代墊追蹤（Split Transaction & Reimbursement）」完整功能**：
  - **多分類拆分與即時差額檢核**：於支出記帳彈窗（[`AddEditTransactionSheet.kt`](app/src/main/java/com/example/accounting/ui/components/AddEditTransactionSheet.kt)、[`TransactionSplitEditorSection.kt`](app/src/main/java/com/example/accounting/ui/components/TransactionSplitEditorSection.kt)）開啟「拆分此筆交易」後，可自由新增多筆子項目（金額、大分類／小分類、個別備註）並提供「填入剩餘」快捷鍵；即時顯示已分配與剩餘未分配金額，差額不為 0 時防止儲存。
  - **應收代墊款標記與不扭曲圓餅圖／回饋統計**：任一拆分項目可標記為「應收代墊款」並填入對象名稱；[`PieChartCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/PieChartCalculator.kt) 與月度個人支出統計自動改以拆分明細入帳並預設排除應收代墊款，同時維持帳戶真實扣款與信用卡額度／回饋以母筆總刷卡金額計算。
  - **一鍵結清回補帳戶、取消結清回滾與已結清防呆保護**：帳戶頁新增 [`ReimbursableSplitsCard.kt`](app/src/main/java/com/example/accounting/ui/account/ReimbursableSplitsCard.kt) 集中管理待收回與已結清代墊款，結清時可一鍵建立 `isReimbursementSettlement` 沖銷入帳紀錄回補所選帳戶餘額（不計入個人月度收入）；提供 [`unsettleReimbursableSplit`](app/src/main/java/com/example/accounting/data/repository/AccountingRepository.kt) 隨時取消結清並選擇是否連帶刪除沖銷紀錄，且編輯器與資料層均鎖定已結清子項防誤刪、防改金額與防刪母筆，避免產生孤兒沖銷帳。
  - **Room Schema 升級（v16 → v17 → v18）與備份 v3 向下相容**：新增 [`TransactionSplitEntity.kt`](app/src/main/java/com/example/accounting/data/local/entity/TransactionSplitEntity.kt)（`transaction_splits` 外鍵 `ON DELETE CASCADE`）與 [`StockDividendEntity.kt`](app/src/main/java/com/example/accounting/data/local/entity/StockDividendEntity.kt)（`stock_dividends` 外鍵 `ON DELETE CASCADE`），建立 `MIGRATION_16_17` 與 `MIGRATION_17_18`（匯出 `17.json`、`18.json`）；完整納入 [`FullBackupSerializer.kt`](app/src/main/java/com/example/accounting/data/backup/FullBackupSerializer.kt)（`backupVersion = 3`）並 100% 向下相容舊版 v1／v2 備份檔。
- **新增「投資與資產負債進階模組」**：
  - **除權息／配息日曆、跨行匯費與含息總報酬率**：新增 [`StockDividendCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/StockDividendCalculator.kt)、[`StockDividendRepositoryHelper.kt`](app/src/main/java/com/example/accounting/data/repository/StockDividendRepositoryHelper.kt) 與 [`StockDividendCalendarCard.kt`](app/src/main/java/com/example/accounting/ui/account/StockDividendCalendarCard.kt)；支援保管銀行／配息頻率／資產類別覆寫設定、依保管銀行自動建議跨行匯費（`0` 或 `10` 元）與二代健保計算、標記已入帳並可選寫入收入明細、取消入帳回滾、股利再投入自動重算加權平均成本，並於持股總覽與每日損益通知加入含息總報酬與 7 日內除息／發放提醒。
  - **資產配置目標與再平衡試算**：新增 [`AssetAllocationCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/AssetAllocationCalculator.kt)、[`AssetAllocationPreferences.kt`](app/src/main/java/com/example/accounting/security/AssetAllocationPreferences.kt) 與 [`AssetAllocationSection.kt`](app/src/main/java/com/example/accounting/ui/chart/AssetAllocationSection.kt)，於圖表頁新增「資產配置」第 4 分頁；佔比與再平衡分母嚴格採用正向總資產（`現金 + 個股 + ETF`，不含負債），負債獨立呈現於淨資產摘要列，支援自訂目標權重與偏離警示門檻，以及「僅加碼投入（最大餘額法）」與「完全對齊」雙模式再平衡試算。
- **安全性審查防禦再加固**：
  - **App 更新檢查補上官方 APK SHA-256 雜湊核對**：[`AppUpdateChecker.kt`](app/src/main/java/com/example/accounting/data/remote/AppUpdateChecker.kt) 自動解析 GitHub Release `digest`／`SHA256SUMS.txt` 對應變體之雜湊值，並於更新對話框與通知呈現供使用者下載前核對。
  - **敏感記憶體清零與免鎖寬限期收斂**：[`BackupCrypto.kt`](app/src/main/java/com/example/accounting/data/backup/BackupCrypto.kt) 於解密完成後在 `finally` 區塊同步清零 `decryptedBytes` 與解壓後 `plainBytes`；[`AccountingApplication.kt`](app/src/main/java/com/example/accounting/AccountingApplication.kt) 將外部檔案選擇器免重鎖寬限期由 3 分鐘縮短為 60 秒單次消費；補齊自訂遠端規則網址完整性驗證提示與 R8 規則維護說明。
- **自動化測試擴充至 195 項**：補齊 Room `v1 → v18` 與 `v16 → v17 → v18` 遷移、`ON DELETE CASCADE`、拆分圓餅圖與下鑽覆寫、除權息匯費／再投入／含息總報酬、資產配置與雙模式再平衡、備份 v3／v2／v1 相容性、結清／取消結清防呆與更新雜湊解析等完整單元與整合測試（GMS 與 FOSS 雙變體與 Lint 全數通過）。

### `v1.1.6`（2026-12-28，穩定版）
- **圖表統計頁新增「大分類 → 小分類 → 全部消費／收入紀錄」三層下鑽**：於「支出總表」與「收入總表」點進大分類後，可直接點選任一小分類（含未指定小分類項目），展開該月份所有對應紀錄並**依日期由新到舊分組**顯示（清楚標示 `M月d日 週X`、當日筆數與小計、帳戶／卡片／備註與折抵資訊，支出模式亦同步更新該小分類每日平均）；點選單筆紀錄即可直接編輯或刪除，系統返回鍵依序退回小分類圖表與大分類總表。
- **圓餅圖外圍標籤支援完整顯示所有分類**：移除 [`MorandiPieChart.kt`](app/src/main/java/com/example/accounting/ui/components/MorandiPieChart.kt) 原本僅顯示前 6 名分類標籤的上限，並升級動態高度計算、頂底分層拱橋與上下行獨立走廊演算法，確保多分類（如 12 個以上）皆可完整顯示且零重疊、不切環、不交叉，未滿 1% 之正金額分類顯示為 `<1%`。
- **回饋／不回饋入口按鈕年份改為動態隨時間與規則更新**：新增 [`CardRewardExclusionRules.resolveDisplayYear`](app/src/main/java/com/example/accounting/domain/calculator/CardRewardExclusionRules.kt)，將卡片總覽、回饋摘要與記帳頁 3 處不回饋清單／指南按鈕年份改為取「有效規則檔 `updatedAt` 年份」與「台北時區當下年份」較新者，跨年或提前同步新年份規則檔時自動更新；單元測試擴充至 **175 項**。

### `v1.1.5`（2026-12-25，穩定版）
- **正式推出「自動加密備份（本機指定資料夾）」功能（SAF + WorkManager）**：由 `v1.1.5-beta.1` 升級為正式穩定版；使用者可於設定頁授權本機指定資料夾（支援持久讀寫授權與失效即時提示）並設定 ≥ 10 碼獨立密碼（由隔離之 Android Keystore AES-256-GCM 金鑰封裝），背景排程定期（每天／每週，帳本無異動時自動略過）產出與手動還原 100% 相容之標準 `v2`（AES-256-GCM + GZIP + AAD）強制加密備份檔，並自動輪替保留最新 7／14／30 份；支援一鍵立即備份、連續失敗隱私提醒，完全離線且零新增第三方依賴（`gms`／`foss` 雙版通用）。
- **修復 SQLCipher 明文資料庫轉加密遷移於 Android 實機／模擬器失敗問題**：修正 [`DatabaseEncryptionHelper.kt`](app/src/main/java/com/example/accounting/data/local/DatabaseEncryptionHelper.kt) 開啟舊明文 DB 時缺少 `CREATE_IF_NECESSARY` 且呼叫 `rawExecSQL` 吞錯導致 `ATTACH DATABASE` 靜默失敗（`invalid target database encrypted`），改為顯式停用 WAL、使用 `OPEN_READWRITE or CREATE_IF_NECESSARY` 與會拋錯之 `execSQL`，徹底修復 Android 模擬器儀器化 CI 測試。
- **SAF 自動備份實機相容與可靠度強化**：
  - 改採單一點號檔名（`*_enc.json`）避免 Android `ExternalStorageProvider` 附加雙副檔名 `.json.json`，並相容輪替清理舊 `.enc.json`、雙副檔名與同秒防衝突檔名。
  - 相容第三方文件供應商（SD 卡／雲端供應商）之 SAF 寫入模式降級（`"w"`／預設串流），並透過 `Mutex` 互斥鎖與 15 分鐘初始排程延遲避免手動立即備份與背景 Worker 併發競態。
  - 補齊分類、固定開支與手動卡片回饋異動之帳本變更通知，確保任何資料變動都會觸發下一次定期自動備份；於設定頁主動檢查 SAF 持久授權狀態、改用 `rememberSaveable` 避免旋轉遺失引導流程，並於重新授權資料夾時清除舊錯誤狀態。

### `v1.1.4`（2026-12-14，穩定版）
- **每日股票損益通知：僅持台股時六日自動免打擾**：於 [`StockPnlReportWorker.kt`](app/src/main/java/com/example/accounting/notification/StockPnlReportWorker.kt) 新增 `StockPnlNotificationPolicy`，若目前持股全為台股（`TWD` 或 `.TW` / `.TWO`），台北時間週六、週日休市期間不發送通知亦不查價（持有美股／海外股者週末仍照常通知；設定頁手動測試通知不受限制），並於資料庫讀取暫時失敗時改以 `Result.retry()` 避免誤判。
- **App 鎖預設 `BIOMETRIC_STRONG + CryptoObject` 強生物辨識與選配 2D 臉部辨識開關**：[`AppLockHelper.kt`](app/src/main/java/com/example/accounting/security/AppLockHelper.kt) 預設透過 Android Keystore `CryptoObject` 驗證每次解鎖（強化改用裝置密碼與 OEM HAL 容錯防競態），僅支援 Class 2 臉部辨識的裝置可於設定頁確認風險後主動開啟「允許 2D 臉部辨識（較低安全性）」；鎖定畫面文案與圖示同步隨設定動態切換。
- **全面隱私與靜態加密加固（Fail-Closed）**：
  - 所有資料庫明文測試開關以 `BuildConfig.DEBUG` 編譯期鎖定（Release 版完全移除），`onOpen` 驗證磁碟檔頭且異常不再被預熱吞錯，確保正確重置單例並進入安全恢復頁。
  - SQLCipher 密鑰改以可清零 `ByteArray` 全程傳遞；設定頁改於背景 IO 非同步偵測並顯示本機 Keystore 主金鑰實際硬體保護層級（StrongBox／TEE／軟體模擬）。
  - 桌面小工具「隱藏小工具金額」改為**預設開啟**；匯出備份改選「明文 JSON」時需通過二次風險確認；新增「背景自動更新股價與公開規則」開關並於隱私權政策完整揭露；開機排程接收器補齊 `RECEIVE_BOOT_COMPLETED` 權限。
- **台股證交稅生效日期規則引擎**：新增 [`TaiwanStockTaxRules.kt`](app/src/main/java/com/example/accounting/domain/calculator/TaiwanStockTaxRules.kt) 與遠端規則同步，明確區分被動式債券 ETF（現行停徵期限至 `2026-12-31`）、主動式債券 ETF（`00*D`）與槓桿／反向型債券 ETF。
- **更新檢查與供應鏈完整性升級**：修正 [`AppUpdateChecker.kt`](app/src/main/java/com/example/accounting/data/remote/AppUpdateChecker.kt) 支援完整 SemVer 2.0.0 預發版比對（`beta` 可正確升級至正式版）並依 GMS／FOSS 變體精準選取對應 APK；導入 Gradle SHA-256 依賴驗證（[`verification-metadata.xml`](gradle/verification-metadata.xml)）、GitHub Build Provenance Attestation、遠端規則檔全面釘選 commit SHA + `#sha256=`，以及僅限 `v*` 標籤簽章的 Release 工作流程防護；單元測試擴充至 **165 項**並補齊 Compose UI 儀器化測試。

### `v1.1.3`（2026-12-09，穩定版）
- **App 鎖定新增支援「臉部辨識」與指紋並行解鎖**：調整 [`AppLockHelper.kt`](app/src/main/java/com/example/accounting/security/AppLockHelper.kt) 改採 `BIOMETRIC_WEAK or DEVICE_CREDENTIAL`（搭配 `setConfirmationRequired(false)`）並更新 [`AppLockAndRecoveryScreens.kt`](app/src/main/java/com/example/accounting/ui/security/AppLockAndRecoveryScreens.kt) 解鎖按鈕同時呈現指紋與臉部圖示，讓支援臉部辨識的 Android 裝置不再只限指紋解鎖（加密備份快捷金鑰 [`BiometricBackupVault.kt`](app/src/main/java/com/example/accounting/security/BiometricBackupVault.kt) 仍維持 `BIOMETRIC_STRONG + CryptoObject` 最高等級保護）。
- **修正股票卡片 `NT$` 下方當日漲跌偶發顯示灰色 `0.00 (0.00%)` 問題**：強化 [`StockPriceService.kt`](app/src/main/java/com/example/accounting/data/remote/StockPriceService.kt) 昨收價（`previousClose`）多層補救機制——Yahoo `range=1d` 若回傳 `chartPreviousClose == 現價` 或缺漏，依序從 `regularMarketChangePercent`、`fulldayChange`、`range=5d` 前一交易日收盤價與台股 TWSE 官方昨收價 `y` 還原，同時避免 Yahoo 429/5xx 限流時誤將 TWSE 昨收價當作現價覆寫；[`StockHoldingDao.kt`](app/src/main/java/com/example/accounting/data/local/dao/StockHoldingDao.kt) 亦改為僅在 `previousClose > 0` 時更新昨收價，避免部分報價清空既有漲跌基準（單元測試擴充至 **147 項**）。
- **修正關閉「防截圖」後仍無法截圖**：調整 [`MainActivity.kt`](app/src/main/java/com/example/accounting/MainActivity.kt) 之 `FLAG_SECURE` 套用邏輯，不再因同時開啟「App 生物辨識鎖」而強制鎖死截圖；當「防截圖與切換畫面隱藏」為關閉且已完成解鎖時，即可正常截圖，並於上鎖／切出背景遮簾期間與 Android 13+ 多工切換縮圖維持隱私保護。
- **修正 SQLCipher 明文轉加密遷移保留資料庫版本號**：於 [`DatabaseEncryptionHelper.kt`](app/src/main/java/com/example/accounting/data/local/DatabaseEncryptionHelper.kt) 執行 `sqlcipher_export` 後顯式複製原始 `PRAGMA user_version`，確保舊版明文資料庫遷移至加密資料庫後與 Room Schema 版本完全一致。
- **GitHub Actions CI／Release 工作流程升級**：全面升級並釘選最新 Node 24 相容 GitHub Actions commit SHA，補齊 Android 模擬器測試步驟之 SDK 授權與診斷報告上傳，並排除 Dependabot PR 觸發不必要的模擬器工作造成 CI 紅燈。

### `v1.1.2`（2026-12-09）
- **深色模式重新配色與圖層階層優化**：改採乾淨的中性石墨炭黑基底（`#0F1113`），讓 8 款莫蘭迪主題在深色模式下各自融入極低比例色相而不偏綠濁；校正背景、卡片、彈窗與內嵌區塊的明暗層級，補齊 Material 3 `surfaceContainer*` 消除預設紫灰底色，並拋光底部懸浮導覽列高光描邊、帳戶／圖表頁分頁標籤與圓餅圖卡片一致度。
- **冷啟動與載入速度大幅提速**：將 SQLCipher 資料庫預熱、`ensureSeeded` 檢查與背景排程移至非同步 IO 執行，首頁改採平滑載入佔位避免開啟卡頓；次要分頁 ViewModel 改為按需建立，並最佳化交易查詢（去多餘 JOIN）與帳戶餘額群組聚合 SQL，縮短首頁與切換分頁等待時間。
- **`gms` / `foss` 雙發行版本（純開源 GPL-3.0 合規）**：拆分 `gms`（標準版，含選配 ML Kit 截圖辨識 Beta）與 `foss`（100% 純開源、零 Google Play Services 二進位依賴），移除安裝期 ML Kit 預載標籤，並於 Release 同步發布雙版本 APK 與 `SHA256SUMS.txt`。
- **獨立安全審查中高風險全數修復**：強化股價與遠端規則檔下載大小上限與驗證、新增設定頁「從還原前安全快照一鍵回復」與資料庫金鑰異常重建逃生閥、強化所有背景 Worker／桌面小工具於金鑰異常時防崩潰容錯，自動化單元與整合測試擴充至 **143 項**（`gms` 與 `foss` 雙變體全數通過）。

### `v1.1.1`（2026-12-08）
- **台股估值設定（對齊各家券商）**：股票頁新增「估值設定」功能，支援切換台股市值取整方式（無條件捨去／四捨五入，解決如口袋證券等券商與預設相差 1 元的狀況）及自訂賣出手續費折數（`0.1`～`10.0` 折），即時連動持股清單、校正預覽、CSV 匯出與每日損益通知。
- **資料庫加密 Fail-Closed 與中斷遷移修復**：強化 SQLCipher 金鑰管理（主備雙槽同步寫入，Keystore 解包失敗時絕不覆寫原金鑰，改顯示「重新嘗試解鎖」恢復頁）；新增啟動自動修復中斷遷移之 `.plain_bak`、`fsync` 落盤與非破壞性 `onCorruption` 保護。
- **還原前快照加密隔離與重置清除**：還原前自動快照改以 GZIP + Android Keystore AES-256-GCM 加密存於 `noBackupFilesDir` 並排除雲端備份與換機；啟動時主動清理舊版明文快照，重置所有資料時一併永久清除。
- **App 鎖最上層獨立視窗與 TalkBack 隱私防護**：鎖定與隱私遮罩改以全螢幕 `FLAG_SECURE` 獨立 Dialog 覆蓋所有開啟中的底部面板／對話框，同時清除底層語意樹防止螢幕閱讀器外洩金額。
- **大型帳本壓縮加密備份與上限提升**：完整備份預設輸出精簡 JSON（明文上限提升至 50 MB）；加密備份（v2）導入 GZIP 壓縮並以 GCM AAD 綁定壓縮標頭與 zip-bomb 防護（加密檔上限 70 MB），實測 3 萬筆交易輕鬆往返且 100% 向下相容舊版備份。
- **固定開支暫停重啟不補扣、無障礙導覽列與移轉防呆**：修正固定開支暫停後重啟或開啟自動入帳不補扣過去月份；底部導覽列預設改為「不縮起（常駐顯示）」並於 TalkBack／焦點狀態停用自動收合（符合 WCAG 2.2.1）；強化 Release 移轉警告、更新通知導向說明頁與首頁空帳本還原引導，並擴充至 **132 項自動化測試**（含 SQLCipher 真機 WAL 遷移測試、全 8 表端對端加密備份／原子回滾與 Entity 欄位反射守護）。

### `v1.1.0`（2026-12-08）
- **正式 `applicationId` 遷移（`io.github.jimmy072021.accounting`）**：脫離範例套件 ID（請舊版使用者先匯出備份再安裝新版還原）。
- **資料庫與生物辨識深度安全加固**：導入 SQLCipher 本機資料庫靜態加密（自動無縫將既有明文 DB 遷移加密）、`AppLockHelper` 強化為 `BIOMETRIC_STRONG` + Keystore `CryptoObject`、備份加密升級 v2 + GCM AAD + 10 碼最低密碼、BiometricBackupVault 改用 A/B 雙槽安全輪換、新增「隱藏小工具金額」隱私開關、遠端規則檔保留 commit SHA 並支援 `#sha256=` 驗證、GitHub Actions 全面釘選 commit SHA。
- **資料庫 v16 `BigDecimal` 持股精度與遷移驗證**：`StockHoldingEntity` 的 `shares` 與 `averageCost` 改以 `TEXT` (`BigDecimal`) 儲存並以 `MigrationTestHelper` 驗證升級；補齊還原前自動本機快照、CSV 公式注入防護、`CardRewardCalculator` 整月 ROUND 模式修正與 `CategoryDao` 預設分類防呆。
- **深色模式、WCAG AA 對比度、無障礙與全面模組化重構**：新增深色／淺色／跟隨系統模式、提升莫蘭迪配色對比度至 ≥ 4.5:1、補齊 48dp 觸控目標與 TalkBack 語意、抽離核心 UI 字串至 `strings.xml`、重構 `MorandiPieChart` 使用 `drawWithCache`、移除 `ledgerRevision` 與 `SharingStarted.Eagerly`、300ms 搜尋去彈跳、拆分所有超過 1,000 行之大型檔案，並新增 App 內 GPL-3.0 授權頁、[`RELEASING.md`](RELEASING.md) 與擴充單元測試套件。

### `v1.0.9`（2026-12-08）
- 定期定額分批股數精準估值（DB v15）與實驗性截圖辨識持股（Beta，預設關閉）；強化刪除帳戶轉帳保留、鎖定帳戶原子性、固定開支補帳與背景排程、`Asia/Taipei` 基準時區、App 鎖與防截圖、Release 簽章防線與 Room Migration／Repository 整合測試。

### `v1.0.0 – v1.0.8` 版本大整理（初期建立與功能演進）
- **核心記帳與視覺化基礎**：建立純本機 Room 記帳架構、莫蘭迪多主題介面與桌面迷你總覽小工具（Widget）；支援支出／收入圓餅圖大分類下鑽小分類、大／小分類自動歸類、底部導覽列自動縮起設定與首次啟動通知授權。
- **帳戶、卡片回饋與台美股追蹤**：內建台灣銀行信用卡／簽帳卡回饋範本與不回饋自動排除偵測（支援 GitHub Raw HTTPS 單向同步）、優化長點數名稱自適應排版、轉帳模式移除點數折抵誤用；加入銀行帳戶即時同步與舊版帳務資料自動校正；整合台美股即時報價、未實現損益圖表與 `BigDecimal` 台股精確估值。
- **隱私安全與自動化排程**：導入 App 生物辨識／裝置密碼鎖、防截圖（`FLAG_SECURE`）、AES-256-GCM 密碼加密 JSON 備份（含 Android Keystore 指紋快捷加解密）、CSV 匯出、鎖屏隱私通知（`VISIBILITY_PRIVATE`）、`WorkManager` 每日股票損益與免 Firebase 的 GitHub Releases 新版本更新推播，以及獨立隱私權政策與 Room Schema 匯出追蹤。
- 詳細逐版變更紀錄請參閱 [`CHANGELOG.md`](CHANGELOG.md)。
