alter table captain_message add column prompt_id text;
alter table captain_message add column notes_owed integer not null default 0;
