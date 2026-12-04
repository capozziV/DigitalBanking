-- Republishes every AccountOpened and AccountClosed already in the outbox (issue 274, contacts).
-- Why: the customer service learns who owns each account from these two events, through its own queues (customer-accounts.fifo),
-- to suggest and validate contacts. Accounts opened or closed before those queues and their subscriptions existed had their
-- events published to a topic with no subscriber, so account_owner would stay empty for them.
-- The rows keep event_id and position: the relay publishes them again in the original order, and every consumer is idempotent by
-- event_id (customer account_owner is an insert on conflict do nothing, notification and statement deduplicate or ignore these types), so a repeated
-- event is harmless. Only the publication state is reset (published_at, attempts, last_error); nothing else changes.
-- SNS FIFO deduplicates by event_id for 5 minutes, so a republish within 5 minutes of the original publish is dropped (irrelevant for the real backfill, where events are old).
-- Precondition: the customer queues and their subscriptions to accounts-events.fifo exist before this accounts version starts
-- (the local ready.d scripts and the Terraform create them before the services). Events published while no queue exists are lost
-- to it. An empty outbox changes nothing.
update outbox
set published_at = null,
    attempts     = 0,
    last_error   = null
where event_type in ('AccountOpened', 'AccountClosed');
