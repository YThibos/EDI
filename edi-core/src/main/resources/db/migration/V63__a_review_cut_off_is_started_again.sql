create temporary table validation_reviewer_kept as select * from validation_reviewer;

drop table validation_reviewer;

create table validation_reviewer (
    validation_id      integer not null references validation (id),
    kind               text    not null check (kind in ('review', 'end-to-end')),
    round              integer not null check (round >= 1),
    attempt            integer not null check (attempt >= 1),
    session_id         text    not null,
    login              text    not null,
    tmux_socket        text    not null,
    server_pid         integer not null,
    server_started_at  text    not null,
    window_id          text    not null,
    pane_pid           integer not null,
    launched_at        text    not null,
    boot_id            text,
    token_hash         text    not null unique,
    rules_commit       text check (rules_commit is null or length(rules_commit) > 0),
    transcript         text,
    limit_name         text,
    limit_resets_at    text,
    limit_parked_at    text,
    resumed_at         text,
    input_tokens       integer not null check (input_tokens >= 0),
    cache_read_tokens  integer not null check (cache_read_tokens >= 0),
    cache_write_tokens integer not null check (cache_write_tokens >= 0),
    output_tokens      integer not null check (output_tokens >= 0),
    refused_stops      integer not null check (refused_stops >= 0),
    reported_at        text,
    ended_at           text,
    cut_off_cause      text check (cut_off_cause in ('silence', 'core-restart')),
    cut_off_reason     text check (length(cut_off_reason) > 0),
    primary key (validation_id, kind, round, attempt),
    check ((limit_name is null) = (limit_parked_at is null)),
    check (reported_at is null or ended_at is not null),
    check ((cut_off_cause is null) = (cut_off_reason is null)),
    check (cut_off_cause is null or (ended_at is not null and reported_at is null))
) strict;

insert into validation_reviewer (validation_id, kind, round, attempt, session_id, login, tmux_socket, server_pid, server_started_at, window_id,
                                 pane_pid, launched_at, boot_id, token_hash, rules_commit, transcript, limit_name, limit_resets_at,
                                 limit_parked_at, resumed_at, input_tokens, cache_read_tokens, cache_write_tokens, output_tokens, refused_stops,
                                 reported_at, ended_at)
select validation_id, kind, round, 1, session_id, login, tmux_socket, server_pid, server_started_at, window_id,
       pane_pid, launched_at, boot_id, token_hash, rules_commit, transcript, limit_name, limit_resets_at,
       limit_parked_at, resumed_at, input_tokens, cache_read_tokens, cache_write_tokens, output_tokens, refused_stops,
       reported_at, ended_at
from validation_reviewer_kept;

drop table validation_reviewer_kept;
