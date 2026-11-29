package io.github.capozziv.digitalbanking.transfers.application.port

import io.github.capozziv.digitalbanking.transfers.domain.TransferStatus
import java.time.Duration

/** Metrics of the transfers that reach a final status. */
interface TransferOutcomeMetrics {
    /**
     * One transfer reached the final [status] (`COMPLETED`, `FAILED` or `COMPENSATED`), with its failure [reason]
     * (null when completed), [sagaDuration] after it was requested. Called once per transfer.
     */
    fun finished(
        status: TransferStatus,
        reason: String?,
        sagaDuration: Duration,
    )
}
