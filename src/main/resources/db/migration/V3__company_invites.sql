-- Codes that let an employee join a company. Every code has an end date and a number of uses.
create table company_invites (
    id bigint not null auto_increment,
    company_id bigint not null,
    code varchar(12) not null,
    max_uses integer not null,
    used_count integer not null,
    expires_at datetime(6) not null,
    revoked_at datetime(6),
    created_at datetime(6) not null,
    primary key (id),
    constraint uk_company_invites_code unique (code),
    constraint fk_company_invites_company foreign key (company_id) references companies (id)
) engine=InnoDB;
