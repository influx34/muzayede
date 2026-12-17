// Node.js 22+, no network calls or external packages.
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'
import { createHash } from 'node:crypto'
import { strict as assert } from 'node:assert'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('../', import.meta.url))
const build = root + 'app/build/reports/simulation/'
const corpus = ['categories.json', 'categories_en.json'].flatMap(name =>
  JSON.parse(readFileSync(root + 'app/src/main/assets/' + name, 'utf8')))
const keys = JSON.parse(readFileSync(new URL('ratings.json', import.meta.url), 'utf8'))
const lines = file => readFileSync(file, 'utf8').trimEnd().split(/\r?\n/).slice(1)
const manual = lines(new URL('evaluation.csv', import.meta.url)).map(line => line.split(','))
const calibration = lines(new URL('calibration.csv', import.meta.url)).map(line => line.split(','))
assert.equal(calibration.length,630)
const width = 34
const scale = 8192
assert.equal(corpus.length, 210)
assert.equal(keys.length, corpus.length)
assert.equal(manual.length, corpus.length)

const data = corpus.map((c, id) => {
  const names = c.groups.flat().sort()
  const fields = [c.language ?? 'tr', c.title, ...c.criteria.flatMap(k => [k.name, k.weight]), ...names]
  const key = createHash('sha256').update(fields.join('\0')).digest().subarray(0, 16)
  const { fingerprint, interactions, labels } = keys[id]
  assert.equal(key.toString('hex'), fingerprint, 'Catalog changed at ' + c.title)
  assert.match(interactions, /^[svb]{4}$/)
  assert.equal(labels.length, 32)
  labels.forEach(label => assert.match(label, /^[0-9]{4}[a-z]$/))
  const roles = labels.map(x => x.charCodeAt(4) - 97)
  assert.ok(new Set(roles).size >= 2)
  const tiers = names.map(name => c.groups.findIndex(g => g.includes(name)))
  return { key, roles, tiers, interactions, weights:c.criteria.map(k => k.weight),
    values:labels.map(x => Array.from(x.slice(0,4), digit => Number(digit)/9)), matches:[] }
})

// Item annotations provide the teaching signal. Team-level interactions reward
// complementary roles and penalize redundant picks. No old verdicts enter here.
function example(cat, encoded) {
  const picks = encoded.split(' ').map(Number)
  assert.equal(picks.length, 5)
  assert.equal(new Set(picks).size, 5)
  const x = new Float64Array(width)
  const counts = new Uint8Array(26)
  let repeated = 0, different = 0
  for (const i of picks) {
    assert.ok(Number.isInteger(i) && i >= 0 && i < 32)
    x[i] = 1 / picks.length
    const n = counts[cat.roles[i]]++
    if (!n) different++
    repeated += n
  }
  const coverage = different / Math.min(picks.length, new Set(cat.roles).size)
  const spread = 1 - repeated * 2 / (picks.length * (picks.length-1))
  x[32] = coverage - 1
  x[33] = spread - 1
  const y = cat.weights.map((_, j) => {
    const marks = picks.map(i => cat.values[i][j])
    const mean = marks.reduce((a,b) => a+b, 0) / picks.length
    const low = Math.min(...marks), high = Math.max(...marks)
    switch (cat.interactions[j]) {
      case 'v': return 0.50*mean + 0.35*coverage + 0.15*spread
      case 'b': return 0.62*mean + 0.18*low + 0.12*coverage + 0.08*spread
      case 's': return 0.80*mean + 0.12*high + 0.08*low
    }
  })
  return { x, y, encoded }
}

const schedule = new Map()
for (const line of lines(build + 'lineups.csv')) {
  const [lang, t, id, a, b] = line.split(',')
  const cat = data[Number(id)]
  assert.equal(lang, Number(id)<105 ? 'tr':'en')
  assert.ok(+t>=0 && +t<10000 && Number.isInteger(+t))
  const key=lang+t
  const seen = schedule.get(key) ?? new Set()
  assert.ok(!seen.has(id))
  seen.add(id)
  schedule.set(key,seen)
  assert.equal(new Set((a+' '+b).split(' ')).size, 10)
  cat.matches.push({ t:+t, pair:[example(cat,a), example(cat,b)] })
}
assert.equal(schedule.size,20000)
for (const ids of schedule.values()) assert.equal(ids.size,5)

