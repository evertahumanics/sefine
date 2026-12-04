-- =========================================================================
-- 0016_update_bill.sql — edit an existing bill (whole series)
-- =========================================================================
-- Editing a bill updates the single source row; every projected occurrence
-- shown on the Keuangan page is derived from that row, so the whole series
-- changes at once (e.g. shortening end_date removes future occurrences).

create or replace function public.update_bill(
  p_bill uuid,
  p_name text, p_amount numeric, p_account_id uuid, p_category_id uuid,
  p_frequency public.sys_frequency, p_next_due_date date, p_end_date date
) returns public.bills language plpgsql security definer set search_path = public as $$
declare v_org uuid; v_row public.bills;
begin
  if p_amount is null or p_amount <= 0 then raise exception 'Nominal harus > 0'; end if;
  if p_name is null or p_name = '' then raise exception 'Nama tagihan wajib diisi'; end if;
  select organization_id into v_org from public.bills where id = p_bill;
  if v_org is null then raise exception 'Tagihan tidak ditemukan'; end if;
  if public.org_role(v_org) not in ('owner','admin') then raise exception 'Hanya owner/admin'; end if;
  if p_account_id is not null then
    if not exists (
      select 1 from public.accounts
      where id = p_account_id and deleted_at is null and organization_id = v_org
    ) then raise exception 'Akun tidak ditemukan'; end if;
  end if;

  update public.bills set
    name = p_name,
    amount = p_amount,
    account_id = p_account_id,
    category_id = p_category_id,
    frequency = p_frequency,
    next_due_date = coalesce(p_next_due_date, next_due_date),
    end_date = p_end_date,
    updated_at = now()
  where id = p_bill
  returning * into v_row;
  return v_row;
end; $$;

grant execute on function public.update_bill(uuid, text, numeric, uuid, uuid, public.sys_frequency, date, date) to authenticated;
