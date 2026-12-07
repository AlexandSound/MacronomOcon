begin;

-- Optional fields edited by the Android custom recipe form (SRS 3.1.24/3.1.25).
alter table public.custom_recipes
  add column servings integer check (servings is null or servings between 1 and 100),
  add column image_url text check (
    image_url is null or (length(image_url) <= 2048 and image_url ~* '^https://')
  );

-- Comments, bookmarks and share records reference recipes by text ID because provider
-- recipes have no local row, so a foreign key with ON DELETE CASCADE is not possible.
-- This trigger gives custom recipes the same composition: deleting the recipe (by its
-- owner under the existing own_custom_recipes RLS policy, or through account deletion)
-- also deletes every comment on it, including other users' comments, which the owner
-- could not delete directly. comment_likes cascade from comments.
create function public.delete_custom_recipe_references()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  delete from public.comments where recipe_id = old.recipe_id::text;
  delete from public.recipe_bookmarks where recipe_id = old.recipe_id::text;
  delete from public.shared_recipes where recipe_id = old.recipe_id::text;
  return old;
end;
$$;
revoke all on function public.delete_custom_recipe_references() from public, anon, authenticated;
create trigger delete_custom_recipe_references after delete on public.custom_recipes
  for each row execute function public.delete_custom_recipe_references();

commit;