// Fit four outputs with a shared regularized Gram matrix. Occurrence features
// sum to 1, so their coefficients also absorb the intercept.
function fit(matches) {
  const a = Array.from({length:width}, () => new Float64Array(width + 4))
  for (const match of matches) for (const {x,y} of match.pair) {
    for (let i=0; i<width; i++) if (x[i]) {
      for (let j=0; j<width; j++) a[i][j] += x[i]*x[j]
      for (let k=0; k<4; k++) a[i][width+k] += x[i]*y[k]
    }
  }
  solve(a,0.001)
  return Array.from({length:4}, (_,k) => a.map(row => quantize(row[width+k])))
}

function quantize(x) {
  const value = Math.round(x*scale)
  assert.ok(value >= -32768 && value <= 32767)
  return value
}

function solve(a, penalty) {
  const width=a.length, columns=a[0].length
  for (let i=0; i<width; i++) a[i][i] += penalty
  // Ridge makes the matrix positive definite, so all pivots are positive.
  for (let p=0; p<width; p++) {
    const d = a[p][p]
    assert.ok(d > 0)
    for (let j=p; j<columns; j++) a[p][j] /= d
    for (let i=0; i<width; i++) if (i !== p) {
      const f = a[i][p]
      for (let j=p; j<columns; j++) a[i][j] -= f*a[p][j]
    }
  }
}

// Each column maps to a feature of the second-stage regression. The last
// draw group is the reference. This stage never uses previous judge scores.
function basis(cat, model, i) {
  return [i<32?1:0,...model.map(w=>w[i]/scale),
    ...[0,1,2].map(k=>+(cat.tiers[i]===k)), +(i===32), +(i===33)]
}
const dot=(x,y)=>x.reduce((out,v,i)=>out+v*y[i],0)
function calibrate(models, evaluationOnly=false) {
  const gram=Array.from({length:10},()=>new Float64Array(11))
  function observe(x,y) {
    for (let i=0;i<10;i++) {
      for (let j=0;j<10;j++) gram[i][j]+=x[i]*x[j]
      gram[i][10]+=x[i]*y
    }
  }
  for (const [id,t,left,right,a,b] of calibration) {
    const cat=data[id], model=models[id]
    if (evaluationOnly && (cat.heldOut.has(left) || cat.heldOut.has(right))) {
      console.log('Excluded calibration pair with overlapping picks', id,t)
      continue
    }
    const match=cat.matches.find(m=>m.t===+t)
    assert.ok(+t<9000)
    assert.deepEqual(match.pair.map(p=>p.encoded),[left,right])
    const xy=match.pair.map((row,j)=>{
      const x=Array(10).fill(0)
      row.x.forEach((quantity,i)=>{
        if (quantity) basis(cat,model,i).forEach((v,h)=>x[h]+=quantity*v)
      })
      const predicted=dot(x.slice(1,5),cat.weights)/100
      const y=Number([a,b][j])/100-predicted
      observe(x,y)
      return {x,y}
    })
    // Learn score margins as well as absolute scores, symmetrically for both players.
    observe(xy[0].x.map((v,i)=>v-xy[1].x[i]),xy[0].y-xy[1].y)
  }
  solve(gram,0.35)
  const adjustment=gram.map(row=>row[10])
  // Fold the shared correction into category weights. Runtime inputs are unchanged.
  return models.map((model,id)=>model.map(w=>w.map((v,i)=>
    quantize(v/scale+dot(basis(data[id],model,i),adjustment)))))
}

