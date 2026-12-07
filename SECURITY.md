# 安全性政策（Security Policy）

本專案為純本機（Local-First）個人記帳與資產管理工具，我們高度重視使用者的資料安全與隱私保護。

## 支援的版本

| 版本 | 是否提供安全性更新 |
| --- | --- |
| `1.x`（最新主分支） | 是 |
| 更舊版本 | 否 |

## 本專案的安全設計原則

1. **純本機儲存**：所有交易、帳戶、卡片設定與股票持股僅存於使用者裝置本機 Room 資料庫，不傳送至任何開發者伺服器，且已排除 Android 自動雲端備份。
2. **嚴格的網路邊界**：停用明文 HTTP（`usesCleartextTraffic="false"`），僅透過 HTTPS 查詢公開股價／匯率與單向下載受信任網域（`raw.githubusercontent.com`、`gist.githubusercontent.com`）的公開 JSON 規則檔（單檔上限 256 KB、停用重新導向）。
3. **輸入與備份防護**：JSON 備份匯入具 10 MB 大小上限與巢狀深度上限，防止惡意檔案造成 OOM 或堆疊溢位。

## 回報安全性漏洞

如果您發現任何安全性問題（例如備份解析漏洞、規則同步驗證繞過、敏感資訊外洩等），**請勿直接在公開 Issue 揭露細節**。

請透過以下任一方式私下回報：
1. 使用本 Repository 的 **Security → Advisories → Report a vulnerability**（GitHub Private Vulnerability Reporting）功能提交報告。
2. 若該功能尚未開啟，請先於 Issue 中僅留下「需要私下回報安全性問題」並等待維護者提供私密聯絡管道。

請在報告中盡量提供：
- 問題描述與影響範圍
- 重現步驟或概念驗證（PoC）
- 測試裝置的 Android 版本與 App 版本號

維護者將於收到後盡速確認並回覆修補時程。感謝您協助守護開源社群的安全！
