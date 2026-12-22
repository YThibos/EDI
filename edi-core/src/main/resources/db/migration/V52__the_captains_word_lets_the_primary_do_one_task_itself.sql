create table captain_word_for_do_it_yourself (
    number     integer not null primary key autoincrement,
    session_id text    not null references primary_session (session_id),
    task_id    text references task (id),
    verbatim   text    not null,
    said_at    text    not null,
    act        text check (act in ('effort-above-high', 'do-it-yourself')),
    plan_key   text references plan (work_key)
) strict;

insert into captain_word_for_do_it_yourself (number, session_id, task_id, verbatim, said_at, act, plan_key)
select number, session_id, task_id, verbatim, said_at, act, plan_key from captain_word;

drop table captain_word;

alter table captain_word_for_do_it_yourself rename to captain_word;

create index captain_word_by_session on captain_word (session_id);

create table primary_task (
    task_id  text not null primary key references task (id),
    taken_at text not null
) strict;
