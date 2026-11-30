create role anon;
create role authenticated;
create schema auth;
create table auth.users(id uuid primary key);
create function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('test.uid',true),'')::uuid $$;
\ir ../supabase/Zabalto.sql
insert into auth.users values ('00000000-0000-0000-0000-000000000001'),('00000000-0000-0000-0000-000000000002');
insert into public.z_team(id,name,admin,rate) values('00000000-0000-0000-0000-000000000001','Správce',true,0),('00000000-0000-0000-0000-000000000002','Pracovník',false,9);
set role authenticated;
set test.uid='00000000-0000-0000-0000-000000000002';
do $$
declare lst jsonb; oid text; body jsonb;
begin
 perform z_api('labels'); lst:=z_api('home')->'orders'; assert jsonb_array_length(lst)=20; oid:=lst->0->>'id';
 body:=jsonb_build_object('id',oid,'rev',0,'info','{}'::jsonb,'state','Přiřazeno'); perform z_api('save',body);
 begin perform z_api('save',body); raise exception 'stale write accepted'; exception when raise_exception then if sqlerrm not like 'Objednávka se změnila%' then raise; end if; end;
 perform z_api('save',jsonb_build_object('id',oid,'rev',1,'info',jsonb_build_object('foto','data:image/jpeg;base64,abcd'),'state','Zabaleno'));
 begin perform z_api('team');raise exception 'admin bypass';exception when raise_exception then if sqlerrm<>'Operace není dostupná.' then raise;end if;end;
end $$;
set test.uid='00000000-0000-0000-0000-000000000001';
do $$
declare w jsonb; a jsonb:=jsonb_build_object('worker','00000000-0000-0000-0000-000000000002','request',gen_random_uuid(),'amount',-2,'reason','Oprava');
begin perform z_api('adjust',a);perform z_api('adjust',a);select value into w from jsonb_array_elements(z_api('team')) where value->>'name'='Pracovník';assert (w->>'total')::numeric=7;assert jsonb_array_length(w->'completed')=1;end $$;
