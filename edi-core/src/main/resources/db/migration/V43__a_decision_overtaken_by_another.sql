alter table decision add column overtaken_by integer references decision (number);

create table decision_kept_open (
    decision_number integer not null references decision (number),
    despite         integer not null references decision (number),
    kept_at         text    not null,
    primary key (decision_number, despite)
) strict;
