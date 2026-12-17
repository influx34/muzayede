// Original score and effects. Regenerate from the repository with node scripts/audio.mjs.
import { writeFileSync } from 'node:fs'
const rate = 22050
const raw = new URL('../app/src/main/res/raw/', import.meta.url)
const { PI, sin, exp, tanh, min, abs, sqrt } = Math
const tau = PI * 2
const hz = n => 440 * 2 ** ((n - 69) / 12)
let seed = 17123
const noise = () => (seed = seed * 16807 % 2147483647) / 1073741824 - 1
const track = seconds => new Float64Array(Math.round(seconds * rate))

// Mix tails past the last bar back into the start for sample-accurate looping.
function mix(buf, start, duration, gain, voice) {
  const at = Math.round(start * rate)
  const len = Math.round(duration * rate)
  for (let i = 0; i < len; i++) {
    const t = i / rate
    buf[(at + i) % buf.length] += gain * voice(t) * min(1, (len-i) / 180)
  }
}

// Diffuse reflections with a short, dark tail. No repeat of the initial transient.
function room(buf, amount, loop = false) {
  const dry = buf.slice()
  for (const ms of [23, 29, 37, 41, 53, 61]) {
    const delay = Math.round(rate * ms / 1000)
    const line = new Float64Array(delay)
    let low = 0
    for (let i = loop ? -rate : 0; i < buf.length; i++) {
      const j = i < 0 ? buf.length + i : i
      const k = (i + rate) % delay
      low += .36 * (line[k] - low)
      line[k] = dry[j] * (.55 + noise()*.4) + low * .68
      if (i >= 0) buf[i] += low * amount
    }
  }
}

function save(name, buffer, rms, ceiling, loop = false) {
  let sum = 0, peak = 0
  for (let i = 0; i < buffer.length; i++) {
    if (!loop) buffer[i] *= min(1, (buffer.length - i) / (.12 * rate))
    sum += buffer[i] ** 2
    peak = Math.max(peak, abs(buffer[i]))
  }
  const gain = min(rms / sqrt(sum / buffer.length), ceiling / peak)
  const bytes = Buffer.alloc(44 + buffer.length * 2)
  bytes.write('RIFF')
  bytes.writeUInt32LE(bytes.length - 8, 4)
  bytes.write('WAVEfmt ', 8)
  bytes.writeUInt32LE(16, 16)
  bytes.writeUInt16LE(1, 20)
  bytes.writeUInt16LE(1, 22)
  bytes.writeUInt32LE(rate, 24)
  bytes.writeUInt32LE(rate * 2, 28)
  bytes.writeUInt16LE(2, 32)
  bytes.writeUInt16LE(16, 34)
  bytes.write('data', 36)
  bytes.writeUInt32LE(buffer.length * 2, 40)
  for (let i = 0; i < buffer.length; i++)
    bytes.writeInt16LE(Math.round(buffer[i] * gain * 32767), 44 + i*2)
  const db = x => (20 * Math.log10(x)).toFixed(1)
  console.log(name, buffer.length / rate + 's', db(peak*gain), 'dB peak', db(sqrt(sum / buffer.length)*gain), 'dB RMS')
  writeFileSync(new URL(name + '.wav', raw), bytes)
}

function gavel() {
  const hit = track(.46)
  // One contact excites a solid sounding board and a much shorter wooden knock.
  const modes = [[105,.13,.086],[177,.56,.063],[234,.78,.047],[369,.41,.032],
    [521,.45,.034],[811,.30,.021],[1261,.27,.013],[1835,.14,.009],[3170,.09,.006]]
  let low = 0
  mix(hit, 0, .45, 1, t => {
    low += .58 * (noise() - low)
    let x = low * 1.1 * exp(-t/.006)
    for (const [f,amp,time] of modes)
      x += amp * sin(tau*f*t*(1 + .046*exp(-t/.007))) * exp(-t/time)
    return tanh(x * 1.75) * min(1, t/.00054)
  })
  room(hit, .055)
  save('gavel', hit, .18, .90)
}

