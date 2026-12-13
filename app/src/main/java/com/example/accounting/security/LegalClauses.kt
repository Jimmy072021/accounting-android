package com.example.accounting.security

data class LegalClauseSection(
    val title: String,
    val bullets: List<String>
)

/**
 * App 內建隱私權政策、本機資料安全政策、使用條款與金融免責聲明、開源與第三方元件授權揭露。
 * 依實際程式網路行為、本機儲存設計，並參酌中華民國《個人資料保護法》（含 2025-11-11 修正動態）、
 * 《消費者保護法》、《民法》及《證券投資信託及顧問法》等公開法規撰擬。
 * 完整公開文件（PRIVACY_POLICY.md、TERMS_OF_USE.md、THIRD_PARTY_NOTICES.md、LICENSE）同步收錄於專案儲存庫供隨時查閱與保存。
 */
object LegalClauses {

    const val LAST_UPDATED = "2026-12-14"

    val privacyAndSecuritySections: List<LegalClauseSection> = listOf(
        LegalClauseSection(
            title = "1. 本機優先架構與開發者資料邊界",
            bullets = listOf(
                "本程式採用「本機優先（Local-First）」架構：您的交易明細、銀行／現金餘額、信用卡設定、手動回饋紀錄、固定開支、股票持股與分類資料皆僅儲存於您的手機本機資料庫。",
                "開發者不營運使用者帳號系統或自有後端伺服器，亦未內嵌第三方廣告、跨站追蹤或行為分析 SDK；開發者不會接收、存取、儲存或出售您的帳務明細、帳戶餘額或持股成本。",
                "當您使用外部公開資料查詢功能（或開啟背景自動更新、每日股票損益推播與新版檢查）時，裝置會直接與第三方服務連線，第三方可能依網際網路通訊特性接收裝置 IP 位址、連線標頭及您查詢之股票／幣別代碼等必要連線資訊（詳見第 2 節），並依各該第三方隱私權政策處理。",
                "本程式已透過 Android 系統設定排除本機資料庫（morandi_accounting.db）與安全偏好設定（accounting_security_prefs.xml）參與系統自動雲端備份與裝置間明文移轉；本機資料庫採用 SQLCipher（主金鑰由 Android Keystore 管理，設定頁即時揭露本機實際硬體保護層級：StrongBox／TEE／軟體模擬）進行靜態加密，密鑰於記憶體中以可清零 ByteArray 傳遞，正式建置嚴格採 Fail-Closed 原則。換機時請透過 App 內「匯出完整備份檔 (JSON)」自行移轉。"
            )
        ),
        LegalClauseSection(
            title = "2. 第三方服務、背景連線條件與跨國連線揭露",
            bullets = listOf(
                "本程式全面停用明文 HTTP，強制透過 HTTPS 加密連線並驗證系統憑證；外部連線僅限以下功能，且可能涉及跨境傳輸（例如美國伺服器），各第三方資料保留期間與處理方式悉依其官方政策：",
                "（一）臺灣證券交易所（mis.twse.com.tw）與 Yahoo Finance（query1 / query2.finance.yahoo.com）：傳輸欄位為股票代碼、幣別代碼、裝置 IP 與標準連線標頭；目的為取得公開報價與匯率；不傳送股數、成本或帳戶餘額。",
                "（二）GitHub 公開主機（raw.githubusercontent.com、gist.githubusercontent.com、api.github.com、github.com）：傳輸欄位為請求網址、裝置 IP 與標準連線標頭；目的為單向下載公開規則 JSON（信用卡目錄、不回饋清單與台股稅率規則；上限 256 KB、停用重新導向、預設釘選 commit SHA 與 #sha256=）及查詢 GitHub Releases 公開版本資訊（上限 512 KB、停用重新導向）。",
                "（三）背景定期更新條件與停用方式：本程式註冊約每 12 小時於裝置連網時執行一次之背景檢查（BackgroundSyncWorker），僅於持股報價或公開規則快取過期時才會發起上述查詢（空持股帳本不會查詢股價，快取尚新鮮時亦不會重複傳輸）。您可隨時至「設定 → 隱私、安全與條款」關閉「背景自動更新股價與公開規則」立即停用；若同時維持「每日股票損益推播」與「新版本更新推播」關閉，未開啟畫面時將不會發起任何背景網路連線。",
                "（四）Google ML Kit 中文文字辨識（經由 Google Play 服務動態交付之 unbundled 離線模型，僅限 GMS 版且預設關閉之 Beta 功能）：您透過系統相片選擇器（PickVisualMedia，不需完整相簿權限）選取之券商截圖，影像辨識本身於手機本機記憶體內執行，本程式不會將圖片上傳至開發者伺服器；惟模型下載與 Google Play 服務運作受 Google APIs Terms of Service 及 Google 隱私權政策規範。",
                "若您於設定中手動輸入第三方或自訂 GitHub 規則網址，請自行確認來源安全性與完整性（建議搭配 commit SHA 或 #sha256= 雜湊釘選），本程式無法就使用者自訂外部來源之內容負擔審查或保證責任。"
            )
        ),
        LegalClauseSection(
            title = "3. 驗證強度區分、備份檔與敏感資訊安全須知",
            bullets = listOf(
                "App 生物辨識／裝置密碼鎖：預設採嚴格模式，透過 BIOMETRIC_STRONG（Class 3）搭配 Android Keystore CryptoObject 驗證每次解鎖（未註冊強生物辨識時退回裝置密碼）；僅於使用者在設定頁確認風險並主動開啟「允許 2D 臉部辨識（較低安全性）」時，才改用 BIOMETRIC_WEAK or DEVICE_CREDENTIAL（不綁定 CryptoObject）。解鎖狀態僅存於行程記憶體，與資料庫靜態加密及備份金鑰箱獨立運作。",
                "加密備份與快捷金鑰箱（強生物辨識綁定加密操作）：匯出 JSON 完整備份預設採用 AES-256-GCM 密碼加密（v2 + AAD，最低 10 碼密碼），亦可選明文 JSON（需經風險提示二次確認）或 CSV。若啟用選配之「指紋快捷記憶備份密碼」，一律強制採 BIOMETRIC_STRONG（Class 3）並綁定 Android Keystore CryptoObject 加解密（硬體支援依裝置而定、已排除雲端備份），換機仍須使用原密碼（開發者無法代為找回）。",
                "請勿在交易備註、帳戶名稱、卡片名稱或任何文字欄位輸入網銀帳密、完整 16 碼卡號、有效期限、安全碼（CVV）或簡訊驗證碼（OTP）；卡片欄位僅建議填寫末四碼供辨識。",
                "本程式另提供「防截圖與切換畫面隱藏（FLAG_SECURE）」及預設開啟之「隱藏桌面小工具金額」保護；帳務與股票推播通知預設套用鎖定畫面隱私模式（VISIBILITY_PRIVATE），未解鎖前隱藏金額與個股明細。"
            )
        ),
        LegalClauseSection(
            title = "4. 系統權限揭露、本機資料操作與刪除範圍說明",
            bullets = listOf(
                "網路存取（INTERNET）：僅用於查詢公開股價／匯率、單向同步 GitHub 公開卡片規則 JSON 與查詢 GitHub Releases 最新版本。",
                "通知權限（POST_NOTIFICATIONS）：Android 13 以上首次啟動時詢問系統授權，供設定頁可獨立開關之「每日記帳提醒」、「每日股票損益通知」與「新版本更新推播」使用；受系統省電政策影響，實際推播時間可能略有誤差。",
                "開機完成廣播（RECEIVE_BOOT_COMPLETED）：僅於重新開機、系統時間／時區變更或更新版本後，自動恢復您先前開啟的本機提醒排程。",
                "精準鬧鐘（SCHEDULE_EXACT_ALARM）：選配權限，獲授權時可使每日提醒於指定分鐘觸發；未授權時自動退回系統標準省電排程。",
                "本機操作能力與法定權利區分：您可隨時透過本程式內建功能直接查閱、更正、匯出（JSON／CSV）或以「重置所有資料」清除本機帳務資料；上述為產品提供之本機自主操作能力，至於您就相關個人資料（含第三方服務接收之連線資訊）依中華民國《個人資料保護法》或其他適用法律得行使之法定權利（例如查閱、請求刪除等），仍依各適用法律規定及各該資料控制者之政策辦理（並留意個資法 2025-11-11 修正條文分階段施行進度）。",
                "解除安裝與刪除範圍限縮：解除安裝本程式將依 Android 平台機制移除本程式私有儲存空間內之資料；惟您另行主動匯出之 JSON／CSV 檔案、下載資料夾或雲端備份副本、其他裝置副本，以及第三方服務已接收之歷史連線紀錄，不會因解除安裝本程式而自動刪除，亦不保證實體儲存媒體達鑑識層級不可復原，請自行妥善管理與刪除已匯出之檔案。"
            )
        )
    )

