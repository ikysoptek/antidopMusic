-- Antidop Musik: tabel akun + fungsi daftar/login. Jalankan di Supabase SQL Editor.
create extension if not exists pgcrypto;

create table if not exists public.antidop_users (
  id            uuid primary key default gen_random_uuid(),
  identifier    text not null unique,          -- nama/email (huruf kecil)
  display_name  text not null,
  password_hash text not null,                 -- SHA-256 dari sisi aplikasi
  is_developer  boolean not null default false,
  created_at    timestamptz not null default now(),
  last_login_at timestamptz
);

-- Tabel tertutup untuk anon; akses hanya lewat fungsi di bawah.
alter table public.antidop_users enable row level security;
revoke all on public.antidop_users from anon, authenticated;

create or replace function public.antidop_auth(
  p_identifier text, p_display_name text, p_hash text
) returns json
language plpgsql security definer set search_path = public
as $$
declare u public.antidop_users;
begin
  select * into u from public.antidop_users where identifier = lower(p_identifier);
  if not found then
    insert into public.antidop_users(identifier, display_name, password_hash, is_developer)
    values (lower(p_identifier), p_display_name, p_hash,
            lower(p_identifier) = 'ikyvortex12@gmail.com')
    returning * into u;
    return json_build_object('status','registered','display_name',u.display_name,'is_developer',u.is_developer);
  end if;
  if u.password_hash <> p_hash then
    return json_build_object('status','wrong_password');
  end if;
  update public.antidop_users set last_login_at = now() where id = u.id;
  return json_build_object('status','login','display_name',u.display_name,'is_developer',u.is_developer);
end $$;

grant execute on function public.antidop_auth(text,text,text) to anon, authenticated;
