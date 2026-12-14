# 隱私權與本機資料安全政策（Privacy Policy）

**政策版本**：`v3`  
**生效／最後更新日期**：2026-12-14  
**適用應用程式**：記帳app（Android `applicationId`：`io.github.jimmy072021.accounting`）  
**開源專案倉庫**：https://github.com/Jimmy072021/accounting-android  
**相關文件**：[使用條款與免責聲明 (`TERMS_OF_USE.md`)](TERMS_OF_USE.md) ｜ [第三方授權與服務條款 (`THIRD_PARTY_NOTICES.md`)](THIRD_PARTY_NOTICES.md) ｜ [安全性政策 (`SECURITY.md`)](SECURITY.md)

> **English Summary**: 記帳app (`io.github.jimmy072021.accounting`) is a **Local-First** personal finance app for Android. The developer does **not** operate user accounts, backend servers, advertising networks, or analytics/tracking SDKs, and does not receive your transactions, account balances, or stock cost basis. When you use optional public-data features (stock quotes, exchange rates, public GitHub rule sync, release checks, or Beta ML Kit OCR model delivery), your device connects directly to the third-party services listed below, which may receive your IP address, connection headers, and queried stock/currency symbols under their own privacy policies.

---

## 1. 本機優先架構與開發者資料邊界

- 本應用程式採用 **本機優先（Local-First）** 架構：您的交易明細、帳戶餘額、信用卡設定、手動回饋紀錄、固定開支、股票持股與分類資料均僅儲存於您裝置本機的 Room 資料庫。
- **開發者不營運使用者帳號或自有後端伺服器**，亦未整合第三方廣告、跨站追蹤或行為分析 SDK；開發者不會接收、存取、儲存、備份或出售您的交易明細、帳戶餘額或持股成本。
- **外部連線邊界透明說明**：我們不宣稱「完全不涉及任何資料傳輸或處理」。當您主動使用或啟用外部公開資料功能（詳見第 2 節）時，裝置會直接向對應第三方服務發出 HTTPS 請求；依網際網路通訊特性，該第三方伺服器將接收您的裝置 IP 位址、標準連線標頭及查詢之股票／幣別代碼等必要連線資訊（在可識別或可連結至特定自然人時，可能構成個人資料處理活動），並依各該第三方之隱私權政策處理。
- **本機資料庫加密與系統備份排除**：
  - 本機資料庫（`morandi_accounting.db`）透過 SQLCipher（256-bit 加密，主金鑰由 Android Keystore 管理，設定頁即時揭露本機實際保護層級：StrongBox／TEE／軟體模擬）進行靜態加密，且密鑰於記憶體中以可清零之 `ByteArray` 傳遞；正式建置（`gmsRelease` / `fossRelease`）嚴格採 Fail-Closed 原則，無法確認加密狀態時立即中止寫入。
  - 本應用程式透過 Android `backup_rules.xml` 與 `data_extraction_rules.xml` 明確**排除本機帳務資料庫與安全偏好設定（`accounting_security_prefs.xml`）參與系統自動雲端備份（`cloud-backup`）與裝置間明文移轉（`device-transfer`）**，避免敏感財務資料未經您主動匯出即離開本機。換機時請透過 App 內「匯出完整備份檔 (JSON)」主動移轉。

---

## 2. 第三方服務、傳輸欄位與跨境連線揭露表

本應用程式全面停用明文 HTTP（`usesCleartextTraffic="false"`），僅透過 HTTPS 加密連線並驗證系統憑證授權中心。下表列出所有可能發生外部連線之第三方服務與資料欄位：