    val financialDisclaimerSections: List<LegalClauseSection> = listOf(
        LegalClauseSection(
            title = "1. 工具定位、非投顧機構與股票損益估算說明",
            bullets = listOf(
                "本程式僅為個人日常收支紀錄與資產整理輔助工具，並非銀行、證券商、證券投資顧問或會計／稅務專業機構；本程式不提供買進／賣出建議、個人化投資推薦、付費投資分析或下單交易介面，亦不涉及資金代收付。",
                "本程式顯示之股價、漲跌幅、匯率、券商手續費（預設 0.1425%）、證交稅（一般股票 0.3%、ETF／ETN／TDR 0.1%、債券 ETF 依現行法定停徵期間規則估算，槓桿／反向債券 ETF 維持 0.1%）、手動校準調整值與未實現損益，均為依最後更新報價及預設／自訂費率推估之「估算參考值」，不構成投資建議、收益保證，亦非券商正式對帳單或法律、會計、報稅憑證。",
                "實際成交與損益可能因盤中報價延遲、休市、各券商折讓、最低手續費、美股佣金／ADR 費用／股息／拆股、除權息或券商進位規則而異，請一律以各證券商官方對帳單為準，投資人應自行判斷並承擔投資風險。"
            )
        ),
        LegalClauseSection(
            title = "2. 信用卡回饋、不回饋規則與點數估算說明",
            bullets = listOf(
                "卡片現金回饋與點數回饋（含百分比、滿額給點、單筆／整月計算、四捨五入／無條件捨去、消費門檻、點數折抵與手動紀錄）均係依設定規則推估之輔助數值；不同發卡銀行可能採逐筆取整、月累計取整、無條件捨去或點數整數化，設定預設值不代表所有卡片之實際入帳公式。",
                "本程式內建或透過 GitHub 同步之各銀行卡片回饋範本與不回饋排除項目清單，係整理自公開資訊供參考；各發卡銀行與支付機構隨時可能變更活動登錄條件、排除通路或回饋上限，實際資格與金額請一律以各機構最新官方公告與正式帳單為準。"
            )
        ),
        LegalClauseSection(
            title = "3. 第三方商標、名稱與圖示來源聲明",
            bullets = listOf(
                "本程式中提及之各銀行名稱、卡片名稱、點數品牌（如 LINE POINTS、小樹點、OPENPOINT 等）、電子支付品牌、臺灣證券交易所及 Yahoo Finance 等名稱與商標，均屬各該原權利人所有。",
                "上述名稱於本程式中僅以純文字方式顯示，單純用於協助使用者辨識自身記帳分類、卡片規則與公開資料來源，未內嵌任何第三方銀行或品牌官方標誌（Logo），亦不代表本程式與上述任何機構存在合作、代理、授權或官方背書關係。",
                "本 App 的應用程式圖示（Icon）係由 Gemini 生成。"
            )
        ),
        LegalClauseSection(
            title = "4. 服務現況、非可歸責事由與法定責任邊界",
            bullets = listOf(
                "本程式係依「現況（As-Is）」及「現有（As-Available）」基礎免費開源提供，不保證外部報價主機、匯率來源或公開規則檔案永久不中斷、無延遲或零誤差；若第三方公開來源調整介面、頻率限制或存取政策，相關線上更新功能可能暫時或永久受限，惟不影響您手動維護持股與使用本機記帳功能。",
                "因裝置遺失、硬體故障、作業系統異常、解除安裝、誤執行「重置所有資料」、未定期備份、遺忘加密備份密碼，或自行匯入錯誤備份檔／外部規則等非可歸責於開發者之事由所生之資料遺失或損害，應依適用法律及個案事實判斷責任歸屬；請務必定期使用「設定 → 匯出完整備份檔 (JSON)」自行留存備份。",
                "本條款任何約定均不排除或限制依中華民國《民法》（包含但不限於第 222 條故意或重大過失責任）、《消費者保護法》或其他強行規定所定不得預先免除之責任，亦不影響您依法享有之強制性法定權利。"
            )
        ),
        LegalClauseSection(
            title = "5. 條款版本、修訂通知、保存與準據法",
            bullets = listOf(
                "本條款現行版本與生效／更新日期標示於本畫面底部，完整電子文本（TERMS_OF_USE.md、PRIVACY_POLICY.md、THIRD_PARTY_NOTICES.md）亦公開置於專案 GitHub 儲存庫，您可隨時查閱、下載或列印保存。",
                "開發者得因應功能更新或法令變動修訂本政策與條款並遞增版次（本機將記錄您同意之版次與時間）；若涉及重大變更，將於您開啟本程式時重新提示審閱並徵詢同意。",
                "本條款任一約定如經有管轄權之法院認定無效或無法執行，不影響其餘條款之效力；本條款以中華民國（臺灣）法律為準據法，如有爭議應先本誠信原則協商處理。"
            )
        )
    )

