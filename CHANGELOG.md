# Changelog

本專案依循 [Keep a Changelog](https://keepachangelog.com/zh-TW/1.1.0/) 格式與 [語意化版本（SemVer）](https://semver.org/lang/zh-TW/) 紀錄變更。

## [Unreleased]

## [1.0.8] - 2026-12-08

### Added
- **新版本更新推播（免 Firebase／純本機零追蹤）**：新增 [`AppUpdateChecker.kt`](app/src/main/java/com/example/accounting/data/remote/AppUpdateChecker.kt)、[`AppUpdateNotificationManager.kt`](app/src/main/java/com/example/accounting/notification/AppUpdateNotificationManager.kt) 與 [`AppUpdateCheckWorker.kt`](app/src/main/java/com/example/accounting/notification/AppUpdateCheckWorker.kt)，每 12 小時及啟動時單向 HTTPS 查詢 GitHub Releases 最新正式版；發現新版即發送系統通知，點擊通知直接開啟瀏覽器下載最新 `Accounting-<version>.apk`，並於設定頁新增開關、版本顯示與「立即檢查更新」按鈕。
- 同步更新 [`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt) 與 [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) 補充說明公開版本檢查連線範圍與通知權限用途。
- 新增 [`AppUpdateCheckerTest.kt`](app/src/test/java/com/example/accounting/data/remote/AppUpdateCheckerTest.kt) 與 [`StockValuationPrecisionTest.kt`](app/src/test/java/com/example/accounting/domain/calculator/StockValuationPrecisionTest.kt) 單元測試。

### Fixed
- 修正 [`StockValuationCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/StockValuationCalculator.kt) 台股市值、賣出手續費、證交稅、成本與當日漲跌改以十進位 `BigDecimal` 運算，根治特定股價因 IEEE 754 浮點數誤差搭配無條件捨去導致少計 1 元的問題。

## [1.0.7] - 2026-12-08

### Added
- **銀行帳戶自動同步與一鍵「立即更新」**：於「帳戶」分頁頂部新增 [`AccountSyncSummaryCard`](app/src/main/java/com/example/accounting/ui/account/AccountCardsAndStocksComponents.kt)，顯示同步狀態、上次同步時間與帳戶明細筆數；支援於 App 啟動、畫面恢復與切換至帳戶分頁時自動同步，亦可手動一鍵立即重算全部帳戶餘額與桌面小工具。
- **舊版本帳務欄位自動校正**：新增 `AccountingRepository#syncAccountBalancesAndRepairLegacyData` 與單元測試 [`LegacyTransactionSyncTest.kt`](app/src/test/java/com/example/accounting/data/repository/LegacyTransactionSyncTest.kt)，自動修正舊版升級或還原後可能殘留的卡片綁定帳戶歸屬、舊版轉帳點數／卡片欄位、非轉帳 `toAccountId` 與 `yearMonth` 不一致問題。

### Fixed
- 編輯簽帳金融卡變更綁定銀行帳戶時，同步將該卡既有的支出刷卡明細移轉至新綁定帳戶，避免銀行餘額計算偏移。

## [1.0.6] - 2026-12-08

### Fixed
- **記帳刪除與異動即時同步銀行／帳戶資料**：在記帳頁刪除、新增或修改交易後，透過資料庫交易完成後的版本號觸發（`ledgerRevision`）與主畫面／帳戶頁常駐訂閱（`SharingStarted.Eagerly`），即時更新銀行帳戶餘額、交易筆數、簽帳卡連結餘額、信用卡額度／回饋與總資產，消除切換分頁時的舊資料殘留或延遲。
- 修正帳戶與卡片操作對話框（校正餘額、刪除帳戶、刪除卡片、繳納卡費）改為依 ID 即時綁定最新狀態，避免操作當下顯示過期餘額快照，並於畫面恢復時自動同步當前月份。

## [1.0.5] - 2026-12-08

### Fixed
- 修正記帳畫面切換至「轉帳（含帳戶互轉、轉給他人、他人轉入）」時，不再顯示或套用「使用點數／折扣折抵」選項，維持僅於一般「支出」顯示。

### Changed
- 調整 Release APK 建置與 GitHub Release 發布檔名格式為 `Accounting-<versionName>.apk`（例：`Accounting-1.0.5.apk`）。

## [1.0.4] - 2026-12-08

### Added
- **圖表支出與收入總表皆支援大分類下鑽小分類**：在「支出總表」與「收入總表」點擊任一大分類列（或點選圓餅圖扇區兩次／點選「查看小分類圖表」膠囊）即可深入查看該大分類底下各小分類佔比，並支援返回總表與系統返回鍵。
- 補齊 `TransactionDao#observeMonthlyIncomeBySubcategory` 收入小分類查詢與對應單元測試（[`SubcategoryPieChartTest.kt`](app/src/test/java/com/example/accounting/domain/calculator/SubcategoryPieChartTest.kt)）。

## [1.0.3] - 2026-12-08

### Added
- 新增 **App 生物辨識／裝置密碼鎖**（`BiometricPrompt`），支援冷啟動與切換背景超過 5 秒後自動鎖定。
- 新增 **JSON 完整備份 AES-256-GCM + PBKDF2 密碼加密**（[`BackupCrypto`](app/src/main/java/com/example/accounting/data/backup/BackupCrypto.kt)），並支援選配 **Android Keystore 指紋快捷加解密金鑰箱**（[`BiometricBackupVault`](app/src/main/java/com/example/accounting/security/BiometricBackupVault.kt)），同機指紋一鍵加解密、換機仍可以密碼跨裝置還原，同時 100% 相容既有明文備份。
- 新增 **底部導覽列自動縮起時間設定**（`不縮起`、`2 秒`、`3.5 秒`、`5 秒`、`10 秒`），選擇「不縮起」時導覽列將常駐顯示且不隨捲動收合。
- 新增 [`BackupCryptoTest.kt`](app/src/test/java/com/example/accounting/BackupCryptoTest.kt) 加解密、防竄改與導覽列設定單元測試。

### Changed
- 模組化拆分大型 UI 與資料層檔案：`PaymentCardComponents.kt`、`AccountScreen.kt`、`SettingsScreen.kt` 與 `AccountingRepository.kt`。
- 同步更新 [`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt) 與 [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)，補充說明加密備份、指紋快捷金鑰箱與 App 生物辨識鎖。

## [1.0.2] - 2026-12-08

### Added
- 新增獨立公開版隱私權政策 [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)，並於設定頁與 README 補齊 Gemini 生成 App 圖示來源說明。
- 開啟 Room Database Schema 匯出追蹤（`app/schemas/`），提升後續資料庫升級維護安全性。

### Changed
- 每日股票損益定時推播改由 `WorkManager`（`StockPnlReportWorker`）於背景更新報價並發送通知，消除廣播接收器逾時（ANR）風險。
- 冷啟動時將規則與卡片快取 JSON 載入移出主執行緒，優化啟動流暢度。
- 每日記帳提醒與股票損益通知預設套用鎖定畫面隱私模式（`VISIBILITY_PRIVATE`），未解鎖前隱藏敏感金額與個股明細。
- 精準對齊 [`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt) 雲端備份範圍、首次通知授權與第三方報價來源免責條款。

## [1.0.1] - 2026-12-07

### Added
- 首次開啟 App 完成隱私條款確認後，自動跳出 Android 系統原生通知權限授權視窗（Android 13+，僅詢問一次）。

### Fixed
- 優化回饋專區與卡片回饋卡片的自適應排版（上下分層與 `FlowRow` 自動換行），修正小螢幕或大字體下長點數名稱（如 `LINE POINTS`）重疊與斷詞換行問題。

## [1.0.0] - 2026-12-07

### Added
- **純本機記帳架構（Local-First）**：使用 Room Database 保存帳戶、分類／子分類、交易明細、固定開支、卡片回饋與股票持股，無需帳號且零追蹤 SDK。
- **莫蘭迪柔和介面與桌面小工具**：支援收支圓餅圖、多主題桌面迷你總覽 Widget 與快速記帳入口。
- **台灣銀行信用卡／簽帳卡回饋引擎**：內建全台灣銀行卡片回饋範本與不回饋自動排除偵測，並支援從 GitHub Raw HTTPS JSON 單向同步最新規則。
- **台美股損益追蹤**：整合證交所／Yahoo Finance 公開報價與匯率換算，支援未實現損益圖表與每日損益通知。
- **資料主權與隱私保護**：支援完整 JSON 備份還原、CSV 匯出、防截圖（`FLAG_SECURE`）與內建隱私權及金融免責聲明。
