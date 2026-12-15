pragma defer_foreign_keys = on;

drop table unbriefed_absence;

drop table turn_item;

create temporary table primary_session_kept as select * from primary_session;

drop table primary_session;

create table primary_session (
    session_id        text    not null primary key,
    started_at        text    not null,
    claude_pid        integer,
    claude_start_tick integer,
    claimed_at        text,
    turn_started_at   text,
    stops_blocked     integer,
    typed_at          text,
    notification      text,
    notified_at       text,
    limit_name        text,
    limit_resets_at   text,
    limit_reached_at  text,
    ended_at          text,
    sitrep_opened_at  text,
    check ((turn_started_at is null) = (stops_blocked is null)),
    check ((limit_name is null) = (limit_reached_at is null))
) strict;

insert into primary_session (session_id, started_at, claude_pid, claude_start_tick, claimed_at, turn_started_at, stops_blocked, typed_at, notification,
                             notified_at, limit_name, limit_resets_at, limit_reached_at, ended_at, sitrep_opened_at)
select session_id, started_at, claude_pid, claude_start_tick, claimed_at, turn_started_at, stops_blocked, typed_at, notification, notified_at,
       limit_name, limit_resets_at, limit_reached_at, ended_at, sitrep_opened_at
from primary_session_kept;

drop table primary_session_kept;
