package dev.wafiul.kasa.engine

import dev.wafiul.kasa.data.local.dao.ROW_ID_DUPLICATE
import dev.wafiul.kasa.data.local.dao.ROW_ID_REJECTED_SETTLEMENT
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.data.local.entity.UnparsedLogEntity
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.policy.TransactionValidator
import dev.wafiul.kasa.parser.ParserRegistry
import dev.wafiul.kasa.parser.model.NotificationPayload
import dev.wafiul.kasa.parser.model.ParseOutcome
import dev.wafiul.kasa.parser.model.ParseResult
import dev.wafiul.kasa.util.Hashing
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class TransactionProcessor @Inject constructor(
    private val parserRegistry: ParserRegistry,
    private val dedupEngine: DedupEngine,
    private val ruleEngine: RuleEngine,
    private val store: EngineStore,
    private val clock: Clock
) {
    private val mutex = Mutex()

    suspend fun process(payload: NotificationPayload): ProcessResult = mutex.withLock {
        try {
            val parser = parserRegistry.find(payload.sourcePackage)
                ?: return@withLock ProcessResult.UnsupportedPackage(payload.sourcePackage)

            when (val outcome = parser.parse(payload)) {
                is ParseOutcome.NotTransaction -> ProcessResult.NotTransaction(outcome.reason)
                is ParseOutcome.Failed -> handleFailed(payload, outcome)
                is ParseOutcome.Success -> handleSuccess(payload, outcome.data)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProcessResult.Failed(reason = describeException(e))
        }
    }

    private suspend fun handleFailed(
        payload: NotificationPayload,
        outcome: ParseOutcome.Failed
    ): ProcessResult {
        val key = payload.notificationKey
        if (!key.isNullOrBlank() && store.existsUnparsedByNotificationKey(key)) {
            return ProcessResult.Duplicate(REASON_DUPLICATE_UNPARSED_LOG)
        }
        val logId = store.insertUnparsedLog(
            UnparsedLogEntity(
                sourcePackage = payload.sourcePackage,
                sourceNotificationKey = key,
                postedAt = payload.postedAt,
                rawText = outcome.rawText,
                reason = outcome.reason,
                payloadHash = Hashing.sha256Hex(payload.content),
                isResolved = false
            )
        )
        if (logId == ROW_ID_DUPLICATE) {
            return ProcessResult.Duplicate(REASON_DUPLICATE_UNPARSED_LOG)
        }
        return ProcessResult.UnparsedLogged(reason = outcome.reason, logId = logId)
    }

    private suspend fun handleSuccess(
        payload: NotificationPayload,
        data: ParseResult
    ): ProcessResult {
        val now = clock.millis()
        val dedupHash = dedupEngine.computeHash(payload.sourcePackage, data)
        when (val dedup = dedupEngine.check(payload.notificationKey, dedupHash, now)) {
            is DedupEngine.DedupResult.Duplicate -> return ProcessResult.Duplicate(dedup.reason)
            DedupEngine.DedupResult.Unique -> Unit
        }

        val activeAccounts = store.findActiveAccountsBySourcePackage(payload.sourcePackage)
        val resolvedAccountId = ruleEngine.resolveAccount(activeAccounts, data.accountHint)
        val classification = ruleEngine.classify(
            ctx = RuleEngine.RuleContext(
                sourcePackage = payload.sourcePackage,
                direction = data.direction,
                amount = data.amount,
                feeAmount = data.feeAmount,
                counterparty = data.counterparty,
                accountHint = data.accountHint
            ),
            rules = store.findEnabledRules(),
            resolvedAccountId = resolvedAccountId,
            loadAccount = { store.findAccountById(it) },
            loadTransaction = { store.findTransactionById(it) },
            sumSettlements = { id, type -> store.sumConfirmedSettlements(id, type) }
        )

        val candidate = toEntity(payload, data, classification, dedupHash, now)
        val validCandidate = if (TransactionValidator.isValid(candidate)) {
            candidate
        } else {
            toEntity(
                payload = payload,
                data = data,
                classification = ruleEngine.fallbackClassification(data.direction, resolvedAccountId),
                dedupHash = dedupHash,
                now = now
            )
        }
        TransactionValidator.requireValid(validCandidate)

        return when (val rowId = store.insertAutoTransaction(validCandidate)) {
            ROW_ID_DUPLICATE -> ProcessResult.Duplicate(REASON_UNIQUE_INDEX)
            ROW_ID_REJECTED_SETTLEMENT -> insertFallbackPending(payload, data, resolvedAccountId, dedupHash, now)
            else -> ProcessResult.Inserted(
                transactionId = rowId,
                status = validCandidate.status,
                ruleId = validCandidate.ruleId
            )
        }
    }

    private suspend fun insertFallbackPending(
        payload: NotificationPayload,
        data: ParseResult,
        resolvedAccountId: Long?,
        dedupHash: String,
        now: Long
    ): ProcessResult {
        val fallback = toEntity(
            payload = payload,
            data = data,
            classification = ruleEngine.fallbackClassification(data.direction, resolvedAccountId),
            dedupHash = dedupHash,
            now = now
        )
        TransactionValidator.requireValid(fallback)
        val rowId = store.insertAutoTransaction(fallback)
        if (rowId == ROW_ID_DUPLICATE) return ProcessResult.Duplicate(REASON_UNIQUE_INDEX)
        if (rowId <= 0L) return ProcessResult.Failed(reason = REASON_INSERT_REJECTED)
        return ProcessResult.Inserted(
            transactionId = rowId,
            status = fallback.status,
            ruleId = fallback.ruleId
        )
    }

    private fun toEntity(
        payload: NotificationPayload,
        data: ParseResult,
        classification: RuleEngine.Classification,
        dedupHash: String,
        now: Long
    ): TransactionEntity = TransactionEntity(
        type = classification.type,
        status = classification.status,
        direction = classification.direction,
        amount = data.amount,
        feeAmount = classification.feeAmount,
        occurredAt = data.occurredAt ?: payload.postedAt,
        createdAt = now,
        updatedAt = now,
        accountId = classification.accountId,
        targetAccountId = classification.targetAccountId,
        categoryId = classification.categoryId,
        counterparty = data.counterparty?.trim()?.ifBlank { null },
        note = null,
        rawNotificationText = payload.content,
        sourcePackage = payload.sourcePackage,
        sourceNotificationKey = payload.notificationKey,
        dedupHash = dedupHash,
        parserKey = data.parserKey,
        parentTransactionId = null,
        isSplitParent = false,
        linkedTransactionId = classification.linkedTransactionId,
        isSettled = false,
        ruleId = classification.ruleId
    )

    companion object {
        private const val TAG = "KasaProcessor"

        const val REASON_UNIQUE_INDEX = "unique_index"
        const val REASON_DUPLICATE_UNPARSED_LOG = "unparsed_duplicate_key"
        const val REASON_INSERT_REJECTED = "insert_rejected"

        /** Hanya nama kelas dan rantai cause: tidak pernah memuat isi notifikasi mentah ke log. */
        internal fun describeException(e: Throwable): String {
            val names = mutableListOf<String>()
            var current: Throwable? = e
            while (current != null && names.size < 4) {
                val simple = current.javaClass.simpleName.ifBlank { "Exception" }
                if (names.lastOrNull() != simple) names += simple
                current = current.cause
            }
            return names.joinToString("/").ifBlank { "processing_error" }
        }
    }
}

sealed interface ProcessResult {
    data class Failed(val reason: String) : ProcessResult

    data class UnsupportedPackage(val sourcePackage: String) : ProcessResult

    data class NotTransaction(val reason: String) : ProcessResult

    data class Duplicate(val reason: String) : ProcessResult

    data class UnparsedLogged(val reason: String, val logId: Long) : ProcessResult

    data class Inserted(
        val transactionId: Long,
        val status: TransactionStatus,
        val ruleId: Long?
    ) : ProcessResult
}