function victory() {
  const song = track(2.32)
  const brass = (at, note, duration, gain) => {
    mix(song, at, duration+.16, gain, t => {
      const a = tau*hz(note)*t*(1-.026*exp(-t/.023)) + .048*sin(32*t)
      const edge = .36 + .64*exp(-t/.16)
      return (1-exp(-t/.008))*exp(-t/1.1)*exp(-Math.max(0,t-duration)/.036) *
        (sin(a) + .32*sin(a*1.003) + edge*(.67*sin(2*a) + .31*sin(3*a) + .14*sin(4*a)))
    })
  }
  for (const [at,root,top] of [[0,48,64],[.144,52,67],[.27,55,72],[.476,53,69],[.61,55,71]]) {
    brass(at,root,.106,.5)
    brass(at,top,.113,.8)
  }
  for (const [n,g] of [[36,.76],[48,.5],[55,.29],[64,.37],[67,.45],[76,.8]])
    brass(.792,n,.83,g)
  for (const [i,n] of [72,76,79,84,88,91].entries()) {
    mix(song,.8+i*.065,1.1,.30-i*.025,t => {
      const a = tau * hz(n) * t
      return (1-exp(-t/.002)) * exp(-t/.217) * (sin(a) + .26*sin(2.01*a))
    })
  }
  for (const at of [0,.61,.792])
    mix(song,at,.42,.73,t => sin(tau*(t*68+.67*(1-exp(-t/.013)))) * exp(-t/.103))
  let last = 0
  mix(song,.792,1.16,.15,t => {
    const n = noise(), high = n-last
    last = n
    return high * exp(-t/.28)
  })
  room(song,.14)
  save('victory',song,.18,.90)
}

