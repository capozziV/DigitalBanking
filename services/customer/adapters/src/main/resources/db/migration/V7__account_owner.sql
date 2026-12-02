-- Which customer owns each account, filled from AccountOpened and marked by AccountClosed of the accounts service.
-- A customer may close an account and open another, so it may have several rows; "has an open account" means a row
-- with closed_at null. Each event touches only the row of its own account, so their order across accounts is irrelevant.
-- No foreign key to customer: the row comes from an event of another service.
create table account_owner (
    account_id  uuid        primary key,
    customer_id uuid        not null,
    closed_at   timestamptz null
);

create index account_owner_open_customer_idx on account_owner (customer_id) where closed_at is null;

-- Own grant of the application user (${appUser}): no DELETE, a closed account keeps its row.
grant select, insert, update on account_owner to ${appUser};
