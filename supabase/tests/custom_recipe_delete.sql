-- Run on a disposable Supabase database after migrations, as postgres:
-- psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f supabase/tests/custom_recipe_delete.sql
-- No pgTAP dependency. All fixtures are rolled back even after success.
begin;

insert into auth.users (id, email) values
  ('30000000-0000-0000-0000-000000000001', 'recipe-owner@example.test'),
  ('30000000-0000-0000-0000-000000000002', 'recipe-reader@example.test');
insert into public.custom_recipes(recipe_id, user_id, title, instructions, servings, image_url)
values (
  '40000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000001',
  'Owner soup', '{Stir}', 2, 'https://example.test/soup.jpg'
);

-- Another user's comment and like on the owner's recipe, plus an unrelated comment.
set local role authenticated;
select set_config('request.jwt.claim.sub', '30000000-0000-0000-0000-000000000002', true);
insert into public.comments(recipe_id, text)
values ('40000000-0000-0000-0000-000000000001', 'Reader tip'), ('716429', 'Keep me');
insert into public.recipe_bookmarks(recipe_id, favorite)
values ('40000000-0000-0000-0000-000000000001', true);

-- A non-owner cannot see or delete the recipe; RLS filters the delete to zero rows.
delete from public.custom_recipes where recipe_id = '40000000-0000-0000-0000-000000000001';
reset role;
do $$
begin
  if not exists (select 1 from public.custom_recipes
                 where recipe_id = '40000000-0000-0000-0000-000000000001')
     or not exists (select 1 from public.comments
                    where recipe_id = '40000000-0000-0000-0000-000000000001') then
    raise exception 'Non-owner deleted the recipe or its comments';
  end if;
end;
$$;

set local role authenticated;
select set_config('request.jwt.claim.sub', '30000000-0000-0000-0000-000000000001', true);
insert into public.comment_likes(comment_id)
select comment_id from public.comments where recipe_id = '40000000-0000-0000-0000-000000000001';
delete from public.custom_recipes where recipe_id = '40000000-0000-0000-0000-000000000001';
reset role;
do $$
begin
  if exists (select 1 from public.custom_recipes
             where recipe_id = '40000000-0000-0000-0000-000000000001')
     or exists (select 1 from public.comments
                where recipe_id = '40000000-0000-0000-0000-000000000001')
     or exists (select 1 from public.comment_likes
                where user_id = '30000000-0000-0000-0000-000000000001')
     or exists (select 1 from public.recipe_bookmarks
                where recipe_id = '40000000-0000-0000-0000-000000000001') then
    raise exception 'Owner delete must remove comments, likes and bookmarks';
  end if;
  if (select count(*) from public.comments where recipe_id = '716429') <> 1 then
    raise exception 'Unrelated comments must survive';
  end if;
end;
$$;

-- Field checks.
do $$
begin
  begin
    insert into public.custom_recipes(user_id, title, servings)
    values ('30000000-0000-0000-0000-000000000001', 'Bad servings', 0);
    raise exception 'servings = 0 was accepted';
  exception when check_violation then null;
  end;
  begin
    insert into public.custom_recipes(user_id, title, image_url)
    values ('30000000-0000-0000-0000-000000000001', 'Bad image', 'http://example.test/a.jpg');
    raise exception 'A non-https image_url was accepted';
  exception when check_violation then null;
  end;
end;
$$;

-- Account deletion cascades to custom_recipes, so the trigger runs alongside the
-- comments.user_id cascade. Both must succeed together and leave nothing behind.
insert into public.custom_recipes(recipe_id, user_id, title, instructions)
values (
  '40000000-0000-0000-0000-000000000002', '30000000-0000-0000-0000-000000000001',
  'Owner stew', '{Simmer}'
);
insert into public.comments(recipe_id, user_id, text) values
  ('40000000-0000-0000-0000-000000000002', '30000000-0000-0000-0000-000000000001', 'Own note'),
  ('40000000-0000-0000-0000-000000000002', '30000000-0000-0000-0000-000000000002', 'Reader note');
delete from auth.users where id = '30000000-0000-0000-0000-000000000001';
do $$
begin
  if exists (select 1 from public.custom_recipes
             where recipe_id = '40000000-0000-0000-0000-000000000002')
     or exists (select 1 from public.comments
                where recipe_id = '40000000-0000-0000-0000-000000000002') then
    raise exception 'Account deletion must remove the recipe and every comment on it';
  end if;
  if (select count(*) from public.comments where recipe_id = '716429') <> 1 then
    raise exception 'Account deletion must keep other users'' unrelated comments';
  end if;
end;
$$;

-- Clients cannot call the trigger function directly.
do $$
begin
  if has_function_privilege('authenticated', 'public.delete_custom_recipe_references()', 'execute') then
    raise exception 'authenticated must not execute the trigger function';
  end if;
end;
$$;
rollback;
