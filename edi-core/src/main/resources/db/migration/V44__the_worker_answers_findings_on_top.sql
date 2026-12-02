pragma defer_foreign_keys = on;

alter table validation add column review_round integer not null default 1 check (review_round >= 1);

alter table validation add column review_scope text not null default 'whole change'
    check (review_scope in ('whole change', 'delta', 'conflict fix'));

alter table validation add column scope_from text check (scope_from is null or length(scope_from) > 0);

alter table validation add column scope_merge text check (scope_merge is null or length(scope_merge) > 0);

create temporary table validation_stage_kept as select * from validation_stage;

drop table validation_stage;

create table validation_stage (
    validation_id integer not null references validation (id),
    position      integer not null check (position >= 1),
    name          text    not null check (name in ('BaseSync', 'Review', 'Verify')),
    state         text    not null check (state in ('running', 'passed', 'failed')),
    primary key (validation_id, position),
    unique (validation_id, name)
) strict;

insert into validation_stage (validation_id, position, name, state)
select validation_id, position, name, state from validation_stage_kept;

drop table validation_stage_kept;

alter table validation_finding add column raised_again_after text check (raised_again_after is null or length(raised_again_after) > 0);

alter table validation_finding add column answer text check (answer is null or answer in ('fixed', 'dismissed'));

alter table validation_finding add column answer_reason text
    check ((answer_reason is null and coalesce(answer, 'fixed') = 'fixed') or (answer = 'dismissed' and length(answer_reason) > 0));

create table base_move_steer (
    task_id       text not null references task (id),
    target_branch text not null check (length(target_branch) > 0),
    target_commit text not null check (length(target_commit) > 0),
    steered_at    text not null,
    primary key (task_id, target_branch, target_commit)
) strict;
