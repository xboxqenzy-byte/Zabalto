begin;
create table if not exists public.z_team (
 id uuid primary key references auth.users(id), name text not null, admin boolean not null default false,
 rate numeric(12,2) not null default 0 check(rate>=0)
);
create table if not exists public.z_orders (
 id text primary key, state text not null default 'Volné', owner_id uuid references public.z_team,
 packed_by uuid references public.z_team, packed_at timestamptz, fee numeric(12,2) not null default 0,
 info jsonb not null default '{}', rev integer not null default 0, created_at timestamptz not null default now()
);
create table if not exists public.z_adjustments (
 id uuid primary key, worker uuid not null references public.z_team, author uuid not null references public.z_team,
 amount numeric(12,2) not null, reason text not null, created_at timestamptz not null default now()
);
alter table public.z_team enable row level security;
alter table public.z_orders enable row level security;
alter table public.z_adjustments enable row level security;
revoke all on public.z_team,public.z_orders,public.z_adjustments from public,anon,authenticated;

create or replace function public.z_api(op text, args jsonb default '{}')
returns jsonb language plpgsql security definer set search_path='' as $$
declare me public.z_team; o public.z_orders; target uuid; val numeric(12,2); k text;
begin
 select * into me from public.z_team where id=auth.uid();
 if me.id is null then raise exception 'Účet nemá přístup k Zabalto.'; end if;
 if op='home' then
  return jsonb_build_object('me',to_jsonb(me),'orders',coalesce((select jsonb_agg(jsonb_build_object('id',id,'state',state,'owner',owner_id) order by created_at desc,id) from public.z_orders where me.admin or owner_id=me.id or owner_id is null),'[]'::jsonb));
 elsif op='labels' then
  for i in 1..20 loop
   insert into public.z_orders(id) values('NK-'||upper(substr(replace(gen_random_uuid()::text,'-',''),1,16)));
  end loop;
 elsif op in ('get','save') then
  select * into o from public.z_orders where id=args->>'id' for update;
  if o.id is null or (not me.admin and o.owner_id is not null and o.owner_id<>me.id) then raise exception 'Objednávka není dostupná.'; end if;
  if op='get' then return to_jsonb(o); end if;
  if o.rev is distinct from (args->>'rev')::int then raise exception 'Objednávka se změnila. Otevři ji znovu.'; end if;
  k:=args->>'state';
  if k is null or k not in ('Přiřazeno','Zabaleno','Expedováno') or o.state='Expedováno'
    or (o.state='Volné' and k<>'Přiřazeno') or (o.state='Přiřazeno' and k='Expedováno')
    or (o.state='Zabaleno' and k<>'Expedováno') then raise exception 'Neplatná změna stavu.'; end if;
  if jsonb_typeof(args->'info') is distinct from 'object' or octet_length((args->'info')::text)>600000 then raise exception 'Neplatná data objednávky.'; end if;
  if k='Zabaleno' and coalesce(args->'info'->>'foto','') not like 'data:image/jpeg;base64,%' then raise exception 'Nejdřív vyfoť obsah.'; end if;
  update public.z_orders set owner_id=coalesce(owner_id,me.id),state=k,info=case when o.state='Zabaleno' then o.info else args->'info' end,
    packed_by=case when k='Zabaleno' then me.id else o.packed_by end,
    packed_at=case when k='Zabaleno' then now() else o.packed_at end,
    fee=case when k='Zabaleno' then me.rate else o.fee end, rev=rev+1 where id=o.id returning * into o;
  return to_jsonb(o);
 elsif op='team' and me.admin then
  return (select jsonb_agg(to_jsonb(t)||jsonb_build_object(
   'completed',coalesce((select jsonb_agg(jsonb_build_object('id',id,'at',packed_at) order by packed_at desc) from public.z_orders where packed_by=t.id),'[]'::jsonb),
   'adjustments',coalesce((select jsonb_agg(jsonb_build_object('amount',amount,'reason',reason,'at',created_at) order by created_at desc) from public.z_adjustments where worker=t.id),'[]'::jsonb),
   'total',coalesce((select sum(fee) from public.z_orders where packed_by=t.id),0)+coalesce((select sum(amount) from public.z_adjustments where worker=t.id),0)
  ) order by t.name) from public.z_team t);
 elsif op in ('rate','adjust') and me.admin then
  target:=(args->>'worker')::uuid; val:=(args->>'amount')::numeric;
  if op='rate' then update public.z_team set rate=val where id=target;
  else
   if length(trim(coalesce(args->>'reason','')))=0 then raise exception 'Vyplň důvod.'; end if;
   insert into public.z_adjustments values((args->>'request')::uuid,target,me.id,val,args->>'reason',now()) on conflict(id) do nothing;
  end if;
 else raise exception 'Operace není dostupná.'; end if;
 return '{}'::jsonb;
end; $$;
revoke all on function public.z_api(text,jsonb) from public,anon;
grant execute on function public.z_api(text,jsonb) to authenticated;
commit;
