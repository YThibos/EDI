alter table delivery add column text_read text check (text_read is null or length(text_read) > 0);
alter table delivery add column text_refused integer not null default 0 check (text_refused in (0, 1));
