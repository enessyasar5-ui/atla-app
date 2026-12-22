-- The passenger chose the place to get in: ALLOWED or DOUBTFUL. Empty = the app chose it.
alter table ride_requests add column own_pickup varchar(10);

-- "This place is not forbidden": passengers tell us, an admin decides.
create table stop_objections (
    id bigint not null auto_increment,
    user_id bigint not null,
    latitude float(53) not null,
    longitude float(53) not null,
    reason varchar(20),
    note varchar(300),
    status varchar(20) not null,
    created_at datetime(6) not null,
    primary key (id),
    constraint fk_stop_objections_user foreign key (user_id) references users (id)
) engine=InnoDB;
create index idx_stop_objections_place on stop_objections (status, latitude, longitude);
