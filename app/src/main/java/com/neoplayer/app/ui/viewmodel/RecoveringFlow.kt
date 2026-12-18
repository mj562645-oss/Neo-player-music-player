package com.neoplayer.app.ui.viewmodel

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** A failed refresh must not terminate a long-lived feed or erase its last good value.
 * Catch only producer work: cancellation and downstream/collector failures still propagate.
 */
internal fun <T,R> Flow<T>.mapRecovering(
    onFailure: suspend (Exception) -> Unit,
    transform: suspend (T) -> R
): Flow<R> = flow {
    this@mapRecovering.collect { input ->
        val result=try { Result.success(transform(input)) }
        catch(cancelled: CancellationException) { throw cancelled }
        catch(error: Exception) { onFailure(error);null }
        if(result!=null) emit(result.getOrThrow())
    }
}
