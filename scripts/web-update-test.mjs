// Run after scripts/web.mjs. A loopback server can switch revisions without
// disturbing the browser's service worker registration or local saves.
import { strict as assert } from 'node:assert'
import { execFileSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { createServer } from 'node:http'
import { createRequire } from 'node:module'
import { extname } from 'node:path'
import { fileURLToPath } from 'node:url'
import { once } from 'node:events'

const browsers=createRequire(import.meta.url)('playwright-core')
const root=fileURLToPath(new URL('../',import.meta.url))
const read=name=>readFileSync(root+'build/site/'+name)
const legacy=path=>execFileSync('git',['show','dcdbd98:'+path],{cwd:root,maxBuffer:4000000})
const old=new Map(['index.html','sw.js','app.js','style.css','art.js'].map(name=>[name,legacy('web/'+name)]))
old.set('music.wav',legacy('app/src/main/res/raw/music.wav'))
const mime={'.html':'text/html; charset=utf-8','.js':'application/javascript','.css':'text/css',
  '.webmanifest':'application/manifest+json','.json':'application/json','.png':'image/png','.wav':'audio/wav'}
const version=read('index.html').toString().match(/data-build="(\w+)"/)[1]
const next='0123456789abcdef'
const nextPage=read('index.html').toString().replaceAll(version,next)
const integrity=bytes=>createHash('sha256').update(bytes).digest('base64')
const nextWorker=read('sw.js').toString().replaceAll(version,next)
  .replace(integrity(read('index.html')),integrity(nextPage))
let revision
const server=createServer((req,res)=>{
  const pathname=new URL(req.url,'http://localhost').pathname
  const file=pathname.substring('/muzayede/'.length)||'index.html'
  if (!pathname.startsWith('/muzayede/') || !/^[\w.-]+$/.test(file) || file.startsWith('.')) {
    res.writeHead(404).end()
    return
  }
  let body
  try { body=read(file) } catch { res.writeHead(404).end(); return }
  if (revision==='legacy') body=old.get(file)??body
  if (revision==='broken' || revision==='next') {
    if (file==='sw.js') body=nextWorker
    if (file==='index.html') body=nextPage
    if (revision==='broken' && file==='music.wav') body=old.get(file)
  }
  res.writeHead(200,{'Content-Type':mime[extname(file)]||'application/octet-stream',
    'Cache-Control':file==='sw.js'?'no-store':'max-age=600'}).end(body)
})
server.listen(0,'127.0.0.1')
await once(server,'listening')
const base='http://127.0.0.1:'+server.address().port+'/muzayede/'
const button=(p,id)=>p.locator('[data-act="'+id+'"]')
const tap=(p,id)=>button(p,id).click()
const saved=p=>p.evaluate(()=>localStorage.getItem('muzayede.web.v1'))
const waitForBuild=(p,id)=>p.waitForFunction(v=>document.documentElement.dataset.build===v &&
  !!document.querySelector('[data-act="new"]'),id)
async function test(kind) {
  const browser=await browsers[kind].launch({headless:true,
    executablePath:kind==='chromium'?process.env.CHROME_PATH:undefined})
  try {
    const context=await browser.newContext({locale:'tr-TR',viewport:{width:390,height:844},reducedMotion:'reduce'})
    context.setDefaultTimeout(18000)
    const errors=[]
    context.on('page',p=>p.on('pageerror',e=>errors.push(e.message)))
    revision='legacy'
    const match=await context.newPage()
    await match.goto(base)
    await match.waitForFunction(()=>!!navigator.serviceWorker.controller)
    await tap(match,'new')
    await tap(match,'start')
    await tap(match,'bid')
    assert.equal(await button(match,'soundPanel').count(),0)
    const game=await saved(match)
    const lot=await match.locator('.lot').innerText()
    const home=await context.newPage()
    revision='current'
    await home.goto(base+'update.html')
    await waitForBuild(home,version)
    assert.equal(home.url(),base)
    assert.equal(await saved(home),game)
    assert.equal(await match.locator('.lot').innerText(),lot)
    await match.reload()
    await tap(match,'resume')
    await tap(match,'plus')
    assert.equal(await match.inputValue('#bidAmount'),'3')
    await tap(match,'soundPanel')
    await tap(match,'close')
    await tap(home,'settings')
    await home.waitForSelector('#status.green')
    console.log(kind,'upgraded the legacy cache with a second tab open and preserved the bid')
    revision='broken'
    await tap(home,'update')
    await home.waitForSelector('[data-act="update"]:enabled')
    await context.setOffline(true)
    await home.reload()
    await waitForBuild(home,version)
    assert.equal(await saved(home),game)
    console.log(kind,'rejected a mismatched audio track and kept the previous game offline')
    revision='next'
    await context.setOffline(false)
    await home.evaluate(async()=>{await (await navigator.serviceWorker.ready).update()}).catch(()=>{})
    await waitForBuild(home,next)
    assert.equal(await match.inputValue('#bidAmount'),'3')
    assert.equal(await match.locator('.lot').innerText(),lot)
    await tap(match,'back')
    await tap(match,'confirm')
    await waitForBuild(match,next)
    await context.setOffline(true)
    await match.reload()
    await tap(match,'resume')
    await tap(match,'soundPanel')
    assert.equal(await saved(match),game)
    assert.deepEqual(errors,[])
    console.log(kind,'auto-updated at home, deferred the active match, resumed offline')
  } finally { await browser.close() }
}
try {
  for (const kind of process.argv.length>2?process.argv.slice(2):['chromium','webkit']) await test(kind)
} finally {
  server.close()
  server.closeAllConnections()
}
