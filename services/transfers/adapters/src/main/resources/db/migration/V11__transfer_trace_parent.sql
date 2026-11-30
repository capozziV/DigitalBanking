-- W3C traceparent of the request that created the transfer: the saga resumed later by the scheduler continues that
-- trace. Written once, at the insert. Null for transfers requested before stage 10 (or outside any trace): those
-- resume in a new trace.
alter table transfer add column trace_parent text;

-- The table grant of V4 already covers a new column; repeated here so the column's access is explicit.
grant select, insert, update on transfer to ${appUser};
