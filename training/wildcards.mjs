// Standalone stress test. The optional experiment lives only in memory.
import { strict as assert } from 'node:assert'
import { createHash } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { pathToFileURL } from 'node:url'

const read = path => readFileSync(new URL('../app/' + path, import.meta.url))
const assets = 'src/main/assets/'
const reports = 'build/reports/'
const catalog = ['categories.json', 'categories_en.json'].flatMap(file =>
  JSON.parse(read(assets + file).toString('utf8')))
const sha = bytes => createHash('sha256').update(bytes).digest()
const breakfast = catalog.findIndex(c => c.title === 'Kahvaltı menüsü')
assert.equal(catalog.length, 210)
assert.ok(breakfast >= 0)

// Experimental compression of unusually large gaps below the 13th item.
// Kept outside the trainer and never serialized into the game.
function compress(c, weights) {
  const strength = Array.from({length:32}, (_,i) =>
    c.criteria.reduce((sum, k, j) => sum + k.weight * weights[j][i],0) / 8192)
  const ranked = [...strength].sort((a,b) => b-a)
  const high = ranked[3], pivot = ranked[12], low = ranked[28]
  const limit = 1.5 * (high - pivot)
  if (pivot - low <= limit || pivot >= 100) return
  const compression = 1 - limit / (pivot - low)
  strength.forEach((s,i) => {
    if (s >= pivot) return
    const fraction = (pivot - s) * compression / (100 - s)
    for (const w of weights) w[i] = Math.round(w[i] + fraction * (8192 - w[i]))
  })
}

// Mirror the Kotlin evaluator up to rounding the final total. Points assigned
// to individual criteria by largest remainder never change that total.
export function load(previousFile, experiment = false) {
  const bytes = previousFile ? readFileSync(previousFile) : read(assets + 'judge.bin')
  if (previousFile) assert.equal(sha(bytes).toString('hex'),
    '04bd6d6a3cc42ff6a1dd43ed16ba29b05e7a3450356e95be173f9e770d7e28a3')
  const body = bytes.subarray(0, -32)
  assert.ok(sha(body).equals(bytes.subarray(-32)))
  assert.equal(body.toString('ascii', 0, 4), 'MZJ1')
  assert.equal(body.readUInt16BE(4), catalog.length)
  let offset = 6
  const models = catalog.map(c => {
    const names = c.groups.flat().sort()
    const groups = c.groups.map(g => g.map(name => names.indexOf(name)))
    const fields = [c.language ?? 'tr', c.title, ...c.criteria.flatMap(k => [k.name,k.weight]), ...names]
    const key = sha(fields.join('\0')).subarray(0,16)
    assert.ok(key.equals(body.subarray(offset, offset+16)), c.title)
    offset += 16
    const roles = body.subarray(offset, offset+32)
    const roleCount = new Set(roles).size
    offset += 32
    const weights = c.criteria.map(() => Array.from({length:34}, () => {
      const v = body.readInt16BE(offset)
      offset += 2
      return v
    }))
    if (experiment) compress(c,weights)
    function score(ids) {
      const counts = new Uint8Array(26)
      let unique = 0, pairs = 0
      for (const id of ids) {
        if (!counts[roles[id]]) unique++
        pairs += counts[roles[id]]++
      }
      const n = ids.length
      const coverage = unique / Math.min(n,roleCount)
      const spread = n === 1 ? 1 : 1 - 2 * pairs / (n * (n-1))
      let total = 0
      for (let j = 0; j < weights.length; j++) {
        const w = weights[j]
        let sum = 0
        for (const id of ids) sum += w[id]
        const raw = (sum/n + (coverage-1)*w[32] + (spread-1)*w[33]) / 8192
        total += Math.min(1,Math.max(0,raw)) * c.criteria[j].weight
      }
      return Math.round(total)
    }
    return {score, names, groups, roles, category:c, key:key.toString('hex')}
  })
  assert.equal(offset,body.length)
  return models
}

function choose(items,n) {
  if (!n) return [[]]
  return items.flatMap((id,i) => choose(items.slice(i+1),n-1).map(rest => [id,...rest]))
}

