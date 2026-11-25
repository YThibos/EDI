alter table delivery add column delivered_head text check (delivered_head is null or length(delivered_head) > 0);

create temporary table steered_after_the_done as
select task.rowid as position,
       task.id,
       task.stage,
       coalesce((select event.at from event where event.task_id = task.id order by event.sequence desc limit 1), task.created_at) as at
from task
where task.stage in ('delivered', 'ready')
  and exists (select 1 from inbox_message where inbox_message.task_id = task.id and inbox_message.acknowledged_at is null);

update task set stage = 'changing' where id in (select id from steered_after_the_done);

insert into event (at, actor, type, task_id, payload)
select at, 'core', 'StageChanged', id, json_object('from', stage, 'to', 'changing', 'reason', 'a steer was sent', 'notLanded', json('[]'))
from steered_after_the_done
order by position;

drop table steered_after_the_done;

update delivery set delivered_head = head_commit
where state = 'open' and head_commit is not null and task_id in (select id from task where stage in ('delivered', 'ready'));
