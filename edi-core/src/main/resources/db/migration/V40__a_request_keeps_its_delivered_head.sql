alter table delivery add column delivered_head text check (delivered_head is null or length(delivered_head) > 0);

update delivery set delivered_head = head_commit
where state = 'open' and head_commit is not null and task_id in (select id from task where stage in ('delivered', 'ready'));
