begin;

create table if not exists public.shared_recipes (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  recipe_id text not null check (length(trim(recipe_id)) > 0),
  created_at timestamptz not null default now()
);

alter table public.shared_recipes enable row level security;

create policy authenticated_shared_recipes_insert on public.shared_recipes
  for insert to authenticated with check ((select auth.uid()) = user_id);

create policy authenticated_shared_recipes_select on public.shared_recipes
  for select to authenticated using ((select auth.uid()) = user_id);

grant select, insert on public.shared_recipes to authenticated;

commit;
