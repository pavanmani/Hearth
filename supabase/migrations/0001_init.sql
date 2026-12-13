-- Hearth schema. Run once in Supabase: SQL Editor > New query > paste > Run.
-- Every table is private to the signed-in user via Row Level Security.

create table public.profiles (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null unique default auth.uid() references auth.users on delete cascade,
  protein_target_g int not null default 25,
  no_repeat_days int not null default 10,
  egg_weekdays int[] not null default '{}',
  created_at timestamptz not null default now()
);

create table public.recipes (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  name text not null,
  role text not null default 'main' check (role in ('main', 'side')),
  diet text not null default 'veg' check (diet in ('veg', 'egg')),
  category text not null default 'curry',
  protein_g int not null default 0,
  status text not null default 'regular' check (status in ('favourite', 'regular', 'want_to_try')),
  source_url text,
  notes text,
  created_at timestamptz not null default now()
);

create table public.day_settings (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  date date not null,
  is_egg_day boolean not null default false,
  unique (user_id, date)
);

create table public.meal_plans (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  date date not null,
  slot text not null default 'lunch',
  main_recipe_id uuid references public.recipes on delete set null,
  side_recipe_ids uuid[] not null default '{}',
  unique (user_id, date, slot)
);

create table public.activities (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  name text not null,
  kind text not null default 'checkbox' check (kind in ('checkbox', 'timed')),
  target_minutes int,
  weekdays int[] not null default '{0,1,2,3,4,5,6}',
  color text not null default '#1f4d3a',
  active boolean not null default true,
  sort_order int not null default 0,
  created_at timestamptz not null default now()
);

create table public.activity_logs (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  activity_id uuid not null references public.activities on delete cascade,
  date date not null,
  done boolean not null default false,
  minutes int not null default 0,
  unique (user_id, activity_id, date)
);

create table public.notes (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  title text not null,
  body text,
  due_date date,
  due_time time,
  done boolean not null default false,
  pinned boolean not null default false,
  created_at timestamptz not null default now()
);

do $$
declare t text;
begin
  foreach t in array array['profiles','recipes','day_settings','meal_plans','activities','activity_logs','notes'] loop
    execute format('alter table public.%I enable row level security', t);
    execute format(
      'create policy "own rows" on public.%I for all to authenticated
         using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id)', t);
    execute format('create index on public.%I (user_id)', t);
  end loop;
end $$;
