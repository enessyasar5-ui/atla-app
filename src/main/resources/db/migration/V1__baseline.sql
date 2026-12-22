-- The schema as it was on 22 December 2026, written by Hibernate from the entities.
-- A database that already has tables starts at version 1, so this file does not run there.
-- Never change a file that is already on main: add a new V<number>__<what>.sql.

create table companies (
    id bigint not null auto_increment,
    code varchar(255) not null,
    description varchar(255),
    name varchar(255) not null,
    primary key (id)
) engine=InnoDB;

create table company_memberships (
    active bit not null,
    company_id bigint not null,
    id bigint not null auto_increment,
    user_id bigint not null,
    department varchar(255),
    employee_title varchar(255),
    primary key (id)
) engine=InnoDB;

create table driver_point_transactions (
    points_delta integer not null,
    created_at datetime(6),
    driver_profile_id bigint not null,
    id bigint not null auto_increment,
    ride_request_id bigint,
    venue_id bigint,
    note varchar(255),
    type enum ('REFUND','RIDE_REWARD','VENUE_REDEMPTION') not null,
    primary key (id)
) engine=InnoDB;

create table driver_profiles (
    company_only bit not null,
    home_latitude float(53),
    home_longitude float(53),
    home_snapped_latitude float(53),
    home_snapped_longitude float(53),
    managed_by_company bit not null,
    point_value_in_try integer not null,
    reward_point_balance integer not null,
    reward_points_per_passenger integer not null,
    reward_program_enabled bit not null,
    total_reward_points_earned integer not null,
    total_reward_points_spent integer not null,
    work_latitude float(53),
    work_longitude float(53),
    work_snapped_latitude float(53),
    work_snapped_longitude float(53),
    id bigint not null auto_increment,
    updated_at datetime(6),
    user_id bigint not null,
    approval_notes varchar(255),
    home_address varchar(255),
    home_place_id varchar(255),
    license_number varchar(255) not null,
    work_address varchar(255),
    work_place_id varchar(255),
    status enum ('APPROVED','NOT_APPLIED','PENDING_REVIEW','REJECTED','SUSPENDED') not null,
    primary key (id)
) engine=InnoDB;

create table event_packages (
    price decimal(10,2) not null,
    recommended bit not null,
    sort_order integer not null,
    event_id bigint not null,
    id bigint not null auto_increment,
    description varchar(500),
    name varchar(255) not null,
    primary key (id)
) engine=InnoDB;

create table event_stages (
    sort_order integer not null,
    end_time datetime(6),
    event_id bigint not null,
    id bigint not null auto_increment,
    start_time datetime(6) not null,
    note varchar(500),
    title varchar(255) not null,
    transfer varchar(255),
    venue varchar(255),
    primary key (id)
) engine=InnoDB;

create table events (
    capacity integer not null,
    prepaid_amount decimal(10,2) not null,
    company_id bigint,
    event_date datetime(6) not null,
    id bigint not null auto_increment,
    venue_id bigint,
    description varchar(1000),
    chain_label varchar(255),
    title varchar(255) not null,
    context enum ('COMPANY','INDIVIDUAL') not null,
    payment_mode enum ('COMPANY_SPONSORED','USER_PAID') not null,
    type enum ('CAFE','CONCERT','NETWORKING','OTHER','SEMINAR','SPORTS','WORKSHOP'),
    visibility enum ('COMPANY','PARTNER','PUBLIC') not null,
    primary key (id)
) engine=InnoDB;

create table passenger_intents (
    dropoff_latitude float(53) not null,
    dropoff_longitude float(53) not null,
    pickup_latitude float(53) not null,
    pickup_longitude float(53) not null,
    snapped_dropoff_latitude float(53),
    snapped_dropoff_longitude float(53),
    snapped_pickup_latitude float(53),
    snapped_pickup_longitude float(53),
    created_at datetime(6) not null,
    expires_at datetime(6) not null,
    id bigint not null auto_increment,
    matched_route_offer_id bigint,
    passenger_id bigint not null,
    context enum ('COMPANY','INDIVIDUAL') not null,
    status enum ('ACCEPTED','CANCELLED','EXPIRED','MATCHED','OPEN') not null,
    primary key (id)
) engine=InnoDB;

