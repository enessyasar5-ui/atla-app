-- "I don't want to ride with this person again." It works in both directions, and the other person isn't told.
create table user_blocks (
    id bigint not null auto_increment,
    blocker_id bigint not null,
    blocked_id bigint not null,
    created_at datetime(6) not null,
    primary key (id),
    constraint uk_user_blocks_pair unique (blocker_id, blocked_id),
    constraint fk_user_blocks_blocker foreign key (blocker_id) references users (id),
    constraint fk_user_blocks_blocked foreign key (blocked_id) references users (id)
) engine=InnoDB;
