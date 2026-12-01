package io.github.capozziv.digitalbanking.transfers.application.port

import io.github.capozziv.digitalbanking.transfers.domain.TransferStatus
import java.time.Duration

/** Metrics of the transfers that reach a final status. */
interface TransferOutcomeMetrics {
    /**
     * One transfer reached the final [status] (`COMPLETED`, `FAILED` or `COMPENSATED`), with its failure [reason]
     * (null when completed), [sagaDuration] after it was requested. Called once per transfer, after the transaction that
     * saved the final status committed: by the saga, or by an admin compensating by hand ([MANUAL_COMPENSATION]).
     */
    fun finished(
        status: TransferStatus,
        reason: String?,
        sagaDuration: Duration,
    )

    companion object {
        /** The reason of a transfer an admin compensated by hand: the saga never gave up on it, a person did. */
        const val MANUAL_COMPENSATION = "manual-compensation"
    }
}