function music() {
  // 28 bars at 140 BPM. Each sixteenth is exactly 2,362.5 samples.
  const step = 60/140/4, song = track(28*16*step)
  const note = (p,len,gain,voice) => mix(song, p*step, len*step, gain, voice)
  const release = (t,d,r) => min(1, (d*step-t)/r)
  const hit = (p,v) => note(p,3.6,v,t => {
    const a = tau*(56*t + 1.75*(1-exp(-t/.016)))
    return (1-exp(-t/.0013)) * exp(-t/.095) *
      (tanh(1.58*sin(a)) + .19*sin(a*2.02) + .12*noise()*exp(-t/.005))
  })
  const snare = (p,v) => {
    let lp = 0
    note(p,2.5,v,t => {
      lp += .59*(noise()-lp)
      const a = tau*(183*t+.69*(1-exp(-t/.014)))
      return (1-exp(-t/.001))*exp(-t/.069) *
        (lp*1.5 + (sin(a)+.47*sin(1.687*a))*exp(-t/.047))
    })
  }
  const metal = (p,v,decay) => {
    let lp = 0, hp = 0
    note(p,4,v,t => {
      lp += .72*(noise()-lp)
      hp += .52*(lp-hp)
      return (lp-hp)*(1-exp(-t/.0013))*exp(-t/decay)
    })
  }
  const tick = (p,f,v) => note(p,1.4,v,t => {
    const a = tau*f*t
    return (1-exp(-t/.0015))*(sin(a)+.58*sin(1.74*a)+.85*noise())*exp(-t/.016)
  })

  // Short, dark pulse with octave reinforcement for smaller phone speakers.
  const pulse = (p,n,d,v) => note(p,d,v,t => {
    const a = tau*hz(n)*t*(1+.024*exp(-t/.018))
    const cut = exp(-t/.062)
    return (1-exp(-t/.004))*release(t,d,.031)*exp(-t/.33) *
      tanh(1.05*sin(a) + .73*sin(2*a) + .36*sin(3*a) + cut*(.26*sin(4*a)+.15*sin(6*a)))
  })
  // Three slightly detuned parts play a spiccato figure with a soft bow transient.
  const bow = (p,n,d,v) => {
    const speed = hz(n)*tau
    note(p,d,v,t => {
      const a = speed*t
      const edge = exp(-t/.094)
      const core = sin(a)+.52*sin(a*1.005)+.46*sin(a*.994)
      return (1-exp(-t/.011))*release(t,d,.046)*exp(-t/.16) *
        (core + .79*sin(2.002*a) + .5*sin(2.99*a) +
        edge*(.42*sin(4.01*a)+.35*sin(5*a)+.22*sin(6.97*a)+.13*noise()))
    })
  }
  // Wide-brass motif with a quieter answering echo and a short pitch scoop.
  const call = (p,n,d,v) => {
    for (const [delay,gain] of [[0,v],[3,v*.18],[6,v*.062]]) {
      const speed = tau*hz(n)
      note(p+delay,d+.6,gain,t => {
        const a = speed*t*(1-.018*exp(-t/.022)) + .065*sin(tau*5.2*t)
        const color = .32+.55*exp(-t/.16)
        return (1-exp(-t/.017))*release(t,d+.6,.118)*exp(-t/1.18) *
          (sin(a) + .48*sin(1.004*a) + .41*sin(.993*a)
          + color*(.91*sin(2*a) + .64*sin(3.006*a) + .48*sin(3.984*a) + .3*sin(5*a)))
      })
    }
  }
  const swell = (p,d) => {
    let low = 0
    note(p,d,.14,t => {
      const x = t/(d*step)
      low += (.08+x*.39)*(noise()-low)
      return x*x*(low+.19*sin(tau*t*(185+128*x*x)))
    })
  }

  // A minor. The dominant uses G sharp. The upper neighbor B keeps the tonic open.
  const chords = {
    a:[33,57,60,64,71], f:[29,57,60,65,72], c:[36,55,60,64,67],
    g:[31,55,59,62,69], d:[38,57,62,65,69], e:[28,56,59,64,71]
  }
  const sequence = 'aafe' + 'afcgdfae' + 'afde' + 'afcgfdae' + 'fade'
  const theme = [
    [[0,64,4],[6,69,3],[10,71,2],[12,72,4]],
    [[0,69,6],[8,65,3],[12,64,3]],
    [[0,67,6],[7,64,2],[10,67,2],[12,72,4]],
    [[0,71,6],[8,67,3],[12,62,3]],
    [[0,65,5],[6,69,3],[10,72,2],[12,74,4]],
    [[0,72,6],[8,69,4],[14,65,2]],
    [[0,64,4],[6,60,3],[10,64,2],[12,69,4]],
    [[0,68,6],[8,71,3],[12,68,2]]
  ]
  for (const [bar,key] of [...sequence].entries()) {
    const at = bar*16
    const [root,...strings] = chords[key]
    const bridge = bar>=12 && bar<16
    const full = bar>=16 && bar<24
    const cadence = [3,11,15,23,27].includes(bar)
    const cut = bar===15 || bar===27
    const accents = bar%2 ? [0,3,6,10,12,14] : [0,3,6,8,11,14]
    const pattern = bar%2 ? [0,2,1,3,0,1,2,1,0,2,1,3,2,1,2,3] :
      [0,1,2,3,1,2,0,2,3,2,1,0,1,2,1,2]
    for (let s=0;s<16;s++) {
      if (cut && s>=14) break
      const p = at+s
      const accent = accents.includes(s)
      if (!bridge || s%2===0 || bar>=14) {
        const pitch = strings[pattern[s]]
        bow(p+.015,pitch,accent?1.85:1.28,(accent ? .139 : .082)*(1+.06*noise()))
        if (accent) bow(p+.05,pitch-12,1.93,.102)
      }
      if (s%2===0) {
        tick(p,s%4===0?1240:879,bridge ? .091 : .039)
        metal(p+.032,s%4===0 ? .133 : .204,s===14 ? .062 : .027)
      } else if (full || cadence) metal(p+.057,.099,.018)
      if (accent && (!bridge || s===0 || s===8 || bar===15)) {
        pulse(p,root+(s===11 || s===10?12:0),s===0 || s===8?2.8:1.79,s%8===0 ? .58 : .46)
      }
      const kicks = bridge ? [0,8] : full ? [0,4,8,12] : bar%2 ? [0,6,10,14] : [0,3,8,11]
      if (kicks.includes(s)) hit(p,.85)
      if (s===4 || s===12) snare(p+.036,bridge ? .16 : .39)
      if (cadence && s>=8 && s!==12 && (s%2===0 || cut)) snare(p,.064+(s-8)*.032)
    }
    if ([0,4,12,16,24].includes(bar)) metal(at,.42,.19)
    if (cadence) swell(at-8,cut?21.8:23.9)
    if ((bar>=4 && bar<12) || full) {
      for (const [off,n,d] of theme[bar-(full?16:4)]) {
        call(at+off,n,d,.176)
        if (full) call(at+off,n-12,d,.116)
      }
    } else if (bridge) {
      call(at+2,strings[2]-12,11,.117)
      call(at+6,strings[3],7,.089)
    } else {
      call(at,strings[2]-12,3,.143)
      call(at+6,strings[1]-12,2,.132)
      if (bar>=24) call(at+10,[69,72,74,71][bar-24],3,.141)
    }
  }
  room(song,.095,true)
  // Round coincident drum peaks without attenuating the following notes.
  for (let i=0;i<song.length;i++) song[i] = tanh(song[i]*.81)
  save('music',song,.071,.43,true)
}

gavel()
victory()
music()
