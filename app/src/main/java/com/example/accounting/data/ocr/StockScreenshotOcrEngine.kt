package com.example.accounting.data.ocr

import android.content.Context
import android.net.Uri
import com.example.accounting.domain.ocr.OcrTextBox
import com.example.accounting.domain.ocr.StockLotOcrResult
import com.example.accounting.domain.ocr.StockPortfolioOcrResult
import com.example.accounting.domain.ocr.StockScreenshotParser
import com.example.accounting.domain.util.runCatchingCancellable
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 裝置端離線股票截圖 OCR 引擎（Google ML Kit 中文＋數字辨識）。
 * 照片僅於手機記憶體中辨識，不會寫入外部儲存或上傳任何伺服器。
 */
object StockScreenshotOcrEngine {

    suspend fun recognizePortfolioOverview(
        context: Context,
        imageUri: Uri
    ): Result<StockPortfolioOcrResult> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val boxes = extractTextBoxes(context.applicationContext, imageUri)
            StockScreenshotParser.parsePortfolioOverview(boxes)
        }
    }

    suspend fun recognizeLotSharesDetail(
        context: Context,
        imageUri: Uri,
        expectedTotalShares: Double? = null
    ): Result<StockLotOcrResult> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val boxes = extractTextBoxes(context.applicationContext, imageUri)
            StockScreenshotParser.parseLotSharesDetail(
                rawBoxes = boxes,
                expectedTotalShares = expectedTotalShares
            )
        }
    }

    private suspend fun extractTextBoxes(context: Context, imageUri: Uri): List<OcrTextBox> {
        val inputImage = InputImage.fromFilePath(context, imageUri)
        val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        return try {
            val visionText = recognizer.processSuspend(inputImage)
            convertVisionTextToBoxes(visionText)
        } finally {
            recognizer.close()
        }
    }

    private suspend fun com.google.mlkit.vision.text.TextRecognizer.processSuspend(
        image: InputImage
    ): Text = suspendCancellableCoroutine { cont ->
        process(image)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            .addOnFailureListener { error ->
                if (cont.isActive) cont.resumeWithException(error)
            }
    }

    /**
     * 將 ML Kit 的 Line/Element 轉換為欄位分明的 [OcrTextBox]。
     * 若同一行中相鄰 Element 水平間距明顯大於字高，拆分為獨立欄位盒，避免表格相鄰欄被合併成同一字串；
     * 若距離相近（如 `4,` + `652` 或 `元大` + `台灣50`），則保留合併。
     */
    private fun convertVisionTextToBoxes(visionText: Text): List<OcrTextBox> {
        val boxes = mutableListOf<OcrTextBox>()

        visionText.textBlocks.forEach { block ->
            block.lines.forEach { line ->
                val elements = line.elements.filter { it.boundingBox != null && it.text.isNotBlank() }
                if (elements.isEmpty()) {
                    val rect = line.boundingBox
                    if (rect != null && line.text.isNotBlank()) {
                        boxes.add(
                            OcrTextBox(
                                text = line.text.trim(),
                                left = rect.left.toFloat(),
                                top = rect.top.toFloat(),
                                right = rect.right.toFloat(),
                                bottom = rect.bottom.toFloat()
                            )
                        )
                    }
                    return@forEach
                }

                val sortedElements = elements.sortedBy { it.boundingBox!!.left }
                val groups = mutableListOf<MutableList<Text.Element>>()
                sortedElements.forEach { element ->
                    val rect = element.boundingBox!!
                    val currentGroup = groups.lastOrNull()
                    if (currentGroup == null) {
                        groups.add(mutableListOf(element))
                    } else {
                        val prevRect = currentGroup.last().boundingBox!!
                        val avgHeight = ((prevRect.height() + rect.height()) / 2f).coerceAtLeast(10f)
                        val horizontalGap = rect.left - prevRect.right
                        // 若水平間距大於 1.15 倍字高，視為不同表格欄位，拆開成獨立文字盒
                        if (horizontalGap > avgHeight * 1.15f) {
                            groups.add(mutableListOf(element))
                        } else {
                            currentGroup.add(element)
                        }
                    }
                }

                groups.forEach { group ->
                    val left = group.minOf { it.boundingBox!!.left }.toFloat()
                    val top = group.minOf { it.boundingBox!!.top }.toFloat()
                    val right = group.maxOf { it.boundingBox!!.right }.toFloat()
                    val bottom = group.maxOf { it.boundingBox!!.bottom }.toFloat()
                    val mergedText = mergeElementsText(group)
                    if (mergedText.isNotEmpty()) {
                        boxes.add(
                            OcrTextBox(
                                text = mergedText,
                                left = left,
                                top = top,
                                right = right,
                                bottom = bottom
                            )
                        )
                    }
                }
            }
        }
        return boxes
    }

    private fun mergeElementsText(elements: List<Text.Element>): String {
        if (elements.size == 1) return elements.first().text.trim()
        val sb = StringBuilder()
        elements.forEachIndexed { index, element ->
            val token = element.text.trim()
            if (token.isEmpty()) return@forEachIndexed
            if (index > 0 && sb.isNotEmpty()) {
                val prevChar = sb.last()
                val nextChar = token.first()
                val shouldNoSpace = prevChar in "-+.,$%" ||
                    nextChar in ".,%" ||
                    (prevChar.isDigit() && nextChar == '股') ||
                    (prevChar.code >= 0x4E00 && nextChar.code >= 0x4E00) ||
                    (prevChar.isDigit() && nextChar.isDigit())
                if (!shouldNoSpace) {
                    sb.append(' ')
                }
            }
            sb.append(token)
        }
        return sb.toString().trim()
    }
}
