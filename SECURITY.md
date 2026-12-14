# 安全性政策（Security Policy）

本專案（記帳app，`io.github.jimmy072021.accounting`）為本機優先（Local-First）個人記帳與資產管理輔助工具，我們重視使用者的資料安全與隱私揭露透明度。

## 支援的版本

| 版本 | 是否提供安全性更新 |
| --- | --- |
| `1.1.x`（最新主分支，`io.github.jimmy072021.accounting`） | 是 |
| `1.0.x` 及更舊版本（`com.example.accounting`） | 否（請依 [`README.md`](README.md) 備份移轉至 `v1.1.0+`） |

## 本專案的安全設計原則

1. **本機靜態加密與嚴格 Fail-Closed 原則**：本機 Room 資料庫（`morandi_accounting.db`）採用 SQLCipher 256-bit 全庫加密（主金鑰由 Android Keystore AES-GCM 包裝保護，設定頁即時揭露本機實際硬體保護層級：StrongBox／TEE／純軟體模擬），資料庫密鑰於記憶體中全程以可清零之 `ByteArray` 傳遞予 SQLCipher，避免在正常建庫／開庫路徑產生不可變 `String` 殘留。正式建置下若原生加密函式庫載入失敗或 Keystore 無法解包金鑰，系統一律拋出 `DatabaseKeyUnwrapException` 並中止開啟，**絕不靜默退回明文 SQLite 或覆寫既有金鑰**；並透過 `data_extraction_rules.xml` 與 `backup_rules.xml` 白名單排除資料庫及安全偏好設定參與系統自動雲端備份與裝置間明文移轉。
2. **App 鎖定與備份快捷金鑰箱之驗證設計**：
   - **App 鎖（`AppLockHelper`）**：預設採**嚴格模式**（`BIOMETRIC_STRONG` 搭配 Android Keystore `CryptoObject` 每次解鎖驗證一次加密挑戰，硬體支援 Class 3 生物辨識且新增生物特徵時自動失效；無強生物辨識時退回系統裝置密碼），解鎖狀態僅保存於行程記憶體。若使用者的裝置僅提供 2D（Class 2）臉部辨識，可於設定頁確認風險提示後，**主動選擇開啟「允許 2D 臉部辨識（較低安全性）」**切換為 `BIOMETRIC_WEAK or DEVICE_CREDENTIAL`（不綁定 `CryptoObject`）。因背景排程（固定開支、每日提醒）與桌面小工具需在鎖屏期間讀取帳本，資料庫主金鑰未設定 `setUserAuthenticationRequired`。
   - **備份密碼指紋金鑰箱（`BiometricBackupVault`）**：獨立採 `BIOMETRIC_STRONG` + Android Keystore `CryptoObject` 硬體加密保護（不受 App 鎖弱生物辨識開關影響），並採 A/B 雙槽安全輪換。
   - **JSON 加密備份（`BackupCrypto`）與 SAF 本機自動加密備份（`AutoBackupPasswordVault`）**：手動備份預設選取 AES-256-GCM（`v2` 格式含 GZIP 壓縮、標頭綁定 GCM AAD、PBKDF2-HMAC-SHA256 600,000 次迭代、最低 10 碼密碼）；若改選明文 JSON 匯出，系統會顯示風險警示並要求二次確認。選配之「自動加密備份（本機資料夾）」透過 Android Storage Access Framework（`OPEN_DOCUMENT_TREE`）定期僅輸出加密 `v2` 備份檔並輪替舊檔（絕不輸出明文、不發起網路連線），使用與指紋金鑰箱隔離之獨立 Android Keystore AES-GCM 金鑰封裝自動備份密碼供背景加密使用。
3. **嚴格的網路邊界與規則完整性釘選**：停用明文 HTTP（`usesCleartextTraffic="false"`），僅透過 HTTPS 查詢公開股價／匯率與單向下載白名單網域（`raw.githubusercontent.com`、`gist.githubusercontent.com`）的公開 JSON 規則檔（單檔上限 256 KB、停用重新導向）；內建預設卡片庫與不回饋規則網址均以 **40 碼 commit SHA 與 `#sha256=` 內容雜湊雙重釘選**，並對 GitHub Releases 版本檢查套用 512 KB 上限與停用重新導向。
4. **輸入、備份與供應鏈防護**：JSON 備份匯入具 50 MB 明文（70 MB 加密檔）上限、解壓防 zip-bomb 上限與巢狀深度限制，還原前自動以 Keystore AES-256-GCM 加密保留本機安全快照並可於設定頁一鍵回復；CSV 匯出自動中和公式注入字元；開機廣播接收器（`DailyReminderBootReceiver`）限定由具 `RECEIVE_BOOT_COMPLETED` 權限之系統廣播觸發；Gradle 建置啟用依賴雜湊驗證（`gradle/verification-metadata.xml`），CI／Release Actions 全面釘選 commit SHA、Release 簽章工作僅允許由 `v*` 標籤觸發並產出 GitHub Build Provenance Attestation。
5. **透明度聲明**：本專案為社群維護之開源軟體，尚未接受第三方付費滲透測試或商業資安認證；完整資料流與第三方服務揭露請參閱 [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)。

