package com.anhvu.loanpay.data.outbox

import android.content.Context
import com.anhvu.loanpay.domain.outbox.OutboxOperation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileOutboxStorage
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : OutboxStorage {
        private val file = File(context.filesDir, FILE_NAME)
        private val json = Json { ignoreUnknownKeys = true }

        override suspend fun read(): List<OutboxOperation> =
            withContext(Dispatchers.IO) {
                if (!file.exists()) return@withContext emptyList()
                runCatching {
                    json.decodeFromString<StoredQueue>(file.readText()).operations.map { it.toDomain() }
                }.getOrDefault(emptyList()) // A corrupt queue is empty, not a crash.
            }

        override suspend fun write(operations: List<OutboxOperation>) {
            withContext(Dispatchers.IO) {
                val queue = StoredQueue(operations.map { it.toStored() })
                file.writeText(json.encodeToString(StoredQueue.serializer(), queue))
            }
        }

        override suspend fun clear() {
            withContext(Dispatchers.IO) {
                file.delete()
            }
        }

        private companion object {
            const val FILE_NAME = "outbox.json"
        }
    }

@Serializable
internal data class StoredQueue(
    val operations: List<StoredOperation> = emptyList(),
)
