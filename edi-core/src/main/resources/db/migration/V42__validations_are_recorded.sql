create table validation (
    id            integer not null primary key,
    task_id       text    not null references task (id),
    head_commit   text    not null check (length(head_commit) > 0),
    target_branch text    not null check (length(target_branch) > 0),
    base_commit   text    not null check (length(base_commit) > 0),
    intent        text    not null check (length(intent) > 0),
    role          text    not null check (role in ('record', 'shadow')),
    outcome       text    not null check (outcome in ('running', 'awaiting the worker', 'awaiting the captain', 'passed', 'failed', 'superseded')),
    started_at    text    not null
) strict;

create index validation_of_a_task on validation (task_id, id);

create table validation_stage (
    validation_id integer not null references validation (id),
    position      integer not null check (position >= 1),
    name          text    not null check (name in ('Verify')),
    state         text    not null check (state in ('running', 'passed', 'failed')),
    primary key (validation_id, position),
    unique (validation_id, name)
) strict;

create table validation_evidence (
    validation_id integer not null,
    stage         text    not null,
    position      integer not null check (position >= 1),
    check_name    text    not null check (check_name in ('quick-checks', 'verify', 'native-build', 'publish-check')),
    command       text    not null check (length(command) > 0),
    log_path      text    not null check (length(log_path) > 0),
    started_at    text,
    exit_code     integer,
    duration_ms   integer check (duration_ms is null or duration_ms >= 0),
    primary key (validation_id, stage, position),
    unique (validation_id, stage, check_name),
    foreign key (validation_id, stage) references validation_stage (validation_id, name),
    check (exit_code is null or (started_at is not null and duration_ms is not null))
) strict;

create table validation_finding (
    validation_id integer not null,
    stage         text    not null,
    position      integer not null check (position >= 1),
    severity      text    not null check (severity in ('error', 'warning', 'info')),
    file          text check (file is null or length(file) > 0),
    line          integer check (line is null or (line >= 1 and file is not null)),
    description   text    not null check (length(description) > 0),
    action        text    not null check (action in ('fix', 'ask-captain', 'note')),
    primary key (validation_id, stage, position),
    foreign key (validation_id, stage) references validation_stage (validation_id, name)
) strict;
