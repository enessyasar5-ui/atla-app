-- The two plans the app sells. They were created at every start by the demo code before.
-- An existing plan with the same name stays as it is.
insert into subscription_plans (name, interval_type, price, active)
select 'Haftalik Ulasim', 'WEEKLY', 149.99, true
where not exists (select 1 from subscription_plans where name = 'Haftalik Ulasim');

insert into subscription_plans (name, interval_type, price, active)
select 'Aylik Ulasim', 'MONTHLY', 499.99, true
where not exists (select 1 from subscription_plans where name = 'Aylik Ulasim');
