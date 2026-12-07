# 貢獻指南（Contributing Guide）

歡迎任何形式的貢獻！不論是回報 Bug、更新台灣各銀行信用卡回饋規則、改善 UI/UX，或協助重構與補齊測試，都非常感謝你的參與。

## 貢獻方式

### 1. 回報 Bug 或提出功能建議
- 請優先使用 GitHub **Issues** 內建的表單模板（Bug 回報／功能建議／銀行卡片規則更新）。
- 提問或交流記帳／回饋設定技巧，歡迎優先前往 **Discussions**。

### 2. 更新台灣銀行卡片回饋或不回饋規則
- 遠端規則檔結構可參考本專案的：
  - `samples/card_presets.sample.json`
  - `samples/reward_exclusions.sample.json`
- 若只是要回報銀行權益異動，請直接使用 **銀行卡片回饋／排除規則更新** Issue 模板並附上官方公告連結。

### 3. 提交程式碼（Pull Request）

1. **Fork** 本專案並建立功能分支（請勿直接修改 `main`）：
   ```bash
   git checkout -b feat/your-feature-name
   # 或
   git checkout -b fix/issue-description
   ```
2. **撰寫與測試程式碼**：
   - 請遵守 Kotlin 官方程式碼風格（`kotlin.code.style=official`）。
   - 核心計算邏輯請放在 `domain/calculator/` 並保持純 Kotlin（不依賴 Android Framework），方便撰寫快速 JVM 單元測試。
   - 若異動 Room 資料庫結構，請務必遞增版本號並提供對應 `Migration`。
3. **本機驗證測試與編譯**：
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
4. **開啟 Pull Request**：
   - 清楚說明變更原因與測試結果；若涉及介面修改，請附上截圖或錄影。
   - 確認無包含任何個人真實財務資料、`local.properties`、簽章金鑰（`.jks`/`.keystore`）或編譯產物（`.apk`）。

## 專案測試資料

請勿使用個人真實帳務資料進行截圖或測試提交。專案根目錄的 `samples/demo_backup.json` 提供了一組匿名台灣示範帳務資料，可直接於 App 內 **設定 → 匯入完整備份檔 (JSON)** 載入使用。

## 授權聲明

提交 Pull Request 即表示您同意您的程式碼以本專案之 `GNU General Public License v3.0 (GPL-3.0)` 授權釋出。
