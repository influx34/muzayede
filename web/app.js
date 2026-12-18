'use strict'
;(() => {
const $ = sel => document.querySelector(sel)
const root = $('#app')
const modal = $('#dialog')
const build = document.documentElement.dataset.build
const key = 'muzayede.web.v1'
const escape = value => String(value).replace(/[&<>"']/g, ch => ({
  '&':'&amp;', '<':'&lt;', '>':'&gt;', '"':'&quot;', "'":'&#39;'
})[ch])
const wait = ms => new Promise(resolve => setTimeout(resolve,ms))
const engine = (action,data) => JSON.parse(window.muzayede(action,JSON.stringify(data)))
const seats = [0,1]
const sides = fn => seats.map(fn).join('')
const sum = scores => scores.reduce((a,b) => a+b,0)
const winner = scores => scores[0] === scores[1] ? -1 : Number(scores[1] > scores[0])
const reduced = matchMedia('(prefers-reduced-motion: reduce)')
const standalone = navigator.standalone || matchMedia('(display-mode: standalone)').matches
const db = {lang:navigator.language.startsWith('tr') ? 'tr' : 'en',sound:true,
  active:null, games:[], series:[], recent:{}}
let writable = true
try { Object.assign(db,JSON.parse(localStorage.getItem(key) || '{}')) } catch { writable=false }
// The old sound switch controlled effects only. Respect a saved mute on upgrade.
if (typeof db.music!=='boolean') db.music=db.sound
// Older saves had open-ended tournaments. Preserve all rounds and the current match.
if (db.active?.tournament && !db.active.planned) db.active.planned=Math.max(5,db.active.ids.length+1)
const t = (tr,en) => db.lang === 'tr' ? tr : en
const unit = n => t(n+' puan',n+' '+(n===1?'pt':'pts'))
const locale = () => t('tr-TR','en-US')
const catalogs = {}
let view = 'home', epoch=0, lastMessage, dialogAccept, draft, amount, archive, selected, parentSeries
let offline=false, lastBid=-Infinity
let registration, checking=false, pendingUpdate=false, reloading=false, lastCheck=0
function toast(msg) {
  clearTimeout(lastMessage)
  $('#toast').textContent = msg
  $('#toast').classList.add('visible')
  lastMessage=setTimeout(()=> $('#toast').classList.remove('visible'),3500)
}
function persist() {
  try { localStorage.setItem(key,JSON.stringify(db)); writable=true }
  catch { writable=false; toast(t('Bu cihazda kayıt yapılamıyor.','Cannot save on this device.')) }
}
// Unlock Web Audio inside an input event, including on iOS. Decoding can
// finish later. Only the loop may start asynchronously, never a stale effect.
let audio
const samples=new Map(), playing=new Map()
function silence(name) {
  const source=playing.get(name)
  if (!source) return
  playing.delete(name)
  try { source.stop() } catch { /* Already stopped. */ }
}
function playSound(name) {
  const loop=name==='music'
  if (document.hidden || audio?.state!=='running' || !(loop?db.music:db.sound)) return
  if (!samples.has(name) || playing.has(name)) return
  try {
    const source=audio.createBufferSource()
    source.buffer=samples.get(name)
    source.loop=loop
    source.connect(audio.destination)
    source.onended=()=>{
      if (playing.get(name)===source) playing.delete(name)
      source.disconnect()
    }
    source.start()
    playing.set(name,source)
  } catch { /* Audio output is optional. */ }
}
async function loadSound(name) {
  try {
    const bytes=await (await get('./'+name+'.wav')).arrayBuffer()
    samples.set(name,await audio.decodeAudioData(bytes))
    if (name==='music') playSound(name)
  } catch { /* Missing or unsupported files must not block a round. */ }
}
function syncAudio(gesture=false) {
  if (!db.sound) { silence('gavel'); silence('victory') }
  if (!db.music) silence('music')
  if (document.hidden || !(db.sound || db.music)) return
  try {
    if (!audio && gesture) {
      const Context=window.AudioContext||window.webkitAudioContext
      if (!Context) return
      audio=new Context()
      audio.onstatechange=()=>playSound('music')
      for(const name of ['gavel','victory','music']) loadSound(name)
    }
    if (!audio) return
    if (audio.state==='running') playSound('music')
    else audio.resume().then(()=>playSound('music')).catch(()=>{})
  } catch { /* The next gesture can retry activation after interruption. */ }
}
function pauseAudio() {
  silence('gavel')
  silence('victory')
  // Suspending keeps the music loop at its current position.
  if (audio) audio.suspend().catch(()=>silence('music'))
}
document.addEventListener('visibilitychange',()=>document.hidden?pauseAudio():syncAudio())
window.addEventListener('pagehide',pauseAudio)
window.addEventListener('pageshow',()=>syncAudio())
function toggleAudio(which) {
  const previous={sound:db.sound,music:db.music}
  if (which==='music') db.music=!db.music
  else if (which==='effects') db.sound=!db.sound
  else if (db.music||db.sound) db.music=db.sound=false
  else {
    db.music=db.beforeMute?.music??true
    db.sound=db.beforeMute?.sound??true
  }
  if (!db.music && !db.sound) db.beforeMute=previous
  persist()
  syncAudio(true)
  if (modal.open && $('#quickAudio')) {
    // Keep the game DOM and transfer token intact, including unsubmitted bids.
    $('#quickAudio').innerHTML=audioControls(true)
    $('#quickAudio [data-act="'+which+'"]').focus({preventScroll:true})
    $('header [data-act="soundPanel"]').innerHTML=icon(db.music||db.sound?'Sound':'Mute')
  } else if(view==='settings') settings()
  else if(view==='home') home(false)
}
const btn = (action,label,mark='',cls='',attrs='') =>
  `<button type="button" class="${cls}" data-act="${action}" ${attrs}>${mark?icon(mark):''}${label}</button>`
const roundBtn = (action,label,mark) => btn(action,'',mark,'round',`aria-label="${label}" title="${label}"`)
const soundTitle=()=>t('Ses ayarları','Sound settings')
const soundButton=()=>btn('soundPanel','',db.music||db.sound?'Sound':'Mute','round',
  `aria-label="${soundTitle()}" title="${soundTitle()}" aria-haspopup="dialog" aria-controls="dialog"`)
const head = (title,tail='',over='',action='back') => `<header>
  ${roundBtn(action,t('Geri','Back'),'Back')}
  <div>${over?`<small class="gold">${over}</small>`:''}<h1>${title}</h1></div>${tail}</header>`
function page(name,html,animate=true) {
  view=name
  epoch++
  document.documentElement.lang=db.lang
  root.className=name
  root.innerHTML=html
  if (animate) {
    window.scrollTo(0,0)
    root.focus({preventScroll:true})
    if (!reduced.matches) root.animate([{opacity:0,transform:'translateY(9px)'},{opacity:1,transform:'none'}],{duration:210,easing:'ease-out'})
  }
}
function dialog(title,content,action,go) {
  dialogAccept=go
  modal.innerHTML=`<div class="between"><h2 id="dialog-title">${title}</h2>${roundBtn('close',t('Kapat','Close'),'Cross')}</div>${content}
    ${action?btn('confirm',action,'','primary'):''}`
  modal.showModal()
}
function home(animate=true) {
  if (applyUpdate()) return
  const a=db.active
  const audible=db.music||db.sound
  const paused=a && (a.match?.game.category || a.names.map(escape).join(' · '))
  page('home',`<header>
    ${!standalone?roundBtn('install',t('Ana ekrana ekle','Add to Home Screen'),'Install'):''}
    ${roundBtn('sound',audible?t('Sesi kapat','Mute'):t('Sesi aç','Unmute'),audible?'Sound':'Mute')}
  </header>
  <section class="hero">${stage()}<h1>MÜZAYEDE</h1>
    <p>${t('Teklifini ver. Kadronu kur.','Place a bid. Build your lineup.')}</p>
  </section>
  <nav>
    ${a?btn('resume',`<span>${a.tournament?t('Turnuvaya devam','Resume tournament'):t('Oyuna devam','Resume game')}<em>${a.match?escape(paused):paused}</em></span>`,'Play','primary'):''}
    ${btn('new',t('Yeni oyun','New game'),a?'Plus':'Play',a?'':'primary')}
    ${btn('tournament',t('Yeni turnuva','New tournament'),'Cup','lilac')}
    <footer>
      ${btn('rules',t('Kurallar','How to play'),'Book')}
      ${btn('history',t('Geçmiş','History'),'Clock')}
      ${btn('settings',t('Ayarlar','Settings'),'Sliders')}
    </footer>
  </nav>`,animate)
  if(!writable) toast(t('Kayıt alanına erişilemiyor.','Local storage is unavailable.'))
}
function install() {
  dialog(t('Ana ekrana ekle','Add to Home Screen'),`
    <p>${t('iPhone’da oyunu Safari’de aç. Paylaş düğmesine, ardından Ana Ekrana Ekle’ye dokun. Sunulursa Web Uygulaması Olarak Aç seçeneğini etkinleştir ve Ekle’ye dokun.',
      'On iPhone, open the game in Safari. Tap Share, then Add to Home Screen. If prompted, turn on Open as Web App and tap Add.')}</p>
    <p>${t('İlk kez ana ekrandan açarken internete bağlı ol. Ayarlar’da çevrimdışı durumunu kontrol edebilirsin. Tarayıcı ve ana ekrandaki oyunun kayıtları ayrı olabilir.',
      'Stay online the first time you launch from the Home Screen. Check offline readiness in Settings. The browser and Home Screen app may keep separate saves.')}</p>`)
}
function audioControls(quick=false) {
  const switchRow=(action,label,on)=>`<div class="between"><b>${label}</b>
    ${btn(action,on?t('Açık','On'):t('Kapalı','Off'),on?'Sound':'Mute',on?'active':'',
    `aria-label="${label}" aria-pressed="${on}"`)}</div>`
  const audible=db.music||db.sound
  return switchRow('music',t('Müzik','Music'),db.music)+
    switchRow('effects',t('Ses efektleri','Sound effects'),db.sound)+
    (quick?btn('sound',audible?t('Tüm sesleri kapat','Mute all'):t('Tüm sesleri aç','Unmute all'),
      audible?'Mute':'Sound','primary'):'')
}
function quickAudio() {
  dialog(soundTitle(),`<div id="quickAudio" class="stack">${audioControls(true)}</div>`)
  modal.addEventListener('close',()=>{
    if (!modal.open) modal.replaceChildren()
  },{once:true})
}
function settings() {
  page('settings',`${head(t('Ayarlar','Settings'))}
    <section class="panel"><h2>${t('Oyun dili','Game language')}</h2>
      <div class="pair">${['Türkçe','English'].map((lang,i)=>btn('lang'+i,lang,'',db.lang===['tr','en'][i]?'active':'')).join('')}</div>
      ${audioControls()}
    </section>
    <section class="panel"><h2>${t('Çevrimdışı oyun','Offline play')}</h2>
    <b id="status"></b>
    ${'serviceWorker' in navigator ? btn('update',t('Güncellemeleri kontrol et','Check for updates'),'Reload') : ''}
    <p>${t('Hazır kategorileri telefondaki eğitilmiş jüri, özel listeleri yerel sözcük kuralları değerlendirir. İsimler, teklifler ve kalan puanlar sonucu etkilemez.',
      'A trained judge scores preset categories on your device. Custom lists use local word rules. Names, bids and remaining points never affect the verdict.')}</p>
    <p>${t('Geçmiş bu cihazda kalır. Site verilerini temizlersen kayıtlar silinir.',
      'History stays on this device. Clearing site data removes your saves.')}</p>
    <p><a href="./privacy.html" style="color:var(--gold)">${t('Gizlilik','Privacy')}</a></p>
    ${standalone?'':btn('install',t('Ana ekrana ekle','Add to Home Screen'),'Install')}</section>`, view!=='settings')
  status()
}
function status() {
  if (!$('#status')) return
  $('#status').classList.toggle('green',offline)
  $('#status').textContent=offline?t('Çevrimdışı oynamaya hazır','Ready to play offline'):t('Çevrimdışı kullanım henüz hazır değil.','Offline copy not ready yet.')
  const update=$('[data-act="update"]')
  if (update) {
    update.disabled=checking
    update.innerHTML=icon('Reload')+(pendingUpdate?t('Şimdi güncelle','Update now'):
      checking?t('Kontrol ediliyor…','Checking…'):t('Güncellemeleri kontrol et','Check for updates'))
  }
}
// Switching the offline copy must never restart an auction, interrupt a
// transfer, close a dialog or discard fields on a setup screen.
function applyUpdate() {
  if (!pendingUpdate || document.hidden || modal.open || !writable) return false
  if (!reloading) {
    reloading=true
    location.reload()
  }
  return true
}
async function checkUpdate(manual=false) {
  if (checking || document.hidden) return
  if (pendingUpdate) {
    if (view==='home' || (manual && view==='settings')) applyUpdate()
    return
  }
  if (!manual && Date.now()-lastCheck<60000) return
  checking=true
  status()
  try {
    if (!registration) registration=await navigator.serviceWorker.register('./sw.js',{updateViaCache:'none'})
    else await registration.update()
    lastCheck=Date.now()
    const worker=registration.installing || registration.waiting
    if (worker) {
      await new Promise((resolve,reject)=>{
        function changed() {
          if (worker.state==='activated') resolve()
          if (worker.state==='redundant') reject(Error('Offline update failed'))
        }
        worker.addEventListener('statechange',changed)
        changed()
      })
    }
    navigator.serviceWorker.controller?.postMessage('game-build')
    if (manual && view==='settings' && !worker && !pendingUpdate)
      toast(t('Oyun güncel.','The game is up to date.'))
  } catch {
    if (manual) toast(t('Güncelleme kontrol edilemedi. Bağlantını kontrol et.','Could not check for updates. Check your connection.'))
  } finally {
    checking=false
    status()
  }
}
function watchUpdates() {
  const sw=navigator.serviceWorker
  if (!sw) return
  const identify=()=>sw.controller?.postMessage('game-build')
  sw.addEventListener('message',event=>{
    if (event.source!==sw.controller || event.data?.type!=='game-build') return
    offline=true
    pendingUpdate=event.data.build!==build
    status()
    if (view==='home') applyUpdate()
  })
  sw.addEventListener('controllerchange',identify)
  sw.ready.then(()=>{offline=true;status();identify()})
  const foreground=()=>{
    if (document.hidden) return
    identify()
    checkUpdate()
  }
  window.addEventListener('online',()=>{lastCheck=0;foreground()})
  window.addEventListener('pageshow',e=>{if(e.persisted) foreground()})
  document.addEventListener('visibilitychange',foreground)
  modal.addEventListener('close',()=>{if(view==='home') applyUpdate()})
  setInterval(foreground,5*60*1000)
  foreground()
}
function rules() {
  const tips=[
    t('İki kişi aynı cihazda oynar. Her oyuncu için bir ad, ortak başlangıç bütçesi ve kadro büyüklüğü belirleyin.',
      'Play together on one device. Set two names, the starting budget and the number of slots per player.'),
    t('Havuz oyun başlamadan karıştırılır. İlk açılışı kura belirler. Sonraki her üründe ilk teklif hakkı el değiştirir.',
      'The pool is shuffled before play. A draw decides the first bidder. The opening turn switches with every item.'),
    t('En az 1 puanla başlayın. Sırayla en yüksek teklifi en az 1 artırın. İlk tekliften sonra SAT ile ürünü en yüksek teklifi verene bırakabilirsiniz. Sadece kazanan öder.',
      'Start at 1 point or more. Take turns raising the bid by at least 1. Tap SELL after any bid to award the item to the highest bidder. Only the winner pays.'),
    t('Rakibin puanı biterse ürünü 1 puana alabilir veya rakibine ücretsiz verebilirsin. İkinizin de puanı biterse birlikte karar verin.',
      'When your opponent runs out, take each item for 1 point or give it away for free. If both budgets run out, decide together.'),
    t('Bir kadro dolarsa diğer oyuncu kalan her ürünü ücretsiz alır. Bu kural bütçeden önce gelir.',
      'When one lineup fills, all remaining items go to the other player for free, regardless of budget.'),
    t('Jüri sadece kadroları değerlendirir. Turnuvada 2–99 tur seçin. Her galibiyet 1 puandır. Beraberlikte puan yazılmaz. Tüm turlar sonunda seri eşitse bir kez ek tur oynayabilirsiniz.',
      'The judge only looks at the lineups. Choose 2–99 tournament rounds. Each win adds 1 point. Draws give no points. If the series ends level, you can play one extra round.')
  ]
  page('rules',head(t('Oyun kuralları','How to play'))+`<ol class="panel">${tips.map(x=>`<li>${x}</li>`).join('')}</ol>`)
}
const options=()=>catalogs[db.lang]
function roundLabel(series,number) {
  if (!series.planned) return ''
  return number>series.planned?t('Ek tur','Tiebreaker'):t('Tur ','Round ')+number+' / '+series.planned
}
function roundStepper() {
  return `<div class="between round-count">
    <label for="roundCount">${t('Tur sayısı','Rounds')}<em>2–99</em></label>
    <div class="row stepper">
      ${btn('roundMinus','','Minus','',`aria-label="${t('Tur sayısını azalt','Fewer rounds')}"`)}
      <input type="text" id="roundCount" inputmode="numeric" maxlength="2" value="5">
      ${btn('roundPlus','','Plus','',`aria-label="${t('Tur sayısını artır','More rounds')}"`)}
    </div>
  </div>`
}
function changeRounds(delta=0) {
  const input=$('#roundCount')
  const n=Number(input.value)
  if (delta) input.value=Math.max(2,Math.min(99,n+delta))
  $('[data-act="roundMinus"]').disabled=Number(input.value)<=2
  $('[data-act="roundPlus"]').disabled=Number(input.value)>=99
}
const field=(id,name,value,attrs='')=>`<label>${name}<input id="${id}" value="${escape(value)}" ${attrs}></label>`
function setup(tournament,continuing=false) {
  const a=continuing && db.active
  let first=options().findIndex(c=>c.title===t('Kahvaltı menüsü','Breakfast menu'))
  if (a) {
    const played=new Set(rounds(a).map(r=>r.title))
    first=options().findIndex(c=>!played.has(c.title))
  }
  draft={tournament,continuing,preset:Math.max(0,first),manual:false}
  const title=a?roundLabel(a,a.ids.length+1):tournament?t('Yeni turnuva','New tournament'):t('Yeni oyun','New game')
  page('setup',`${head(title,soundButton())}
    <section class="panel"><h2>${t('Oyuncular','Players')}</h2>
      <div class="pair">${sides(i=>`<div class="p${i}">${field('player'+i,`<i class="dot"></i>${t('Oyuncu','Player')} ${i+1}`,a?a.names[i]:t('Oyuncu ','Player ')+(i+1),
      'maxlength="24" autocomplete="off" '+(a?'readonly':''))}</div>`)}</div>
      <div class="pair">
        ${field('budget',t('Bütçe','Budget'),a?a.budget:20,'type="number" min="1" max="999" inputmode="numeric" '+(a?'readonly':''))}
        ${field('capacity',t('Kontenjan','Slots'),a?a.capacity:5,'type="number" min="1" max="10" inputmode="numeric" '+(a?'readonly':''))}
      </div>
    </section>
    <section class="panel"><h2>${t('Kategori','Category')}</h2>
      ${tournament&&!continuing?roundStepper():''}
      ${btn('choose',`<span id="category">${escape(options()[draft.preset].title)}</span>${icon('Next')}`,'','picker')}
      <div class="pair">${btn('random',t('Rastgele','Random'),'Dice')}${btn('manual',t('Özel','Custom'),'Edit')}</div>
      <div id="manual" hidden>${field('topic',t('Kategori adı','Category name'),'','maxlength="100"')}
      <label>${t('Her satıra bir seçenek','One item per line')}<textarea id="items" rows="6"></textarea></label>
      <p id="needed"></p></div>
    </section>
    ${btn('start',a?t('Turu başlat','Start round'):t('Oyunu başlat','Start game'),'Play','primary')}`)
}
function choose(index) {
  draft.preset=index
  draft.manual=false
  $('#manual').hidden=true
  $('[data-act="manual"]').classList.remove('active')
  $('#category').textContent=options()[index].title
  $('#category').parentNode.classList.remove('muted')
}
function needed() {
  if(!$('#needed')) return
  const n=Number($('#capacity').value)*2
  $('#needed').textContent=t('En az '+n+' farklı seçenek gerekli.', 'Enter at least '+n+' unique items.')
}
function categoryDialog() {
  dialog(t('Kategori seç','Choose a category'),`<input type="search" placeholder="${t('Kategori ara','Search categories')}" id="search"><div id="choices"></div>`)
  const filter=()=>{
    const term=$('#search').value.trim().toLocaleLowerCase(locale())
    $('#choices').innerHTML=options().map(({title},i)=>title.toLocaleLowerCase(locale()).includes(term)?
      btn('choose-'+i,escape(title),draft.preset===i?'Check':'','option'):'').join('')||`<p>${t('Eşleşme bulunamadı.','No matches.')}</p>`
  }
  $('#search').oninput=filter
  filter()
}
function start() {
  const {continuing,tournament,manual,preset}=draft
  const planned=continuing?db.active.planned:tournament?Number($('#roundCount').value):1
  if (tournament && !continuing && (!Number.isInteger(planned)||planned<2||planned>99))
    return toast(t('2 ile 99 arasında bir tur sayısı gir.','Enter a round count between 2 and 99.'))
  if (continuing && db.active.ids.length>=planned && !canBreakTie(db.active)) return
  const names=seats.map(i=>$('#player'+i).value.trim())
  const budget=Number($('#budget').value), capacity=Number($('#capacity').value)
  if (names.includes('') || names[0].toLocaleLowerCase(locale())===names[1].toLocaleLowerCase(locale()))
    return toast(t('İki farklı isim gir.','Enter two different names.'))
  if (!Number.isInteger(budget)||budget<1||budget>999||!Number.isInteger(capacity)||capacity<1||capacity>10)
    return toast(t('Bütçe 1–999, kontenjan 1–10 olmalı.','Choose 1–999 points and 1–10 slots.'))
  const category=manual?null:options()[preset]
  const title=category?.title||$('#topic').value.trim()
  const items=manual?$('#items').value.split('\n').map(x=>x.trim()).filter(Boolean):[]
  if (!title || (manual&&items.length<capacity*2)) return toast(t('Kategori adını ve seçenekleri gir.','Enter the category and enough items.'))
  const run=()=>{
    const recentKey=db.lang+'-'+title
    const next=engine('planStart',{names,budget,capacity,category,language:db.lang,title,manual:items,avoid:db.recent[recentKey]||[]})
    if (!continuing) {
      archiveSeries()
      db.active={names,budget,capacity,tournament,planned,ids:[]}
    }
    db.active.match={...next,seen:0,automatic:0}
    db.recent[recentKey]=next.game.pool
    persist()
    play()
  }
  if (db.active&&!continuing) dialog(t('Yeni oyuna geçilsin mi?','Start over?'),
    `<p>${t('Devam eden oyun kapanır. Tamamlanan turlar geçmişte kalır.','This ends the current game. Completed rounds stay in your history.')}</p>`,
    t('Yeni oyuna geç','Start over'),run)
  else run()
}

function progress(current,max,style='') {
  return `<div class="progress ${style}" aria-hidden="true">${Array.from({length:max},(_,n)=>`<i class="${n<current?'on':''}"></i>`).join('')}</div>`
}
// Committed sales may include automatic awards. Render only the prefix
// whose transfers have completed, so reloads never reveal the next item.
function team(game,side,seen) {
  let money=game.budget, items=[]
  game.sales.slice(0,seen).forEach(({price,player},i)=>{
    if (player===side) { money-=price; items.push(game.pool[i]) }
  })
  return {money, items}
}
function play(animate=true) {
  const a=db.active, {game:g,seen,automatic}=a.match
  const previous=$('.lot')?.dataset.index
  const {pool,sales,bids,names,capacity}=g
  if(seen===pool.length) return finish()
  const pending=sales[seen]
  const both=seats.map(i=>team(g,i,seen))
  const high=Math.max(...bids), leader=high?bids.indexOf(high):-1
  const together=both.every(x=>!x.money)
  const distributor=both.findIndex(x=>!x.money)
  const turn=together?-1:distributor>=0?1-distributor:high?1-leader:(g.firstStarter+seen)%2
  const minimum=high+1, max=both[turn]?.money||0
  const auction=!pending && distributor<0
  const name=i=>escape(names[i])
  amount=minimum
  const card=i=>{
    const {money,items}=both[i]
    return `<article id="team${i}" class="player p${i} ${turn===i&&!pending?'turn':''}">
      <h2><i class="dot"></i>${name(i)}</h2>
      <div class="money">${icon('Coin')}<strong>${money}</strong>${t('puan',money===1?'pt':'pts')}</div>
      <div class="row slots">${progress(items.length,capacity)}${items.length}/${capacity}</div>
      <div class="roster">${items.map(x=>`<div>${escape(x)}</div>`).join('')||t('Kadro boş','No items yet')}</div>
      <div class="last ${leader===i?'accent':''}">${t('Son teklif','Last bid')} &nbsp;${bids[i]||'–'}</div>
    </article>`
  }
  let controls=''
  if (pending) {
    const free=!pending.price
    controls=`<div class="panel settled">
      <small class="green">${free?t('Ücretsiz aktarım','Free transfer'):t('Satıldı','Sold')}</small>
      <h2 class="p${pending.player} accent">${name(pending.player)} · ${unit(pending.price)}</h2>
    </div>`
  } else if(auction) {
    controls=`<div class="panel bids">
      <div class="between"><div><small>${t('En yüksek teklif','Highest bid')}</small>
      <h2 class="${high?'accent p'+leader:''}">${high?name(leader)+' · '+unit(high):t('Henüz teklif yok','No bids yet')}</h2></div>${icon('Gavel')}</div>
      <div class="between p${turn}">
        <div><small class="accent">${t('Sırada','Up next')}</small><h2>${name(turn)}</h2></div>
        <div class="row stepper">
          ${btn('minus','','Minus','',`aria-label="${t('Teklifi azalt','Lower bid')}" disabled`)}
          <input type="text" id="bidAmount" aria-label="${t('Teklif','Bid')}" inputmode="numeric" maxlength="3" value="${minimum<=max?minimum:'–'}" data-min="${minimum}" data-max="${max}" ${minimum>max?'disabled':''}>
          ${btn('plus','','Plus','',`aria-label="${t('Teklifi artır','Raise bid')}" ${minimum>=max?'disabled':''}`)}
        </div>
      </div>
    </div>
    <div class="pair actions">
      ${btn('bid',max<minimum?t('Puan yetersiz','Can’t outbid'):t('Teklif ver','Place bid'),'','solid p'+turn,max<minimum?'disabled':'')}
      ${btn('sell',t('SAT','SELL'),'Gavel','solid success',high?'':'disabled')}
    </div>`
  } else {
    controls=`<div class="panel">
      <h2 class="${together?'gold':'p'+turn+' accent'}">${together?t('Ortak karar','Joint decision'):name(turn)}</h2>
      <p>${together?t('Kimin alacağına birlikte karar verin.','Decide together who gets this item.'):t('Ürünü kim alsın?','Who gets this item?')}</p>
      <div class="pair">${together?
        sides(i=>btn('share'+i,name(i),'','solid p'+i)):
        btn('take',t('Kendime al','Take it')+' · '+unit(1),'','solid p'+turn)+
        btn('give',t('Rakibime ver','Give it away')+' · '+unit(0),'','solid p'+(1-turn))}</div>
    </div>`
  }
  const item=pool[seen]
  page('play',`${head(escape(g.category),(a.tournament?roundBtn('end',t('Turnuvayı bitir','End tournament'),'Cup'):'')+soundButton(),
    (a.tournament?roundLabel(a,a.ids.length+1)+' · ':'')+t('Ürün ','Item ')+(seen+1)+' / '+pool.length)}
    ${progress(seen+1,pool.length,'gold')}
    <div class="arena">
      <section class="lot" data-index="${seen}" aria-live="polite"><h2 class="${item.length>26?'long':item.length>16?'medium':''}">${escape(item)}</h2></section>
      ${sides(card)}
      <section class="controls">${controls}</section>
    </div>`,animate)
  document.querySelectorAll('.roster').forEach(list=>{list.scrollTop=list.scrollHeight})
  if(!reduced.matches && !animate) {
    if(previous!==String(seen)) $('.lot h2').animate([
      {opacity:0,transform:'translateY(-9px) scale(.92)'},{opacity:1,transform:'none'}
    ],{duration:300,easing:'ease-out'})
    $('.controls').animate([{opacity:.62},{opacity:1}],{duration:200})
    $('.turn')?.animate([{borderColor:'#333750',boxShadow:'none'},{}],{duration:210})
  }
  if (pending) transfer(epoch,pending,seen>=sales.length-automatic)
}
function changeAmount(value) {
  const input=$('#bidAmount')
  if(!input||input.disabled) return
  const min=Number(input.dataset.min), max=Number(input.dataset.max)
  amount=Math.max(min,Math.min(max,Math.floor(Number(value))||min))
  input.value=amount
  $('[data-act="minus"]').disabled=amount===min
  $('[data-act="plus"]').disabled=amount===max
}
async function transfer(token,sale,auto) {
  if(auto) await wait(1150)
  else await wait(180)
  if(epoch!==token) return
  const from=$('.lot h2'), anchor=$('#team'+sale.player+' .roster')
  const box=from.getBoundingClientRect(), dest=anchor.getBoundingClientRect()
  const dx=dest.x+dest.width/2-box.x-box.width/2, dy=dest.y+dest.height/2-box.y-box.height/2
  if(!reduced.matches) {
    from.animate([
      {transform:'translate(0,0) scale(1)',opacity:1},
      {transform:`translate(${dx*.38}px,${dy*.48-15}px) scale(.7)`,opacity:1,offset:.5},
      {transform:`translate(${dx}px,${dy}px) scale(.35)`,opacity:.1}
    ],{duration:660,fill:'forwards',easing:'ease-in-out'})
  }
  await wait(reduced.matches?450:660)
  if(epoch!==token) return
  anchor.parentNode.classList.add('received')
  db.active.match.seen++
  persist()
  await wait(190)
  if(modal.open) await new Promise(resolve=>modal.addEventListener('close',resolve,{once:true}))
  if(epoch===token) safely(()=>play(false))
}
function act(action,player) {
  const m=db.active.match, game=m.game
  if (game.sales.length!==m.seen) return
  if(action==='bid') {
    if(performance.now()-lastBid<260) return
    changeAmount($('#bidAmount').value)
  }
  const next=engine(action,{game,revision:game.revision,amount,player})
  if(next.revision===game.revision) return
  if(action==='bid') lastBid=performance.now()
  if(next.sales[m.seen]?.price>0) playSound('gavel')
  m.game=next
  m.automatic=Math.max(0,next.sales.length-m.seen-1)
  persist()
  play(false)
}
function finish() {
  const session=db.active,{game,category,automatic}=session.match
  const verdict=engine('judge',{game,category})
  const scores=verdict.reviews.map(r=>sum(r.scores))
  const id=Math.max(Date.now(),(db.games[0]?.id||0)+1)
  const round={id,title:category.title,names:game.names,scores,verdict,criteria:category.criteria,
    rosters:seats.map(i=>team(game,i,game.sales.length).items),automatic,finalSide:game.sales.at(-1).player}
  db.games.unshift(round)
  session.ids.push(id)
  session.match=null
  if(session.tournament && session.ids.length>=session.planned) {
    if(!canBreakTie(session)) return finishSeries()
    persist()
    return board(session,true)
  }
  if(!session.tournament)db.active=null
  persist()
  if(winner(scores)>=0) playSound('victory')
  result(round,session.tournament?'live':'single')
}
function celebrate() {
  if (reduced.matches) return
  const box=document.createElement('div')
  box.className='confetti'
  root.append(box)
  const colors=['#ffd05b','#69b0ff','#ff82ba','#b3a1ff','#58e3a5']
  for(let k=0;k<56;k++) {
    const bit=document.createElement('i')
    bit.style.left=(Math.random()*100)+'%'
    bit.style.background=colors[k%colors.length]
    box.append(bit)
    bit.animate([{transform:'translate(0,0)'},{transform:`translate(${80*Math.random()-40}px,108vh) rotate(${Math.random()*600}deg)`,opacity:.2}],
      {delay:Math.random()*900,duration:1700+Math.random()*900,easing:'ease-in'})
  }
  setTimeout(()=>box.remove(),3800)
}
function result(round,from) {
  selected=round
  archive=from
  const {title,names,verdict,criteria,scores,rosters}=round, side=winner(scores)
  const details=verdict.reviews.map(review=>engine('highlights',{review,criteria}))
  const delta=Math.abs(scores[0]-scores[1])
  const name=i=>escape(names[i])
  const summary=side<0?t('Berabere!','It’s a tie!'):name(side)+t(' kazandı!',' wins!')
  page('result',`${head(t('Tur sonucu','Round results'),roundBtn('share',t('Sonucu paylaş','Share results'),'Share')+soundButton(),
    from==='live'?roundLabel(db.active,db.active.ids.length):'')}
    <div class="results">
      <section class="victory">
        <p>${escape(title)}</p>${stage(true)}
        <h2>${summary}</h2><b>${delta?t(delta+' puan farkla','By '+unit(delta)):t('İki kadronun puanı eşit','Both scores are equal')}</b>
        <small class="lilac">${verdict.onDevice?t('Çevrimdışı · Eğitilmiş jüri','Offline · Trained judge'):t('Çevrimdışı otomatik değerlendirme','Offline automatic scoring')}</small>
      </section>
      <section class="panel score">
        ${sides(i=>`<div class="p${i}"><div class="between"><h2 class="accent">${name(i)}</h2><b><strong>${scores[i]}</strong> / 100</b></div>
          <div class="meter"><div style="width:${scores[i]}%"></div></div></div>`)}
        <table><thead><tr><th>${t('Jüri puanları','Scorecard')}</th>${sides(i=>`<th class="accent p${i}">${name(i)}</th>`)}</tr></thead>
        <tbody>${criteria.map((c,j)=>`<tr><td>${escape(c.name)}</td>${sides(i=>`<td class="accent p${i}">${verdict.reviews[i].scores[j]} / ${c.weight}</td>`)}</tr>`).join('')}</tbody></table>
      </section>
      ${round.automatic?`<p class="auto">${name(round.finalSide)} · ${round.automatic} ${t('ücretsiz aktarım','automatic free transfer'+(round.automatic>1?'s':''))}</p>`:''}
      ${sides(i=>`<section class="panel p${i} feedback"><h2 class="accent">${name(i)}</h2>
        <ul>${rosters[i].map(x=>`<li>${escape(x)}</li>`).join('')}</ul>
        <small class="green">${t('Güçlü yön','Strength')}</small><p>${escape(details[i].strength)}</p>
        <small class="gold">${t('Zayıf yön','Weakness')}</small><p>${escape(details[i].weakness)}</p>
      </section>`)}
    </div>
    <div class="stack">${from==='live'?btn('next',t('Yeni tur','Next round'),'Play','primary')+btn('standings',t('Puan durumu','Standings'),'Cup'):
      from==='single'?btn('new',t('Yeni oyun','New game'),'Play','primary')+btn('back',t('Ana menü','Main menu'),'Back'):
      btn('back',from==='history'?t('Geçmişe dön','Back to history'):t('Puan durumu','Standings'),'Back')}</div>`)
  if (side>=0 && (from==='live'||from==='single')) celebrate()
}
async function shareResult() {
  const {names,scores,title,rosters}=selected
  const text=`Müzayede · ${title}\n`+seats.map(i=>`${names[i]} · ${scores[i]}/100\n${rosters[i].join(', ')}`).join('\n\n')
  try {
    if(navigator.share) await navigator.share({text})
    else { await navigator.clipboard.writeText(text); toast(t('Sonuç kopyalandı.','Result copied.')) }
  } catch(e) { if(e.name!=='AbortError') dialog(t('Sonuç','Result'),`<textarea readonly rows="8">${escape(text)}</textarea>`) }
}

// History keeps a single copy of each scorecard. Series link to those records.
function rounds(series) {
  const byId=new Map(db.games.map(game=>[game.id,game]))
  return series.ids.map(id=>byId.get(id)).filter(Boolean)
}
function wins(series) {
  const list=rounds(series)
  return seats.map(i=>list.filter(r=>winner(r.scores)===i).length)
}
function canBreakTie(series) {
  return !series.match && series.ids.length===series.planned && winner(wins(series))<0
}
function archiveSeries() {
  const a=db.active
  if(a?.tournament && a.ids.length) db.series.unshift({ids:a.ids,names:a.names,planned:a.planned,id:Date.now()})
  db.active=null
}
function end() {
  const a=db.active
  const text=a.match?t('Devam eden tur sayılmaz. Yalnızca tamamlanan turlar kaydedilir.','The current round won’t count. Only completed rounds are saved.'):
    t('Sonuçlar turnuva geçmişine kaydedilecek.','The results will be saved in your tournament history.')
  dialog(t('Turnuva bitsin mi?','End tournament?'),`<p>${text}</p>`,t('Bitir','End tournament'),finishSeries)
}
function finishSeries() {
  const hasResults=db.active.ids.length>0
  archiveSeries()
  persist()
  if(hasResults && winner(wins(db.series[0]))>=0) playSound('victory')
  if(hasResults) board(db.series[0],true)
  else home()
}
function line(r,action) {
  const s=r.scores||wins(r), side=winner(s)
  const date=new Date(r.id).toLocaleDateString(locale(),{month:'short',day:'numeric',year:'numeric'})
  return btn(action,`<div><b>${escape(r.title||r.names.join(' · '))}</b>
    <em>${date} · ${side<0?t('Berabere','Tie'):escape(r.names[side])+t(' kazandı',' wins')}</em></div>
    <strong><span class="accent p0">${s[0]}</span> – <span class="accent p1">${s[1]}</span></strong>${icon('Next')}`,'','entry')
}
function board(series,celebration=false) {
  parentSeries=series
  const live=series===db.active
  const tied=live&&canBreakTie(series)
  const list=rounds(series), s=wins(series), side=winner(s)
  const title=live&&!tied?t('Puan durumu','Standings'):t('Turnuva sonucu','Tournament results')
  page('board',`${head(title,soundButton(),roundLabel(series,list.length))}
    <section class="victory">${stage(true)}
      <h2>${side<0?t('Seri berabere','Tied series'):live?escape(series.names[side])+t(' önde',' leads'):t('Şampiyon ','Champion · ')+escape(series.names[side])}</h2></section>
    <div class="pair">${sides(i=>`<section class="panel p${i}"><h2 class="accent">${escape(series.names[i])}</h2>
      <div><small>${t('Galibiyet','Wins')}</small><strong class="accent">${s[i]}</strong></div>
      <div><small>${t('En iyi puan','Best score')}</small><b>${Math.max(...list.map(r=>r.scores[i]))}/100</b></div></section>`)}</div>
    ${tied?`<div class="stack">
      <p>${t('Bir ek tur oynayabilirsiniz. Bu tur da berabere biterse seri berabere kalır.','You can play one extra round. If it ends level, the series stays tied.')}</p>
      ${btn('tie',t('Beraberliği bitir','Break the tie'),'Cup','primary')}
      ${btn('end',t('Bu skorla kaydet','End in a tie'))}</div>`:
      live?`<div class="pair">${btn('next',t('Yeni tur','Next round'),'Play','primary')}${btn('end',t('Bitir','End series'),'Cup')}</div>`:''}
    <section class="stack">${list.map(r=>line(r,'round-'+r.id)).join('')}</section>
    ${btn('home',t('Ana menü','Main menu'),'Back')}`)
  if(celebration && side>=0) celebrate()
}
function historyScreen(series=false) {
  const list=series?db.series:db.games
  page('history',`${head(t('Geçmiş','History'))}
    <div class="pair">${btn('history',t('Oyunlar','Games'),'Clock',!series?'active':'')}
      ${btn('series',t('Turnuvalar','Tournaments'),'Cup',series?'active':'')}</div>
    <section class="stack">${list.map(r=>line(r,(series?'series-':'game-')+r.id)).join('')||`<p>${t('Henüz sonuç yok.','No results yet.')}</p>`}</section>`,
    view!=='history')
}
function resume() {
  if (db.active.match) play()
  else board(db.active)
}
function back() {
  if(view==='play') return dialog(t('Oyundan çıkılsın mı?','Leave game?'),
    `<p>${writable?t('Ana menüden kaldığın yerden devam edebilirsin.','Resume from the main menu whenever you’re ready.'):t('Bu oturumda yerel kayıtlar kapalı.','Local storage is unavailable.')}</p>
    ${db.active.tournament?btn('end',t('Turnuvayı bitir','End tournament'),'Cup'):''}`,
    writable?t('Kaydet ve çık','Save and exit'):t('Ana menü','Main menu'),()=>home())
  if(view==='result') {
    if(archive==='live') return board(db.active)
    if(archive==='series') return board(parentSeries)
    if(archive==='history') return historyScreen()
  }
  if(view==='board'&&parentSeries!==db.active) return historyScreen(true)
  if(view==='setup'&&draft.continuing) return resume()
  if(view!=='home') home()
}
function dispatch(action) {
  if(action==='close') return modal.close()
  if(action==='confirm') { modal.close(); return dialogAccept() }
  if(action.startsWith('choose-')) { modal.close(); return choose(+action.split('-')[1]) }
  if(action.startsWith('round-')||action.startsWith('game-')) return result(
    db.games.find(r=>r.id===+action.split('-')[1]),action.startsWith('round-')?'series':'history')
  if(action.startsWith('series-')) return board(db.series.find(r=>r.id===+action.split('-')[1]))
  switch(action) {
    case 'home': return home()
    case 'back': return back()
    case 'new': return setup(false)
    case 'tournament': return setup(true)
    case 'next': if(db.active.ids.length<db.active.planned) setup(true,true); return
    case 'tie': if(canBreakTie(db.active)) setup(true,true); return
    case 'roundMinus': return changeRounds(-1)
    case 'roundPlus': return changeRounds(1)
    case 'resume': return resume()
    case 'rules': return rules()
    case 'settings': return settings()
    case 'install': return install()
    case 'soundPanel': return quickAudio()
    case 'update': return checkUpdate(true)
    case 'sound': case 'music': case 'effects': return toggleAudio(action)
    case 'lang0': case 'lang1':
      db.lang=action==='lang0'?'tr':'en'
      persist()
      return settings()
    case 'choose': return categoryDialog()
    case 'manual':
      draft.manual=!draft.manual
      $('#manual').hidden=!draft.manual
      $('[data-act="manual"]').classList.toggle('active',draft.manual)
      $('#category').parentNode.classList.toggle('muted',draft.manual)
      needed()
      if(draft.manual) $('#topic').focus()
      return
    case 'random': {
      const index=Math.floor(Math.random()*(options().length-1))
      return choose(index>=draft.preset?index+1:index)
    }
    case 'start': return start()
    case 'minus': return changeAmount(amount-1)
    case 'plus': return changeAmount(amount+1)
    case 'bid': case 'sell': case 'give': case 'take': return act(action)
    case 'share0': case 'share1': return act('share',+action.at(-1))
    case 'standings': return board(db.active)
    case 'end': modal.close(); return end()
    case 'history': return historyScreen()
    case 'series': return historyScreen(true)
    case 'share': return shareResult()
    case 'reload': return location.reload()
  }
}
function safely(fn) {
  try { fn() } catch(e) {
    console.error(e)
    const text=view==='setup'&&draft.manual?
      t('Özel listeyi kontrol et. Tekrarlar sayılmaz ve her öğe en çok 90 karakter olabilir.',
        'Check your custom list. Duplicates do not count and each item is limited to 90 characters.'):
      t('İşlem tamamlanamadı. Tekrar dene.','Could not finish this action. Please try again.')
    toast(text)
  }
}
document.addEventListener('click',e=>{
  const button=e.target.closest('button[data-act]')
  if (!['music','sound','effects'].includes(button?.dataset.act)) syncAudio(true)
  if (!button||button.disabled||!button.isConnected) return
  safely(()=>dispatch(button.dataset.act))
})
document.addEventListener('input',e=>{
  if(e.target.id==='capacity') needed()
  if(e.target.id==='roundCount') {
    e.target.value=e.target.value.replace(/[^0-9]/g,'')
    changeRounds()
  }
  if(e.target.id==='bidAmount') e.target.value=e.target.value.replace(/[^0-9]/g,'')
})
document.addEventListener('change',e=>{
  if(e.target.id==='bidAmount') changeAmount(e.target.value)
})
document.addEventListener('keydown',e=>{
  if(modal.open || e.repeat || e.metaKey || e.ctrlKey || e.altKey) return
  if(e.target.tagName!=='BUTTON') syncAudio(true)
  if(e.key==='Escape') return safely(back)
  if(view!=='play'||!$('#bidAmount')) return
  if(e.key==='ArrowUp'||e.key==='ArrowDown') {
    e.preventDefault()
    return changeAmount(amount+(e.key==='ArrowUp'?1:-1))
  }
  if(e.target.tagName==='BUTTON') return
  if(e.key==='Enter'||e.key===' ') {
    e.preventDefault()
    $(e.key==='Enter'?'[data-act="bid"]':'[data-act="sell"]').click()
  }
})
// Keep all required assets local. A failed optional sound load never blocks a game.
async function get(path) {
  const response=await fetch(path+'?v='+build)
  if(!response.ok) throw Error(path)
  return response
}
async function boot() {
  watchUpdates()
  const [tr,en,buffer]=await Promise.all([
    get('./categories.json').then(r=>r.json()),
    get('./categories_en.json').then(r=>r.json()),
    get('./judge.bin').then(r=>r.arrayBuffer())
  ])
  let binary=''
  for(const b of new Uint8Array(buffer)) binary+=String.fromCharCode(b)
  engine('init',{base64:btoa(binary)})
  Object.assign(catalogs,{tr,en})
  home()
}
boot().catch(error=>{
  console.error(error)
  page('error',`<div class="boot"><h1>Müzayede</h1>
    <p>${t('Oyun yüklenemedi. İlk açılış için internet bağlantını kontrol et.',
      'Unable to load the game. Connect to the internet for the first launch.')}</p>
    ${btn('reload',t('Tekrar dene','Try again'),'Reload','primary')}</div>`)
})
})()
