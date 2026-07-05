-- =========================================================================
-- 0014_wa_provider.sql — multi-provider WhatsApp config (Fonnte / Meta).
-- The WhatsApp gateway token + provider-specific settings live in the DB
-- (encrypted token) so the super admin can switch/edit them without touching
-- Edge Function env vars. Mirrors platform_ai_config (migration 0007/0008).
--
-- config jsonb shape:
--   meta   : { phone_number_id, app_secret, verify_token }
--   fonnte : { device?, webhook_secret }   -- webhook_secret validates ?k= on inbound
-- =========================================================================

do $$ begin
  create type public.sys_wa_provider as enum ('meta','fonnte');
exception when duplicate_object then null; end $$;

-- platform WhatsApp config (singleton, super admin managed)
create table if not exists public.platform_wa_config (
  id smallint primary key default 1 check (id = 1),
  provider public.sys_wa_provider not null default 'fonnte',
  token_encrypted bytea,                       -- Fonnte device token / Meta access token
  config jsonb not null default '{}'::jsonb,   -- provider-specific non-secret fields (+ secrets below)
  is_active boolean not null default true,
  updated_at timestamptz not null default now()
);
insert into public.platform_wa_config (id) values (1) on conflict (id) do nothing;
drop trigger if exists trg_pwac_updated_at on public.platform_wa_config;
create trigger trg_pwac_updated_at before update on public.platform_wa_config
  for each row execute function public.set_updated_at();

-- =========================================================================
-- RPCs
-- =========================================================================

-- super admin write. p_token blank => keep the existing token (editing other fields).
create or replace function public.set_platform_wa_config(
  p_provider public.sys_wa_provider,
  p_token text default null,
  p_config jsonb default '{}'::jsonb
) returns void language plpgsql security definer set search_path = public, extensions as $$
declare v_pass text; v_existing bytea; v_cfg jsonb;
begin
  if not public.is_super_admin() then raise exception 'Hanya super admin yang dapat mengonfigurasi WhatsApp'; end if;
  v_pass := public.ai_encryption_passphrase();
  if v_pass is null then
    raise exception 'Vault belum dikonfigurasi. Jalankan: select vault.create_secret(''<passphrase>'', ''sefine_ai_key'');';
  end if;
  select token_encrypted, config into v_existing, v_cfg from public.platform_wa_config where id = 1;
  if coalesce(p_token, '') = '' and v_existing is null then
    raise exception 'Token wajib diisi saat pengaturan pertama';
  end if;
  -- blank secrets in p_config fall back to the previously stored value (blank-to-keep UX)
  if v_cfg is null then v_cfg := '{}'::jsonb; end if;
  if coalesce(p_config->>'app_secret','') = '' and v_cfg ? 'app_secret' then
    p_config := jsonb_set(p_config, '{app_secret}', v_cfg->'app_secret');
  end if;
  if coalesce(p_config->>'webhook_secret','') = '' and v_cfg ? 'webhook_secret' then
    p_config := jsonb_set(p_config, '{webhook_secret}', v_cfg->'webhook_secret');
  end if;

  update public.platform_wa_config set
    provider = p_provider,
    token_encrypted = case when coalesce(p_token, '') = '' then token_encrypted
                           else pgp_sym_encrypt(p_token, v_pass) end,
    config = p_config,
    updated_at = now()
  where id = 1;
end; $$;
grant execute on function public.set_platform_wa_config(public.sys_wa_provider, text, jsonb) to authenticated;

-- safe read (no token; secrets masked). super admin only.
drop function if exists public.get_platform_wa_config_safe();
create or replace function public.get_platform_wa_config_safe()
returns table (
  provider public.sys_wa_provider, has_token boolean, config jsonb
) language plpgsql stable security definer set search_path = public as $$
declare v_row record; v_cfg jsonb; v_stored jsonb;
begin
  if not public.is_super_admin() then raise exception 'Hanya super admin'; end if;
  select * into v_row from public.platform_wa_config where id = 1;
  v_stored := coalesce(v_row.config, '{}'::jsonb);
  v_cfg := v_stored - 'app_secret' - 'webhook_secret';   -- never ship secrets to the browser
  v_cfg := v_cfg || jsonb_build_object(
    'has_app_secret',     coalesce((v_stored->>'app_secret'), '') <> '',
    'has_webhook_secret', coalesce((v_stored->>'webhook_secret'), '') <> ''
  );
  return query select v_row.provider, v_row.token_encrypted is not null, v_cfg;
end; $$;
grant execute on function public.get_platform_wa_config_safe() to authenticated;

-- decrypt token (service role only — Edge Functions)
create or replace function public.decrypt_platform_wa_token()
returns text language plpgsql stable security definer set search_path = public, extensions as $$
declare v text;
begin
  select pgp_sym_decrypt(token_encrypted, public.ai_encryption_passphrase()) into v
  from public.platform_wa_config where id = 1;
  return v;
end; $$;
grant execute on function public.decrypt_platform_wa_token() to service_role;

-- =========================================================================
-- RLS — never expose the row directly; reads/writes go through the RPCs.
-- =========================================================================
alter table public.platform_wa_config enable row level security;
drop policy if exists "pwac no read" on public.platform_wa_config;
create policy "pwac no read" on public.platform_wa_config for select using (false);
drop policy if exists "pwac no write" on public.platform_wa_config;
create policy "pwac no write" on public.platform_wa_config for insert with check (false);
