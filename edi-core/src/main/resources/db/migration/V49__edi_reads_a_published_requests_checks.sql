pragma defer_foreign_keys = on;

alter table delivery add column mergeability text not null default 'undecided' check (mergeability in ('mergeable', 'conflicting', 'undecided'));

create temporary table validation_stage_kept as select * from validation_stage;

drop table validation_stage;

create table validation_stage (
    validation_id integer not null references validation (id),
    position      integer not null check (position >= 1),
    name          text    not null check (name in ('BaseSync', 'Review', 'Verify', 'Publish', 'Checks')),
    state         text    not null check (state in ('running', 'passed', 'failed')),
    primary key (validation_id, position),
    unique (validation_id, name)
) strict;

insert into validation_stage (validation_id, position, name, state)
select validation_id, position, name, state from validation_stage_kept;

drop table validation_stage_kept;
