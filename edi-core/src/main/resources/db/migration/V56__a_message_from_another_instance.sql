create table wake_with_an_optional_task (
    number          integer not null primary key autoincrement,
    event_sequence  integer not null unique references event (sequence),
    kind            text    not null,
    task_id         text references task (id),
    worker_id       text,
    detail          text    not null,
    moment          text,
    raised_at       text    not null,
    delivered_to    text,
    delivered_at    text,
    acknowledged_at text,
    offered_to      text references wake_stream (id),
    check ((delivered_to is null) = (delivered_at is null))
) strict;

insert into wake_with_an_optional_task (number, event_sequence, kind, task_id, worker_id, detail, moment, raised_at, delivered_to, delivered_at,
                                        acknowledged_at, offered_to)
select number, event_sequence, kind, task_id, worker_id, detail, moment, raised_at, delivered_to, delivered_at, acknowledged_at, offered_to
from wake order by number;

drop table wake;

alter table wake_with_an_optional_task rename to wake;

create index wake_unacknowledged on wake (acknowledged_at, number);

create index wake_by_task on wake (task_id, number);

create table exchange_message (
    name            text    not null primary key,
    sender          text    not null,
    sent            text    not null,
    wants_reply     integer not null check (wants_reply in (0, 1)),
    in_the_exchange integer not null check (in_the_exchange in (0, 1)),
    noticed_at      text    not null,
    confirmed_at    text
) strict;

create table exchange_outage (
    number   integer not null primary key autoincrement,
    since    text    not null,
    cause    text    not null,
    ended_at text
) strict;
