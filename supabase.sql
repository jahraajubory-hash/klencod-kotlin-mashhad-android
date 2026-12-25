create table public.config (
  id int primary key default 1 check (id = 1),
  host text not null, username text not null, password text not null
);
alter table public.config enable row level security;
grant select, insert on public.config to anon;
create policy "read" on public.config for select to anon using (true);
create policy "first insert" on public.config for insert to anon with check (true);
