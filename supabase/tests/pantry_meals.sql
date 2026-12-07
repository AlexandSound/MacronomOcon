-- Run on a disposable database after migrations as postgres; all fixtures roll back.
begin;
create function pg_temp.expect_meal_error(statement text)
returns void language plpgsql as $$
begin
  begin execute statement;
  exception when others then return;
  end;
  raise exception 'Expected meal commit to fail';
end;
$$;
insert into auth.users(id, email) values
  ('20000000-0000-0000-0000-000000000001', 'meal-owner@example.test'),
  ('20000000-0000-0000-0000-000000000002', 'meal-other@example.test');
insert into public.pantry_items(pantry_item_id, user_id, ingredient_id, name, quantity, unit, expiration_date)
values
  ('30000000-0000-0000-0000-000000000001','20000000-0000-0000-0000-000000000001','rice','Rice',100,'g','2026-12-30'),
  ('30000000-0000-0000-0000-000000000002','20000000-0000-0000-0000-000000000001','rice','Rice',50,'g','2026-12-20'),
  ('30000000-0000-0000-0000-000000000003','20000000-0000-0000-0000-000000000002','rice','Rice',200,'g','2026-12-30');

create temporary table meal_snapshots(before_items jsonb, after_items jsonb);
insert into meal_snapshots select jsonb_agg(jsonb_build_object(
  'pantry_item_id',pantry_item_id,'ingredient_id',ingredient_id,'quantity',quantity,
  'unit',unit,'expiration_date',expiration_date)),
  '[{"pantry_item_id":"30000000-0000-0000-0000-000000000001","ingredient_id":"rice","quantity":70,"unit":"g","expiration_date":"2026-12-30"}]'::jsonb
from public.pantry_items where user_id='20000000-0000-0000-0000-000000000001';
grant select on meal_snapshots to authenticated;

set local role authenticated;
select set_config('request.jwt.claim.sub','20000000-0000-0000-0000-000000000001',true);
select pg_temp.expect_meal_error($q$select public.commit_pantry_meal('[]','[]')$q$);
select pg_temp.expect_meal_error($q$select public.commit_pantry_meal(before_items,
  jsonb_set(after_items,'{0,quantity}','500')) from meal_snapshots$q$);
select pg_temp.expect_meal_error($q$select public.commit_pantry_meal(before_items,
  after_items || after_items) from meal_snapshots$q$);
select pg_temp.expect_meal_error($q$select public.commit_pantry_meal(before_items,
  jsonb_set(after_items,'{0,pantry_item_id}','"30000000-0000-0000-0000-000000000003"'))
  from meal_snapshots$q$);
-- Deduction-only: no new IDs, metadata edits, zero quantities, or malformed snapshots.
select pg_temp.expect_meal_error(format($q$select public.commit_pantry_meal(before_items,
  jsonb_set(after_items,%L,%L)) from meal_snapshots$q$, path, value))
from (values
  ('{0,pantry_item_id}', '"30000000-0000-0000-0000-000000000009"'),
  ('{0,unit}', '"kg"'),
  ('{0,ingredient_id}', '"oats"'),
  ('{0,expiration_date}', '"2027-01-01"'),
  ('{0,quantity}', '0')
) as changes(path, value);
select pg_temp.expect_meal_error($q$select public.commit_pantry_meal(
  jsonb_set(before_items,'{1}',before_items->0), after_items) from meal_snapshots$q$);
-- A lot added or removed elsewhere changes the row count, so the snapshot is stale.
select pg_temp.expect_meal_error($q$select public.commit_pantry_meal(
  jsonb_build_array(before_items->0), after_items) from meal_snapshots$q$);
do $$ begin
  if (select sum(quantity) from public.pantry_items) <> 150 then raise exception 'Rejected meal changed stock'; end if;
end $$;

-- A stale snapshot must not consume any other row.
update public.pantry_items set quantity=101 where pantry_item_id='30000000-0000-0000-0000-000000000001';
select pg_temp.expect_meal_error($q$select public.commit_pantry_meal(before_items,after_items) from meal_snapshots$q$);
do $$ begin
  if (select sum(quantity) from public.pantry_items) <> 151 then raise exception 'Partial deduction'; end if;
end $$;
update public.pantry_items set quantity=100 where pantry_item_id='30000000-0000-0000-0000-000000000001';

-- Force failure after deletion but during update; the transaction must restore the deleted lot.
reset role;
create function pg_temp.reject_meal_update() returns trigger language plpgsql as $$
begin raise exception 'Simulated write failure'; end $$;
create trigger meal_write_failure before update on public.pantry_items
  for each row execute function pg_temp.reject_meal_update();
set local role authenticated;
select pg_temp.expect_meal_error($q$select public.commit_pantry_meal(before_items,after_items) from meal_snapshots$q$);
do $$ begin
  if (select count(*) from public.pantry_items) <> 2 or
     (select sum(quantity) from public.pantry_items) <> 150 then raise exception 'Rollback failed'; end if;
end $$;
reset role;
drop trigger meal_write_failure on public.pantry_items;
set local role authenticated;
select public.commit_pantry_meal(before_items,after_items) from meal_snapshots;
do $$ begin
  if (select count(*) from public.pantry_items) <> 1 or
     (select sum(quantity) from public.pantry_items) <> 70 then raise exception 'Wrong deduction'; end if;
end $$;
-- A repeated request cannot deduct twice.
select pg_temp.expect_meal_error($q$select public.commit_pantry_meal(before_items,after_items) from meal_snapshots$q$);
select set_config('request.jwt.claim.sub','20000000-0000-0000-0000-000000000002',true);
select pg_temp.expect_meal_error($q$select public.commit_pantry_meal(before_items,after_items) from meal_snapshots$q$);
do $$ begin
  if (select sum(quantity) from public.pantry_items) <> 200 then raise exception 'Other owner changed'; end if;
end $$;
-- A meal that uses every remaining lot leaves the owner's pantry empty.
select set_config('request.jwt.claim.sub','20000000-0000-0000-0000-000000000001',true);
select public.commit_pantry_meal((select jsonb_agg(jsonb_build_object(
  'pantry_item_id',pantry_item_id,'ingredient_id',ingredient_id,'quantity',quantity,
  'unit',unit,'expiration_date',expiration_date)) from public.pantry_items), '[]');
do $$ begin
  if exists (select 1 from public.pantry_items) then raise exception 'Whole-pantry meal left stock'; end if;
end $$;
reset role;
set local role anon;
select pg_temp.expect_meal_error($q$select public.commit_pantry_meal('[]','[]')$q$);
rollback;
