package com.example.accounting.domain.util

import kotlin.coroutines.cancellation.CancellationException

/**
 * A6：與 [runCatching] 相同，但遇到 [CancellationException] 時一律重新拋出，
 * 避免在協程中吞掉取消訊號（導致 viewModelScope / WorkManager 取消後仍繼續執行）。
 */
inline fun <R> runCatchingCancellable(block: () -> R): Result<R> {
    return try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
}

/**
 * 接收者版本，對應 `receiver.runCatching { ... }`。
 */
inline fun <T, R> T.runCatchingCancellable(block: T.() -> R): Result<R> {
    return try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
}
