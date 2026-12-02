-- A saved recipient of a customer. The phone and the registered name of the recipient are not copied: they are read
-- from customer at read time (the phone may change). One contact per owner and recipient; the name has 1 to 40
-- characters after the trim, done by the application.
create table contact (
    id                    uuid        primary key,
    owner_customer_id     uuid        not null references customer (id),
    recipient_customer_id uuid        not null references customer (id),
    name                  text        not null check (char_length(name) between 1 and 40),
    created_at            timestamptz not null,
    updated_at            timestamptz not null,
    constraint contact_owner_recipient_key unique (owner_customer_id, recipient_customer_id)
);

-- The unique pair already indexes by owner; contacts of a recipient are deleted when its last account closes.
create index contact_recipient_customer_idx on contact (recipient_customer_id);

-- Own grant of the application user (${appUser}). The "No DELETE anywhere" note of V3 no longer holds for this table:
-- a customer deletes its contacts, and they are deleted when the recipient has no open account left.
grant select, insert, update, delete on contact to ${appUser};