create table payment_transactions (
    paid_price decimal(10,2) not null,
    created_at datetime(6),
    id bigint not null auto_increment,
    reservation_id bigint,
    updated_at datetime(6),
    conversation_id varchar(255) not null,
    payment_page_url varchar(255),
    payment_provider varchar(255) not null,
    provider_payment_id varchar(255),
    purpose enum ('EVENT','SUBSCRIPTION') not null,
    status enum ('FAILED','PENDING','REFUNDED','REQUIRES_ACTION','SUCCEEDED') not null,
    primary key (id)
) engine=InnoDB;

create table push_subscriptions (
    created_at datetime(6) not null,
    id bigint not null auto_increment,
    user_id bigint not null,
    auth varchar(100) not null,
    p256dh varchar(200) not null,
    endpoint varchar(700) not null,
    primary key (id)
) engine=InnoDB;

create table reservations (
    amount_to_pay decimal(10,2) not null,
    arrival_by_car bit not null,
    created_at datetime(6),
    event_id bigint not null,
    event_package_id bigint,
    id bigint not null auto_increment,
    updated_at datetime(6),
    user_id bigint not null,
    status enum ('APPROVED','AWAITING_PAYMENT','CANCELLED','CONFIRMED','EXPIRED','PAYMENT_FAILED','PENDING','REJECTED') not null,
    primary key (id)
) engine=InnoDB;

create table ride_requests (
    boarding_pin varchar(4),
    boarding_pin_attempts integer,
    destination_walk_meters integer,
    dropoff_route_offset_meters integer,
    no_show bit,
    pickup_route_offset_meters integer,
    pickup_walk_meters integer,
    requested_destination_latitude float(53),
    requested_destination_longitude float(53),
    requested_pickup_latitude float(53),
    requested_pickup_longitude float(53),
    requested_seats integer not null,
    company_id bigint,
    created_at datetime(6),
    destination_stop_id bigint not null,
    driver_wait_started_at datetime(6),
    event_id bigint,
    id bigint not null auto_increment,
    origin_stop_id bigint not null,
    passenger_boarded_at datetime(6),
    passenger_id bigint not null,
    route_offer_id bigint not null,
    match_provider varchar(255),
    match_quality varchar(255),
    context enum ('COMPANY','INDIVIDUAL') not null,
    status enum ('APPROVED','CANCELLED','COMPLETED','PENDING','REJECTED') not null,
    primary key (id)
) engine=InnoDB;

create table route_offers (
    available_seats integer not null,
    company_only bit not null,
    covered_stop_count integer not null,
    route_distance_meters integer,
    route_duration_seconds integer,
    company_id bigint,
    departure_time datetime(6) not null,
    destination_stop_id bigint not null,
    driver_id bigint not null,
    event_id bigint,
    id bigint not null auto_increment,
    origin_stop_id bigint not null,
    routing_computed_at datetime(6),
    notes varchar(255),
    route_candidate_source varchar(255),
    route_candidate_warning varchar(255),
    routing_provider varchar(255),
    context enum ('COMPANY','INDIVIDUAL') not null,
    covered_stop_ids_json LONGTEXT,
    no_stop_ranges_json LONGTEXT,
    route_encoded_polyline LONGTEXT,
    route_path_json LONGTEXT,
    route_steps_json LONGTEXT,
    primary key (id)
) engine=InnoDB;

create table stop_hazard_reports (
    latitude float(53) not null,
    longitude float(53) not null,
    created_at datetime(6) not null,
    id bigint not null auto_increment,
    reporter_id bigint not null,
    note varchar(300),
    status enum ('CONFIRMED','OPEN','REJECTED') not null,
    primary key (id)
) engine=InnoDB;

create table stop_suggestions (
    latitude float(53) not null,
    longitude float(53) not null,
    created_at datetime(6),
    id bigint not null auto_increment,
    user_id bigint not null,
    name varchar(255) not null,
    reason varchar(255),
    status varchar(255) not null,
    primary key (id)
) engine=InnoDB;

create table subscription_plans (
    active bit not null,
    price decimal(10,2) not null,
    id bigint not null auto_increment,
    interval_type varchar(255) not null,
    name varchar(255) not null,
    primary key (id)
) engine=InnoDB;

create table subscription_transactions (
    paid_price decimal(10,2) not null,
    created_at datetime(6),
    id bigint not null auto_increment,
    subscription_id bigint not null,
    checkout_url varchar(255),
    conversation_id varchar(255) not null,
    payment_provider varchar(255) not null,
    status enum ('FAILED','PENDING','REFUNDED','REQUIRES_ACTION','SUCCEEDED') not null,
    primary key (id)
) engine=InnoDB;

