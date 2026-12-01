-- W3C traceparent of the span that wrote the event, so the relay publishes it in the same trace (etapa 10).
-- Nullable: rows written before this migration, or without a span, are published in a new trace.
-- The table-wide select and insert grants of the app user already cover the new column.
alter table outbox add column trace_parent text;
