# Release Checklist（正式版發行檢核表）

本文件規範「記帳app」（`io.github.jimmy072021.accounting`）從程式碼完成到 GitHub Releases 發布的標準流程，確保簽章、資料遷移、安全設定與版本紀錄完整可追溯。

---

## 1. 發行前程式碼與品質檢核

- [ ] **Git Commit 衛生**：所有變更已依功能／修正主題拆分為語意清晰的 commit，工作目錄乾淨（無未追蹤暫存檔、`.idea/` 或 `keystore.properties`）。
- [ ] **版本號遞增**：確認 [`app/build.gradle.kts`](app/build.gradle.kts) 中的 `versionCode`（單調遞增）與 `versionName`（SemVer，例如 `1.1.0`）已更新。
- [ ] **Room Schema 追蹤**：若有資料庫結構變更，確認 `app/schemas/com.example.accounting.data.local.AccountingDatabase/<version>.json` 已納入版控，且 [`AccountingDatabaseMigrationTest.kt`](app/src/test/java/com/example/accounting/data/local/AccountingDatabaseMigrationTest.kt) 涵蓋最新遷移鏈。
- [ ] **法律與文件同步**：更新 [`CHANGELOG.md`](CHANGELOG.md)、[`README.md`](README.md) 與（若有隱私或權限異動）[`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) / [`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt)。

---

## 2. 本地自動化驗證指令

於專案根目錄依序執行並確認全部通過（0 failure / 0 error）：

```bash
# 1. 全部 JVM / Robolectric 單元與整合測試
./gradlew testDebugUnitTest

# 2. Android Lint 靜態檢查（abortOnError = true）
./gradlew lintDebug

# 3. Debug APK 編譯
./gradlew assembleDebug

# 4. R8 Release 建置驗證（本機無正式 keystore 時可暫用 flag 測試混淆）
./gradlew assembleRelease -PallowDebugReleaseSigning=true
```

若有連接實體機或模擬器，建議另執行：

```bash
./gradlew connectedDebugAndroidTest
```

---

## 3. 正式簽章與金鑰安全檢核

- [ ] 本機 `keystore.properties` 與 `.jks` / `.keystore` **絕對不可** 納入 Git（已被 `.gitignore` 排除）。
- [ ] GitHub Repository Secrets 已完整設定（須與 `.github/workflows/release.yml` 變數名稱完全一致）：
  - `KEYSTORE_BASE64`
  - `KEYSTORE_PASSWORD`
  - `KEY_ALIAS`
  - `KEY_PASSWORD`
- [ ] 確認在未帶 `-PallowDebugReleaseSigning=true` 且缺少 keystore 時，`./gradlew verifyReleaseSigningConfig` 會立即失敗中止，防止誤發 Debug 簽章的 Release APK。
- [ ] 確認 `.github/workflows/release.yml` 之 `RELEASE_NOTES.md` 前兩行已包含移轉／備份提醒（舊版 App 更新通知僅擷取 Release 說明前兩行）。

---

## 4. 真機發行前手動回歸測試（Release APK）

請於實體 Android 裝置安裝本次編譯的 Release APK 驗證：

1. **全新安裝**：隱私權條款同意 → 首次通知授權詢問 → 新增交易／編輯／刪除 → 重開 App 資料完整（SQLCipher 正常讀寫）。
2. **備份與還原**：匯出加密 JSON 備份（10 碼以上密碼）→ 匯出 CSV → 還原剛剛的加密備份 → 確認帳戶餘額、卡片回饋與持股無誤。
3. **跨版本升級**：若有 `applicationId` 或 DB schema 升級，實際驗證從前一正式版匯出備份並還原至新版。
4. **安全與隱私**：開啟 App 生物辨識鎖 → 切至背景 5 秒後返回須驗證解鎖 → 確認多工縮圖受 `FLAG_SECURE` 遮蔽；開啟「隱藏小工具金額」確認桌面小工具顯示 `NT$ ••••`。
5. **深淺主題與無障礙**：切換淺色／深色／跟隨系統模式，確認文字清晰可讀、圓餅圖與按鈕無裁切。

---

## 5. 標記 Tag 與自動發布

1. 建立並推送符合 `vX.Y.Z` 格式的 annotated tag：
   ```bash
   git tag -a v1.1.0 -m "Release v1.1.0"
   git push origin main --follow-tags
   ```
2. 等待 [`.github/workflows/release.yml`](.github/workflows/release.yml) 自動執行測試、建置正式簽章 `Accounting-<version>.apk`、產生 `SHA256SUMS.txt` 並發布至 GitHub Releases。
3. 下載發布頁上的 `Accounting-<version>.apk` 與 `SHA256SUMS.txt`，本地核對 SHA-256 一致：
   ```bash
   sha256sum -c SHA256SUMS.txt
   ```
4. 在 GitHub Release 說明頁面補齊摘要與（若有）升級移轉提醒。
