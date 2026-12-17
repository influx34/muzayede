// Exercise the browser binary, including serialization, immutable transfers and both languages.
import { readFileSync } from 'node:fs'
import { strict as assert } from 'node:assert'
import { runInThisContext } from 'node:vm'
const read = name => readFileSync(new URL('../build/site/' + name,import.meta.url))
runInThisContext(read('engine.js').toString())
const act = (name, data) => JSON.parse(globalThis.muzayede(name, JSON.stringify(data)))
assert.equal(act('init',{ base64:read('judge.bin').toString('base64') }),true)
const cats = ['categories.json','categories_en.json'].flatMap(name=>JSON.parse(read(name)))
const parity = readFileSync(new URL('../training/parity.csv',import.meta.url),'utf8').trim().split(/\r?\n/).slice(1)
const start = (category,capacity=5,budget=20) => act('planStart',{
  category, capacity, budget, language:category.language||'tr', names:['Alex','Sam']
}).game
assert.deepEqual(act('highlights',{
  review:{scores:[17,12,13,14],comment:'Old text',weakness:'Obsolete'},
  criteria:[30,30,20,20].map((weight,i)=>({name:'C'+i,weight}))
}),{strength:'C3 · 14/20',weakness:'C1 · 12/30'})
assert.equal(cats.length,210)
for (const [id,category] of cats.entries()) {
  let game = start(category)
  assert.equal(new Set(game.pool).size,10)
  // Place each of the same five picks into the roster in the same parity fixture used on JVM.
  const items = category.groups.flat().sort()
  const sides = parity.slice(id*2,id*2+2).map(line=>line.split(','))
  game.pool = sides.flatMap(row=>row[1].split(' ').map(i=>items[i]))
  game.sales = game.pool.map((_,i)=>({player:i<5?0:1,price:i<5?1:0}))
  const verdict = act('judge',{game,category})
  assert.equal(verdict.onDevice,true)
  assert.deepEqual(verdict.reviews.map(r=>r.scores.join(' ')),sides.map(r=>r[2]),category.title)
  for(const size of [2,3,10]) assert.equal(new Set(start(category,size).pool).size,2*size)
}
let game = start(cats[1],4,1)
const apply = (name,data) => game=act(name,{game,revision:game.revision,...data})
apply('bid',{amount:2})
assert.equal(game.revision,0)
apply('bid',{amount:1})
assert.equal(game.revision,1)
apply('bid',{amount:1})
assert.equal(game.revision,1)
apply('sell')
const sold=game
apply('sell',{revision:1})
assert.deepEqual(game,sold)
apply('give')
apply('take')
apply('share',{player:game.firstStarter})
apply('share',{player:game.firstStarter})
assert.equal(game.sales.length,8)
assert.equal(game.sales.reduce((a,b)=>a+b.price,0),2)
assert.ok(act('judge',{game,category:cats[1]}).onDevice)
const manual = act('planStart',{names:['Alex','Sam'],title:'New ideas',capacity:1,budget:10,
  language:'en',manual:['Ice cream','Tea']})
game = manual.game
apply('bid',{amount:3})
apply('sell')
assert.equal(act('judge',{game,category:manual.category}).onDevice,false)
console.log('Web engine passed 420 lineup comparisons and all auction paths.')
