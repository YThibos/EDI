create table task_hold_with_outside_waits (
    task_id   text    not null references task (id),
    kind      text    not null check (kind in ('decision', 'deferral', 'approval', 'outside', 'outage')),
    decision  integer references decision (number) deferrable initially deferred,
    outage    integer check (outage is null or outage >= 1),
    party     text check (party is null or length(party) > 0),
    why       text check (why is null or length(why) > 0),
    until     text,
    set_at    text    not null,
    check ((kind = 'decision') = (decision is not null)),
    check ((kind = 'outage') = (outage is not null)),
    check ((kind = 'outside') = (party is not null)),
    check ((kind = 'decision') = (why is null)),
    check (kind in ('deferral', 'approval') or until is null)
) strict;

insert into task_hold_with_outside_waits (task_id, kind, decision, outage, why, until, set_at)
select task_id, kind, decision, outage, why, until, set_at from task_hold order by rowid;

drop table task_hold;

alter table task_hold_with_outside_waits rename to task_hold;

create unique index task_hold_of_each_kind_once on task_hold (task_id, kind) where kind <> 'decision';

create unique index task_hold_of_each_decision_once on task_hold (decision) where decision is not null;
