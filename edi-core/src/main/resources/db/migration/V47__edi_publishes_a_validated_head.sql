pragma defer_foreign_keys = on;

alter table validation add column publishes integer not null default 0 check (publishes in (0, 1));

create temporary table validation_stage_kept as select * from validation_stage;

drop table validation_stage;

create table validation_stage (
    validation_id integer not null references validation (id),
    position      integer not null check (position >= 1),
    name          text    not null check (name in ('BaseSync', 'Review', 'Verify', 'Publish')),
    state         text    not null check (state in ('running', 'passed', 'failed')),
    primary key (validation_id, position),
    unique (validation_id, name)
) strict;

insert into validation_stage (validation_id, position, name, state)
select validation_id, position, name, state from validation_stage_kept;

drop table validation_stage_kept;

create table validation_publication (
    validation_id      integer not null primary key references validation (id),
    title              text    not null check (length(title) > 0),
    description        text    not null,
    published_head     text check (published_head is null or length(published_head) > 0),
    posted_title       text,
    posted_description text,
    check ((posted_title is null) = (posted_description is null))
) strict;
