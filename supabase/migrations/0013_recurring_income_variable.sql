-- 0013: recurring income with a variable amount.
--
-- Some income varies per period (freelance, commissions, bonuses). When
-- is_amount_variable = true, the app prompts for the actual amount on each
-- "Terima". The default amount still serves as an estimate for projections.

alter table public.recurring_incomes
  add column if not exists is_amount_variable boolean not null default false;

-- create_recurring_income: signature gains p_is_amount_variable -> drop first.
drop function if exists public.create_recurring_income(
  text, numeric, uuid, uuid, public.sys_frequency, date, date
);

create or replace function public.create_recurring_income(
  p_name text, p_amount numeric, p_account_id uuid, p_category_id uuid default null,
  p_frequency public.sys_frequency default 'monthly', p_start_date date default null,
  p_end_date date default null, p_is_amount_variable boolean default false
) returns public.recurring_incomes
language plpgsql security definer set search_path = public as $$
declare
  v_org uuid;
  v_row public.recurring_incomes;
begin
  if p_amount is null or p_amount <= 0 then
    raise exception 'Nominal harus > 0';
  end if;
  if p_account_id is null then
    raise exception 'Pilih akun';
  end if;
  select organization_id into v_org from public.accounts
    where id = p_account_id and deleted_at is null;
  if v_org is null then
    raise exception 'Akun tidak ditemukan';
  end if;
  if public.org_role(v_org) not in ('owner','admin') then
    raise exception 'Hanya owner/admin';
  end if;

  insert into public.recurring_incomes
    (organization_id, name, amount, account_id, category_id, frequency,
     start_date, next_due_date, end_date, is_amount_variable)
  values
    (v_org, p_name, p_amount, p_account_id, p_category_id, p_frequency,
     coalesce(p_start_date, current_date), coalesce(p_start_date, current_date),
     p_end_date, p_is_amount_variable)
  returning * into v_row;
  return v_row;
end;
$$;

grant execute on function public.create_recurring_income(
  text, numeric, uuid, uuid, public.sys_frequency, date, date, boolean
) to authenticated;


-- receive_recurring_income: optional actual amount (for variable income).
drop function if exists public.receive_recurring_income(uuid);

create or replace function public.receive_recurring_income(p_id uuid, p_amount numeric default null)
returns void
language plpgsql security definer set search_path = public as $$
declare
  r record;
  v_org uuid;
  v_new date;
  v_amt numeric;
begin
  select * into r from public.recurring_incomes where id = p_id;
  if not found then
    raise exception 'Pendapatan tidak ditemukan';
  end if;
  v_org := r.organization_id;
  if public.org_role(v_org) not in ('owner','admin','member') then
    raise exception 'Tidak diizinkan';
  end if;

  -- Use the caller-provided amount when given (variable income), else the default.
  v_amt := coalesce(p_amount, r.amount);
  if v_amt is null or v_amt <= 0 then
    raise exception 'Nominal harus > 0';
  end if;

  insert into public.transactions
    (organization_id, account_id, type, amount, category_id, description,
     transaction_date, created_by, source, source_ref)
  values
    (v_org, r.account_id, 'income'::public.sys_tx_type, v_amt, r.category_id,
     'Pendapatan: ' || r.name, current_date, auth.uid(),
     'recurring'::public.sys_tx_source, 'income:' || r.id);

  if r.frequency = 'once' or r.is_active = false then
    update public.recurring_incomes set is_active = false, last_received_at = now() where id = p_id;
  else
    v_new := public.income_next_due(r.frequency, r.next_due_date);
    if r.end_date is not null and v_new > r.end_date then
      update public.recurring_incomes
        set is_active = false, last_received_at = now(), next_due_date = v_new where id = p_id;
    else
      update public.recurring_incomes
        set next_due_date = v_new, last_received_at = now() where id = p_id;
    end if;
  end if;
end;
$$;

grant execute on function public.receive_recurring_income(uuid, numeric) to authenticated;
