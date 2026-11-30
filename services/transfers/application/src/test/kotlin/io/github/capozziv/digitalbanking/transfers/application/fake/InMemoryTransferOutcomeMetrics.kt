package io.github.capozziv.digitalbanking.transfers.application.fake

import io.github.capozziv.digitalbanking.transfers.application.port.TransferOutcomeMetrics
import io.github.capozziv.digitalbanking.transfers.domain.TransferStatus
import java.time.Duration

/** Keeps every finished transfer recorded, in order. */
class InMemoryTransferOutcomeMetrics : TransferOutcomeMetrics {
    data class Finished(
        val status: TransferStatus,
        val reason: String?,
        val sagaDuration: Duration,
    )

    val finished = mutableListOf<Finished>()

    override fun finished(
        status: TransferStatus,
        reason: String?,
        sagaDuration: Duration,
    ) {
        finished += Finished(status, reason, sagaDuration)
    }
}
