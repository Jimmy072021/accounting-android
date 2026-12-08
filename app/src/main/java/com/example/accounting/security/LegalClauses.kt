package com.example.accounting.security

data class LegalClauseSection(
    val title: String,
    val bullets: List<String>
)

/**
 * App 內建隱私權政策、本機資料安全政策、金融與回饋免責條款及權限透明揭露。
 * 依中華民國《個人資料保護法》、《消費者保護法》、《民法》第 222 條及實際程式網路行為撰擬。
 */
object LegalClauses {

    const val LAST_UPDATED = "2026-12-08"

    val privacyAndSecuritySections: List<LegalClauseSection> = listOf(
        LegalClauseSection(
            title = "1. 本機優先架構與零伺服器收集",
            bullets = listOf(
                "本程式採用「純本機儲存（Local-First）」架構，您的交易明細、銀行／現金餘額、信用卡設定、手動回饋紀錄、股票持股與分類資料皆僅儲存於您的手機本機資料庫。",
                "開發者不設立會員帳號或遠端資料庫，亦不內嵌任何第三方廣告、跨站追蹤或行為分析 SDK，不會蒐集、側錄或向任何第三方出售您的財務與個人資料。",
                "本程式已明確停用 Android 自動雲端資料庫備份與本機裝置間明文資料庫移轉（cloud-backup 與 device-transfer 皆已排除本機資料庫與安全偏好設定 `accounting_security_prefs.xml`），且本機 SQLite 資料庫已透過 SQLCipher（搭配 Android Keystore 硬體保護金鑰）進行靜態加密，避免敏感財務資料外洩；換機時請透過 App 內「匯出加密備份檔 (JSON)」主動移轉。"
            )
        ),
        LegalClauseSection(
            title = "2. 網路連線範圍、HTTPS 加密與第三方來源",
            bullets = listOf(
                "本程式已全面停用明文 HTTP，強制透過 HTTPS 加密連線並僅信任系統憑證授權中心，且僅於下列必要公開資料查詢時連線：",
                "（一）臺灣證券交易所（mis.twse.com.tw）與 Yahoo Finance 公開報價主機：僅傳送您查詢或持有之股票代碼與幣別代碼以更新股價與匯率。",
                "（二）GitHub 公開靜態檔主機（raw.githubusercontent.com、gist.githubusercontent.com）：僅單向下載公開之「信用卡不回饋規則」與「各銀行卡片回饋範本」JSON 檔案（單檔上限 256 KB，且禁止 HTTP 重新導向）。",
                "（三）GitHub Releases 公開介面（api.github.com、github.com）：當開啟「新版本更新推播」或手動點擊「立即檢查更新」時，僅單向查詢最新公開版本號與 APK 下載連結（單次回應上限 512 KB，禁止 HTTP 重新導向）。",
                "（四）股票截圖離線文字辨識（Google ML Kit）：您主動透過系統相片選擇器挑選之券商截圖，全程於手機本機記憶體內辨識，絕不上傳圖片內容至開發者或任何外部伺服器（亦不需索取完整相簿存取權限）；首次啟用時可能由系統 Google Play 服務自動下載離線辨識模型。",
                "上述連線絕不會傳送您的持股股數、成本、帳戶餘額、消費明細或任何個人識別資訊；惟依網際網路通訊特性，您的裝置 IP 位址與基本連線標頭將依各該第三方服務之隱私權政策由其伺服器接收。",
                "若您於設定中自行輸入第三方或自訂之 GitHub 規則網址，請務必自行確認該來源之安全性與內容正確性，本程式無法就使用者自訂外部來源之內容負擔審查或保證責任。"
            )
        ),
        LegalClauseSection(
            title = "3. 備份檔、桌面小工具與敏感資訊安全須知",
            bullets = listOf(
                "當您主動匯出 JSON 完整備份檔時，可選擇以「自訂密碼進行 AES-256-GCM 加密」或以明文格式匯出；CSV 報表為可讀明文格式。若啟用選配之「指紋快捷記憶備份密碼」，密碼僅經由 Android Keystore 硬體安全金鑰加密存於本機（已排除雲端備份）且每次取用須即時驗證指紋，換新手機時仍可透過原密碼跨裝置還原。請務必妥善記憶密碼（開發者無法代為復原）；若為明文備份，請存放於受密碼或生物辨識保護的私人空間，切勿上傳至公開連結。",
                "請勿在交易備註、帳戶名稱、卡片名稱或任何文字欄位中輸入網銀登入帳密、信用卡完整 16 碼卡號、有效期限、安全碼（CVV）或簡訊驗證碼（OTP）；卡片欄位僅建議填寫末四碼供辨識。",
                "本程式提供「App 強生物辨識／裝置密碼鎖」、「防截圖與切換畫面隱藏（FLAG_SECURE）」及「隱藏桌面小工具金額」三重隱私保護（開啟 App 鎖時預設同步隱藏桌面小工具金額）；推播通知亦預設採鎖定畫面隱私模式（VISIBILITY_PRIVATE），於未解鎖前隱藏敏感金額與個股明細。"
            )
        ),
        LegalClauseSection(
            title = "4. 系統權限揭露與個人資料自主控制",
            bullets = listOf(
                "網路存取（INTERNET）：僅用於更新股票公開報價、外幣匯率、同步公開之信用卡回饋／不回饋規則 JSON 清單，以及單向查詢 GitHub Releases 最新正式版本號。",
                "通知權限（POST_NOTIFICATIONS）：Android 13 以上首次啟動時將詢問系統通知授權，用於您於設定頁啟用之「每日記帳提醒」、「每日股票損益通知」與「新版本更新推播」（各項皆可於設定頁獨立開關）；受系統省電模式影響，實際推播時間可能略有誤差。",
                "開機完成廣播（RECEIVE_BOOT_COMPLETED）：僅於手機重新開機、系統時間變更或更新版本後自動恢復您已開啟的定時提醒排程。",
                "精準鬧鐘（SCHEDULE_EXACT_ALARM）：選配權限，若獲系統授權可讓每日記帳提醒與每日股票損益通知於指定分鐘準時觸發；未授權時自動退回系統標準省電排程。",
                "依《個人資料保護法》第 3 條精神，您對本機資料享有完全自主控制權，可隨時於 App 內查閱、更正、匯出（JSON／CSV）、執行「重置所有資料」或直接解除安裝本程式以永久刪除所有本機資料；因開發者不保有任何遠端副本，刪除後將無法由開發者代為復原。"
            )
        )
    )

