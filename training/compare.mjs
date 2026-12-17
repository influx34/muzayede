// Run after the simulation and fit.mjs. Baseline results never enter model training.
import { readFileSync } from 'node:fs'
import { strict as assert } from 'node:assert'
const load = path => readFileSync(new URL('../app/build/reports/'+path, import.meta.url),'utf8')
  .trim().split(/\r?\n/).slice(1).map(row=>row.split(',').map(Number))
const reference = load('simulation/reference.csv').sort((a,b)=>a[0]-b[0])
const comparison = load('training/comparisons.csv')
assert.equal(reference.length,210)
assert.equal(comparison.length,210)
for(const [label,rows] of [['tr',comparison.slice(0,105)],['en',comparison.slice(105)],['all',comparison]]) {
  let baseline=0, learned=0, beforeError=0, afterError=0, firstPass=0, firstError=0
  for (const [id,series,a,b,c,d,e,f] of rows) {
    const [index,t,left,right] = reference[id]
    assert.equal(index,id)
    assert.equal(t,series)
    const winner=Math.sign(a-b)
    if (winner===Math.sign(left-right)) baseline++
    if (winner===Math.sign(c-d)) learned++
    if (winner===Math.sign(e-f)) firstPass++
    firstError+=Math.abs(a-e)+Math.abs(b-f)
    beforeError+=Math.abs(a-left)+Math.abs(b-right)
    afterError+=Math.abs(a-c)+Math.abs(b-d)
  }
  console.log({label, matches:rows.length, baseline, firstPass, learned, firstMAE:firstError/(2*rows.length),
    baselineMAE:beforeError/(2*rows.length), trainedMAE:afterError/(2*rows.length)})
}
