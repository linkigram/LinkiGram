/* M3 Expressive spatial spring + effects tokens. All previews use locally simulated data. */
const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => [...root.querySelectorAll(selector)];
const root = document.documentElement;
const reduced = matchMedia('(prefers-reduced-motion: reduce)');
const prefersDark = matchMedia('(prefers-color-scheme: dark)');
const storage = {
  get(key) { try { return localStorage.getItem(key); } catch { return null; } },
  set(key, val) { try { localStorage.setItem(key, val); } catch {} }
};
const palettes = ['purple','gray','red','yellow'];
let mode = ['light','dark','system'].includes(storage.get('lg-mode')) ? storage.get('lg-mode') : 'system';
let palette = palettes.includes(storage.get('lg-palette') || storage.get('lg-theme')) ? (storage.get('lg-palette') || storage.get('lg-theme')) : 'purple';
const motion = {
  spatialFast: {stiffness: 440, damping: 28, duration: 360},
  spatialDefault: {stiffness: 290, damping: 23, duration: 520},
  effectsFast: {duration: 180, easing: 'cubic-bezier(.2,0,0,1)'}
};
const activeAnimations = new WeakMap();
function spatialSpring(element, render, token = motion.spatialDefault) {
  if (!element || reduced.matches || !element.animate) return;
  activeAnimations.get(element)?.cancel();
  const mass = 1, damping = token.damping, k = token.stiffness;
  const w0 = Math.sqrt(k/mass), z = damping/(2*Math.sqrt(k*mass));
  const wd = w0*Math.sqrt(Math.max(.0001,1-z*z));
  const samples = 32;
  const frames = Array.from({length:samples+1}, (_,i) => {
    const t = i/samples*token.duration/1000;
    const x = 1-Math.exp(-z*w0*t)*(Math.cos(wd*t)+(z*w0/wd)*Math.sin(wd*t));
    return {offset:i/samples,...render(i === samples ? 1 : x)};
  });
  const a = element.animate(frames,{duration:token.duration,easing:'linear',fill:'none'});
  activeAnimations.set(element,a);
  a.onfinish = () => { if (activeAnimations.get(element) === a) activeAnimations.delete(element); };
}
function appearance() {
  const panel = $('#appearance-panel'), trigger = $('.appearance-trigger');
  const menu = $('.menu-toggle'), nav = $('#site-nav');
  function apply() {
    root.dataset.theme = mode === 'system' ? (prefersDark.matches ? 'dark' : 'light') : mode;
    root.dataset.palette = palette;
    const color = getComputedStyle(root).getPropertyValue('--md-sys-color-surface').trim();
    $('meta[name="theme-color"]').content = color;
    $$('input[name="site-mode"]').forEach(el => {el.checked = el.value === mode;});
    $$('input[name="site-palette"]').forEach(el => {el.checked = el.value === palette;});
  }
  function toggleNav(open, focus = false) {
    nav.classList.toggle('open',open);menu.setAttribute('aria-expanded',String(open));
    menu.setAttribute('aria-label',open?'Закрыть меню':'Открыть меню');
    $('.ms',menu).textContent=open?'close':'menu';
    if(open){closePanel(false);spatialSpring(nav,x=>({transform:'translateY('+(-9*(1-x))+'px) scale('+(0.98+.02*x)+')'}));}
    if(focus) menu.focus();
  }
  function closePanel(focus=false){panel.hidden=true;trigger.setAttribute('aria-expanded','false');if(focus)trigger.focus();}
  trigger.addEventListener('click',()=>{
    if(!panel.hidden){closePanel(true);return;}
    toggleNav(false);panel.hidden=false;trigger.setAttribute('aria-expanded','true');
    spatialSpring(panel,x=>({transform:'translateY('+(-10*(1-x))+'px) scale('+(0.92+0.08*x)+')'}));
    $('input:checked',panel)?.focus();
  });
  $('[data-appearance-close]').addEventListener('click',()=>closePanel(true));
  menu.addEventListener('click',()=>toggleNav(!nav.classList.contains('open')));
  $$('#site-nav a').forEach(el=>el.addEventListener('click',()=>toggleNav(false)));
  document.addEventListener('keydown',e=>{if(e.key==='Escape'){if(!panel.hidden)closePanel(true);else if(nav.classList.contains('open'))toggleNav(false,true);}});
  document.addEventListener('pointerdown',e=>{if(!panel.hidden&&!panel.contains(e.target)&&!trigger.contains(e.target))closePanel();if(nav.classList.contains('open')&&!nav.contains(e.target)&&!menu.contains(e.target))toggleNav(false);});
  matchMedia('(min-width:901px)').addEventListener('change',e=>{if(e.matches)toggleNav(false);});
  $$('input[name="site-mode"]').forEach(el=>el.addEventListener('change',()=>{mode=el.value;storage.set('lg-mode',mode);apply();}));
  $$('input[name="site-palette"]').forEach(el=>el.addEventListener('change',()=>{palette=el.value;storage.set('lg-palette',palette);apply();}));
  prefersDark.addEventListener('change',apply);apply();
}
function navigation() {
  const header = $('.topbar');
  const anchors = $$('#site-nav a');
  const sections = anchors.map(a=>[a,$(a.hash)]);
  let scheduled=false;
  function refresh() {
    header.classList.toggle('scrolled',window.scrollY>10);
    const y=window.innerHeight*.28;
    let active=null;
    for(const [a,s] of sections){if(s&&s.getBoundingClientRect().top<=y)active=a;}
    if(window.innerHeight+window.scrollY>=document.documentElement.scrollHeight-4)active=anchors.at(-1);
    anchors.forEach(a=>a===active?a.setAttribute('aria-current','location'):a.removeAttribute('aria-current'));
    scheduled=false;
  }
  window.addEventListener('scroll',()=>{if(!scheduled){scheduled=true;requestAnimationFrame(refresh);}}, {passive:true});refresh();
}
function demos() {
  const tabs = $$('.demo-tabbar [role="tab"]');
  const panes = $$('.demo-pane');
  function choose(name,{focus=false,scroll=false}={}) {
    const selected=tabs.find(t=>t.dataset.tab===name);
    if(!selected)return;
    for(const t of tabs){const on=t===selected;t.setAttribute('aria-selected',String(on));t.tabIndex=on?0:-1;}
    for(const p of panes)p.hidden=p.id!=='demo-'+name;
    const pane=$('#demo-'+name);
    spatialSpring($('.mini-phone',pane),x=>({transform:'translateY('+((1-x)*15)+'px) scale('+(0.97+0.03*x)+')'}));
    if(focus) selected.focus();
    if(scroll) { $('#demo').scrollIntoView({behavior:reduced.matches?'auto':'smooth'});selected.focus({preventScroll:true}); }
    if(name!=='music')stopMusic();
    if(!reduced.matches)selected.scrollIntoView({block:'nearest',inline:'nearest',behavior:'smooth'});
  }
  tabs.forEach((t,index)=>{
    t.addEventListener('click',()=>choose(t.dataset.tab));
    t.addEventListener('keydown',e=>{
      let target;
      if(e.key==='ArrowRight')target=(index+1)%tabs.length;
      else if(e.key==='ArrowLeft')target=(index+tabs.length-1)%tabs.length;
      else if(e.key==='Home')target=0;
      else if(e.key==='End')target=tabs.length-1;
      else return;
      e.preventDefault();choose(tabs[target].dataset.tab,{focus:true});
    });
  });
  $$('[data-open-demo]').forEach(b=>b.addEventListener('click',()=>choose(b.dataset.openDemo,{scroll:true})));
  $$('input[name="demo-color"]').forEach(el=>el.addEventListener('change',()=>{$('#demo-appearance .demo-preview').dataset.demoPalette=el.value;}));
  $$('input[name="avatar-shape"]').forEach(el=>el.addEventListener('change',()=>{const av=$('.profile-avatar');av.dataset.avatarShape=el.value;spatialSpring(av,x=>({transform:'scale('+(0.92+.08*x)+')'}),motion.spatialFast);}));
  $$('input[name="cover-shape"]').forEach(el=>el.addEventListener('change',()=>{$('.album-art').classList.toggle('disc-shape',el.value==='disc');}));
  const range=$('#track-range'), play=$('#track-play'), time=$('#track-time');
  let timer=null;
  function setTime(v){range.value=Math.max(0,Math.min(+range.max,v));const sec=+range.value;$('#wave-progress').setAttribute('width',String(sec/+range.max*260));time.textContent=Math.floor(sec/60)+':'+String(sec%60).padStart(2,'0');range.setAttribute('aria-valuetext',time.textContent+' из 3:04');if(sec>=+range.max)stopMusic();}
  function stopMusic(){if(timer){clearInterval(timer);timer=null;}$('.ms',play).textContent='play_arrow';play.setAttribute('aria-label','Воспроизвести демо');play.classList.remove('playing');}
  function startMusic(){if(+range.value>=+range.max)setTime(0);timer=setInterval(()=>setTime(+range.value+1),1000);$('.ms',play).textContent='pause';play.setAttribute('aria-label','Приостановить демо');play.classList.add('playing');}
  play.addEventListener('click',()=>{if(timer)stopMusic();else startMusic();spatialSpring(play,x=>({transform:'scale('+(0.88+.12*x)+')'}),motion.spatialFast);});
  range.addEventListener('input',()=>setTime(+range.value));
  $('#track-prev').addEventListener('click',()=>setTime(+range.value-10));
  $('#track-next').addEventListener('click',()=>setTime(+range.value+10));
  document.addEventListener('visibilitychange',()=>{if(document.hidden)stopMusic();});
  setTime(+range.value);
  const rewindPages=[
    {value:'12 480',label:'сообщений за год',icon:'send'},
    {value:'210',label:'активных дней',icon:'history'},
    {value:'84 ч',label:'музыки в плеере',icon:'music_note'}
  ];
  let page=0;
  function rewind(next) {
    page=(next+rewindPages.length)%rewindPages.length;
    const v=rewindPages[page],card=$('#rewind-card');
    card.dataset.page=page;$('#rewind-value').textContent=v.value;$('#rewind-label').textContent=v.label;$('#rewind-icon').textContent=v.icon;$('#rewind-index').textContent=(page+1)+' из '+rewindPages.length;
    $$('.story-progress i').forEach((el,i)=>el.classList.toggle('current',i===page));
    spatialSpring(card,x=>({transform:'translateX('+((1-x)*12)+'px) scale('+(0.97+0.03*x)+')'}));
  }
  $('#rewind-prev').addEventListener('click',()=>rewind(page-1));$('#rewind-next').addEventListener('click',()=>rewind(page+1));
  const syncBtn=$('#backup-create'), list=$('#backup-list'),status=$('#sync-status'),categories=$$('input[name="sync-category"]');
  let backups=0;
  function updateCreate(){syncBtn.disabled=!categories.some(x=>x.checked);if(syncBtn.disabled)status.textContent='Выбери хотя бы одну категорию.';else if(status.textContent==='Выбери хотя бы одну категорию.')status.textContent='Локальная демонстрация';}
  categories.forEach(el=>el.addEventListener('change',updateCreate));
  syncBtn.addEventListener('click',()=>{
    const selected=categories.filter(x=>x.checked).map(x=>x.value);if(!selected.length)return;
    backups++;$('.backup-empty',list)?.remove();
    const row=document.createElement('div');row.className='backup-row';
    const icon=document.createElement('span');icon.className='ms';icon.setAttribute('aria-hidden','true');icon.textContent='folder';
    const label=document.createElement('div');const title=document.createElement('b');title.textContent='Копия '+backups;const sub=document.createElement('small');sub.textContent=selected.join(', ');label.append(title,sub);
    const restore=document.createElement('button');restore.className='icon-button tonal';restore.type='button';restore.setAttribute('aria-label','Восстановить демо-копию '+backups);
    const restoreIcon=document.createElement('span');restoreIcon.className='ms';restoreIcon.setAttribute('aria-hidden','true');restoreIcon.textContent='sync';restore.append(restoreIcon);
    const number=backups;restore.addEventListener('click',()=>{categories.forEach(x=>{x.checked=selected.includes(x.value);});updateCreate();status.textContent='Копия '+number+' восстановлена в демо.';spatialSpring(row,x=>({transform:'scale('+(0.95+.05*x)+')'}),motion.spatialFast);});
    row.append(icon,label,restore);list.prepend(row);
    while(list.children.length>5)list.lastElementChild.remove();
    status.textContent='Демо-копия '+number+' готова. Ничего не отправлено.';
    spatialSpring(row,x=>({transform:'translateY('+((1-x)*8)+'px) scale('+(0.95+.05*x)+')'}),motion.spatialFast);
  });
  updateCreate();
  const switches=$$('.switch-list input');
  function updateGhost(){$('#ghost-count').textContent='Включено: '+switches.filter(x=>x.checked).length+' из '+switches.length;}
  switches.forEach(s=>s.addEventListener('change',updateGhost));updateGhost();
}
appearance();navigation();demos();
