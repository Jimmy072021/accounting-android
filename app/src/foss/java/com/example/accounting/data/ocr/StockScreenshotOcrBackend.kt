package com.example.accounting.data.ocr

import android.content.Context
import android.net.Uri
import com.example.accounting.domain.ocr.OcrTextBox

/**
 * L-01：純開源 FOSS 變體 OCR 後端（零 Google Play Services / 專有二進位依賴，完全相容 GPL-3.0 與 F-Droid 規範）。
 */
internal object StockScreenshotOcrBackend {

    const val isSupported: Boolean = false

    suspend fun extractTextBoxes(context: Context, imageUri: Uri): List<OcrTextBox> {
        throw UnsupportedOperationException(
            "此為純開源 FOSS 版本（不含 Google Play Services ML Kit），請改用手動輸入或安裝標準 GMS 版本"
        )
    }
}
