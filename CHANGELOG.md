# Changelog

本專案依循 [Keep a Changelog](https://keepachangelog.com/zh-TW/1.1.0/) 格式與 [語意化版本（SemVer）](https://semver.org/lang/zh-TW/) 紀錄變更。

## [1.1.9] - 2027-01-02

### Added
- **記帳表單內建緊湊 5×4 計算機鍵盤**：
  - 新增 [`AmountCalculatorEngine.kt`](app/src/main/java/com/example/accounting/domain/calculator/AmountCalculatorEngine.kt)，採 `BigDecimal` 精確執行先乘除後加減四則運算，支援小數運算、`00` 快捷鍵、連續 `=` 結算、尾端運算符即時預覽、千分位算式格式化與除以 0／負數／9 位數金額上限防呆，套用時以 `RoundingMode.HALF_UP` 四捨五入為新台幣整數 `Long`。
  - 新增 [`CalculatorKeyboardPanel.kt`](app/src/main/java/com/example/accounting/ui/components/CalculatorKeyboardPanel.kt) 與 `CalculatorAmountInputBox`：單列顯示目標欄位標籤（`金額`／`原價`／`折抵`／`拆分 #N`）、可水平捲動算式、即時試算結果與收起鍵；下方為緊湊 5×4 鍵盤（左 3 欄九宮格、第 4 欄 `÷ × − +`、第 5 欄 `⌫ C = ✓填入`），支援莫蘭迪深淺色對比優化與輕微觸覺回饋。
  - 整合至 [`AddEditTransactionSheet.kt`](app/src/main/java/com/example/accounting/ui/components/AddEditTransactionSheet.kt)、[`TransactionRewardAndDiscountSection.kt`](app/src/main/java/com/example/accounting/ui/components/TransactionRewardAndDiscountSection.kt) 與 [`TransactionSplitEditorSection.kt`](app/src/main/java/com/example/accounting/ui/components/TransactionSplitEditorSection.kt)，涵蓋主金額、消費原價、折抵金額與所有未結清拆分明細金額欄，自動帶入既有金額、與系統 IME 文字鍵盤自動互斥，並支援返回鍵優先收起計算機。
  - 新增 [`AmountCalculatorEngineTest.kt`](app/src/test/java/com/example/accounting/domain/calculator/AmountCalculatorEngineTest.kt) 11 項單元測試（全案單元測試達 **208 項**）。

### Fixed
- **固定債券 ETF 停徵期限測試日期**：[`AccountingCalculatorsTest.kt`](app/src/test/java/com/example/accounting/AccountingCalculatorsTest.kt) 明確指定 `asOfDate = 2026-12-31`（免徵）與 `2027-01-01`（回復 0.1% 證交稅），避免系統跨年後測試因預設當下日期而失敗。

## [1.1.8] - 2026-12-30

### Added
- **本月累積可用結餘與資產摘要新增「可動用／已鎖定」金額小字提示**：
  - [`TransactionDao.kt`](app/src/main/java/com/example/accounting/data/local/dao/TransactionDao.kt) 與 [`AccountingRepository.kt`](app/src/main/java/com/example/accounting/data/repository/AccountingRepository.kt) 新增 `observeLockedNetFlowUpTo`，計算截至目標月份流向已鎖定常規帳戶的累積淨額（排除期初餘額）。
  - [`RolloverBalanceCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/RolloverBalanceCalculator.kt) 於 `MonthlyBalanceSummary` 新增 `lockedBalance`、`spendableBalance` 與 `hasLockedBalance`（保證 `可動用 + 已鎖定 == 本月累積可用結餘`，無鎖定資金或透支時完全隱藏），並提供 `AccountLockBalanceSummary` 供帳戶頁總資產淨值摘要使用。
  - [`HomeViewModel.kt`](app/src/main/java/com/example/accounting/ui/home/HomeViewModel.kt)、[`HomeScreen.kt`](app/src/main/java/com/example/accounting/ui/home/HomeScreen.kt)、[`ChartViewModel.kt`](app/src/main/java/com/example/accounting/ui/chart/ChartViewModel.kt)、[`ChartScreen.kt`](app/src/main/java/com/example/accounting/ui/chart/ChartScreen.kt)、[`AccountViewModel.kt`](app/src/main/java/com/example/accounting/ui/account/AccountViewModel.kt) 與 [`AccountScreen.kt`](app/src/main/java/com/example/accounting/ui/account/AccountScreen.kt) 連動呈現一行小字鎖定資金拆分。
  - [`HomeViewModelTest.kt`](app/src/test/java/com/example/accounting/ui/home/HomeViewModelTest.kt) 補齊期初餘額排除、跨月切換、解鎖即時隱藏、夾限與透支隱藏等測試（單元測試達 **197 項**）。

### Changed
- **資產配置環狀圖中心對齊與文案精簡**：[`MorandiPieChart.kt`](app/src/main/java/com/example/accounting/ui/components/MorandiPieChart.kt) 改以 `BoxWithConstraints` 依實際圓環內徑限制中心文字寬度並精準置中；[`AssetAllocationCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/AssetAllocationCalculator.kt) 將圓心標題精簡為 `總資產`，[`AssetAllocationSection.kt`](app/src/main/java/com/example/accounting/ui/chart/AssetAllocationSection.kt) 精簡資產負債摘要卡片文案。
- **翻新示範資料與 `README.md` 介面預覽截圖**：[`samples/demo_backup.json`](samples/demo_backup.json) 升級至備份格式 `v3`（涵蓋鎖定預備金轉存範例、拆分記帳代墊交易、台股配息紀錄與資產配置目標），並以 `v1.1.8` 實機模擬器重新擷取 `docs/screenshots/` 全部 9 張最新版截圖（含新增之 `allocation.png`）。

## [1.1.7] - 2026-12-30

### Added
- **拆分記帳與代墊追蹤（Split Transaction & Reimbursement Tracking）**：
  - **Room Schema v16 → v17**：新增 [`TransactionSplitEntity.kt`](app/src/main/java/com/example/accounting/data/local/entity/TransactionSplitEntity.kt)（`transaction_splits`，`parentTransactionId` 具 `ON DELETE CASCADE` 外鍵與複合索引），於 [`TransactionEntity.kt`](app/src/main/java/com/example/accounting/data/local/entity/TransactionEntity.kt) 新增 `isReimbursementSettlement` 欄位，並於 [`AccountingDatabase.kt`](app/src/main/java/com/example/accounting/data/local/AccountingDatabase.kt) 新增 `MIGRATION_16_17` 與匯出 [`17.json`](app/schemas/com.example.accounting.data.local.AccountingDatabase/17.json)。
  - **完整備份 v2 與向下相容**：[`FullBackupSerializer.kt`](app/src/main/java/com/example/accounting/data/backup/FullBackupSerializer.kt)（`CURRENT_BACKUP_VERSION = 2`）與 [`AccountingBackupAndExportHelper.kt`](app/src/main/java/com/example/accounting/data/repository/AccountingBackupAndExportHelper.kt) 完整納入 `transactionSplits` 與 `isReimbursementSettlement`，並確保無拆分欄位之舊版 v1 備份檔可無縫還原。
  - **拆分感知統計與不扭曲信用卡回饋**：[`PieChartCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/PieChartCalculator.kt)、[`TransactionDao.kt`](app/src/main/java/com/example/accounting/data/local/dao/TransactionDao.kt)、[`ChartViewModel.kt`](app/src/main/java/com/example/accounting/ui/chart/ChartViewModel.kt)、[`ChartScreen.kt`](app/src/main/java/com/example/accounting/ui/chart/ChartScreen.kt) 與 [`HomeViewModel.kt`](app/src/main/java/com/example/accounting/ui/home/HomeViewModel.kt) 於支出圖表與月度個人統計改依各拆分明細歸類且預設排除應收代墊款，同時維持帳戶餘額與信用卡回饋以母筆總刷卡金額計算。
  - **一鍵結清、取消結清與已結清編輯保護**：[`AccountingRepository.kt`](app/src/main/java/com/example/accounting/data/repository/AccountingRepository.kt) 實作原子化 `upsertTransactionWithSplits`、`settleReimbursableSplit`（可選建立不計入個人月度收入之 `isReimbursementSettlement` 沖銷入帳紀錄回補帳戶餘額）與 `unsettleReimbursableSplit`（支援回滾狀態並選擇刪除對應沖銷紀錄），並對已結清子項與含已結清子項之母筆交易施加防呆保護，防止產生孤兒沖銷帳。
  - **拆分編輯器、列表徽章與帳戶頁代墊追蹤卡片**：新增 [`TransactionSplitEditorSection.kt`](app/src/main/java/com/example/accounting/ui/components/TransactionSplitEditorSection.kt) 與 [`ReimbursableSplitsCard.kt`](app/src/main/java/com/example/accounting/ui/account/ReimbursableSplitsCard.kt)，整合至 [`AddEditTransactionSheet.kt`](app/src/main/java/com/example/accounting/ui/components/AddEditTransactionSheet.kt)、[`TransactionListItem.kt`](app/src/main/java/com/example/accounting/ui/components/TransactionListItem.kt)、[`AccountViewModel.kt`](app/src/main/java/com/example/accounting/ui/account/AccountViewModel.kt) 與 [`AccountScreen.kt`](app/src/main/java/com/example/accounting/ui/account/AccountScreen.kt)。
  - 新增 [`SplitTransactionPieChartTest.kt`](app/src/test/java/com/example/accounting/domain/calculator/SplitTransactionPieChartTest.kt) 並擴充 [`AccountingDatabaseMigrationTest.kt`](app/src/test/java/com/example/accounting/data/local/AccountingDatabaseMigrationTest.kt)、[`FullBackupSerializerTest.kt`](app/src/test/java/com/example/accounting/FullBackupSerializerTest.kt) 與 [`AccountingRepositoryIntegrationTest.kt`](app/src/test/java/com/example/accounting/data/repository/AccountingRepositoryIntegrationTest.kt)。
- **投資與資產負債進階模組（除權息／配息日曆、含息總報酬與資產配置再平衡）**：
  - **Room Schema v17 → v18**：新增 [`StockDividendEntity.kt`](app/src/main/java/com/example/accounting/data/local/entity/StockDividendEntity.kt)（`stock_dividends`，`holdingId` 具 `ON DELETE CASCADE` 外鍵與索引）與 [`StockDividendDao.kt`](app/src/main/java/com/example/accounting/data/local/dao/StockDividendDao.kt)；[`StockHoldingEntity.kt`](app/src/main/java/com/example/accounting/data/local/entity/StockHoldingEntity.kt) 新增選填欄位 `custodianBank`、`dividendFrequency`、`assetClassOverride`；於 [`AccountingDatabase.kt`](app/src/main/java/com/example/accounting/data/local/AccountingDatabase.kt) 新增 `MIGRATION_17_18` 並匯出 [`18.json`](app/schemas/com.example.accounting.data.local.AccountingDatabase/18.json)。
  - **完整備份 v3 與獨立資產配置偏好**：新增 [`AssetAllocationPreferences.kt`](app/src/main/java/com/example/accounting/security/AssetAllocationPreferences.kt)（`accounting_allocation_prefs.xml`，排除於系統雲端備份白名單）；[`FullBackupSerializer.kt`](app/src/main/java/com/example/accounting/data/backup/FullBackupSerializer.kt) 升版至 `CURRENT_BACKUP_VERSION = 3` 納入 `stockDividends`、`assetAllocationTarget` 與持股新欄位並維持 v1／v2 向下相容，同步更新 [`AccountingBackupAndExportHelper.kt`](app/src/main/java/com/example/accounting/data/repository/AccountingBackupAndExportHelper.kt)。
  - **除權息／配息日曆、跨行匯費與含息總報酬**：新增 [`StockDividendCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/StockDividendCalculator.kt)、[`StockDividendRepositoryHelper.kt`](app/src/main/java/com/example/accounting/data/repository/StockDividendRepositoryHelper.kt) 與 [`StockDividendCalendarCard.kt`](app/src/main/java/com/example/accounting/ui/account/StockDividendCalendarCard.kt)，整合至 [`StockValuationCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/StockValuationCalculator.kt)、[`AccountScreen.kt`](app/src/main/java/com/example/accounting/ui/account/AccountScreen.kt)、[`AccountViewModel.kt`](app/src/main/java/com/example/accounting/ui/account/AccountViewModel.kt)、[`StockHoldingEditorDialog.kt`](app/src/main/java/com/example/accounting/ui/account/StockHoldingEditorDialog.kt) 與每日損益通知（[`StockPnlReportWorker.kt`](app/src/main/java/com/example/accounting/notification/StockPnlReportWorker.kt)、[`StockPnlNotificationManager.kt`](app/src/main/java/com/example/accounting/notification/StockPnlNotificationManager.kt)）。支援跨行匯費自動建議、標記已入帳並可選寫入收入明細、取消入帳回滾、股利再投入更新持股加權平均成本，以及刪除連動收入明細時自動還原配息狀態。
  - **資產配置目標與雙模式再平衡試算**：新增 [`AssetAllocationCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/AssetAllocationCalculator.kt) 與 [`AssetAllocationSection.kt`](app/src/main/java/com/example/accounting/ui/chart/AssetAllocationSection.kt)，於 [`ChartScreen.kt`](app/src/main/java/com/example/accounting/ui/chart/ChartScreen.kt) 與 [`ChartViewModel.kt`](app/src/main/java/com/example/accounting/ui/chart/ChartViewModel.kt) 新增第 4 分頁「資產配置」；嚴格以正向總資產（`現金 + 個股 + ETF`，不含負債）計算目前佔比與再平衡建議，負債獨立呈現於淨資產摘要列，支援「僅加碼投入（最大餘額法）」與「完全對齊」雙模式試算。
  - 新增 [`StockDividendCalculatorTest.kt`](app/src/test/java/com/example/accounting/domain/calculator/StockDividendCalculatorTest.kt) 與 [`AssetAllocationCalculatorTest.kt`](app/src/test/java/com/example/accounting/domain/calculator/AssetAllocationCalculatorTest.kt)，並擴充資料庫遷移、備份 v3 反射覆蓋與整合測試（單元測試達 **195 項**）。

### Security
- **App 更新檢查補齊 APK SHA-256 雜湊解析與顯示**：[`AppUpdateChecker.kt`](app/src/main/java/com/example/accounting/data/remote/AppUpdateChecker.kt)、[`SettingsDialogsAndDataCard.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsDialogsAndDataCard.kt) 與 [`AppUpdateNotificationManager.kt`](app/src/main/java/com/example/accounting/notification/AppUpdateNotificationManager.kt) 支援解析 GitHub Release `digest`／`SHA256SUMS.txt` 並於更新介面展示對應變體之官方 SHA-256 供使用者比對。
- **解密暫存明文位元組清零**：[`BackupCrypto.kt`](app/src/main/java/com/example/accounting/data/backup/BackupCrypto.kt) 於解密轉出字串後在 `finally` 區塊即時歸零 `decryptedBytes` 與 `plainBytes`。
- **縮短外部檔案選擇器免重鎖寬限期**：[`AccountingApplication.kt`](app/src/main/java/com/example/accounting/AccountingApplication.kt) 將 `EXTERNAL_PICKER_GRACE_MS` 由 3 分鐘收斂至 60 秒單次消費。
- **補齊明文遷移註記、自訂遠端規則雜湊提示與 R8 規則維護說明**：更新 [`DatabaseEncryptionHelper.kt`](app/src/main/java/com/example/accounting/data/local/DatabaseEncryptionHelper.kt)、[`PaymentCardGuidesAndPresetsDialogs.kt`](app/src/main/java/com/example/accounting/ui/account/PaymentCardGuidesAndPresetsDialogs.kt)、[`SettingsScreen.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsScreen.kt) 與 [`rules.keep`](app/src/main/keepRules/rules.keep)。

## [1.1.6] - 2026-12-28

### Added
- **圖表統計頁新增「小分類 → 全部消費／收入明細（依日期分組）」三層下鑽**：
  - [`TransactionDao.kt`](app/src/main/java/com/example/accounting/data/local/dao/TransactionDao.kt) 與 [`AccountingRepository.kt`](app/src/main/java/com/example/accounting/data/repository/AccountingRepository.kt) 新增 `observeMonthlyTransactionsBySubcategory` 查詢，完整支援支出／收入、特定小分類及未指定小分類（`NULL` / `-1L`）。
  - [`PieChartCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/PieChartCalculator.kt) 與 [`MorandiPieChart.kt`](app/src/main/java/com/example/accounting/ui/components/MorandiPieChart.kt) 擴充 `drillDownSubcategoryId` 與動態下鑽按鈕文案，使小分類切片與列表列皆可直接點擊展開全部紀錄。
  - [`ChartViewModel.kt`](app/src/main/java/com/example/accounting/ui/chart/ChartViewModel.kt)、[`ChartScreen.kt`](app/src/main/java/com/example/accounting/ui/chart/ChartScreen.kt) 與 [`AccountingApp.kt`](app/src/main/java/com/example/accounting/ui/navigation/AccountingApp.kt) 新增小分類明細頁（顯示月份、總筆數、總額、支出每日平均與依 `M月d日 週X` 分組之全部交易清單），支援點選單筆直接開啟編輯彈窗與三層 `BackHandler` 返回邏輯。
  - 新增 [`ChartViewModelTest.kt`](app/src/test/java/com/example/accounting/ui/chart/ChartViewModelTest.kt) 並擴充 [`SubcategoryPieChartTest.kt`](app/src/test/java/com/example/accounting/domain/calculator/SubcategoryPieChartTest.kt)。

### Changed
- **圓餅圖外圍引導標籤完整顯示所有正金額分類**：[`MorandiPieChart.kt`](app/src/main/java/com/example/accounting/ui/components/MorandiPieChart.kt) 移除原本僅顯示前 6 名的上限，新增依單側最大標籤數動態調整畫布高度與密集模式排版、放寬頂底左右平衡分流並升級分層拱橋與上下行走廊演算法（未滿 1% 之正金額項目顯示 `<1%`），並於 [`PieCalloutLayoutTest.kt`](app/src/test/java/com/example/accounting/ui/components/PieCalloutLayoutTest.kt) 補齊 12 分類防重疊／防切環／防交叉單元測試。
- **回饋／不回饋入口按鈕年份自動隨時間與規則更新**：[`CardRewardExclusionRules.kt`](app/src/main/java/com/example/accounting/domain/calculator/CardRewardExclusionRules.kt) 新增 `resolveDisplayYear`（取規則檔 `updatedAt` 年份與台北時區當下年份較新者），並套用於 [`PaymentCardComponents.kt`](app/src/main/java/com/example/accounting/ui/account/PaymentCardComponents.kt)、[`RewardSummaryComponents.kt`](app/src/main/java/com/example/accounting/ui/account/RewardSummaryComponents.kt) 與 [`TransactionRewardAndDiscountSection.kt`](app/src/main/java/com/example/accounting/ui/components/TransactionRewardAndDiscountSection.kt)，同步於 [`AccountingCalculatorsTest.kt`](app/src/test/java/com/example/accounting/AccountingCalculatorsTest.kt) 補齊單元測試（共 **175 項**）。

## [1.1.5] - 2026-12-25

正式穩定版，將 `v1.1.5-beta.1` 之「SAF 本機指定資料夾自動加密備份」升級為正式功能，並修復 Android 模擬器 CI 之 SQLCipher 明文轉加密遷移錯誤及多項 SAF 實機相容與可靠度問題：

### Fixed
- **修復 SQLCipher 明文轉加密遷移 `ATTACH DATABASE` 靜默失敗（CI #62 / #67）**：[`DatabaseEncryptionHelper.kt`](app/src/main/java/com/example/accounting/data/local/DatabaseEncryptionHelper.kt) 開啟舊明文資料庫時改用 `SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY` 使 `ATTACH` 得以建立加密暫存檔，改以 `rawQuery` 執行 `PRAGMA wal_checkpoint(TRUNCATE)` 並顯式呼叫 `disableWriteAheadLogging()`，且將 `ATTACH DATABASE`、`PRAGMA encrypted.user_version` 與 `DETACH DATABASE` 由會吞錯的 `rawExecSQL` 改為 `execSQL`，完整修復真機／模擬器 `DatabaseEncryptionMigrationTest`。
- **避免 Android SAF 附加雙副檔名與相容第三方文件供應商寫入**：[`SafAutoBackupStorage.kt`](app/src/main/java/com/example/accounting/data/backup/SafAutoBackupStorage.kt) 將新建備份檔名改為單一點號 `accounting_auto_yyyyMMdd_HHmmss_enc.json`（並於輪替正規表示式相容舊 `.enc.json`、`.json.json` 與 ` (N)` 衝突後綴），寫入串流改用 `"w"` 並具備預設 `openOutputStream(uri)` 降級容錯，同時以實際落盤顯示檔名回報狀態；[`SettingsViewModel.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsViewModel.kt) 手動 JSON / CSV 匯出亦補齊 `"wt"` → `"w"` → 預設串流容錯。
- **防止自動備份背景排程與手動立即備份併發競態**：[`AutoBackupWorker.kt`](app/src/main/java/com/example/accounting/notification/AutoBackupWorker.kt) 為 `AutoBackupExecutor` 加入協程 `Mutex` 互斥鎖，並為 `AutoBackupScheduler` 週期任務加上 15 分鐘初始延遲（`setInitialDelay`），避免開啟開關或手動觸發時重複寫出重疊檔案。
- **補齊所有帳本資料異動通知**：[`CategoryRepositoryHelper.kt`](app/src/main/java/com/example/accounting/data/repository/CategoryRepositoryHelper.kt)、[`RecurringExpenseRepositoryHelper.kt`](app/src/main/java/com/example/accounting/data/repository/RecurringExpenseRepositoryHelper.kt) 與 [`PaymentCardRepositoryHelper.kt`](app/src/main/java/com/example/accounting/data/repository/PaymentCardRepositoryHelper.kt) 補齊分類、固定開支與手動卡片回饋增刪改之 `onLedgerDataChanged()` 通知，避免僅修改上述資料時自動備份誤判為無異動而略過。
- **強化 SAF 持久授權檢查與設定頁引導流程**：[`SettingsScreen.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsScreen.kt) 改用自訂 `PersistableOpenDocumentTreeContract` 顯式請求持久讀寫授權旗標並以 `rememberSaveable` 保存首次啟用引導狀態；[`AccountingApplication.kt`](app/src/main/java/com/example/accounting/AccountingApplication.kt)、[`SettingsViewModel.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsViewModel.kt) 與 [`SettingsAutoBackupComponents.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsAutoBackupComponents.kt) 主動偵測資料夾授權失效並顯示「重新授權」提示與 Android 11+ 子資料夾建議；[`AutoBackupPreferences.kt`](app/src/main/java/com/example/accounting/data/backup/AutoBackupPreferences.kt) 於重新選取資料夾時自動重置前次錯誤狀態。

## [1.1.5-beta.1] - 2026-12-14

### Added
- **SAF 指定資料夾自動加密備份（方案一，零網路依賴、雙變體通用）**：
  - 新增 [`AutoBackupPasswordVault.kt`](app/src/main/java/com/example/accounting/security/AutoBackupPasswordVault.kt)：以獨立 Android Keystore AES-256-GCM 金鑰（與 [`BiometricBackupVault`](app/src/main/java/com/example/accounting/security/BiometricBackupVault.kt) 及資料庫主金鑰完全隔離）安全封裝自動備份密碼，背景加密完成後即時清零記憶體陣列，產出與手動還原 100% 相容之標準 `v2`（AES-256-GCM + GZIP + AAD）加密備份檔。
  - 新增 [`AutoBackupPreferences.kt`](app/src/main/java/com/example/accounting/data/backup/AutoBackupPreferences.kt) 與 [`SafAutoBackupStorage.kt`](app/src/main/java/com/example/accounting/data/backup/SafAutoBackupStorage.kt)：透過 Android Framework `DocumentsContract`（`OPEN_DOCUMENT_TREE`）寫入使用者授權的本機資料夾，支援頻率切換（每天／每週）、舊檔輪替（保留 7／14／30 份，嚴格檔名過濾絕不誤刪其他檔案）、寫入失敗自動清理半成品，以及帳本異動偵測（無異動時自動略過重複備份）。
  - 新增 [`AutoBackupWorker.kt`](app/src/main/java/com/example/accounting/notification/AutoBackupWorker.kt)：於電量正常時透過 `WorkManager` 執行背景加密備份（遵守 R-01 資料庫金鑰未就緒退避原則、開機與更新後自動恢復排程），僅於連續失敗 2 次以上發送隱私提醒通知。
  - 新增 [`SettingsAutoBackupComponents.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsAutoBackupComponents.kt) 並整合至 [`SettingsScreen.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsScreen.kt) 與 [`SettingsViewModel.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsViewModel.kt)：提供「自動加密備份（本機資料夾）」卡片、首次開啟引導流程（選資料夾 → 設加密密碼 → 自動啟用）、上次備份時間／錯誤狀態顯示與「立即執行一次自動加密備份」按鈕。
  - 新增 [`AutoBackupTest.kt`](app/src/test/java/com/example/accounting/data/backup/AutoBackupTest.kt) 並擴充 [`BackgroundWorkersSafetyTest.kt`](app/src/test/java/com/example/accounting/notification/BackgroundWorkersSafetyTest.kt) 與 [`SettingsViewModelTest.kt`](app/src/test/java/com/example/accounting/ui/settings/SettingsViewModelTest.kt)（單元測試達 **170 項**），同步更新 [`SECURITY.md`](SECURITY.md) 與 [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)。

## [1.1.4] - 2026-12-14

正式穩定版，完整彙整 `v1.1.4-beta.1` 與 `v1.1.4-beta.2` 所有安全加固、台股週末免打擾通知、台股證交稅規則引擎與供應鏈驗證更新，並於正式發布前完成下列 8 項 Beta 回歸除錯修正：

### Fixed
- **修正測試版升級偵測（SemVer 2.0.0 Pre-release 排序）**：[`AppUpdateChecker.kt`](app/src/main/java/com/example/accounting/data/remote/AppUpdateChecker.kt) 之 `compareVersions` 完整支援預發版識別段排序（`1.1.4` > `1.1.4-rc.1` > `1.1.4-beta.2` > `1.1.4-beta.1` > `1.1.3`），確保 `beta` 測試版使用者可正常偵測並升級至同版號正式版。
- **修正雙版本（GMS / FOSS）更新檔選取**：[`AppUpdateChecker.kt`](app/src/main/java/com/example/accounting/data/remote/AppUpdateChecker.kt) 之 `parseLatestReleaseJson` 依目前安裝變體（`StockScreenshotOcrEngine.isOcrAvailableInBuild`）精準優先下載對應之 `Accounting-<ver>.apk`（GMS）或 `Accounting-<ver>-foss.apk`（FOSS），不受 GitHub API 資產回傳順序影響。
- **修正資料庫預熱吞錯導致異常無法進入恢復頁**：[`AccountingApplication.kt`](app/src/main/java/com/example/accounting/AccountingApplication.kt) 移除 `preWarmDatabase()` 之靜默 `runCatching`，並於 `tryInitializeContainer()` 統一捕捉 `DatabaseKeyUnwrapException`、`IllegalStateException` 與 `SQLException` 後先執行 `AccountingDatabase.closeAndResetInstance()` 再進入安全恢復頁。
- **修正強生物辨識改用裝置密碼與 OEM HAL 啟動競態**：[`AppLockHelper.kt`](app/src/main/java/com/example/accounting/security/AppLockHelper.kt) 將 `ERROR_NEGATIVE_BUTTON` 轉呼叫裝置密碼提示延後至下一幀（`decorView.post` 搭配生命週期檢查），避免 `BiometricFragment` 關閉競態失敗，並對 `BiometricPrompt.authenticate` 加入 `try/catch` 保護與裝置密碼降級容錯。
- **修正設定頁主執行緒查詢 Keystore 硬體層級**：[`SettingsSecurityComponents.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsSecurityComponents.kt) 將 `inspectMasterKeyHardwareLevel()` 移至 `LaunchedEffect` + `Dispatchers.IO` 非同步執行，消除設定頁首次開啟之 Binder IPC 主執行緒卡頓。
- **修正股票損益通知資料庫暫時讀取異常誤判**：[`StockPnlReportWorker.kt`](app/src/main/java/com/example/accounting/notification/StockPnlReportWorker.kt) 讀取 `stockDao.getAllOnce()` 失敗時改回傳 `Result.retry()`，不再靜默當成空清單誤發空通知。
- **對齊 App 鎖定畫面嚴格模式與 2D 臉部辨識模式文案與圖示**：[`AppLockAndRecoveryScreens.kt`](app/src/main/java/com/example/accounting/ui/security/AppLockAndRecoveryScreens.kt)、[`MainActivity.kt`](app/src/main/java/com/example/accounting/MainActivity.kt) 與 [`strings.xml`](app/src/main/res/values/strings.xml) 依 `appLockAllowWeakBiometricEnabled` 動態顯示嚴格模式或 2D 臉部辨識提示文案與圖示。
- **更新自動化測試並清理編譯警告**：修正 [`AccountingUiInstrumentationTest.kt`](app/src/androidTest/java/com/example/accounting/ui/AccountingUiInstrumentationTest.kt) 解鎖按鈕與雙模式副標斷言、於 [`AppUpdateCheckerTest.kt`](app/src/test/java/com/example/accounting/data/remote/AppUpdateCheckerTest.kt) 新增 SemVer 預發版與 GMS/FOSS APK 選取回歸測試（單元測試達 **165 項**，GMS / FOSS 雙變體與 R8 Release 建置全數零警告通過）。

## [1.1.4-beta.2] - 2026-12-14

### Security
- **App 鎖預設恢復 `BIOMETRIC_STRONG + CryptoObject` 強生物辨識並新增 opt-in 2D 臉部辨識開關（F-01）**：[`AppLockHelper.kt`](app/src/main/java/com/example/accounting/security/AppLockHelper.kt) 預設改回 Android Keystore `CryptoObject` 搭配 `BIOMETRIC_STRONG`（Class 3 指紋／硬體臉部辨識）驗證每次解鎖，無強生物辨識時退回裝置密碼；同時於設定頁（[`SettingsSecurityComponents.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsSecurityComponents.kt)、[`AppSecurityPreferences.kt`](app/src/main/java/com/example/accounting/security/AppSecurityPreferences.kt)）新增預設關閉、需確認風險對話框之「允許 2D 臉部辨識（較低安全性）」開關供僅支援 Class 2 臉部辨識裝置選擇啟用。
- **桌面小工具金額改為預設遮蔽（F-03）**：[`AppSecurityPreferences.kt`](app/src/main/java/com/example/accounting/security/AppSecurityPreferences.kt) 將 `isWidgetHideAmountsEnabled` 預設值改為 `true`，桌面小工具預設顯示 `NT$ ••••`，避免未開啟 App 鎖的使用者在桌面意外外洩資產餘額。
- **設定頁即時揭露本機 Keystore 主金鑰硬體保護層級（F-04）**：[`DatabasePassphraseManager.kt`](app/src/main/java/com/example/accounting/security/DatabasePassphraseManager.kt) 新增 `inspectMasterKeyHardwareLevel()`（API 31+ 使用 `KeyInfo.securityLevel`，API 24–30 使用 `KeyInfo.isInsideSecureHardware`），並於設定頁安全區顯示 StrongBox／TEE／純軟體模擬狀態（純軟體時以醒目警示提醒）。
- **明文 JSON 備份匯出改為顯著風險警示與二次確認（F-05）**：[`SettingsSecurityComponents.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsSecurityComponents.kt) 強化備份選項對話框說明，點選「明文 JSON」時需再通過「確認以未加密明文匯出？」二次確認對話框才會開始匯出。
- **SQLCipher 資料庫密鑰於記憶體中全程以可清零 `ByteArray` 傳遞（F-06）**：[`DatabasePassphraseManager.kt`](app/src/main/java/com/example/accounting/security/DatabasePassphraseManager.kt) 新增 `getOrCreatePassphraseUtf8Bytes()` 直接產出 64-byte ASCII hex `ByteArray`，[`DatabaseEncryptionHelper.kt`](app/src/main/java/com/example/accounting/data/local/DatabaseEncryptionHelper.kt) 直接傳遞予 `SupportOpenHelperFactory(ByteArray)` 並於錯誤路徑立即清零，消除正常開庫流程的不可變 `String` 殘留。
- **Manifest、CI/CD 與簽章設定檔防禦強化（F-07 / F-09 / F-10 / F-11）**：
  - [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) 為 `DailyReminderBootReceiver` 加上 `android:permission="android.permission.RECEIVE_BOOT_COMPLETED"`，防止第三方 App 偽造廣播。
  - [`.github/workflows/release.yml`](.github/workflows/release.yml) 移除 `workflow_dispatch` 觸發並新增 `if: startsWith(github.ref, 'refs/tags/v')` 防護，確保簽章 Secrets 僅能由 `v*` 標籤發行流程存取。
  - [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml) 將 Debug APK 產物上傳改為僅限手動 `workflow_dispatch` 且保留 1 天。
  - [`keystore.properties.example`](keystore.properties.example) 修正過時註解，正確記錄 Fail-Closed 簽章與 `-PallowDebugReleaseSigning=true` 本地測試旗標。
- 同步更新 [`SECURITY.md`](SECURITY.md)、[`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) 與 [`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt)。

## [1.1.4-beta.1] - 2026-12-14

### Security
- **嚴格 Fail-Closed 資料庫加密與正式版發行加密條件（F2 / MASVS-STORAGE）**：[`app/build.gradle.kts`](app/build.gradle.kts) 啟用 `BuildConfig`；[`DatabaseEncryptionHelper.kt`](app/src/main/java/com/example/accounting/data/local/DatabaseEncryptionHelper.kt) 將全部測試覆寫與明文測試旗標以 `BuildConfig.DEBUG` 編譯期常數鎖定於 Debug／測試組態（Release 建置中完全移除），並於 `onOpen` 驗證磁碟檔案不得為明文 SQLite 檔頭（未能確認加密即中止寫入）；[`AccountingDatabase.kt`](app/src/main/java/com/example/accounting/data/local/AccountingDatabase.kt) 於 Release 建置強制要求非空 SQLCipher 工廠；同步更新 [`DatabaseEncryptionHelperTest.kt`](app/src/test/java/com/example/accounting/data/local/DatabaseEncryptionHelperTest.kt) 與真機 [`DatabaseEncryptionMigrationTest.kt`](app/src/androidTest/java/com/example/accounting/data/local/DatabaseEncryptionMigrationTest.kt)（新增首次建庫密文驗收）。
- **背景定期同步開關與連線透明度（MASVS-PRIVACY）**：新增設定頁「背景自動更新股價與公開規則」開關（[`AppSecurityPreferences.kt`](app/src/main/java/com/example/accounting/security/AppSecurityPreferences.kt)、[`BackgroundSyncWorker.kt`](app/src/main/java/com/example/accounting/notification/BackgroundSyncWorker.kt)、[`SettingsSecurityComponents.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsSecurityComponents.kt)），關閉後立即取消 12 小時 WorkManager 週期排程且背景不發起任何網路連線，並於 [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) 與 [`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt) 完整揭露背景更新條件、傳輸欄位與停用方法。
- **建置供應鏈與遠端規則完整性加固（F4）**：
  - 啟用 Gradle Dependency Verification（[`gradle/verification-metadata.xml`](gradle/verification-metadata.xml)），以 SHA-256 鎖定全部直接、間接依賴與建置外掛（含跨平台 Linux／macOS／Windows `aapt2`）。
  - 於 [`.github/workflows/release.yml`](.github/workflows/release.yml) 導入 GitHub Build Provenance Attestation（`actions/attest-build-provenance`），並於 Release Notes、[`SECURITY.md`](SECURITY.md)、[`README.md`](README.md) 與 [`RELEASING.md`](RELEASING.md) 公開官方 APK 簽章憑證 SHA-256 指紋與 `gh attestation verify` 驗證指令。
  - [`CardPresetSyncManager.kt`](app/src/main/java/com/example/accounting/data/remote/CardPresetSyncManager.kt) 與 [`RewardExclusionRuleManager.kt`](app/src/main/java/com/example/accounting/data/remote/RewardExclusionRuleManager.kt) 預設遠端規則網址全面釘選至不可變 commit SHA 與 `#sha256=` 雜湊，並自動將既有用戶儲存的舊版 `main` 預設網址無縫升級為釘選版本。

### Added
- **每日股票損益推播：僅持台股時週末休市自動免打擾**：[`StockPnlReportWorker.kt`](app/src/main/java/com/example/accounting/notification/StockPnlReportWorker.kt) 新增 `StockPnlNotificationPolicy`，若目前持股全部為台股，於台北時間週六與週日休市期間自動略過查價與推播通知（持有美股／海外股票者週末仍正常接收）；同步更新設定頁說明（[`SettingsReminderComponents.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsReminderComponents.kt)）並新增 [`StockPnlNotificationPolicyTest.kt`](app/src/test/java/com/example/accounting/notification/StockPnlNotificationPolicyTest.kt) 回歸測試。
- **資料驅動且具生效日期之台股證交稅規則引擎（F3）**：新增 [`TaiwanStockTaxRules.kt`](app/src/main/java/com/example/accounting/domain/calculator/TaiwanStockTaxRules.kt)、[`StockTaxRuleSyncManager.kt`](app/src/main/java/com/example/accounting/data/remote/StockTaxRuleSyncManager.kt) 與範例 [`samples/stock_tax_rules.sample.json`](samples/stock_tax_rules.sample.json)，整合至 [`StockValuationCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/StockValuationCalculator.kt)、[`StockValuationConfigDialog.kt`](app/src/main/java/com/example/accounting/ui/account/StockValuationConfigDialog.kt)、[`AccountingApplication.kt`](app/src/main/java/com/example/accounting/AccountingApplication.kt) 與 [`BackgroundSyncWorker.kt`](app/src/main/java/com/example/accounting/notification/BackgroundSyncWorker.kt)。明確區分被動式債券 ETF（現行停徵期限至 `2026-12-31`，屆期未延長自動恢復 `0.1%`）、主動式債券 ETF（`00*D` 預設 `0.1%`，可於修法公告後透過 SHA-256 驗證規則檔即時啟用）與槓桿／反向型債券 ETF（`00680L`/`00681R`/`00688L`/`00689R` 等一律課徵 `0.1%`），新增 [`TaiwanStockTaxRulesTest.kt`](app/src/test/java/com/example/accounting/domain/calculator/TaiwanStockTaxRulesTest.kt) 單元測試。
- **Compose UI 儀器化測試與跨裝置升級驗證流程（F5）**：新增 [`AccountingUiInstrumentationTest.kt`](app/src/androidTest/java/com/example/accounting/ui/AccountingUiInstrumentationTest.kt) 涵蓋鎖定畫面、資料庫恢復二次確認重建與台股估值設定對話框，擴充 [`DatabaseEncryptionMigrationTest.kt`](app/src/androidTest/java/com/example/accounting/data/local/DatabaseEncryptionMigrationTest.kt) 之真機 `.plain_bak` 中斷復原與 Fail-Closed 實測；[`.github/workflows/release.yml`](.github/workflows/release.yml) 支援含 `-` 標籤（如 `v1.1.4-rc.1`）自動標記為 GitHub Pre-release，並於 [`RELEASING.md`](RELEASING.md) 建立多裝置／多 OEM 升級測試矩陣。

### Documentation
- **安全架構、驗證強度區分與威脅模型全面對齊（F1 / MASVS-AUTH）**：同步更新 [`SECURITY.md`](SECURITY.md)、[`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)、[`README.md`](README.md)、[`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt) 與設定頁文案（[`SettingsSecurityComponents.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsSecurityComponents.kt)），更正資料庫檔名為 `morandi_accounting.db`，明確分開說明 App 鎖（`BIOMETRIC_WEAK or DEVICE_CREDENTIAL` 前景閘門、無 `CryptoObject`）與備份快捷金鑰箱（`BIOMETRIC_STRONG + CryptoObject`），將 Keystore 硬體保護改述為依裝置而定，並於 [`SECURITY.md`](SECURITY.md) 新增正式威脅模型（In Scope／Out of Scope）。

## [1.1.3] - 2026-12-09

### Added
- **App 鎖定支援「臉部辨識」與指紋／裝置密碼並行解鎖**：[`AppLockHelper.kt`](app/src/main/java/com/example/accounting/security/AppLockHelper.kt) 調整為 `BIOMETRIC_WEAK or DEVICE_CREDENTIAL` 搭配 `setConfirmationRequired(false)`，解決多數 Android 裝置（Class 2 臉部辨識）在強制 `BIOMETRIC_STRONG + CryptoObject` 下無法喚起臉部辨識的問題；[`AppLockAndRecoveryScreens.kt`](app/src/main/java/com/example/accounting/ui/security/AppLockAndRecoveryScreens.kt) 同步在鎖定按鈕並排顯示指紋與臉部圖示，並更新 [`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt) 與 [`SECURITY.md`](SECURITY.md) 說明（[`BiometricBackupVault.kt`](app/src/main/java/com/example/accounting/security/BiometricBackupVault.kt) 加密備份快捷金鑰維持 `BIOMETRIC_STRONG + CryptoObject`）。

### Fixed
- **修正股票卡片當日漲跌偶發顯示灰色 `0.00 (0.00%)` 問題**：[`StockPriceService.kt`](app/src/main/java/com/example/accounting/data/remote/StockPriceService.kt) 新增多層 `previousClose` 補救邏輯（當 Yahoo `range=1d` 回傳之 `chartPreviousClose` 缺漏或等於現價時，依序由 `regularMarketChangePercent`、`fulldayChange`、`range=5d` 前一交易日收盤價與台股 TWSE 官方 `y` 昨收價補齊；TWSE MIS 補齊最佳賣價 `a` 並標記 `hasLiveQuote`，防止 Yahoo 429/5xx 限流時誤用昨收價覆寫現價造成假性 `0.00%`）；[`StockHoldingDao.kt`](app/src/main/java/com/example/accounting/data/local/dao/StockHoldingDao.kt) 僅在 `previousClose > 0` 時覆寫昨收價，並於 [`StockPriceServiceTest.kt`](app/src/test/java/com/example/accounting/data/remote/StockPriceServiceTest.kt) 新增 4 項回歸測試（總計 147 項單元測試）。
- **修正關閉「防截圖與切換畫面隱藏」後仍無法截圖的問題**：[`MainActivity.kt`](app/src/main/java/com/example/accounting/MainActivity.kt) 過去在啟用「App 生物辨識／裝置密碼鎖」時會強制對主視窗套用 `FLAG_SECURE`，導致使用者即使關閉防截圖開關也無法在解鎖後截圖。現改為僅在開啟防截圖開關、上鎖畫面或切出背景遮簾期間套用 `FLAG_SECURE`，解鎖後若防截圖為關閉即立即解除限制，同時於 Android 13+ 獨立透過 `setRecentsScreenshotEnabled` 保護多工切換縮圖。
- **修正 SQLCipher 明文轉加密遷移未保留 `PRAGMA user_version`**：[`DatabaseEncryptionHelper.kt`](app/src/main/java/com/example/accounting/data/local/DatabaseEncryptionHelper.kt) 於 `sqlcipher_export` 後顯式寫回原始 Room `user_version` 並以 `rawQuery` 確實執行匯出游標，防止從明文資料庫升級至 SQLCipher 後因版本歸零觸發 Room `onCreate` 重複建表錯誤，同步於 [`DatabaseEncryptionMigrationTest.kt`](app/src/androidTest/java/com/example/accounting/data/local/DatabaseEncryptionMigrationTest.kt) 補齊版本斷言。

### Changed
- **GitHub Actions CI 與 Release 工作流程升級與穩定化**：將 [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml) 與 [`.github/workflows/release.yml`](.github/workflows/release.yml) 之第三方 Action 全面升級並釘選至最新 Node 24 相容 commit SHA（`actions/checkout` v7.0.1、`actions/setup-java` v6.3.0、`gradle/actions/setup-gradle` v6.4.1、`actions/upload-artifact` v7.0.2、`actions/download-artifact` v8.0.2、`softprops/action-gh-release` v3.0.5），並於模擬器測試工作補齊 Android SDK 授權同意、失敗報告上傳與排除 Dependabot 純相依更新 PR 觸發冗長模擬器測試。

## [1.1.2] - 2026-12-09

### Added
- **`gms` / `foss` 雙發行版本（Product Flavors）**：於 [`app/build.gradle.kts`](app/build.gradle.kts) 拆分 `gms`（標準版，含選配 Google ML Kit 截圖辨識 Beta）與 `foss`（100% 純開源、零專有二進位依賴），於 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) 增訂 GPL-3.0 §7 連結附加許可，並同步於 CI 與 Release workflow 驗證及發布 `Accounting-1.1.2.apk` 與 `Accounting-1.1.2-foss.apk`。
- **還原前安全快照一鍵回復與資料庫重建逃生閥**：設定頁新增從 Keystore 加密安全快照一鍵回復功能；資料庫金鑰異常恢復頁（[`AppLockAndRecoveryScreens.kt`](app/src/main/java/com/example/accounting/ui/security/AppLockAndRecoveryScreens.kt)）新增二次確認重建帳本逃生閥，避免金鑰永久毀損時無法進入 App。
- **自動化測試擴充至 143 項**：新增 [`CardPresetSyncManagerTest.kt`](app/src/test/java/com/example/accounting/data/remote/CardPresetSyncManagerTest.kt)、[`StockPriceServiceTest.kt`](app/src/test/java/com/example/accounting/data/remote/StockPriceServiceTest.kt)、[`PreRestoreSnapshotStoreTest.kt`](app/src/test/java/com/example/accounting/security/PreRestoreSnapshotStoreTest.kt) 與 [`BackgroundWorkersSafetyTest.kt`](app/src/test/java/com/example/accounting/notification/BackgroundWorkersSafetyTest.kt)。

### Performance
- **冷啟動與資料載入速度大幅優化**：將 SQLCipher 資料庫預熱、`ensureSeeded` 檢查與背景排程初始化全面移至背景 IO 執行並於首頁顯示平滑載入佔位（[`AccountingApplication.kt`](app/src/main/java/com/example/accounting/AccountingApplication.kt)、[`HomeViewModel.kt`](app/src/main/java/com/example/accounting/ui/home/HomeViewModel.kt)、[`HomeScreen.kt`](app/src/main/java/com/example/accounting/ui/home/HomeScreen.kt)）；[`AccountingApp.kt`](app/src/main/java/com/example/accounting/ui/navigation/AccountingApp.kt) 改為按需建立次要分頁 ViewModel；[`TransactionDao.kt`](app/src/main/java/com/example/accounting/data/local/dao/TransactionDao.kt) 與 [`AccountDao.kt`](app/src/main/java/com/example/accounting/data/local/dao/AccountDao.kt) 優化為免多餘 JOIN 與群組 SQL 一次聚合餘額。

### Changed
- **深色模式重新配色與 Material 3 圖層階層修正**：[`Color.kt`](app/src/main/java/com/example/accounting/ui/theme/Color.kt)、[`Theme.kt`](app/src/main/java/com/example/accounting/ui/theme/Theme.kt) 與 [`themes.xml`](app/src/main/res/values-night/themes.xml) 改採中性石墨炭黑基底（`#0F1113`），依所選 8 款莫蘭迪主題融入極低比例色相消除偏綠濁感；校正 `background < contentCard < surface < sageLight` 明暗高度並完整指定 `surfaceContainer*` 消除預設紫灰底色；同步拋光 [`BottomNavBar.kt`](app/src/main/java/com/example/accounting/ui/navigation/BottomNavBar.kt)、[`AccountScreen.kt`](app/src/main/java/com/example/accounting/ui/account/AccountScreen.kt) 與 [`ChartScreen.kt`](app/src/main/java/com/example/accounting/ui/chart/ChartScreen.kt) 深色對比。

### Security & Fixed
- **移除 ML Kit 安裝期預載與強化遠端服務安全**：移除 [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) 中 `com.google.mlkit.vision.DEPENDENCIES` 預載標籤，確保未開啟 Beta 前不預載模型；強化 [`StockPriceService.kt`](app/src/main/java/com/example/accounting/data/remote/StockPriceService.kt)、[`CardPresetSyncManager.kt`](app/src/main/java/com/example/accounting/data/remote/CardPresetSyncManager.kt) 與 [`RewardExclusionRuleManager.kt`](app/src/main/java/com/example/accounting/data/remote/RewardExclusionRuleManager.kt) 之回應大小上限、輸入校驗與連線防護。
- **背景排程與小工具容錯強化**：強化所有背景 Worker、廣播接收器與桌面小工具於資料庫金鑰異常或鎖定期間的安全防呆，避免背景崩潰。

## [1.1.1] - 2026-12-08

### Added
- **台股估值設定（對齊各家券商 App）**：於股票分頁新增 [`StockValuationConfigDialog`](app/src/main/java/com/example/accounting/ui/account/StockValuationConfigDialog.kt)，支援切換台股市值取整方式（無條件捨去／四捨五入）與自訂券商手續費折數（`0.1`～`10.0` 折），即時套用於持股總覽、校正預覽、CSV 匯出與每日損益通知。
- **SQLCipher 資料庫金鑰異常恢復畫面（S1）**：[`MainActivity.kt`](app/src/main/java/com/example/accounting/MainActivity.kt) 與 [`AccountingApplication.kt`](app/src/main/java/com/example/accounting/AccountingApplication.kt) 新增啟動金鑰異常容錯與「重新嘗試解鎖」畫面，完整保留既有金鑰與加密帳本。
- **首頁舊版移轉還原引導卡片（R1）**：[`HomeScreen.kt`](app/src/main/java/com/example/accounting/ui/home/HomeScreen.kt) 於全新安裝空帳本狀態顯示可關閉之「從舊版升級還原備份」提示卡片，一鍵前往設定頁；[`.github/workflows/release.yml`](.github/workflows/release.yml) 自動於 Release Notes 前兩行加入移轉與備份警告。
- **完整加密備份壓縮、SQLCipher 實測與端對端測試（T1 / T2）**：新增 [`DatabaseEncryptionHelperTest.kt`](app/src/test/java/com/example/accounting/data/local/DatabaseEncryptionHelperTest.kt) 與真機 [`DatabaseEncryptionMigrationTest.kt`](app/src/androidTest/java/com/example/accounting/data/local/DatabaseEncryptionMigrationTest.kt)，並擴充全 8 表加密備份→重置→還原、SQLite trigger 模擬中途失敗之原子回滾、Entity 欄位反射守護與 3 萬筆交易壓縮往返測試（單元＋整合測試達 132 項）。

### Security
- **Fail-Closed 金鑰持久化與中斷遷移修復（S1 / S2 / B3）**：[`DatabasePassphraseManager.kt`](app/src/main/java/com/example/accounting/security/DatabasePassphraseManager.kt) 改以同步 `commit()` 寫入主備雙槽且解包失敗絕不覆寫既有金鑰；[`DatabaseEncryptionHelper.kt`](app/src/main/java/com/example/accounting/data/local/DatabaseEncryptionHelper.kt) 新增 `.plain_bak` 中斷恢復、`fsync` 落盤與非破壞性 `onCorruption` 防護。
- **還原前快照加密隔離與重置清除（P1 / P2）**：新增 [`PreRestoreSnapshotStore.kt`](app/src/main/java/com/example/accounting/security/PreRestoreSnapshotStore.kt)，改以 GZIP + Keystore AES-256-GCM 加密儲存於 `noBackupFilesDir/pre_restore_backups/`（並排除於 `backup_rules.xml`／`data_extraction_rules.xml`），自動清理舊版明文快照並於 `resetAllData()` 時永久刪除。
- **App 鎖最上層獨立視窗與底層語意樹清除（A2 / S4）**：鎖定與隱私遮罩期間以設定 `FLAG_SECURE` 的全螢幕最上層 `Dialog` 覆蓋所有開啟中的 `ModalBottomSheet`／`AlertDialog`，同時對底層內容套用 `clearAndSetSemantics {}` 防止 TalkBack 讀取金額。

### Changed
- **精簡 JSON 備份與 GZIP 壓縮加密（B2）**：[`FullBackupSerializer.kt`](app/src/main/java/com/example/accounting/data/backup/FullBackupSerializer.kt) 預設輸出精簡 JSON 並將明文上限提升至 50 MB；[`BackupCrypto.kt`](app/src/main/java/com/example/accounting/data/backup/BackupCrypto.kt) 加密備份導入 GZIP 壓縮（綁定 GCM AAD 並具備解壓上限防護，向下相容舊版 v1／無壓縮 v2），加密檔上限放寬至 70 MB。
- **底部導覽列無障礙合規（U1）**：[`NavBarAutoHideOption`](app/src/main/java/com/example/accounting/security/AppSecurityPreferences.kt) 預設改為 `NEVER`（常駐顯示），並於啟用 TalkBack／切換存取或導覽列具焦點時自動停用縮起，遵循 `LocalAccessibilityManager.calculateRecommendedTimeoutMillis`。
- **更新通知移轉版本導向與發行檢核修正（R1 / R2）**：[`AppUpdateChecker.kt`](app/src/main/java/com/example/accounting/data/remote/AppUpdateChecker.kt) 偵測移轉提醒時優先開啟 Release 說明頁而非直接下載 APK；修正 [`RELEASING.md`](RELEASING.md) GitHub Secrets 變數名稱。

### Fixed
- **固定開支暫停後重啟不補扣歷史月份（D1）**：修正 [`RecurringExpenseRepositoryHelper.kt`](app/src/main/java/com/example/accounting/data/repository/RecurringExpenseRepositoryHelper.kt) 重新啟用暫停項目或切換自動入帳時未推進水位導致一次回補多期扣款的問題。

## [1.1.0] - 2026-12-08

> ⚠️ **重大升級提醒（`applicationId` 變更）**：本版本將 `applicationId` 由 `com.example.accounting` 正式變更為 `io.github.jimmy072021.accounting`。既有使用者請先於舊版 **設定 → 匯出完整備份 (JSON)**，安裝 `v1.1.0` 後透過 **從備份檔還原 (JSON)** 移轉資料，再解除安裝舊版。

### Added
- **SQLCipher 本機資料庫靜態加密（S13）**：導入 `net.zetetic:sqlcipher-android`，透過 Android Keystore 保護的隨機密鑰自動加密 `accounting.db`，既有用戶首次啟動將自動無縫轉換為加密資料庫（搭配自動還原容錯）。
- **深色／淺色／跟隨系統外觀模式（A9）**：設定頁新增「深色與淺色外觀」卡片，提供柔和莫蘭迪夜間配色並同步更新系統狀態列／導覽列圖示明暗。
- **桌面小工具隱藏金額開關（S8）**：設定頁新增「隱藏小工具金額」開關，開啟後桌面小工具以 `NT$ ••••` / `••••` 遮罩餘額與支出，保護主畫面隱私。
- **還原前自動本機快照與進階備份格式（S4 / S15 / N7）**：`BackupCrypto` 升級為 `v2`（AES-256-GCM 附帶版本與鹽值 AAD、最低 10 碼密碼、真實 `JSONObject` 序列化並向下相容 `v1` 舊檔）；還原備份前自動於 `filesDir/pre_restore_backups/` 保留近 3 份覆寫前快照；設定頁新增 App 內 **GPL-3.0 開源授權聲明（B6）**。
- **法律與法遵文件全面升級（條款 `v3`）**：新增獨立 [`TERMS_OF_USE.md`](TERMS_OF_USE.md) 與 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)（列出全部直接依賴精確版本、授權與獨立揭露 Google ML Kit / Play Services unbundled 專有條款）；同步修訂 [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) 與 [`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt)，移除「零個人資料蒐集」與全面免責等過度概括用語、新增第三方服務與跨境連線揭露表、區分本機操作與法定權利、限縮解除安裝刪除範圍、保留《民法》與《消費者保護法》強制責任，並於持股總覽頁顯示估算值非憑證提示及於本機記錄條款同意時間。
- **發行流程檢核表與測試擴充（B1 / B2 / B7）**：新增 [`RELEASING.md`](RELEASING.md)、Room `MigrationTestHelper` 遷移驗證（含 `v15 → v16`），以及涵蓋 `HomeViewModel`、`AccountViewModel`、`SettingsViewModel`、`AccountDao` 餘額 SQL、`ExpenseWidgetProvider` 與 `RewardExclusionRuleManager` 的完整單元測試套件。

### Security
- **App 鎖定行程級狀態與 `BIOMETRIC_STRONG` + `CryptoObject`（N2 / S13）**：解鎖狀態僅存於行程記憶體（不寫入 `Bundle`），生物辨識優先以 Keystore `CryptoObject` 驗證防 hook 繞過。
- **BiometricBackupVault A/B 雙槽安全輪換（S14）**：更新或重新儲存備份密碼時先寫入備用槽再原子切換，避免中斷遺失既有密鑰。
- **遠端規則與範本完整性防護（S12）**：[`RewardExclusionRuleManager.kt`](app/src/main/java/com/example/accounting/data/remote/RewardExclusionRuleManager.kt) 與 [`CardPresetSyncManager.kt`](app/src/main/java/com/example/accounting/data/remote/CardPresetSyncManager.kt) 不再將 40 碼 commit SHA 改寫為浮動 `main` 分支，並支援 `#sha256=<64-hex>` 下載雜湊驗證。
- **CSV 公式注入防禦與 CI 供應鏈加固（S5 / S9 / S10）**：CSV 匯出自動中和 `=`、`+`、`-`、`@`、`\t`、`\r` 前置公式字元；GitHub Actions 全面釘選 commit SHA 與最小權限設定；還原／更新通知新增 `SHA256SUMS.txt` 核對提示。

### Changed
- **正式 `applicationId` 與套件清理（B4 / B5 / N5）**：`applicationId` 升級為 `io.github.jimmy072021.accounting`；移除未使用的 `androidx.appcompat` 依賴並改採 `android:Theme.Material.Light.NoActionBar`；將 `.idea/` 加入 `.gitignore` 並自版本控制移除。
- **資料庫 v16 `BigDecimal` 持股精度（D16）**：`StockHoldingEntity` 的 `shares` 與 `averageCost` 改以 `TEXT` (`BigDecimal`) 儲存（`MIGRATION_15_16`），匯出 `app/schemas/.../16.json`。
- **效能、響應式資料流與無障礙全面優化（A5 / A6 / A10 / A11 / A12 / A13 / A15 / A16 / A17 / A18）**：
  - 移除 `ledgerRevision` 與 `SharingStarted.Eagerly`，統一改為 `WhileSubscribed(5_000)`；首頁搜尋加入 300ms 去彈跳；啟動舊版掃描改為單次執行並僅在有變更時刷新小工具（N1）。
  - 莫蘭迪配色調整至符合 WCAG AA ≥ 4.5:1 對比度；補齊 48dp 最小觸控目標與 TalkBack 語意角色；抽離核心導覽與標題字串至 `strings.xml`；`MorandiPieChart` 改用 `Modifier.drawWithCache`。
  - 領域列舉抽離至 [`DomainEnums.kt`](app/src/main/java/com/example/accounting/domain/model/DomainEnums.kt)；全面改用 `runCatchingCancellable` 避免吞沒協程取消訊號；補齊 `SCHEDULE_EXACT_ALARM` 權限宣告；將全部超過 1,000 行的 Kotlin 檔案模組化拆分至 1,000 行以下。

### Fixed
- **整月回饋四捨五入、預設分類與提醒時區修正（D12 / D13 / D14 / N3 / N4 / N6）**：修正 `CardRewardCalculator` 整月計算於 `ROUND` 模式下直接進位而非四捨五入的問題；強化 `CategoryDao` 刪除分類回退 SQL；修正備份還原重設與外鍵檢查、每日提醒固定 `Asia/Taipei` 時區，並移除 `BackgroundSyncWorker` 重複更新檢查。

## [1.0.9] - 2026-12-08

### Added
- **定期定額分批股數精準估值（資料庫 v15）**：`StockHoldingEntity` 新增 `lotSharesSpec`（`MIGRATION_14_15`），支援逐批無條件捨去市值與每批最低 NT$1 手續費計算，與各大台股券商 App 零股定期定額市值完全對齊。
- **實驗性截圖自動辨識持股（Beta，預設關閉）**：新增純本機離線 ML Kit 中文 OCR（[`StockScreenshotOcrEngine.kt`](app/src/main/java/com/example/accounting/data/ocr/StockScreenshotOcrEngine.kt)、[`StockScreenshotParser.kt`](app/src/main/java/com/example/accounting/domain/ocr/StockScreenshotParser.kt)、[`StockOcrImportDialog.kt`](app/src/main/java/com/example/accounting/ui/account/StockOcrImportDialog.kt)），可於設定頁手動開啟 Beta 開關後上傳各家券商庫存截圖自動解析股票代碼、股數與成本（影像僅於本機處理、不上傳雲端，且不保證 100% 成功）。
- **背景自動化排程與桌面小工具午夜換日**：新增 [`RecurringExpenseWorker.kt`](app/src/main/java/com/example/accounting/notification/RecurringExpenseWorker.kt)（12 小時檢查並補齊固定開支）、[`BackgroundSyncWorker.kt`](app/src/main/java/com/example/accounting/notification/BackgroundSyncWorker.kt)（網路條件下背景同步規則與範本）與 [`ExpenseWidgetProvider.kt`](app/src/main/java/com/example/accounting/widget/ExpenseWidgetProvider.kt) 每日 `00:00:05`（`Asia/Taipei`）自動換日刷新，並於開機廣播自動恢復排程。
- **資料庫遷移與整合自動化測試**：新增 [`AccountingDatabaseMigrationTest.kt`](app/src/test/java/com/example/accounting/data/local/AccountingDatabaseMigrationTest.kt)（驗證完整 `v1 → v15` 與 `14.json → v15` 遷移）與 [`AccountingRepositoryIntegrationTest.kt`](app/src/test/java/com/example/accounting/data/repository/AccountingRepositoryIntegrationTest.kt)（驗證帳戶刪除轉帳保留、鎖定帳戶防護、固定開支漏月補帳、部分欄位報價更新、簽帳卡改綁同步與惡意溢位備份鉗制），單元＋整合測試總數提升至 96 項。

### Security & Stability
- **App 生物辨識鎖與防截圖全面強化**：[`MainActivity.kt`](app/src/main/java/com/example/accounting/MainActivity.kt) 在首次解鎖後保持主畫面掛載並以遮罩保護（解鎖不重設畫面）、透過 `onSaveInstanceState` 避免旋轉重問生物辨識、裝置無鎖屏密碼時自動解除鎖定並通知防止永久反鎖、啟用 App 鎖時強制套用 `FLAG_SECURE` 與 API 33+ `setRecentsScreenshotEnabled(false)`，並於呼叫 SAF 檔案選擇器時提供返回寬限期。
- **加密備份升級與數值防溢位**：[`BackupCrypto.kt`](app/src/main/java/com/example/accounting/data/backup/BackupCrypto.kt) 密碼最低長度提高至 8 碼、PBKDF2 預設迭代提升至 `600,000`（向下相容舊版 `120,000` 備份檔）；[`FullBackupSerializer.kt`](app/src/main/java/com/example/accounting/data/backup/FullBackupSerializer.kt) 加入金額上限（NT$99,999,999,999）、持股數量與 UTF-8 大小上限，防止惡意 JSON 觸發 SQLite `SUM` 溢位。
- **備份／匯出生命週期與覆寫安全**：[`SettingsViewModel.kt`](app/src/main/java/com/example/accounting/ui/settings/SettingsViewModel.kt) 接管備份匯出、解密還原與 CSV 匯出流程並改用 `openOutputStream(uri, "wt")` 截斷覆寫；[`AccountingApp.kt`](app/src/main/java/com/example/accounting/ui/navigation/AccountingApp.kt) 與 [`AddEditTransactionSheet.kt`](app/src/main/java/com/example/accounting/ui/components/AddEditTransactionSheet.kt) 表單與面板狀態改用 `rememberSaveable` 保存。
- **Release 簽章強制防線與 CI 強化**：[`app/build.gradle.kts`](app/build.gradle.kts) 加入 `verifyReleaseSigningConfig` 防呆任務避免無正式 keystore 時誤簽 debug 憑證；[`.github/workflows/release.yml`](.github/workflows/release.yml) 缺密鑰立即失敗並於 `$RUNNER_TEMP` 建置後清除金鑰；[`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml) 新增 `lintDebug`（`abortOnError = true`）與 R8 Release 建置驗證。

### Fixed
- **刪除帳戶／信用卡不再破壞對方餘額**：刪除帳戶或信用卡時將涉及留存帳戶的跨帳戶轉帳（例如繳卡費）改寫為留存帳戶的單邊支出／收入並註記來源，避免對方餘額平白回升。
- **刷卡回饋精度與鎖定帳戶原子性**：[`CardRewardCalculator.kt`](app/src/main/java/com/example/accounting/domain/calculator/CardRewardCalculator.kt) 全面改採 `BigDecimal` 計算修正浮點捨去少 1 元誤差；`saveTransaction`／`deleteTransaction` 全程包裹 `withTransaction` 並同時驗證新舊帳戶鎖定狀態，防止繞過鎖定。
- **固定開支補帳、固定時區與背景更新併發安全**：自動固定開支支援補齊跨月遺漏期數；[`DateAndCurrencyUtils.kt`](app/src/main/java/com/example/accounting/domain/util/DateAndCurrencyUtils.kt) 固定基準時區為 `Asia/Taipei`；背景抓價改採 `updateMarketQuote` 部分欄位更新不覆寫使用者編輯；簽帳卡改綁銀行帳戶時同步更新固定開支扣款帳戶；台股整股最低手續費對齊 NT$20、ETN/TDR 套用 0.1% 證交稅，並支援 `GBp`/`ZAc`/`ILA` 次級幣別正規化與匯率失敗沿用保護。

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
