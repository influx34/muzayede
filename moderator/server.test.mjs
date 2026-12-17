import { test } from 'node:test'
import { strict as assert } from 'node:assert'
import { chatModel, moderatorServer } from './server.mjs'

const criteria = [
  { name: 'Lezzet', weight: 30 }, { name: 'Renk', weight: 30 },
  { name: 'Çeşitlilik', weight: 20 }, { name: 'Denge', weight: 20 }
]
const pool = { groups: [['Çilek'], ['Üzüm'], ['Kumkuat'], ['Hıyar']], criteria }
const plan = { title: 'Meyveler', count: 4 }
const judge = { title: plan.title, criteria, rosters: [['Çilek', 'Üzüm'], ['Kumkuat', 'Hıyar']] }
const review = { scores: [25, 24, 14, 14], strength: 'Lezzet', weakness: 'Denge', comment: 'Taptaze!' }

async function endpoint(t, predict, minute = 8, day = 200) {
  const server = moderatorServer(predict, minute, day)
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  t.after(() => new Promise(resolve => server.close(resolve)))
  return (path, body) => fetch('http://127.0.0.1:' + server.address().port + path, {
    method: 'POST', headers: { 'content-type': 'application/json; charset=utf-8' },
    body: JSON.stringify(body)
  })
}

test('Havuz ve jüri sözleşmeleri UTF-8 ile çalışıyor', async t => {
  const post = await endpoint(t, async (_, body) => body.rosters ? { reviews: [review, review] } : pool)
  assert.deepEqual(await (await post('/plan', plan)).json(), pool)
  assert.deepEqual(await (await post('/judge', judge)).json(), { reviews: [review, review] })
})

test('Fazladan bilgi, geçersiz ağırlık ve tanımsız uç nokta modele gitmiyor', async t => {
  let calls = 0
  const post = await endpoint(t, async () => { calls++ })
  assert.equal((await post('/judge', { ...judge, budget: 999 })).status, 400)
  assert.equal((await post('/judge', { ...judge, criteria: criteria.slice(1) })).status, 400)
  assert.equal((await post('/plan', { ...plan, count: 99 })).status, 400)
  assert.equal((await post('/other', plan)).status, 404)
  assert.equal(calls, 0)
})

test('Yinelenen ürün ve taşan puan yanıta yansımıyor', async t => {
  const post = await endpoint(t, async (_, body) => body.rosters
    ? { reviews: [review, { ...review, scores: [31, 30, 15, 18] }] }
    : { groups: [['Çilek'], ['çilek'], ['Erik'], ['Muz']], criteria })
  assert.equal((await post('/plan', plan)).status, 502)
  assert.equal((await post('/judge', judge)).status, 502)
})

test('Çağrı sınırı ve model hatasının gizliliği', async t => {
  const post = await endpoint(t, async () => { throw new Error('gizli') }, 1)
  const failed = await post('/plan', plan)
  assert.equal(failed.status, 502)
  assert.deepEqual(await failed.json(), {})
  assert.equal((await post('/plan', plan)).status, 429)
})

test('Model adresi açık HTTP veya anahtar içeren URL olamaz', () => {
  for (const url of ['http://example.org', 'https://user@host', 'https://host/?key=value']) {
    assert.throws(() => chatModel({ MODEL_URL: url, MODEL_KEY: 'x', MODEL_NAME: 'y' }))
  }
})
