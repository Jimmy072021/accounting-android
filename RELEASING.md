# Release Checklist（正式版與公開測試版發行檢核表）

本文件規範「記帳app」（`io.github.jimmy072021.accounting`）從程式碼完成到 GitHub Releases 發布的標準流程，確保簽章、依賴雜湊驗證、建置來源證明（Build Provenance）、資料遷移與跨裝置測試矩陣完整可追溯。

---

## 1. 發行前程式碼與品質檢核

- [ ] **Git Commit 衛生**：所有變更已依功能／修正主題拆分為語意清晰的 commit，工作目錄乾淨（無未追蹤暫存檔、`.idea/` 或 `keystore.properties`）。
- [ ] **版本號遞增**：確認 [`app/build.gradle.kts`](app/build.gradle.kts) 中的 `versionCode`（單調遞增）與 `versionName`（SemVer，例如 `1.1.4` 或 `1.2.0-rc.1`）已更新。
- [ ] **Gradle 依賴雜湊驗證**：若本次有新增或升級任何套件／外掛，確認已更新並檢視 [`gradle/verification-metadata.xml`](gradle/verification-metadata.xml)（同時涵蓋 Windows 與 Linux 平台原生產物）。
- [ ] **Room Schema 追蹤**：若有資料庫結構變更，確認 `app/schemas/com.example.accounting.data.local.AccountingDatabase/<version>.json` 已納入版控，且 [`AccountingDatabaseMigrationTest.kt`](app/src/test/java/com/example/accounting/data/local/AccountingDatabaseMigrationTest.kt) 涵蓋最新遷移鏈。
- [ ] **預設規則檔釘選檢查**：若遠端規則檔（`card_presets.json`、`reward_exclusions.json`）有更新，須更新 40 碼 commit SHA 與 `#sha256=` 雜湊釘選值。
- [ ] **法律與安全文件同步**：更新 [`CHANGELOG.md`](CHANGELOG.md)、[`README.md`](README.md)、[`SECURITY.md`](SECURITY.md) 與（若有隱私或權限異動）[`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) / [`LegalClauses.kt`](app/src/main/java/com/example/accounting/security/LegalClauses.kt)。

---

## 2. 本地自動化驗證指令

於專案根目錄依序執行並確認全部通過（0 failure / 0 error）：

```bash
# 1. 全部 JVM / Robolectric 單元與整合測試（GMS + FOSS 雙變體）
./gradlew testGmsDebugUnitTest testFossDebugUnitTest

# 2. Android Lint 靜態檢查（abortOnError = true，GMS + FOSS 雙變體）
./gradlew lintGmsDebug lintFossDebug

# 3. Debug 與 AndroidTest APK 編譯
./gradlew assembleGmsDebug assembleFossDebug assembleGmsDebugAndroidTest

# 4. R8 Release 建置驗證（本機無正式 keystore 時可暫用 flag 測試混淆）
./gradlew assembleGmsRelease assembleFossRelease -PallowDebugReleaseSigning=true
```

若有連接實體機或模擬器，務必另執行真機 SQLCipher 遷移與 Compose UI Instrumentation 測試：

```bash
./gradlew connectedGmsDebugAndroidTest
```

---

## 3. 正式簽章、憑證指紋與建置來源證明

- [ ] 本機 `keystore.properties` 與 `.jks` / `.keystore` **絕對不可** 納入 Git（已被 `.gitignore` 排除）。
- [ ] GitHub Repository Secrets 已完整設定（須與 `.github/workflows/release.yml` 變數名稱完全一致）：
  - `KEYSTORE_BASE64`
  - `KEYSTORE_PASSWORD`
  - `KEY_ALIAS`
  - `KEY_PASSWORD`
- [ ] 確認在未帶 `-PallowDebugReleaseSigning=true` 且缺少 keystore 時，`./gradlew verifyReleaseSigningConfig` 會立即失敗中止，防止誤發 Debug 簽章的 Release APK。
- [ ] 確認 `.github/workflows/release.yml` 之 `RELEASE_NOTES.md` 前兩行已包含移轉／備份提醒（舊版 App 更新通知僅擷取 Release 說明前兩行）。
- [ ] **官方簽章憑證 SHA-256 指紋核對**：
  `B5:F7:AE:C1:A8:4E:E8:57:4B:29:29:96:79:A6:40:46:41:FC:FD:62:51:71:ED:B9:8C:38:4F:AD:01:9E:48:1E`

---

## 4. 公開測試版（Pre-release / Beta）穩定化策略

涉及資料庫 Schema 遷移、加密／金鑰管理異動、備份格式更新或重大 UI 重構之版本，建議採兩階段發布降低成熟度風險：

1. **公開測試版（Pre-release）**：推送含連字號之語意標籤（例如 `v1.2.0-beta.1` 或 `v1.2.0-rc.1`），[`.github/workflows/release.yml`](.github/workflows/release.yml) 將自動以 `prerelease: true` 標記發布，供測試裝置進行至少 72 小時以上之日常記帳、背景排程與跨日驗證。
2. **正式穩定版（Stable Release）**：確認公開測試版無遷移／閃退／計算回報且完成下方真機遷移矩陣檢核後，再標記正式版標籤（例如 `v1.2.0`）。

---

## 5. 真機跨版本與多廠牌遷移測試矩陣（Device Migration Test Matrix）

重大版本或遷移異動發版前，依下列矩陣於實體機／模擬器逐項勾選驗證：

| 測試項目 | 涵蓋 Android 版本／廠牌建議 | 驗證標準 | 狀態 |
| :--- | :--- | :--- | :---: |
| **雙正式變體合成帳本加密驗收（首次建庫）** | `gmsRelease` + `fossRelease`（Android 14 / 15 / 16） | 以合成帳本執行全新安裝 → 條款同意 → 寫入交易 → 檢視磁碟 `morandi_accounting.db` 檔頭絕非 `SQLite format 3\0`；未能確認加密時 `onOpen` / 工廠檢查須停止寫入 | [ ] |
| **舊版 JSON 移轉還原** | `v1.0.9` → 最新 `v1.1.x`（至少 1 台中低階機） | 舊版匯出明文與 `v1` 加密備份 → 新版還原成功 → 帳戶餘額、信用卡、持股股數（`BigDecimal`）與歷史明細 100% 吻合 | [ ] |
| **覆蓋升級＋WAL 遷移** | 前一正式版 → 新版 APK（Android 10 / 12 / 14） | 同簽章覆蓋安裝無閃退、現有加密資料庫無縫讀取、背景 Worker 與小工具正常更新 | [ ] |
| **遷移中斷與金鑰異常恢復** | 模擬器 API 34（自動化 `DatabaseEncryptionMigrationTest`）＋ 實機 | `.plain_bak` 孤檔自動還原、Keystore 異常進入恢復頁而不刪庫、從加密備份重建成功 | [ ] |
| **雙驗證強度分開驗收（App 鎖 vs 備份金鑰箱）** | Class 2 臉部機型（Samsung / Xiaomi / OPPO）＋ Class 3 指紋機型（Pixel） | App 鎖可喚起指紋／臉部／裝置憑證；備份快捷金鑰箱獨立要求 `BIOMETRIC_STRONG + CryptoObject`；關閉防截圖可截圖且多工與小工具遮罩正確 | [ ] |
| **背景同步連線矩陣與週末股票推播** | 代理／流量觀測（合成持股） | 比較空帳本、資料新鮮、資料過期、關閉「背景自動更新股價與公開規則」四情境（關閉後背景零連線）；僅持台股時週六日略過推播與查價，含美股時正常推播 | [ ] |
| **備份加解密與還原前快照** | 任意實機（含 `v2` 10 碼密碼＋指紋金鑰箱） | 匯出 `v2` 加密備份與 CSV → 還原觸發加密快照 → 設定頁可一鍵從安全快照回復 | [ ] |
| **台美股報價、稅率與深淺主題** | 盤中／盤後實機測試 | 台美股當日漲跌非假性灰色 `0.00%`、被動／主動／槓桿債券 ETF 稅率正確、深色／淺色／TalkBack 無裁切 | [ ] |

---

## 6. 標記 Tag 與自動發布

1. 建立並推送符合 `vX.Y.Z`（或預發布 `vX.Y.Z-rc.1`）格式的 annotated tag：
   ```bash
   git tag -a v1.1.4 -m "Release v1.1.4"
   git push origin main --follow-tags
   ```
2. 等待 [`.github/workflows/release.yml`](.github/workflows/release.yml) 自動執行測試、Lint、建置正式簽章 `Accounting-<version>.apk` 與 `Accounting-<version>-foss.apk`、產生 `SHA256SUMS.txt`、簽發 **GitHub Build Provenance Attestation** 並發布至 GitHub Releases。
3. 下載發布頁上的 APK 與 `SHA256SUMS.txt`，本地核對 SHA-256、憑證指紋與建置來源證明皆一致：
   ```bash
   sha256sum -c SHA256SUMS.txt
   apksigner verify --print-certs Accounting-<version>.apk
   gh attestation verify Accounting-<version>.apk --repo Jimmy072021/accounting-android
   ```
4. 在 GitHub Release 說明頁面覆核摘要與升級移轉提醒。