    val financialDisclaimerSections: List<LegalClauseSection> = listOf(
        LegalClauseSection(
            title = "1. 非金融／投顧機構與股票損益試算免責",
            bullets = listOf(
                "本程式僅為個人日常收支紀錄與資產整理輔助工具，並非銀行、證券商、證券投資顧問或會計／稅務專業機構；本程式不串接任何網銀或證券交易下單介面，亦不涉及任何資金代收付。",
                "本程式提供之股價、漲跌幅、匯率、券商手續費（預設 0.1425%）、證交稅（ETF 0.1%／一般股票 0.3%）、手動校準調整值與未實現損益試算，均僅供個人記帳參考，不構成任何形式之證券投資建議、買賣推介、收益保證，亦不具備法律、會計或報稅憑證效力。",
                "實際成交與損益可能因盤中報價延遲、各券商電子下單折讓、最低手續費、除權息、零股撮合或券商進位規則而有差異，請一律以各證券商官方對帳單為準，投資人應自行判斷並承擔投資風險。"
            )
        ),
        LegalClauseSection(
            title = "2. 信用卡回饋、不回饋規則與點數估算免責",
            bullets = listOf(
                "卡片現金回饋與點數回饋（包含百分比、花多少給一點、單筆或整月計算、四捨五入／無條件捨去、單筆或月消費門檻、點數／折扣折抵後實付金額試算，以及使用者手動增減之回饋紀錄）均係依設定規則推估之輔助數值。",
                "本程式內建或透過 GitHub 同步之各銀行卡片回饋範本與不回饋排除項目清單，皆係整理自公開資訊供參考；各發卡銀行與電子支付機構隨時可能變更權益方案、活動登錄條件、通路排除定義、綁定支付限制或每月上限，本程式不保證規則清單即時同步或完全無誤。",
                "實際刷卡是否符合回饋資格、最終入帳點數／刷卡金與折抵結果，均請一律以各發卡銀行及支付機構之最新官方公告與正式帳單為準。"
            )
        ),
        LegalClauseSection(
            title = "3. 第三方商標、名稱與圖示來源聲明",
            bullets = listOf(
                "本程式中提及之各銀行名稱、卡片名稱、點數品牌（如 LINE POINTS、小樹點、OPENPOINT 等）、電子支付品牌、臺灣證券交易所及 Yahoo Finance 等名稱與商標，均屬各該原權利人所有。",
                "上述名稱僅為便利使用者記帳分類、卡片辨識與公開資料來源標示之指示性合理使用，本程式與上述任何機構均無合作、代理、授權或官方背書關係。",
                "本 App 的應用程式圖示（Icon）係由 Gemini 生成。"
            )
        ),
        LegalClauseSection(
            title = "4. 服務現況、不可抗力與法定責任限制",
            bullets = listOf(
                "本程式係依「現況（As-Is）」及「現有（As-Available）」基礎免費提供，不保證外部報價主機、匯率來源或公開規則檔案永久不中斷、無延遲或零誤差；若第三方公開報價來源（如臺灣證券交易所或 Yahoo Finance）調整介面、頻率限制或存取政策，相關即時報價更新功能可能暫時或永久失效，使用者仍可手動維護持股成本與本機帳務資料。",
                "因裝置遺失、硬體故障、作業系統異常、解除安裝、誤執行「重置所有資料」、未定期備份，或自行匯入錯誤備份檔／外部規則所造成之資料遺失或衍生損失，開發者不負擔賠償責任。請務必定期使用「設定 → 匯出完整備份檔 (JSON)」留存備份。",
                "於中華民國法律允許之最大範圍內，除因開發者之故意或重大過失所致者外（參照《民法》第 222 條），開發者就使用或無法使用本程式所生之任何間接、附帶、衍生性損害或所失利益，概不負損害賠償責任。"
            )
        ),
        LegalClauseSection(
            title = "5. 條款修訂、可分性與準據法",
            bullets = listOf(
                "開發者得因應功能更新或法令變動隨時修訂本政策與條款並更新版次及日期；若涉及重大變更，將於您開啟本程式時再次提示審閱。",
                "本條款任一約定如經有管轄權之法院認定無效或無法執行，其餘條款仍繼續保持完全效力。",
                "本政策與條款以中華民國（臺灣）法律為準據法；如有爭議應先本誠信原則協商解決，且本條款不排除或限制您依《消費者保護法》等強行規定所享有之法定權利。"
            )
        )
    )

