# 隱私權與本機資料安全政策（Privacy Policy）

**最後更新日期**：2026-12-08  
**適用應用程式**：Morandi Accounting（台灣個人記帳與資產管理 Android App）  
**開源專案倉庫**：https://github.com/Jimmy072021/accounting-android

> **English Summary**: Morandi Accounting is a strictly **Local-First** personal finance app for Android. We do **not** operate user accounts, backend databases, advertising networks, or third-party analytics/tracking SDKs. All transactions, account balances, card reward settings, and stock holdings remain exclusively on your device.

---

## 1. 純本機儲存與零個人資料蒐集

- 本應用程式採用 **純本機優先（Local-First）** 架構：您的所有記帳明細、帳戶餘額、信用卡設定、手動回饋紀錄、固定開支與股票持股均僅儲存於您裝置本機的 Room（SQLite）資料庫。
- 本應用程式不設立會員帳號或遠端伺服器，亦未整合任何第三方廣告、跨站追蹤或行為分析 SDK；開發者無法存取、檢視、備份或出售您的任何財務與個人資料。
- **雲端備份與換機移轉控制**：
  - 本應用程式透過 Android `backup_rules.xml` 與 `data_extraction_rules.xml` 明確**排除本機帳務資料庫與安全偏好設定（`accounting_security_prefs.xml`）進行系統自動雲端備份**，避免敏感財務資料未經您主動匯出即上傳至雲端。
  - 僅一般外觀主題、提醒偏好與公開規則快取可能隨系統備份；Android 12 以上裝置於您主動換機時，則保留本機裝置間加密移轉能力。

---

## 2. 網路連線範圍與第三方公開來源

本應用程式已全面停用明文 HTTP（`usesCleartextTraffic="false"`），僅透過 HTTPS 加密連線並驗證系統憑證授權中心，且僅於下列公開資料查詢時對外連線：

1. **公開股價與匯率查詢**：連線至臺灣證券交易所（`mis.twse.com.tw`）及 Yahoo Finance（`query1.finance.yahoo.com`、`query2.finance.yahoo.com`），僅傳送您查詢或持有的股票代碼／幣別代碼以取得公開報價與匯率。
2. **公開信用卡規則檔單向同步**：連線至 GitHub 公開靜態檔主機（`raw.githubusercontent.com`、`gist.githubusercontent.com`），單向下載公開的「信用卡不回饋規則」與「各銀行卡片回饋範本」JSON 檔案（單檔上限 256 KB，且停用 HTTP 重新導向）。
3. **公開版本更新檢查**：當啟用「新版本更新推播」或手動點擊「立即檢查更新」時，單向連線至 GitHub Releases 公開介面（`api.github.com`、`github.com`）查詢最新正式版本號與 APK 下載連結（回應上限 512 KB，停用 HTTP 重新導向）。
4. **股票截圖本機離線辨識（Google ML Kit）**：透過 Android 系統相片選擇器（`PickVisualMedia`，不需索取完整相簿權限）選取的券商截圖，全程在手機本機記憶體中執行文字辨識，**絕不會將圖片上傳至任何外部伺服器**；首次啟用時可能由 Google Play 服務自動下載離線中文辨識模型。

上述連線**絕不會**傳送您的持股股數、買入成本、帳戶餘額、交易明細或任何個人識別資訊。惟依網際網路通訊特性，您的裝置 IP 位址與標準連線標頭將依各第三方服務之隱私權政策由其伺服器接收。若您於設定中手動填入自訂之第三方 GitHub 規則網址，請自行確認來源安全性。

---

## 3. 系統權限使用說明

| 系統權限 | 使用目的與範圍 |
| --- | --- |
| `INTERNET` | 僅用於查詢公開股價／匯率、單向同步 GitHub 公開卡片規則 JSON 與查詢 GitHub Releases 最新版本。 |
| `POST_NOTIFICATIONS` | Android 13 以上首次啟動時將詢問系統授權，用於設定頁可獨立控制之「每日記帳提醒」、「每日股票損益通知」與「新版本更新推播」。帳務與股票通知預設採用鎖定畫面隱私模式（`VISIBILITY_PRIVATE`），未解鎖前隱藏金額與個股明細。 |
| `RECEIVE_BOOT_COMPLETED` | 僅於手機重新開機、時間／時區變更或更新 App 後，自動恢復您先前已開啟的本機定時提醒與版本檢查排程。 |

---

## 4. 本機安全防護與使用者自主權

- **App 生物辨識／裝置密碼鎖（`BiometricPrompt`）**：可於「設定 → 隱私、安全與條款」開啟，支援指紋、臉部辨識或系統密碼解鎖，防止他人直接檢視本機帳務。
- **防截圖保護（`FLAG_SECURE`）**：可於「設定 → 隱私、安全與條款」開啟，防止 App 內畫面被截圖或錄影，並於切換多工預覽時隱藏畫面（不含桌面小工具）。
- **加密與明文備份提醒**：主動匯出的 JSON 完整備份檔支援選配 **AES-256-GCM 密碼加密**，並可選擇搭配 **Android Keystore 指紋快捷記憶**（密碼僅經硬體金鑰加密存於本機且排除雲端備份，換新手機時仍請使用原密碼還原，遺忘密碼無法找回）；若選擇明文 JSON 或匯出 CSV 報表，請妥善保存於受密碼或生物辨識保護的私人空間。切勿在備註或卡片名稱欄位填入網銀帳密、完整 16 碼卡號、有效期限、CVV 或 OTP。
- **資料查閱、匯出與永久刪除**：您對本機資料擁有完整自主權，可隨時於 App 內修改、匯出備份（JSON／CSV）、執行「重置所有資料」或直接解除安裝以永久清除所有本機資料。

---

## 5. 金融試算、第三方商標與圖示來源免責

- 本應用程式僅為個人日常收支紀錄與資產試算輔助工具，非金融／投顧／會計機構，所有股價、匯率、稅費與卡片回饋計算均僅供參考，實際金額請一律以券商與發卡銀行正式帳單為準。
- 若第三方公開報價來源（如臺灣證券交易所或 Yahoo Finance）調整介面、頻率限制或存取政策，相關即時報價更新功能可能暫時或永久失效，不影響既有本機記帳與離線使用。
- 程式中提及之銀行、卡片、點數與資料來源名稱均屬各原權利人所有，僅為指示性合理使用。
- 本應用程式的圖示（Icon）係由 **Gemini** 生成。

---

## 6. 政策修訂與聯絡方式

- 若本政策有重大修訂，將於本檔案與 App 內建 [`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt) 同步更新日期與版次，並於開啟 App 時提示審閱。
- 如對本隱私權政策或資料安全有任何疑問，請透過本專案之 [GitHub Issues](https://github.com/Jimmy072021/accounting-android/issues) 提出，或依 [`SECURITY.md`](SECURITY.md) 指引透過 GitHub Security Advisories 私下回報安全性議題。