| 第三方服務與主機 | 觸發時機 | 可能接收之資料欄位 | 使用目的 | 跨境傳輸與保留期間 | 官方隱私權／條款連結 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **臺灣證券交易所（TWSE / OTC）**<br>`mis.twse.com.tw` | 使用者手動查詢／刷新台股報價、啟用「每日股票損益推播」（僅持台股時週六日略過），或「背景自動更新」開啟且台股持股快取已過期（每 12 小時檢查） | 股票代碼、裝置 IP 位址、標準 HTTP 連線標頭 | 取得公開市場報價與收盤價 | 位於臺灣主機；保留期間依證交所網站政策 | [TWSE 隱私權保護聲明](https://www.twse.com.tw/zh/privacy.html) |
| **Yahoo Finance**<br>`query1.finance.yahoo.com`<br>`query2.finance.yahoo.com` | 使用者手動查詢／刷新美股／台股報價與匯率、啟用「每日股票損益推播」，或「背景自動更新」開啟且持股快取已過期（每 12 小時檢查） | 股票代碼、幣別代碼、裝置 IP 位址、標準連線標頭 | 取得公開報價與即時參考匯率 | 可能跨境傳輸至美國等地伺服器；依 Yahoo 政策保留 | [Yahoo Privacy Policy](https://legal.yahoo.com/us/en/yahoo/privacy/index.html) |
| **GitHub（Raw / Gist / Releases API）**<br>`raw.githubusercontent.com`<br>`gist.githubusercontent.com`<br>`api.github.com`、`github.com` | 手動或每 12 小時「背景自動更新」同步公開規則 JSON（信用卡目錄、不回饋清單、台股稅率規則；上限 256 KB、停用重新導向、預設釘選 commit SHA 與 `#sha256=`），或啟用「新版本更新推播」／手動檢查新版（上限 512 KB、停用重新導向） | 請求路徑、裝置 IP 位址、標準連線標頭 | 單向下載公開規則檔與查詢 GitHub Releases 公開版本號 | 可能跨境傳輸至美國等地伺服器；依 GitHub 政策保留 | [GitHub Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) |
| **Google ML Kit / Google Play Services**<br>（`play-services-mlkit-text-recognition-chinese` 16.0.2，unbundled 模式，僅限 GMS 版） | 僅在使用者於設定頁**手動開啟**「股票截圖自動辨識（Beta，預設關閉）」時 | **影像辨識本身於本機記憶體執行，本程式不上傳截圖**；惟透過 Google Play 服務動態下載／維護中文辨識模型時，Google 可能接收模型下載請求、裝置 IP 與 Play Services 必要技術診斷資訊 | 提供本機離線中文文字辨識模型 | 可能跨境傳輸至 Google 全球伺服器；依 Google 政策保留 | [Google Privacy Policy](https://policies.google.com/privacy) / [ML Kit Terms](https://developers.google.com/ml-kit/terms) |

- **背景自動連線條件與停用方式（`BackgroundSyncWorker`）**：
  - **排程與條件**：本程式透過 WorkManager 註冊約每 **12 小時**執行一次的背景檢查任務（僅於裝置有網路連線時啟動）。**排程啟動不等於每次皆會傳輸資料**：若帳本尚無持股則不會發起任何股價查詢；若既有報價與規則快取仍在有效新鮮期內，亦不會重複對外連線。僅於資料過期時才會發送上述對應之公開查詢（僅含 IP、連線標頭與股票／幣別代碼或公開規則路徑）。
  - **如何停用背景連線**：您可隨時前往 **設定 → 隱私、安全與條款 → 關閉「背景自動更新股價與公開規則」** 立即取消 12 小時週期排程；若同時維持「每日股票損益推播」與「新版本更新推播」關閉，本程式於未開啟畫面時將不會主動發起任何背景網路連線。
- **絕不傳送之欄位**：上述連線**不會**傳送您的持股股數、買入成本、帳戶餘額、交易明細、備註或卡片末四碼。
- **自訂外部網址責任**：若您於設定中手動填入自訂之第三方 GitHub 規則網址，請自行確認來源安全性，並建議使用 40 碼 commit SHA 與 `#sha256=` 雜湊驗證。

---

## 3. 系統權限使用說明

| 系統權限 | 使用目的與範圍 |
| :--- | :--- |
| `INTERNET` | 僅用於查詢公開股價／匯率、單向同步 GitHub 公開卡片規則 JSON 與查詢 GitHub Releases 最新版本。 |
| `POST_NOTIFICATIONS` | Android 13 以上首次啟動時將詢問系統授權，用於設定頁可獨立控制之「每日記帳提醒」、「每日股票損益通知」與「新版本更新推播」。帳務與股票通知預設採用鎖定畫面隱私模式（`VISIBILITY_PRIVATE`），未解鎖前隱藏金額與個股明細。 |
| `RECEIVE_BOOT_COMPLETED` | 僅於手機重新開機、時間／時區變更或更新 App 後，自動恢復您先前已開啟的本機定時提醒與背景排程。 |
| `SCHEDULE_EXACT_ALARM` | 選配權限；獲系統授權時可讓每日記帳提醒與每日股票損益通知於指定分鐘觸發，未授權時自動退回系統標準省電排程。 |

*(備註：選配測試版「股票截圖辨識」使用 Android 系統 `PickVisualMedia` 相片選擇器，僅讀取您單次選取之圖片 URI，不要求完整相簿／外部儲存讀取權限。)*

---

## 4. 本機安全防護、操作能力與刪除範圍說明

- **App 生物辨識／裝置密碼鎖**：預設採嚴格模式，透過系統 `BiometricPrompt` 使用 **`BIOMETRIC_STRONG`（Class 3）搭配 Android Keystore `CryptoObject`** 驗證每次解鎖（未註冊強生物辨識時退回裝置 PIN／圖形／密碼）。若您的裝置僅提供 2D（Class 2）臉部辨識，可於設定頁確認風險提示後主動選擇開啟「允許 2D 臉部辨識（較低安全性）」切換為 `BIOMETRIC_WEAK or DEVICE_CREDENTIAL`（不綁定 `CryptoObject`）。解鎖狀態僅保存於行程記憶體且系統回收行程後重新上鎖（詳細威脅模型請見 [`SECURITY.md`](SECURITY.md)）。
- **加密備份快捷金鑰箱（強生物辨識綁定加密操作）**：與 App 解鎖獨立運作；選配啟用「指紋快捷記憶備份密碼」時，強制採用 `BIOMETRIC_STRONG`（Class 3）並綁定 Android Keystore `CryptoObject` 加解密操作（不受 App 鎖 2D 臉部辨識選項影響），僅於本機保護加密備份密碼（已排除雲端備份；換機仍須使用原密碼，遺忘密碼無法找回）。
- **防截圖保護（`FLAG_SECURE`）與桌面小工具隱私遮罩**：開啟防截圖可阻止 App 畫面截圖錄影並於切換多工時隱藏內容；設定頁提供「隱藏小工具金額」開關（**預設開啟**），使桌面小工具預設僅顯示 `NT$ ••••`，需主動關閉才會於桌面顯示真實金額。
- **加密與明文備份須知**：JSON 完整備份預設選取 **AES-256-GCM 密碼加密（`v2` 格式含 GCM AAD，最低 10 碼密碼）**，亦提供一般明文 JSON（需經風險提示二次確認）與 CSV 報表供跨工具整理；另提供選配之「自動加密備份（本機資料夾）」，透過系統 Storage Access Framework 僅寫入強制加密 `v2` 備份檔至您授權的資料夾（完全離線、不主動上傳任何雲端，僅於連續失敗時發送隱私提醒通知）。明文副本請妥善保存於受密碼或生物辨識保護的私人空間。切勿在備註或卡片名稱欄位填入網銀帳密、完整 16 碼卡號、有效期限、CVV 或 OTP。
- **本機操作能力與法定權利區分**：
  - 您可隨時透過 App 內功能直接查閱、更正、匯出（JSON／CSV）或使用「重置所有資料」清除本機帳務資料；此為本產品提供之本機自主操作能力。
  - 至於您依中華民國《個人資料保護法》（註：該法於 2025-11-11 修正，部分條文施行日期由行政院另定，本政策將隨法令施行狀態定期檢視更新）或其他適用法律所得主張之法定當事人權利，仍依各適用法規及各第三方資料控制者之隱私權政策辦理。
- **解除安裝與刪除範圍限縮**：
  - 解除安裝本應用程式會依 Android 平台行為移除本應用程式私有儲存空間內的資料庫與設定檔。
  - 惟**您另行主動匯出之 JSON／CSV 備份檔、下載資料夾或雲端副本、其他裝置副本，以及第三方服務已接收之歷史連線紀錄，不會因解除安裝本程式而自動刪除**，亦不保證實體儲存媒體達鑑識層級不可復原，請自行妥善管理與清除匯出檔案。

---

## 5. 政策修訂、版本保存與聯絡方式

- 本政策同步收錄於專案公開儲存庫（`PRIVACY_POLICY.md`）與 App 內建 [`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt)，您可隨時查閱、下載或列印保存。
- 若本政策有重大修訂，將更新版次與生效日期，並於開啟 App 時重新提示審閱及記錄同意版次與時間。
- 如有隱私或資料安全疑問，請透過 [GitHub Issues](https://github.com/Jimmy072021/accounting-android/issues) 聯繫，或依 [`SECURITY.md`](SECURITY.md) 透過 GitHub Security Advisories 私下回報安全性議題。
