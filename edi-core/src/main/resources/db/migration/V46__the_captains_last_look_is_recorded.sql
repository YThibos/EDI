create table captains_look (
    source text not null primary key check (source in ('report', 'page')),
    at     text not null
) strict;