## 威脅模型（Threat Model）

### 防範範圍（In Scope）
- **離線實體／檔案系統提取**：未解鎖裝置或透過未授權方式取得本機資料庫檔案（`morandi_accounting.db`）時，無法在無 Keystore 主金鑰下直接讀取明文帳務資料。
- **系統雲端備份與明文換機外洩**：透過白名單規則阻斷資料庫、加密金鑰與還原前快照自動上傳雲端。
- **短暫借出裝置與旁窺**：透過 App 鎖（預設 `BIOMETRIC_STRONG + CryptoObject`）、切出背景隱私遮簾、獨立可控之 `FLAG_SECURE` 防截圖、Android 13+ 多工縮圖遮蔽與**預設啟用**之「隱藏小工具金額」降低視覺外洩風險。
- **備份檔竄改、降級與惡意輸入**：以 GCM AAD 驗證備份格式標頭、zip-bomb 解壓上限、JSON 深度限制與金額邊界檢查防禦惡意備份檔。
- **遠端規則檔與發行產物竄改**：以 HTTPS 主機白名單、停用重新導向、commit SHA + `#sha256=` 雜湊釘選、Gradle 依賴雜湊驗證與 Build Provenance Attestation 確保來源完整性。

### 不防範範圍（Out of Scope）
- **已 Root／越獄或作業系統遭入侵之裝置**：若攻擊者具備系統最高權限（root）或可透過 Frida 等工具於執行期注入行程，因資料庫主金鑰未要求每次 SQLCipher 存取均重新通過生物辨識硬體驗證，攻擊者可能於 App 運行期間自記憶體讀取資料或繞過行程內解鎖狀態。
- **實體快閃記憶體鑑識還原**：檔案系統刪除動作（如舊檔清除或解除安裝）受 Android 儲存媒體 wear-leveling 特性影響，不保證達鑑識層級不可復原。
- **使用者主動匯出之明文檔案或弱密碼**：明文 JSON、CSV 報表或使用者自行設定之易猜測密碼，請使用者自行妥善保管。

## 驗證官方發行 APK（簽章指紋與建置來源證明）

正式發布之 `Accounting-<version>.apk` 與 `Accounting-<version>-foss.apk` 皆由官方簽章金鑰簽署，並隨 GitHub Actions 產出 SLSA Build Provenance Attestation：

- **官方簽章憑證 SHA-256 指紋**：
  `B5:F7:AE:C1:A8:4E:E8:57:4B:29:29:96:79:A6:40:46:41:FC:FD:62:51:71:ED:B9:8C:38:4F:AD:01:9E:48:1E`
- **核對 APK 簽章憑證**：
  ```bash
  apksigner verify --print-certs Accounting-<version>.apk
  ```
- **驗證 GitHub Build Provenance 建置來源證明**：
  ```bash
  gh attestation verify Accounting-<version>.apk --repo Jimmy072021/accounting-android
  ```

## 回報安全性漏洞

如果您發現任何安全性問題（例如加密或備份解析漏洞、規則同步驗證繞過、敏感資訊外洩等），**請勿直接在公開 Issue 揭露細節**。

請透過以下任一方式私下回報：
1. 使用本 Repository 的 **Security → Advisories → Report a vulnerability**（GitHub Private Vulnerability Reporting）功能提交報告。
2. 若該功能尚未開啟，請先於 Issue 中僅留下「需要私下回報安全性問題」並等待維護者提供私密聯絡管道。

請在報告中盡量提供：
- 問題描述與影響範圍
- 重現步驟或概念驗證（PoC）
- 測試裝置的 Android 版本與 App 版本號

維護者將於收到後盡速確認並回覆修補時程。感謝您協助守護開源社群的安全！