create table subscriptions (
    end_date datetime(6) not null,
    id bigint not null auto_increment,
    plan_id bigint not null,
    start_date datetime(6) not null,
    user_id bigint not null,
    status varchar(255) not null,
    primary key (id)
) engine=InnoDB;

create table trip_ratings (
    score integer not null,
    created_at datetime(6) not null,
    id bigint not null auto_increment,
    ratee_id bigint not null,
    rater_id bigint not null,
    ride_request_id bigint not null,
    tags varchar(300),
    comment varchar(500),
    primary key (id)
) engine=InnoDB;

create table trip_sessions (
    driver_id bigint not null,
    ended_at datetime(6),
    id bigint not null auto_increment,
    route_offer_id bigint not null,
    started_at datetime(6) not null,
    status enum ('CANCELLED','ENDED','STARTED') not null,
    primary key (id)
) engine=InnoDB;

create table trip_share_links (
    emergency bit not null,
    created_at datetime(6) not null,
    created_by_id bigint not null,
    expires_at datetime(6) not null,
    id bigint not null auto_increment,
    ride_request_id bigint not null,
    token varchar(64) not null,
    primary key (id)
) engine=InnoDB;

create table user_reports (
    created_at datetime(6) not null,
    id bigint not null auto_increment,
    reported_id bigint not null,
    reporter_id bigint not null,
    ride_request_id bigint,
    admin_note varchar(1000),
    description varchar(1000),
    category enum ('DIFFERENT_VEHICLE','HARASSMENT','NO_SHOW','OFF_PLATFORM_PAYMENT','OTHER','RUDE','UNSAFE_DRIVING') not null,
    status enum ('CLOSED','OPEN','REVIEWING') not null,
    primary key (id)
) engine=InnoDB;

create table users (
    bonus_points integer,
    home_latitude float(53),
    home_longitude float(53),
    home_snapped_latitude float(53),
    home_snapped_longitude float(53),
    no_show_count integer,
    referral_rewarded bit,
    work_latitude float(53),
    work_longitude float(53),
    work_snapped_latitude float(53),
    work_snapped_longitude float(53),
    anonymized_at datetime(6),
    deletion_requested_at datetime(6),
    id bigint not null auto_increment,
    location_consent_at datetime(6),
    referred_by_id bigint,
    terms_accepted_at datetime(6),
    invite_code varchar(12),
    emergency_contact_phone varchar(30),
    terms_accepted_version varchar(40),
    emergency_contact_name varchar(120),
    email varchar(255) not null,
    full_name varchar(255) not null,
    home_address varchar(255),
    home_place_id varchar(255),
    password varchar(255) not null,
    phone varchar(255) not null,
    role varchar(255),
    work_address varchar(255),
    work_place_id varchar(255),
    active_context enum ('COMPANY','INDIVIDUAL') not null,
    primary key (id)
) engine=InnoDB;

create table vehicle_profiles (
    seat_count integer not null,
    driver_profile_id bigint not null,
    id bigint not null auto_increment,
    brand_model varchar(255),
    color varchar(255),
    insurance_policy_number varchar(255),
    plate_number varchar(255) not null,
    vehicle_type varchar(255) not null,
    primary key (id)
) engine=InnoDB;

create table venues (
    accepts_driver_points bit not null,
    id bigint not null auto_increment,
    address varchar(255) not null,
    contact_email varchar(255) not null,
    name varchar(255) not null,
    primary key (id)
) engine=InnoDB;

create table virtual_stops (
    active bit not null,
    latitude float(53) not null,
    longitude float(53) not null,
    radius_meters integer not null,
    temporary_stop bit not null,
    company_id bigint,
    created_by_user_id bigint,
    event_id bigint,
    id bigint not null auto_increment,
    name varchar(255) not null,
    stop_type enum ('COMPANY','EVENT','PUBLIC') not null,
    primary key (id)
) engine=InnoDB;

alter table companies 
   add constraint UKm1bj83lpw9ykgqyv6wj7krxlo unique (code);

alter table companies 
   add constraint UK50ygfritln653mnfhxucoy8up unique (name);

alter table driver_profiles 
   add constraint UKjefqm229den1fl199p9tt5ao0 unique (user_id);

