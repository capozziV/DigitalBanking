-- Model migration for the Transactional Outbox table.
-- Each service copies this file into its own Flyway migrations.
create table outbox (
    position       bigserial   primary key,
    event_id       uuid        not null unique,
    aggregate_id   text        not null,
    event_type     text        not null,
    event_version  int         not null,
    payload        jsonb       not null,
    correlation_id text,
    -- W3C traceparent of the span that wrote the event; null for rows written before tracing or without a span.
    trace_parent   text,
    occurred_at    timestamptz not null,
    published_at   timestamptz null,
    -- Failed publication attempts; -1 marks an event discarded by hand (POST /admin/outbox/events/{eventId}/discard).
    attempts       int         not null default 0,
    last_error     text
);

create index outbox_unpublished_idx on outbox (position) where published_at is null;

-- Unpublished events that already failed: lets the relay leave out what queues behind a stuck aggregate
-- without scanning the table (it stays tiny, since only failed events enter it).
create index outbox_stuck_idx on outbox (aggregate_id, position) where published_at is null and attempts > 0;
