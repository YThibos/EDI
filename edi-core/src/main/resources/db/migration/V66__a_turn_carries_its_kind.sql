alter table primary_session add column turn_kind text;

update primary_session set turn_kind = case turn_typed when 1 then 'typed' else 'upkeep' end where turn_started_at is not null;

alter table primary_session drop column turn_typed;
