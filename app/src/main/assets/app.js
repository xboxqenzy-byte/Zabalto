'use strict';
const main=document.querySelector('main'), notice=document.querySelector('aside');
const read=(k,d)=>JSON.parse(localStorage.getItem(k)||JSON.stringify(d));
let config=read('config',{url:'https://xisasrzslhsebnkvszvp.supabase.co',key:'sb_publishable_DtAR0H_WjTqiY6Kj9EqNEQ_kOOq99hX'}), session=read('session',null), local=!session, orders=[], me={}, order=null, team=[], page='', busy=false, timer;
const el=(tag,text,parent=main,cls='')=>{const n=document.createElement(tag);n.textContent=text;n.className=cls;parent.append(n);return n};
function say(msg){notice.textContent=msg;notice.hidden=false;clearTimeout(timer);timer=setTimeout(()=>notice.hidden=true,6500)}
async function run(fn){if(busy)return;busy=true;try{await fn()}catch(e){say(e.message||String(e))}finally{busy=false}}
function button(title,fn,cls='',parent=main){const b=el('button',title,parent,cls);b.onclick=()=>run(fn);return b}
function screen(id,title){page=id;main.replaceChildren();el('h1',title);window.scrollTo(0,0)}
function field(label,value='',type='text',parent=main){const l=el('label',label,parent),i=el(type==='area'?'textarea':'input','',l);if(type!=='area')i.type=type;i.value=value??'';return i}
function storeSession(s){session=s;local=!s;if(s)localStorage.setItem('session',JSON.stringify(s));else localStorage.removeItem('session')}
async function request(path,data,token){
 let res;try{res=await fetch(config.url+path,{method:'POST',headers:{'Content-Type':'application/json',apikey:config.key,...(token?{Authorization:'Bearer '+token}:{})},body:JSON.stringify(data)})}catch{throw Error('Připojení se nezdařilo. Zkontroluj internet a adresu projektu.')}
 const body=await res.json();if(!res.ok){const e=Error(body.message||body.msg||body.error_description||'Požadavek se nezdařil');e.status=res.status;throw e}return body;
}
async function api(op,args={}){
 if(local)return localApi(op,args);
 async function call(){return request('/rest/v1/rpc/z_api',{op,args},session.access_token)}
 try{return await call()}catch(e){if(e.status!==401)throw e}
 try{storeSession(await request('/auth/v1/token?grant_type=refresh_token',{refresh_token:session.refresh_token}))}catch(e){if(e.status===400||e.status===401){storeSession(null);settings();throw Error('Přihlas se znovu.')}throw e}return call();
}
function uuid(){return crypto.randomUUID?crypto.randomUUID():Array.from(crypto.getRandomValues(new Uint8Array(16)),v=>v.toString(16).padStart(2,'0')).join('').replace(/^(........)(....)(....)(....)(............)$/,'$1-$2-$3-$4-$5')}
function localApi(op,a){const rows=read('local-orders',{});let o=rows[a.id];
 if(op==='home')return {me:{name:'Místní evidence'},orders:Object.values(rows).reverse().map(({id,state})=>({id,state}))};
 if(op==='labels'){for(let i=0;i<20;i++){const id='NK-'+uuid().replace(/-/g,'').slice(0,16).toUpperCase();rows[id]={id,state:'Volné',info:{},rev:0}}}
 else if(!o)throw Error('Objednávka nebyla nalezena.');
 else if(op==='get')return o;
 else if(op==='save'){if(o.rev!==a.rev)throw Error('Otevři objednávku znovu.');Object.assign(o,{state:a.state,info:a.info,rev:o.rev+1})}
 localStorage.setItem('local-orders',JSON.stringify(rows));return o;
}
async function home(){const d=await api('home');orders=d.orders;me=d.me;order=null;screen('home','Objednávky');
 const row=el('div','',main,'row');for(const [title,n] of [['K balení',orders.filter(o=>o.state==='Přiřazeno').length],['Zabaleno',orders.filter(o=>o.state==='Zabaleno').length]]){const tile=el('div',title,row,'tile');el('b',String(n).padStart(2,'0'),tile)}
 button('⌗   Naskenovat štítek',startScan,'scan');el('small','Čtečku otevřeš také tlačítkem hlasitosti +.');
 button('Vygenerovat 20 volných štítků',async()=>{await api('labels');await home()});button('Tisk volných štítků',()=>Device.labels(JSON.stringify(orders.filter(o=>o.state==='Volné').map(o=>o.id))));
 if(me.admin)button('Tým a odměny',admin,'primary');el('h2','Objednávky · '+orders.length);
 if(!orders.length)el('p','Začni vygenerováním prvních štítků.');
 for(const o of orders){const b=button(o.id,()=>detail(o.id),'item');el('span',o.state,b,'tag')}
}
function settings(){order=null;screen('settings',session?'Účet':'Připojení týmu');
 if(session){el('p',session.user.email);button('Zpět na objednávky',home);button('Odhlásit se',async()=>{try{await request('/auth/v1/logout',{},session.access_token)}catch{}storeSession(null);me={};orders=[];team=[];settings()});return}
 const url=field('URL projektu Supabase',config.url,'url'),key=field('Veřejný klíč projektu',config.key),email=field('E-mail','','email'),pass=field('Heslo','','password');
 const options=document.createElement('details');const title=document.createElement('summary');title.textContent='Nastavení projektu';options.append(title);main.insertBefore(options,email.parentNode);options.append(url.parentNode,key.parentNode);
 button('Přihlásit se',async()=>{const host=new URL(url.value.trim());if(host.protocol!=='https:'||!/^\w[\w-]*\.supabase\.co$/.test(host.hostname))throw Error('Použij HTTPS adresu projektu na supabase.co.');
 const publicKey=key.value.trim();if(!publicKey.startsWith('sb_publishable_')){let role;try{role=JSON.parse(atob(publicKey.split('.')[1].replace(/-/g,'+').replace(/_/g,'/'))).role}catch{}if(role!=='anon')throw Error('Použij veřejný klíč publishable nebo anon.')}
 config={url:host.origin,key:publicKey};localStorage.setItem('config',JSON.stringify(config));storeSession(await request('/auth/v1/token?grant_type=password',{email:email.value.trim(),password:pass.value}));try{await home()}catch(e){settings();throw e}},'primary');
 button('Otevřít místní evidenci',home);el('small','Místní objednávky zůstávají v tomto telefonu.');
}
let inputs={};
async function detail(id){order=await api('get',{id});packing()}
function packing(){screen('detail','Balení');button('‹  Objednávky',home);el('h2',order.id);el('small',order.state);const card=el('section','',main,'card');inputs={};
 const editable=['Volné','Přiřazeno'].includes(order.state);
 for(const [k,t,type] of [['zakaznik','Zákazník'],['adresa','Adresa'],['zbozi','Cena zboží Kč','number'],['doprava','Doprava Kč','number'],['platba','Zaplaceno Kč','number'],['pozice','Skladová pozice'],['produkty','Produkty','area']]){const i=field(t,order.info[k],type,card);inputs[k]=i;i.readOnly=!editable}
 if(order.info.foto?.startsWith('data:image/jpeg;base64,')){const img=el('img','',card);img.src=order.info.foto;img.alt='Obsah zásilky'}
 if(editable){button('⌗  Pípnout produkt / pozici',startScan);button('Vyfotit obsah',()=>Device.photo());button(order.state==='Volné'?'Přiřadit objednávku':'Uložit změny',()=>save('Přiřazeno'),'primary')}
 if(order.state==='Přiřazeno')button('Dokončit balení',()=>save('Zabaleno'),'primary');
 if(order.state==='Zabaleno')button('Označit jako expedováno',()=>save('Expedováno'),'primary');
 button('Tisk QR štítku',()=>Device.labels(JSON.stringify([order.id])));
}
function collect(){for(const [k,i] of Object.entries(inputs))order.info[k]=i.value}
async function save(state){collect();if(state==='Zabaleno'&&!order.info.foto)throw Error('Nejdřív vyfoť obsah.');order=await api('save',{id:order.id,rev:order.rev,info:order.info,state});packing();say('Objednávka uložena')}
window.photographed=data=>{if(page==='detail'){collect();order.info.foto=data;packing();say('Fotka přidána. Ulož objednávku.')}};
window.startScan=()=>{if(page==='home'||page==='detail')Device.scan()};
window.scanned=code=>run(async()=>{if(page==='detail'&&!code.startsWith('NK-')&&['Volné','Přiřazeno'].includes(order.state)){collect();if(code.startsWith('LOC:'))order.info.pozice=code.slice(4);else order.info.produkty=[order.info.produkty,code].filter(Boolean).join('\n');packing();say('Kód načten');return}await detail(code)});
const money=v=>Number(v).toLocaleString('cs-CZ',{style:'currency',currency:'CZK'});
async function admin(){team=await api('team');screen('team','Tým a odměny');button('‹  Objednávky',home);el('p',team.length+' členů týmu · '+team.reduce((n,w)=>n+w.completed.length,0)+' zabalených objednávek');for(const w of team){const b=button(w.name,()=>worker(w),'item');el('span',w.completed.length+' ks · '+money(w.total),b,'tag')}}
function worker(w){screen('worker',w.name);button('‹  Tým',admin);el('h2','Celková odměna '+money(w.total));el('small','Odměny za dokončené balení a ruční úpravy.');
 const rate=field('Sazba za další zabalenou objednávku (Kč)',w.rate,'number');
 async function reload(){team=await api('team');worker(team.find(t=>t.id===w.id))}
 function amount(i){if(!i.value.trim()||!Number.isFinite(Number(i.value)))throw Error('Vyplň částku.');return Number(i.value)}
 button('Uložit sazbu',async()=>{const n=amount(rate);if(n<0)throw Error('Sazba musí být alespoň 0 Kč.');await api('rate',{worker:w.id,amount:n});await reload()});
 const adj=field('Úprava odměny (+ / − Kč)','','number'),reason=field('Důvod úpravy');let req=uuid();
 button('Potvrdit úpravu',async()=>{const n=amount(adj);if(!reason.value.trim()||!n)throw Error('Vyplň částku a důvod.');await api('adjust',{worker:w.id,amount:n,reason:reason.value.trim(),request:req});await reload()},'primary');
 el('h2','Zabalené objednávky · '+w.completed.length);for(const o of w.completed)button(o.id+' · '+new Date(o.at).toLocaleDateString('cs-CZ'),()=>detail(o.id));
 el('h2','Historie úprav');for(const a of w.adjustments)el('p',new Date(a.at).toLocaleDateString('cs-CZ')+' · '+money(a.amount)+' · '+a.reason);
}
window.backPage=()=>run(page==='worker'?admin:home);
document.querySelector('#account').onclick=()=>run(settings);
run(async()=>{if(!session&&!localStorage.getItem('local-orders'))settings();else try{await home()}catch(e){settings();throw e}});