// Every left-hand lineup and every right-hand lineup in a test draw from
// disjoint groups. A cumulative histogram counts all opponents exactly once.
function stress(models, num) {
  const result = {cases:0, winless:0, games:0, wins:0, ties:0}
  for (const [id, {score,names,groups}] of models.entries()) {
    const [strong, regular, unexpected, wild] = groups
    const histogram = new Uint32Array(101)
    for (const count of num === 1 ? [5] : [2,3]) {
      const rest = choose(unexpected,5-count)
      for (const a of choose(regular,count)) for (const b of rest) {
        histogram[score([...a,...b])]++
      }
    }
    for (let i = 1; i <= 100; i++) histogram[i] += histogram[i-1]
    const cores = choose(strong,5-num)
    for (const picks of choose(wild,num)) {
      let wins = 0, ties = 0
      for (const core of cores) {
        const total = score([...core,...picks])
        const below = total === 0 ? 0 : histogram[total-1]
        wins += below
        ties += histogram[total] - below
      }
      const games = histogram[100] * cores.length
      result.cases++
      result.games += games
      result.wins += wins
      result.ties += ties
      if (!wins) result.winless++
      if (id === breakfast && (num === 2 || names[picks[0]] === 'Kokoreç')) {
        const sub = result[num === 1 ? 'kokorec' : 'breakfast'] ??= {games:0,wins:0,ties:0}
        sub.games += games
        sub.wins += wins
        sub.ties += ties
      }
    }
  }
  assert.equal(result.cases, num === 1 ? 1680 : 5880)
  assert.equal(result.games, num === 1 ? 6_585_600 : 1_032_622_080)
  return result
}

// A ten-item pool with counts [3,3,2,2]. Both teams receive one wildcard.
// Exclude the regular and wildcard picks on the left from the right team.
function split(models) {
  const result = {games:0, wins:0, ties:0, winless:0}
  for (const [id,{score,names,groups}] of models.entries()) {
    const [strong,regular,unexpected,wild] = groups
    const triples = choose(strong,3)
    const pairs = choose(unexpected,2)
    const byWildcard = wild.map(() => ({games:0,wins:0,ties:0}))
    for (const single of regular) {
      const otherPairs = choose(regular.filter(i => i !== single),2)
      const hist = wild.map(() => new Uint32Array(101))
      const all = new Uint32Array(101)
      wild.forEach((w,j) => {
        for (const a of otherPairs) for (const b of pairs) {
          const total = score([...a,...b,w])
          hist[j][total]++
          all[total]++
        }
      })
      wild.forEach((w,j) => {
        const below = new Uint32Array(102)
        for (let s = 0; s <= 100; s++) below[s+1] = below[s] + all[s] - hist[j][s]
        for (const a of triples) {
          const s = score([...a,single,w])
          byWildcard[j].games += below[101]
          byWildcard[j].wins += below[s]
          byWildcard[j].ties += below[s+1] - below[s]
        }
      })
    }
    byWildcard.forEach((row,j) => {
      if (id === breakfast && names[wild[j]] === 'Kokoreç') result.kokorec = row
      for (const field of ['games','wins','ties']) result[field] += row[field]
      if (!row.wins) result.winless++
    })
  }
  assert.equal(result.games,3_097_866_240)
  assert.equal(result.winless,0)
  return result
}

function replay(models, directory) {
  const rows = read(reports + directory + '/lineups.csv').toString('utf8').trim().split(/\r?\n/).slice(1)
  assert.equal(rows.length,100_000)
  const results = {}
  function record(key, margin) {
    const stats = results[key] ??= {games:0,wins:0,ties:0}
    stats.games++
    if (margin > 0) stats.wins++
    if (margin === 0) stats.ties++
  }
  for (const row of rows) {
    const [,,id,left,right] = row.split(',')
    const {groups,names,score} = models[id]
    const [a,b] = [left,right].map(s => s.split(' ').map(Number))
    const [x,y] = [a,b].map(ids => ids.filter(i => groups[3].includes(i)).length)
    const margin = score(a) - score(b)
    record('seatA',margin)
    if (x !== y) record(Math.max(x,y) + ' vs ' + Math.min(x,y), x > y ? margin : -margin)
    if (+id === breakfast) {
      const k = names.indexOf('Kokoreç')
      if (a.includes(k) || b.includes(k)) {
        record('kokorec',a.includes(k) ? margin : -margin)
        if ((a.includes(k) ? x : y) === 1) record('kokorecOnly',a.includes(k) ? margin : -margin)
      }
    }
  }
  return results
}

function check(previousFile,experiment = false) {
  const models = load(previousFile,experiment)
  const one = stress(models,1), two = stress(models,2)
  const history = process.argv.includes('--replay') ? replay(models,'simulation') : undefined
  const live = !previousFile && process.argv.includes('--live') ? replay(models,'live') : undefined
  const shared = experiment ? undefined : split(models)
  console.log(JSON.stringify({previousFile, experiment, one, two, shared, history, live}, null, 2))
  if (previousFile) {
    assert.equal(one.winless, experiment ? 0 : 13)
    assert.equal(two.winless, experiment ? 0 : 229)
  }
  assert.ok(one.kokorec.wins > 0 && one.kokorec.wins + one.kokorec.ties < one.kokorec.games)
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const prior = process.argv.indexOf('--previous')
  if (prior >= 0) {
    const file = process.argv[prior+1]
    assert.ok(file, 'Provide the original 1.2.0 asset path')
    check(file)
    if (process.argv.includes('--experiment')) check(file,true)
  }
  check()
}
