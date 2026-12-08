package com.ftfiles.app.data

import com.ftfiles.core.model.FileOperation
import com.ftfiles.core.model.OperationStatus
import com.ftfiles.core.model.OperationType
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

/**
 * Central registry for background file operations (spec §21).
 * Progress is only ever published from real work callbacks — never fabricated.
 */
class OperationManager(private val scope: CoroutineScope) {

    private val _operations = MutableStateFlow<List<FileOperation>>(emptyList())
    val operations: StateFlow<List<FileOperation>> = _operations.asStateFlow()

    private val jobs = mutableMapOf<String, Job>()
    private val lock = Any()

    private fun publish(update: (List<FileOperation>) -> List<FileOperation>) {
        synchronized(lock) { _operations.value = update(_operations.value) }
    }

    fun create(type: OperationType, title: String, sourceLabel: String? = null, destinationLabel: String? = null): String {
        val id = UUID.randomUUID().toString()
        val operation = FileOperation(
            id = id,
            type = type,
            title = title,
            sourceLabel = sourceLabel,
            destinationLabel = destinationLabel,
            status = OperationStatus.PENDING,
        )
        publish { listOf(operation) + it }
        return id
    }

    fun update(id: String, status: OperationStatus? = null, progress: Float? = null, errorMessage: String? = null, finished: Boolean = false) {
        publish { list ->
            list.map { op ->
                if (op.id != id) op else op.copy(
                    status = status ?: op.status,
                    progress = progress ?: op.progress,
                    errorMessage = errorMessage ?: op.errorMessage,
                    finishedAtMillis = if (finished) System.currentTimeMillis() else op.finishedAtMillis,
                )
            }
        }
    }

    fun trackJob(id: String, job: Job) {
        synchronized(lock) { jobs[id] = job }
    }

    fun cancel(id: String) {
        synchronized(lock) { jobs[id]?.cancel() }
        update(id, status = OperationStatus.CANCELLED, finished = true)
    }

    fun dismiss(id: String) {
        publish { list -> list.filterNot { it.id == id } }
        synchronized(lock) { jobs.remove(id) }
    }

    /**
     * Runs [block] as a tracked operation. [block] receives a progress sink
     * `(0f..1f) -> Unit` it may call from real byte/entry counts.
     * Returns the operation id immediately; completion is observed via [operations].
     */
    fun runTracked(
        type: OperationType,
        title: String,
        sourceLabel: String? = null,
        destinationLabel: String? = null,
        block: suspend (progress: (Float?) -> Unit) -> Unit,
    ): String {
        val id = create(type, title, sourceLabel, destinationLabel)
        val job = scope.launch(Dispatchers.IO) {
            update(id, status = OperationStatus.RUNNING)
            try {
                withContext(Dispatchers.IO) {
                    block { fraction -> update(id, progress = fraction) }
                }
                update(id, status = OperationStatus.COMPLETED, progress = 1f, finished = true)
            } catch (e: CancellationException) {
                update(id, status = OperationStatus.CANCELLED, finished = true)
            } catch (e: Exception) {
                update(id, status = OperationStatus.FAILED, errorMessage = e.message ?: "Operation failed", finished = true)
            }
        }
        synchronized(lock) { jobs[id] = job }
        return id
    }
}
