package com.example.accounting.data.ocr

import android.content.Context
import android.net.Uri
import com.example.accounting.domain.ocr.StockLotOcrResult
import com.example.accounting.domain.ocr.StockPortfolioOcrResult
import com.example.accounting.domain.ocr.StockScreenshotParser
import com.example.accounting.domain.util.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 裝置端離線股票截圖 OCR 引擎。
 * 實際文字辨識實作由建置變體提供（`gms` 變體使用 Google ML Kit 按需模型；`foss` 純開源變體為零專有相依空實作）。
 * 照片僅於手機記憶體中辨識，不會寫入外部儲存或上傳任何伺服器。
 */
object StockScreenshotOcrEngine {

    val isOcrAvailableInBuild: Boolean
        get() = StockScreenshotOcrBackend.isSupported

    suspend fun recognizePortfolioOverview(
        context: Context,
        imageUri: Uri
    ): Result<StockPortfolioOcrResult> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val boxes = StockScreenshotOcrBackend.extractTextBoxes(context.applicationContext, imageUri)
            StockScreenshotParser.parsePortfolioOverview(boxes)
        }
    }

    suspend fun recognizeLotSharesDetail(
        context: Context,
        imageUri: Uri,
        expectedTotalShares: Double? = null
    ): Result<StockLotOcrResult> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val boxes = StockScreenshotOcrBackend.extractTextBoxes(context.applicationContext, imageUri)
            StockScreenshotParser.parseLotSharesDetail(
                rawBoxes = boxes,
                expectedTotalShares = expectedTotalShares
            )
        }
    }
}
