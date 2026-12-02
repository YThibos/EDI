alter table delivery add column delivered_head text check (delivered_head is null or length(delivered_head) > 0);

create temporary table changed_after_the_done as
select position,
       id,
       stage,
       at,
       case
           when steered then 'a steer was sent'
           when withdrawn_by = 'failed' then 'its worker reported failed'
           when withdrawn_by = 'blocked' then 'its worker is blocked'
           when withdrawn_by = 'needs-decision' then 'its worker asks a question'
           when withdrawn_by = 'paused' then 'its worker paused'
           else 'its worker is back at work'
       end as reason
from (select task.rowid as position,
             task.id,
             task.stage,
             coalesce((select event.at from event where event.task_id = task.id order by event.sequence desc limit 1), task.created_at) as at,
             exists (select 1 from inbox_message where inbox_message.task_id = task.id and inbox_message.acknowledged_at is null) as steered,
             (select case when worker.done_check is null and worker.status_state <> 'done' then worker.status_state end
              from worker where worker.task_id = task.id order by worker.incarnation desc limit 1) as withdrawn_by
      from task
      where task.stage in ('delivered', 'ready'))
where steered or withdrawn_by is not null;

update task set stage = 'changing' where id in (select id from changed_after_the_done);

insert into event (at, actor, type, task_id, payload)
select at, 'core', 'StageChanged', id, json_object('from', stage, 'to', 'changing', 'reason', reason, 'notLanded', json('[]'))
from changed_after_the_done
order by position;

drop table changed_after_the_done;

update delivery set delivered_head = head_commit
where state = 'open' and head_commit is not null and task_id in (select id from task where stage in ('delivered', 'ready'));
