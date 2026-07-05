-- =========================================================================
-- 0015_passcode.sql — app-lock PIN (6 digit) stored per profile
-- =========================================================================
-- A UX deterrent lock: the user is already authenticated (session cookie),
-- so this gates the UI on app open, not a cryptographic boundary. The PIN
-- hash is stored server-side so it syncs across devices and can't be cleared
-- by wiping browser storage. Recovery uses passcode_reset_at + a fresh sign-in
-- (proves email ownership) — see lib/session.ts consumePasscodeReset.

alter table public.profiles
  add column if not exists passcode_hash text,            -- null = no passcode
  add column if not exists passcode_reset_at timestamptz; -- recovery window

-- Set / change / clear the caller's PIN (owner of the row only).
create or replace function public.set_passcode(p_passcode text)
returns void language plpgsql security definer set search_path = public, extensions as $$
declare v_uid uuid := auth.uid();
begin
  if v_uid is null then
    raise exception 'Wajib login';
  end if;
  if p_passcode is null or p_passcode = '' then
    -- clear (disable)
    update public.profiles
      set passcode_hash = null, passcode_reset_at = null
      where id = v_uid;
  elsif p_passcode !~ '^\d{6}$' then
    raise exception 'PIN harus 6 digit angka';
  else
    update public.profiles
      set passcode_hash = crypt(p_passcode, gen_salt('bf', 8)), passcode_reset_at = null
      where id = v_uid;
  end if;
end; $$;

-- Verify a PIN against the stored hash. Returns false (never null) for
-- no-row / no-hash / mismatch.
create or replace function public.verify_passcode(p_passcode text) returns boolean
language sql security definer set search_path = public, extensions as $$
  select coalesce(
    (select passcode_hash is not null
            and crypt(p_passcode, passcode_hash) = passcode_hash
     from public.profiles where id = auth.uid()),
    false
  );
$$;

-- Mark a reset request (timestamp). A fresh sign-in within the recovery
-- window authorises clearing the PIN — see consumePasscodeReset.
create or replace function public.request_passcode_reset() returns void
language plpgsql security definer set search_path = public, extensions as $$
begin
  if auth.uid() is null then
    raise exception 'Wajib login';
  end if;
  update public.profiles set passcode_reset_at = now() where id = auth.uid();
end; $$;

grant execute on function public.set_passcode(text) to authenticated;
grant execute on function public.verify_passcode(text) to authenticated;
grant execute on function public.request_passcode_reset() to authenticated;
