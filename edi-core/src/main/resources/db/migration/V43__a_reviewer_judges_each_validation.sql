pragma defer_foreign_keys = on;

create temporary table validation_stage_kept as select * from validation_stage;

drop table validation_stage;

create table validation_stage (
    validation_id integer not null references validation (id),
    position      integer not null check (position >= 1),
    name          text    not null check (name in ('Review', 'Verify')),
    state         text    not null check (state in ('running', 'passed', 'failed')),
    primary key (validation_id, position),
    unique (validation_id, name)
) strict;

insert into validation_stage (validation_id, position, name, state)
select validation_id, position, name, state from validation_stage_kept;

drop table validation_stage_kept;

alter table validation_finding add column rules_commit text check (rules_commit is null or length(rules_commit) > 0);

create table validation_reviewer (
    validation_id      integer not null references validation (id),
    round              integer not null check (round >= 1),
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
    primary key (validation_id, round),
    check ((limit_name is null) = (limit_parked_at is null)),
    check (reported_at is null or ended_at is not null)
) strict;
