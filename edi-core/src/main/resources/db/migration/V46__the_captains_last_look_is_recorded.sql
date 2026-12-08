create table captains_look (
    id     integer not null primary key check (id = 1),
    source text    not null check (source in ('report', 'page')),
    at     text    not null
) strict;
