alter table delivery add column head_checks text not null default 'undecided' check (head_checks in ('passed', 'failed', 'skipped', 'undecided'));

update delivery set head_checks = checks;

alter table delivery drop column checks;

alter table delivery rename column head_checks to checks;

alter table delivery add column labels text not null default '';

alter table delivery add column seen_out_of_draft integer not null default 0 check (seen_out_of_draft in (0, 1));

update delivery set seen_out_of_draft = 1 where draft = 0;

alter table validation_publication add column release_label text check (release_label is null or length(release_label) > 0);