create index idx_intent_status 
   on passenger_intents (status);

create index idx_intent_passenger 
   on passenger_intents (passenger_id);

alter table payment_transactions 
   add constraint UKmh9q90qjyeaujk4mis0vu0gph unique (reservation_id);

alter table payment_transactions 
   add constraint UK4r0bs1u72kg6cf3txrbcm7njh unique (conversation_id);

alter table push_subscriptions 
   add constraint UK6vabkyu7g789ehysoff7cfumf unique (endpoint);

alter table subscription_plans 
   add constraint UKoim1kg8luw8o6q3ayhcup6vtl unique (name);

alter table subscription_transactions 
   add constraint UKpxn35kdlu2mf167vwbs5qqttx unique (conversation_id);

alter table trip_ratings 
   add constraint UKj3cvwoq35me0yq5as339mymsy unique (ride_request_id, rater_id);

alter table trip_share_links 
   add constraint IDX18c9m1d2f0v8dcm77rvo95m7a unique (token);

alter table users 
   add constraint UK6hglwlkeap17hv0j2n8gqi2q unique (invite_code);

alter table users 
   add constraint UK6dotkott2kjsp8vw4d0m25fb7 unique (email);

alter table vehicle_profiles 
   add constraint UKifk2x04c8mxyuywwf1vym18tl unique (driver_profile_id);

alter table vehicle_profiles 
   add constraint UKmcw59fckmygvlvgvmdldogqc3 unique (plate_number);

alter table company_memberships 
   add constraint FKixn4rfqjq7brqt46lfny21q54 
   foreign key (company_id) 
   references companies (id);

alter table company_memberships 
   add constraint FKrtuifu72k0ni63ksorc3839du 
   foreign key (user_id) 
   references users (id);

alter table driver_point_transactions 
   add constraint FKtblhdqf5blvjci3wi6bld7xjh 
   foreign key (driver_profile_id) 
   references driver_profiles (id);

alter table driver_point_transactions 
   add constraint FKmv11vmldok7c2pwijtmpr9p6u 
   foreign key (ride_request_id) 
   references ride_requests (id);

alter table driver_point_transactions 
   add constraint FKp6gd4vue9pgxdwrdbmvn9falq 
   foreign key (venue_id) 
   references venues (id);

alter table driver_profiles 
   add constraint FKqn29tvl9im463s414dfe9rctk 
   foreign key (user_id) 
   references users (id);

alter table event_packages 
   add constraint FKjp1yxvtvd39hq2g7l3iwq6ge5 
   foreign key (event_id) 
   references events (id);

alter table event_stages 
   add constraint FKqpyqyll1v9nr5lyc2sw011bl8 
   foreign key (event_id) 
   references events (id);

alter table events 
   add constraint FKpndphgrrt2p3rr01e9ymfwx4k 
   foreign key (company_id) 
   references companies (id);

alter table events 
   add constraint FKqdxygdernwwt74hdvix9u5nr3 
   foreign key (venue_id) 
   references venues (id);

alter table passenger_intents 
   add constraint FKp3pd8k4og59w1qr087t1jchn2 
   foreign key (passenger_id) 
   references users (id);

alter table payment_transactions 
   add constraint FK6lysm563jhpge8piv14tglqqx 
   foreign key (reservation_id) 
   references reservations (id);

alter table push_subscriptions 
   add constraint FK1v577hpc7v9mdrm2uyk6kqgnl 
   foreign key (user_id) 
   references users (id);

alter table reservations 
   add constraint FKcnr8finplwp8whntrr02jpvre 
   foreign key (event_id) 
   references events (id);

alter table reservations 
   add constraint FKk0bseairr4ayjr82vbuho09hv 
   foreign key (event_package_id) 
   references event_packages (id);

alter table reservations 
   add constraint FKb5g9io5h54iwl2inkno50ppln 
   foreign key (user_id) 
   references users (id);

alter table ride_requests 
   add constraint FKsp1t45jfbtemgxudobcbrsrl 
   foreign key (company_id) 
   references companies (id);

alter table ride_requests 
   add constraint FK8uck7g0a255xl278kl21mlqi6 
   foreign key (destination_stop_id) 
   references virtual_stops (id);

alter table ride_requests 
   add constraint FK9iv8ngulnqgufttywxj0dvrws 
   foreign key (event_id) 
   references events (id);

