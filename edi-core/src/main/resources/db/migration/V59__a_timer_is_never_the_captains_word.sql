create table captain_message_with_untyped (
    session_id text    not null references primary_session (session_id),
    number     integer not null,
    kind       text    not null check (kind in ('typed', 'dialog-answer', 'scheduled', 'unplaced')),
    text       text,
    question   text,
    chosen     text,
    notes      text,
    sent_at    text    not null,
    told_at    text,
    checked_against_transcript integer not null default 0 check (checked_against_transcript in (0, 1)),
    primary key (session_id, number),
    check ((kind in ('typed', 'scheduled', 'unplaced')) = (text is not null)),
    check ((kind = 'dialog-answer') = (question is not null and chosen is not null))
) strict;

insert into captain_message_with_untyped (session_id, number, kind, text, question, chosen, notes, sent_at, told_at, checked_against_transcript)
select session_id, number, kind, text, question, chosen, notes, sent_at, sent_at, 0 from captain_message;

drop table captain_message;

alter table captain_message_with_untyped rename to captain_message;

alter table captain_word add column voided_at text;

alter table captain_word add column message_number integer;
