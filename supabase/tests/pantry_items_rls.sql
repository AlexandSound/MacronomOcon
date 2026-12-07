-- SRS 3.1.6 Add Pantry Item Using Camera: the confirmed item is stored for its owner only.
-- Run on a disposable Supabase database after migrations, as postgres:
-- psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f supabase/tests/pantry_items_rls.sql
-- No pgTAP dependency. All fixtures are rolled back even after success.
begin;

create function pg_temp.expect_error(statement text, expected text)
returns void language plpgsql as $$
begin
  begin execute statement;
  exception when others then
    if sqlstate <> expected then
      raise exception 'Expected SQLSTATE % but got % (%)', expected, sqlstate, sqlerrm;
    end if;
    return;
  end;
  raise exception 'Expected failure %: %', expected, statement;
end;
$$;

insert into auth.users (id, email) values
  ('60000000-0000-0000-0000-000000000001', 'scanner@example.test'),
  ('60000000-0000-0000-0000-000000000002', 'other@example.test');

set local role authenticated;
select set_config('request.jwt.claim.sub', '60000000-0000-0000-0000-000000000001', true);
-- The app's upsert: user_id comes from auth.uid(), the scanned barcode is kept.
insert into public.pantry_items(pantry_item_id, ingredient_id, name, barcode, quantity, unit, expiration_date)
values ('70000000-0000-0000-0000-000000000001', '20040', 'brown rice', '012345678905', 100, 'g', '2026-12-13')
on conflict (pantry_item_id) do update set quantity = excluded.quantity;
-- Items added by search have no barcode.
insert into public.pantry_items(ingredient_id, name, barcode, quantity, unit, expiration_date)
values ('9003', 'apple', '', 3, 'pieces', '2026-12-10');
select pg_temp.expect_error($q$
  insert into public.pantry_items(ingredient_id, name, barcode, quantity, unit, expiration_date)
  values ('x', 'Bad', 'abc', 1, 'g', '2026-12-10')
$q$, '23514');
select pg_temp.expect_error($q$
  insert into public.pantry_items(ingredient_id, name, barcode, quantity, unit, expiration_date)
  values ('x', 'Short', '123', 1, 'g', '2026-12-10')
$q$, '23514');
select pg_temp.expect_error($q$
  insert into public.pantry_items(user_id, ingredient_id, name, quantity, unit, expiration_date)
  values ('60000000-0000-0000-0000-000000000002', 'x', 'Forged', 1, 'g', '2026-12-10')
$q$, '42501');
reset role;
do $$
begin
  if (select count(*) from public.pantry_items
      where user_id = '60000000-0000-0000-0000-000000000001') <> 2 then
    raise exception 'Scanned and searched items must both be stored for the owner';
  end if;
  if (select barcode from public.pantry_items
      where pantry_item_id = '70000000-0000-0000-0000-000000000001') <> '012345678905' then
    raise exception 'Barcode was not persisted';
  end if;
end;
$$;

-- Another user cannot read, change or delete the owner's stock.
set local role authenticated;
select set_config('request.jwt.claim.sub', '60000000-0000-0000-0000-000000000002', true);
do $$
begin
  if exists (select 1 from public.pantry_items) then
    raise exception 'Another user can see the pantry';
  end if;
end;
$$;
update public.pantry_items set quantity = 0;
delete from public.pantry_items;
reset role;
do $$
begin
  if (select sum(quantity) from public.pantry_items
      where user_id = '60000000-0000-0000-0000-000000000001') <> 103 then
    raise exception 'Another user changed the pantry';
  end if;
end;
$$;

rollback;
