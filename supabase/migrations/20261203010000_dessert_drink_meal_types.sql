begin;

-- Custom recipes can now be Dessert or Drink, matching the Android MealType enum.
alter table public.custom_recipes
  drop constraint if exists custom_recipes_meal_type_check,
  add constraint custom_recipes_meal_type_check
    check (meal_type in ('BREAKFAST', 'LUNCH', 'DINNER', 'SNACK', 'DESSERT', 'DRINK'));

commit;
