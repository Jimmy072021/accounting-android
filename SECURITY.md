# 安全性政策（Security Policy）

本專案（記帳app，`io.github.jimmy072021.accounting`）為本機優先（Local-First）個人記帳與資產管理輔助工具，我們重視使用者的資料安全與隱私揭露透明度。

## 支援的版本

| 版本 | 是否提供安全性更新 |
| --- | --- |
| `1.1.x`（最新主分支，`io.github.jimmy072021.accounting`） | 是 |
| `1.0.x` 及更舊版本（`com.example.accounting`） | 否（請依 [`README.md`](README.md) 備份移轉至 `v1.1.0+`） |

## 本專案的安全設計原則

1. **本機靜態加密與備份排除**：本機 Room 資料庫（`accounting.db`）採用 SQLCipher 256-bit 全庫加密（主金鑰由 Android Keystore 硬體保護），並透過 `data_extraction_rules.xml` 與 `backup_rules.xml` 排除資料庫及安全偏好設定參與系統自動雲端備份與裝置間明文移轉。
2. **生物辨識鎖與備份加密**：App 鎖透過系統 `BiometricPrompt` 支援指紋、臉部辨識與裝置密碼解鎖且解鎖狀態僅保存於行程記憶體；備份密碼指紋金鑰箱獨立採 `BIOMETRIC_STRONG` + Android Keystore `CryptoObject`；JSON 加密備份採 AES-256-GCM（`v2` 格式附帶 AAD、PBKDF2-HMAC-SHA256 600,000 次迭代、最低 10 碼密碼）。
3. **嚴格的網路邊界與完整性驗證**：停用明文 HTTP（`usesCleartextTraffic="false"`），僅透過 HTTPS 查詢公開股價／匯率與單向下載白名單網域（`raw.githubusercontent.com`、`gist.githubusercontent.com`）的公開 JSON 規則檔（單檔上限 256 KB、停用重新導向，支援 commit SHA 釘選與 `#sha256=` 驗證）及 GitHub Releases 公開版本資訊（上限 512 KB）。
4. **輸入與備份防護**：JSON 備份匯入具 50 MB 明文（70 MB 加密檔）大小上限、巢狀深度上限與金額防溢位鉗制，還原前自動以 Keystore AES-256-GCM 加密保留本機安全快照並可於設定頁一鍵回復；CSV 匯出自動中和公式注入字元。
5. **透明度聲明**：本專案為社群維護之開源軟體，尚未接受第三方付費滲透測試或商業資安認證；完整資料流與第三方服務揭露請參閱 [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)。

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
