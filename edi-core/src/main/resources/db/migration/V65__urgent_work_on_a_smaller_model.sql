create table captain_word_for_a_smaller_model (
    number         integer not null primary key autoincrement,
    session_id     text    not null references primary_session (session_id),
    task_id        text    references task (id),
    verbatim       text    not null,
    said_at        text    not null,
    act            text    check (act in ('effort-above-high', 'smaller-model', 'do-it-yourself')),
    plan_key       text    references plan (work_key),
    voided_at      text,
    message_number integer
) strict;

insert into captain_word_for_a_smaller_model (number, session_id, task_id, verbatim, said_at, act, plan_key, voided_at, message_number)
select number, session_id, task_id, verbatim, said_at, act, plan_key, voided_at, message_number from captain_word;

drop table captain_word;

alter table captain_word_for_a_smaller_model rename to captain_word;

create index captain_word_by_session on captain_word (session_id);

create table worker_notice_with_urgent_work (
    worker_id  text not null references worker (id),
    kind       text not null check (kind in ('died', 'stale', 'busy-too-long', 'wait-ended', 'limit-resumed', 'limit-held-back',
                                             'urgent-on-a-smaller-model')),
    since      text not null,
    noticed_at text not null,
    primary key (worker_id, kind, since)
) strict;

insert into worker_notice_with_urgent_work (worker_id, kind, since, noticed_at)
select worker_id, kind, since, noticed_at from worker_notice;

drop table worker_notice;

alter table worker_notice_with_urgent_work rename to worker_notice;

alter table dispatch add column override_names_a_model integer not null default 1 check (override_names_a_model in (0, 1));

alter table dispatch add column deferred_launch_reason text;

update dispatch
set deferred_launch_reason = 'a worker place on its project came free'
where deferred_at is not null;

update dispatch
set override_names_a_model = 0
where exists (select 1 from plan_slice
              where plan_slice.task_id = dispatch.task_id
                and dispatch.override_reason = 'the effort word for the plan ' || plan_slice.plan_key);