function points(cat, values) {
  return values.map((v,k) => Math.round(Math.max(0,Math.min(1,v))*cat.weights[k]))
}
function infer(cat, model, row) {
  // Mirror the integer item sum and order of operations in the phone client.
  const picks = row.encoded.split(' ').map(Number)
  const raw=model.map((w,k) => {
    const v=(picks.reduce((sum,i) => sum+w[i],0)/picks.length + row.x[32]*w[32] + row.x[33]*w[33])/scale
    return Math.max(0,Math.min(1,v))*cat.weights[k]
  })
  // Preserve the nearest total while keeping the table in whole points.
  const out=raw.map(Math.floor)
  const order=out.map((n,i)=>i).sort((a,b)=>(raw[b]-out[b])-(raw[a]-out[a]) || a-b)
  for(const k of order.slice(0,Math.round(raw.reduce((a,b)=>a+b,0))-out.reduce((a,b)=>a+b,0))) out[k]++
  return out
}
const sum = scores => scores.reduce((a,b)=>a+b,0)
const result = scores => Math.sign(scores[0]-scores[1])
function stats() {
  return {train:0, exclusions:0, test:0, error:0, agree:0, close:0, blind:0, blindAgree:0, blindError:0,
    blindClear:0, blindClearAgree:0, signed:0}
}
const report = {tr:stats(), en:stats()}
const bytes = Buffer.alloc(6+data.length*(16+32+4*width*2))
let pos = 0
pos += bytes.write('MZJ1', pos)
pos = bytes.writeUInt16BE(data.length, pos)
const parity = ['category,lineup,scores']
const comparisons = ['category,series,reference_a,reference_b,model_a,model_b,first_a,first_b']
const labels = ['category,series,lineup,criterion_1,criterion_2,criterion_3,criterion_4']
const base = data.map((cat,id) => {
  const s=report[id<105?'tr':'en']
  assert.ok([476,477].includes(cat.matches.length))
  const test = cat.matches.filter(m=>m.t>=9000)
  const heldOut = new Set(test.flatMap(m=>m.pair.map(e=>e.encoded)))
  // Remove both sides of a training match if either exact lineup occurs in testing.
  const train = cat.matches.filter(m=>m.t<9000 && m.pair.every(e=>!heldOut.has(e.encoded)))
  cat.heldOut=heldOut
  s.train += train.length
  s.exclusions += cat.matches.length - train.length - test.length
  return fit(train)
})
const adjusted = calibrate(base,true)
for (const [id,cat] of data.entries()) {
  const s=report[id<105?'tr':'en']
  const test=cat.matches.filter(m=>m.t>=9000)
  const model=adjusted[id]
  for (const {t,pair} of test) {
    const predicted=pair.map(row=>sum(infer(cat,model,row)))
    const target=pair.map(row=>sum(points(cat,row.y)))
    s.test++
    if (result(predicted)===result(target)) s.agree++
    if (Math.abs(target[0]-target[1])<=2) s.close++
    for (let i=0;i<2;i++) {
      s.error += Math.abs(target[i]-predicted[i])
      s.signed += predicted[i]-target[i]
    }
    const [catId, series, left, right, a, b]=manual[id]
    if (+series===t) {
      assert.equal(+catId,id)
      assert.equal(left,pair[0].encoded)
      assert.equal(right,pair[1].encoded)
      const agree = result(predicted)===result([+a,+b])
      s.blind++
      if (agree) s.blindAgree++
      s.blindError += Math.abs(+a-predicted[0])+Math.abs(+b-predicted[1])
      if (Math.abs(+a - +b)>=10) {
        s.blindClear++
        if (agree) s.blindClearAgree++
      }
      comparisons.push([id,t,a,b,...predicted,...pair.map(row=>sum(infer(cat,base[id],row)))].join(','))
    }
  }
}
// Use all simulated examples to refit, with the same direct calibration set.
// The separate 210 direct evaluation pairs never contribute targets.
const deployed = calibrate(data.map(cat=>fit(cat.matches)))
for (const [id,cat] of data.entries()) {
  const final=deployed[id]
  for(const m of cat.matches) for(const row of m.pair)
    labels.push([id,m.t,row.encoded,...points(cat,row.y)].join(','))
  pos += cat.key.copy(bytes,pos)
  for(const role of cat.roles) pos = bytes.writeUInt8(role,pos)
  for(const row of final) for(const w of row) pos = bytes.writeInt16BE(w,pos)
  for(const row of cat.matches.find(m=>m.t>=9000).pair)
    parity.push([id,row.encoded,infer(cat,final,row).join(' ')].join(','))
}
assert.equal(pos,bytes.length)
for (const s of Object.values(report)) {
  assert.equal(s.test,5000)
  assert.equal(s.blind,105)
}
assert.equal(labels.length,200001)
const output = root+'app/build/reports/training/'
mkdirSync(output,{recursive:true})
const hash = createHash('sha256').update(bytes).digest()
const payload = Buffer.concat([bytes,hash])
writeFileSync(output+'judge.bin',payload)
writeFileSync(output+'annotations.csv',labels.join('\n')+'\n')
writeFileSync(output+'comparisons.csv',comparisons.join('\n')+'\n')
writeFileSync(output+'parity.csv',parity.join('\n')+'\n')
writeFileSync(output+'report.json',JSON.stringify(report,null,2)+'\n')
if(process.argv.includes('--install')) {
  writeFileSync(root+'app/src/main/assets/judge.bin',payload)
  writeFileSync(root+'training/parity.csv',parity.join('\n')+'\n')
}
console.log(JSON.stringify(report,null,2))
console.log('Final model',payload.length,'bytes',createHash('sha256').update(payload).digest('hex'))
