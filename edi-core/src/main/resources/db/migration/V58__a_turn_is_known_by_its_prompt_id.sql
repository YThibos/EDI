alter table primary_session add column turn_prompt_id text;
alter table primary_session add column turn_typed integer not null default 0;

update primary_session set turn_typed = 1 where turn_started_at is not null and typed_at is not null and typed_at >= turn_started_at;
