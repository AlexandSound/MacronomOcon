begin;

-- Compare-and-swap the User aggregate's planned deduction in one transaction.
-- Invoker security preserves RLS; identity is never accepted from the client.
create function public.commit_pantry_meal(expected_items jsonb, remaining_items jsonb)
returns setof public.pantry_items
language plpgsql security invoker
set search_path = ''
as $$
declare
  owner_id uuid := auth.uid();
  item record;
  expected record;
  current_count integer;
begin
  if owner_id is null then raise exception 'Authentication required'; end if;
  if jsonb_typeof(expected_items) is distinct from 'array'
     or jsonb_typeof(remaining_items) is distinct from 'array'
     or jsonb_array_length(expected_items) = 0 then
    raise exception 'Invalid inventory snapshot';
  end if;

  -- Deterministic row locks serialize concurrent deductions. Any conflict aborts all writes.
  perform pantry_item_id from public.pantry_items
    where user_id = owner_id order by pantry_item_id for update;
  select count(*) into current_count from public.pantry_items where user_id = owner_id;
  if current_count <> jsonb_array_length(expected_items) then
    raise exception 'Inventory changed; refresh and retry';
  end if;
  if (select count(distinct (value->>'pantry_item_id')::uuid) from jsonb_array_elements(expected_items))
       <> jsonb_array_length(expected_items)
     or (select count(distinct (value->>'pantry_item_id')::uuid) from jsonb_array_elements(remaining_items))
       <> jsonb_array_length(remaining_items) then
    raise exception 'Duplicate inventory IDs';
  end if;

  for expected in select * from jsonb_to_recordset(expected_items) as x(
    pantry_item_id uuid, ingredient_id text, quantity numeric, unit text, expiration_date date
  ) loop
    if not exists (
      select 1 from public.pantry_items p where p.user_id = owner_id
        and p.pantry_item_id = expected.pantry_item_id
        and p.ingredient_id = expected.ingredient_id and p.quantity = expected.quantity
        and p.unit = expected.unit and p.expiration_date = expected.expiration_date
    ) then raise exception 'Inventory changed; refresh and retry'; end if;
  end loop;

  -- This endpoint can only deduct: no new IDs, quantity increases, or metadata edits.
  for item in select * from jsonb_to_recordset(remaining_items) as x(
    pantry_item_id uuid, ingredient_id text, quantity numeric, unit text, expiration_date date
  ) loop
    if not exists (
      select 1 from public.pantry_items p where p.user_id = owner_id
        and p.pantry_item_id = item.pantry_item_id
        and p.ingredient_id = item.ingredient_id and p.unit = item.unit
        and p.expiration_date = item.expiration_date
        and item.quantity > 0 and item.quantity <= p.quantity
    ) then raise exception 'Invalid pantry deduction'; end if;
  end loop;

  delete from public.pantry_items p where p.user_id = owner_id
    and exists (select 1 from jsonb_array_elements(expected_items) e
                where (e->>'pantry_item_id')::uuid = p.pantry_item_id)
    and not exists (select 1 from jsonb_array_elements(remaining_items) r
                    where (r->>'pantry_item_id')::uuid = p.pantry_item_id);
  update public.pantry_items p set quantity = r.quantity
    from jsonb_to_recordset(remaining_items) as r(pantry_item_id uuid, quantity numeric)
    where p.user_id = owner_id and p.pantry_item_id = r.pantry_item_id;
  return query select * from public.pantry_items where user_id = owner_id order by pantry_item_id;
end;
$$;
revoke all on function public.commit_pantry_meal(jsonb, jsonb) from public, anon;
grant execute on function public.commit_pantry_meal(jsonb, jsonb) to authenticated;
commit;
