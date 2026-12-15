create table work_booking_cut_over (
    sequence integer not null
) strict;

insert into work_booking_cut_over (sequence) select coalesce(max(sequence), 0) from event;