alter table ride_requests 
   add constraint FKu9s55m9w2gxrbk6dle36sn7g 
   foreign key (origin_stop_id) 
   references virtual_stops (id);

alter table ride_requests 
   add constraint FKpttucy20k41m98onmfvmim9jo 
   foreign key (passenger_id) 
   references users (id);

alter table ride_requests 
   add constraint FKqe2qxqsubr9v52esvyif9nh9a 
   foreign key (route_offer_id) 
   references route_offers (id);

alter table route_offers 
   add constraint FKp0we4035sd0reeoslry0iifw8 
   foreign key (company_id) 
   references companies (id);

alter table route_offers 
   add constraint FKe6gncebxfsjapafp0pvhk562x 
   foreign key (destination_stop_id) 
   references virtual_stops (id);

alter table route_offers 
   add constraint FK8sa08ans3vmhm853mrki45isp 
   foreign key (driver_id) 
   references users (id);

alter table route_offers 
   add constraint FKk2fnfdaw37dlw4a410a0y7fy5 
   foreign key (event_id) 
   references events (id);

alter table route_offers 
   add constraint FKmhvaqefvqvqu3lvogk2a31vq9 
   foreign key (origin_stop_id) 
   references virtual_stops (id);

alter table stop_hazard_reports 
   add constraint FK65mucx7yic75pn5479itxj3li 
   foreign key (reporter_id) 
   references users (id);

alter table stop_suggestions 
   add constraint FK5a3nmygg5b4y2fvhqjvupsijb 
   foreign key (user_id) 
   references users (id);

alter table subscription_transactions 
   add constraint FK6n1p0pdpnkna7sbvty30nscy8 
   foreign key (subscription_id) 
   references subscriptions (id);

alter table subscriptions 
   add constraint FKg41f5iev0mretaqhvepf0lks0 
   foreign key (plan_id) 
   references subscription_plans (id);

alter table subscriptions 
   add constraint FKhro52ohfqfbay9774bev0qinr 
   foreign key (user_id) 
   references users (id);

alter table trip_ratings 
   add constraint FKpcim18x9s4srdon9270mopfnl 
   foreign key (ratee_id) 
   references users (id);

alter table trip_ratings 
   add constraint FK7u7o4by26yaxu1m8mnfn98h27 
   foreign key (rater_id) 
   references users (id);

alter table trip_ratings 
   add constraint FKrw9uuunoc8uv2rvfaeqht2b67 
   foreign key (ride_request_id) 
   references ride_requests (id);

alter table trip_sessions 
   add constraint FKpy3geyuii8h0skerkgxq2r27b 
   foreign key (driver_id) 
   references users (id);

alter table trip_sessions 
   add constraint FKdujkcnhqwmg40a7wigv6orgsd 
   foreign key (route_offer_id) 
   references route_offers (id);

alter table trip_share_links 
   add constraint FKglw61pi13e5t327cow1dlxa96 
   foreign key (created_by_id) 
   references users (id);

alter table trip_share_links 
   add constraint FKnpmbthbmqlyxs01usswuyl9oa 
   foreign key (ride_request_id) 
   references ride_requests (id);

alter table user_reports 
   add constraint FKn9g6sh0j1corsna0v58ve9tkw 
   foreign key (reported_id) 
   references users (id);

alter table user_reports 
   add constraint FKo091kj8ufs63qduxpnbeuefa3 
   foreign key (reporter_id) 
   references users (id);

alter table user_reports 
   add constraint FKja963qb1ui9enq4y9j5umkyda 
   foreign key (ride_request_id) 
   references ride_requests (id);

alter table users 
   add constraint FKeim7ep3vib0k5h3pi8qrkmmg 
   foreign key (referred_by_id) 
   references users (id);

alter table vehicle_profiles 
   add constraint FKiqtewci4qdm22m8naw0uakrxo 
   foreign key (driver_profile_id) 
   references driver_profiles (id);

alter table virtual_stops 
   add constraint FKk3ddcc71gf355e4rqwgvrm3qu 
   foreign key (company_id) 
   references companies (id);

alter table virtual_stops 
   add constraint FKhk0djfcnus93uk93o51tp6q5r 
   foreign key (created_by_user_id) 
   references users (id);

alter table virtual_stops 
   add constraint FK57p8w0vqsmft4b6ucpvkfhjus 
   foreign key (event_id) 
   references events (id);
