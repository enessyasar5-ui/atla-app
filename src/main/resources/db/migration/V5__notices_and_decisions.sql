-- Messages of the app to one person ("your application was approved").
create table user_notices (
    id bigint not null auto_increment,
    user_id bigint not null,
    kind varchar(40) not null,
    created_at datetime(6) not null,
    read_at datetime(6),
    primary key (id),
    constraint fk_user_notices_user foreign key (user_id) references users (id)
) engine=InnoDB;
create index idx_user_notices_user on user_notices (user_id, created_at);

-- Which admin decided what. Rows are only added, never changed.
create table admin_decisions (
    id bigint not null auto_increment,
    admin_id bigint not null,
    action varchar(40) not null,
    target_id bigint,
    outcome varchar(200),
    created_at datetime(6) not null,
    primary key (id),
    constraint fk_admin_decisions_admin foreign key (admin_id) references users (id)
) engine=InnoDB;
create index idx_admin_decisions_created on admin_decisions (created_at);

-- Why a driver waits for a review (low rating, applied again). Only admins see it.
alter table driver_profiles add column review_reason varchar(200);