    val firstLaunchHighlights: List<String> = listOf(
        "本機優先儲存：開發者不營運帳號或自有後端，不會接收您的交易明細、帳戶餘額或持股成本；使用外部報價／規則／版本查詢時，第三方服務可能接收裝置 IP、連線標頭與股票／幣別代碼並依其政策處理。",
        "估算參考值說明：股價損益、稅費、匯率與信用卡回饋皆為依公開報價與規則推估之參考值，非投資建議、非券商對帳單，亦不具報稅或會計憑證效力，實際金額請以官方帳單為準。",
        "隱私與刪除範圍：請勿輸入完整卡號、CVV 或網銀密碼；可開啟 App 鎖與「隱藏桌面小工具金額」。解除安裝僅移除 App 私有資料，不會自動刪除您另行匯出之 JSON／CSV 檔案。",
        "權利保留與完整條款：本條款不排除中華民國《民法》、《消費者保護法》等依法不得預先免除之責任；您可隨時於設定頁或 GitHub 儲存庫檢視並保存完整條款與隱私權政策。"
    )

    /** B6 + 3.5：App 內建 GNU GPL-3.0 授權、完整直接相依開源元件清單，以及獨立之 Google ML Kit 條款 */
    val openSourceLicenseSections: List<LegalClauseSection> = listOf(
        LegalClauseSection(
            title = "1. 本程式授權條款（GNU GPL v3.0）",
            bullets = listOf(
                "「記帳app」（applicationId：io.github.jimmy072021.accounting）以 GNU General Public License v3.0（GPL-3.0）開源授權釋出。",
                "原始碼儲存庫：https://github.com/Jimmy072021/accounting-android",
                "依據 GPL-3.0 條款，您得自由檢視、使用、修改與散佈本程式原始碼；惟若對外散佈修改版或二進位檔，須以相同 GPL-3.0 授權條款公開對應原始碼、建置資訊並保留著作權與無擔保聲明。",
                "完整英文授權條文見專案根目錄 LICENSE，完整直接相依套件清單見 THIRD_PARTY_NOTICES.md。"
            )
        ),
        LegalClauseSection(
            title = "2. 直接相依開源元件與授權（版本對應 libs.versions.toml）",
            bullets = listOf(
                "AndroidX Core KTX (1.15.0)、Activity Compose (1.13.0)、Lifecycle (2.11.1)、Navigation Compose (2.10.2)、Compose BOM (2026.05.00)、Room (2.8.5)、WorkManager (2.12.0)、Biometric (1.4.0)、SQLite KTX (2.7.1)：Apache License 2.0",
                "Material Components for Android (1.12.0)：Apache License 2.0",
                "Kotlin Standard Library & Compiler (2.5.0)、kotlinx.coroutines：Apache License 2.0",
                "SQLCipher for Android（net.zetetic:sqlcipher-android 4.21.0）：BSD-3-Clause License",
                "Android desugar_jdk_libs (2.1.5)：GPL-2.0 with Classpath Exception"
            )
        ),
        LegalClauseSection(
            title = "3. 非開源第三方服務條款（Google ML Kit / Play Services）",
            bullets = listOf(
                "選配之「股票截圖自動辨識（Beta，預設關閉）」使用 Google Play Services ML Kit 中文文字辨識套件（com.google.android.gms:play-services-mlkit-text-recognition-chinese 16.0.2）。",
                "該套件並非一般開源授權元件，其模型下載與使用受 Google APIs Terms of Service（https://developers.google.com/terms）及 ML Kit Terms（https://developers.google.com/ml-kit/terms）規範。",
                "您所挑選之截圖影像辨識係於本機記憶體執行，但透過 Google Play 服務交付與維護離線模型時，Google 可能依其隱私權政策（https://policies.google.com/privacy）處理必要之服務連線與技術診斷資訊。若您不同意其條款，請維持設定頁「股票截圖自動辨識（測試版）」為關閉狀態。"
            )
        )
    )
}
