// Run after fit.mjs. The direct comparisons use the held-out fit. All replay
// and item-order checks use the actual weights distributed with the game.
import { strict as assert } from 'node:assert'
import { readFileSync, writeFileSync } from 'node:fs'
import { load } from './wildcards.mjs'

const read = file => readFileSync(new URL(file,import.meta.url),'utf8').trim()
const rows = file => read(file).split(/\r?\n/).slice(1).map(row => row.split(','))
const reports = '../app/build/reports/'
const reviews = rows('evaluation.csv')
const previous = rows('comparisons-1.2.0.csv')
const results = rows(reports + 'training/comparisons.csv')
const labels = JSON.parse(read('ratings.json'))
const current = load()
const previousIndex = process.argv.indexOf('--previous')
if (previousIndex !== -1) assert.ok(process.argv[previousIndex+1], 'Missing previous asset path')
const old = previousIndex === -1 ? null : load(process.argv[previousIndex+1])
for (const data of [reviews,previous,results,labels,current]) assert.equal(data.length,210)
assert.ok(readFileSync(new URL(reports+'training/judge.bin',import.meta.url)).equals(
  readFileSync(new URL('../app/src/main/assets/judge.bin',import.meta.url))), 'Run fit.mjs for the current asset')

// Count ordered pairs with all four marks at least as high and one strictly
// higher, yet a lower one-slot score. Keep same-role cases separate.
function inversions(model,id) {
  const {key,score,roles} = model
  const {fingerprint,labels:codes} = labels[id]
  assert.equal(key,fingerprint)
  const singles = codes.map((code,i) => {
    assert.match(code,/^[0-9]{4}[a-z]$/)
    assert.equal(code.charCodeAt(4)-97,roles[i])
    return score([i])
  })
  const counts = {pairs:0, sameRole:0, maxGap:0}
  codes.forEach((a,i) => codes.forEach((b,j) => {
    const gap = singles[j] - singles[i]
    if (gap <= 0 || a.slice(0,4) === b.slice(0,4) || [0,1,2,3].some(k => a[k]<b[k])) return
    counts.pairs++
    if (roles[i] === roles[j]) counts.sameRole++
    counts.maxGap = Math.max(counts.maxGap,gap)
  }))
  return counts
}

function replay(models) {
  const totals = models.map(() => ({games:0, a:0, b:0, ties:0, margin:0, close:0, points:0}))
  const history = rows(reports+'simulation/lineups.csv')
  assert.equal(history.length,100_000)
  for (const [lang,,id,left,right] of history) {
    const {category,score} = models[id]
    assert.equal(lang,category.language ?? 'tr')
    const [a,b] = [left,right].map(text => score(text.split(' ').map(Number)))
    const t = totals[id]
    t.games++
    t.points += a + b
    t.margin += Math.abs(a-b)
    t[a>b ? 'a' : b>a ? 'b' : 'ties']++
    if (Math.abs(a-b)<=3) t.close++
  }
  return totals
}

const games = replay(current)
const csv = ['category,catalog,title,series,review_a,review_b,previous_a,previous_b,current_a,current_b,agrees,rounds,seat_a_wins,seat_b_wins,ties,mean_score,mean_margin,within_three,inversions,same_role_inversions,max_inversion']
let agreed = 0, earlier = 0, beforeError = 0, afterError = 0
for (const [id,{category}] of current.entries()) {
  const [index,t,a,b,x,y] = results[id].map(Number)
  const [oldIndex,oldT,u,v] = previous[id].map(Number)
  assert.deepEqual([index,t,a,b],[id,+reviews[id][1],+reviews[id][4],+reviews[id][5]])
  assert.deepEqual([oldIndex,oldT],[index,t])
  const match = Math.sign(a-b) === Math.sign(x-y)
  if (match) agreed++
  if (Math.sign(a-b) === Math.sign(u-v)) earlier++
  beforeError += Math.abs(a-u) + Math.abs(b-v)
  afterError += Math.abs(a-x) + Math.abs(b-y)
  const r = games[id]
  assert.ok(r.games === 476 || r.games === 477)
  assert.equal(r.games,r.a+r.b+r.ties)
  const check = inversions(current[id],id)
  assert.equal(check.sameRole,0,category.title)
  assert.ok(check.maxGap<=1,category.title)
  const title = '"' + category.title.replaceAll('"','""') + '"'
  csv.push([id,category.language??'tr',title,t,a,b,u,v,x,y,match,r.games,r.a,r.b,r.ties,
    (r.points/(2*r.games)).toFixed(2),(r.margin/r.games).toFixed(2),r.close,
    check.pairs,check.sameRole,check.maxGap].join(','))
}

console.log({earlier,agreed,beforeMAE:beforeError/420,afterMAE:afterError/420})
for (const models of [old,current].filter(Boolean)) {
  const stats = models.map(inversions)
  console.log({asset:models === old ? 'previous' : 'current',
    inversions:stats.reduce((sum,s) => sum+s.pairs,0),
    sameRole:stats.reduce((sum,s) => sum+s.sameRole,0),
    categoriesWithSameRoleInversions:stats.filter(s => s.sameRole).length,
    maxGap:Math.max(...stats.map(s => s.maxGap))})
}
const file = new URL('categories.csv',import.meta.url)
if (process.argv.includes('--write')) writeFileSync(file,csv.join('\n')+'\n')
else assert.equal(read(file).replaceAll('\r\n','\n'),csv.join('\n'),'Recheck categories.csv')