    val firstLaunchHighlights: List<String> = listOf(
        "純本機記帳：您的帳務、餘額、手動回饋與持股資料皆僅存於手機本機，不回傳開發者伺服器。",
        "有限公開連線：僅透過 HTTPS 連線至證交所／Yahoo Finance（查詢股價與匯率）及 GitHub（單向下載公開卡片與不回饋規則 JSON），絕不上傳個人財務資料。",
        "報價與回饋僅供參考：股價損益、稅費、卡片回饋範本與自動排除清單皆為輔助試算，不構成投資建議或稅務憑證，實際金額請以券商與銀行官方帳單為準。",
        "隱私與備份須知：請勿輸入完整卡號、CVV 或銀行密碼；可於設定頁開啟「隱藏桌面小工具金額」；換機或刪除 App 前請定期使用「匯出完整備份檔 (JSON)」。"
    )

    /** B6：App 內建 GNU GPL-3.0 授權與第三方開源套件聲明 */
    val openSourceLicenseSections: List<LegalClauseSection> = listOf(
        LegalClauseSection(
            title = "1. 本程式授權條款（GNU GPL v3.0）",
            bullets = listOf(
                "「記帳app」以 GNU General Public License v3.0（GPL-3.0）開源授權釋出。",
                "原始碼儲存庫：https://github.com/Jimmy072021/accounting-android",
                "依據 GPL-3.0 條款，您得自由檢視、使用、修改與散佈本程式原始碼；惟若對外散佈修改版或二進位檔，須以相同 GPL-3.0 授權條款公開對應原始碼並保留著作權與無擔保聲明。",
                "本程式係依「現況（AS IS）」免費提供，不附帶任何明示或默示擔保（包含適售性或特定用途適用性）。完整英文條文請見專案根目錄之 LICENSE 檔案。"
            )
        ),
        LegalClauseSection(
            title = "2. 主要開源相依元件與授權",
            bullets = listOf(
                "AndroidX（Jetpack Compose、Room、WorkManager、Biometric、Navigation、Lifecycle、Core）：Apache License 2.0",
                "Kotlin Standard Library & kotlinx.coroutines：Apache License 2.0",
                "SQLCipher for Android（net.zetetic:sqlcipher-android）：BSD-3-Clause License",
                "Material Components for Android：Apache License 2.0",
                "Google ML Kit On-Device Text Recognition（選配測試版股票截圖辨識）：Google APIs Terms of Service（離線模型本機執行）"
            )
        )
    )
}
