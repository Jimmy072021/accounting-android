# Changelog

本專案依循 [Keep a Changelog](https://keepachangelog.com/zh-TW/1.1.0/) 格式與 [語意化版本（SemVer）](https://semver.org/lang/zh-TW/) 紀錄變更。

## [Unreleased]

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
