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
  // Sixteen bars, 100 bpm. A swung eighth sits just behind the middle of each beat.
  const beat = .6, song = track(64*beat)
  const play = (at,beats,gain,voice) => mix(song,at*beat,beats*beat,gain,voice)
  const bass = (at,n,len,vel) => play(at,len,vel,t => {
    const a = tau*hz(n)*t*(1 + .022*exp(-t/.04))
    return (1-exp(-t/.004))*exp(-t/.42)*min(1,(len*beat-t)/.084) *
      (sin(a) + .53*sin(2*a)*exp(-t/.28) + .3*sin(3*a)*exp(-t/.15) + .15*sin(5*a)*exp(-t/.055))
  })
  const keys = (at,n,len,gain) => play(at,len,gain,t => {
    const a = tau*hz(n)*t
    const tine = .46*exp(-t/.12)*sin(a*2.004)
    return (1-exp(-t/.008))*exp(-t/.65)*min(1,(len*beat-t)/.13) *
      (sin(a+tine) + .28*sin(a*.997) + .12*sin(2.002*a)*exp(-t/.32))
  })
  const lead = (at,n,v) => play(at,2.4,v,t => {
    const a = tau*hz(n)*t + .055*sin(tau*4.9*t)
    return (1-exp(-t/.004))*exp(-t/.31) *
      (sin(a)+.24*sin(a*2.002)*exp(-t/.15)+.36*sin(a*3.982)*exp(-t/.052))
  })
  const kick = (at,v) => play(at,.58,v,t =>
    (1-exp(-t/.003))*sin(tau*(t*65+.91*(1-exp(-t/.018))))*exp(-t/.087))
  const brush = (at,v,len) => {
    let prev = 0
    play(at,.5,v,t => {
      const n = noise()
      const x = n-prev
      prev += .83*x
      return (1-exp(-t/.004))*exp(-t/len)*x
    })
  }
  const rim = (at,v) => play(at,.3,v,t => (1-exp(-t/.001)) *
    (sin(tau*475*t)+.67*sin(tau*743*t)+.8*noise())*exp(-t/.019))

  // Root, passing note, keys, melody (offset within bar and pitch).
  const bars = [
    [38,42,[53,60,64,69],[[.56,76],[1,77],[1.56,81],[2.56,76],[3,72]]],
    [31,35,[53,59,64,69],[[.56,71],[1.56,74],[2,76],[3.56,74]]],
    [36,35,[52,59,62,67],[[0,72],[1.56,67],[2.56,69]]],
    [33,37,[55,61,65,69],[[2,69],[2.56,72],[3,73]]],
    [38,42,[53,60,64,69],[[0,74],[.56,76],[1,77],[2.56,81],[3,84]]],
    [31,35,[53,59,64,67],[[.56,83],[1,79],[1.56,76],[2.56,74]]],
    [36,35,[52,57,62,67],[[0,72],[1.56,76],[3,67]]],
    [36,40,[52,59,62,67],[[3.56,72]]],
    [41,40,[57,60,64,67],[[0,76],[1.56,79],[2,81],[3.56,76]]],
    [40,39,[55,59,62,67],[[1,74],[1.56,71],[2.56,67]]],
    [38,37,[53,60,64,69],[[.56,69],[1,72],[1.56,76],[2.56,74],[3.56,72]]],
    [33,37,[55,61,64,69],[[0,73],[2,69]]],
    [38,42,[53,60,64,69],[[.56,76],[1,77],[1.56,81],[2.56,76],[3,72]]],
    [31,35,[53,59,64,67],[[.56,71],[1.56,74],[2,76],[2.56,79],[3.56,74]]],
    [36,35,[52,59,62,67],[[0,72],[2,67],[2.56,64]]],
    [33,37,[55,61,65,69],[[2.56,69],[3,73],[3.56,74]]]
  ]
  bars.forEach(([root,pickup,chord,melody],i) => {
    const at = i*4
    bass(at,root,1.27,.53)
    bass(at+1.56,root+7,.37,.28)
    bass(at+2,root+12,.83,.34)
    bass(at+3.04,pickup,.77,.32)
    const comp = i%2 ? [[.04,1.1,.13],[1.56,1.5,.148],[3.56,.43,.09]] :
      [[.03,1.9,.15],[2.56,1.24,.126]]
    for (const [off,len,v] of comp)
      chord.forEach((n,k) => keys(at+off+k*.015,n,len,v*(1+.07*noise())))
    for (const [off,n] of melody) lead(at+off+.013,n,(off%1?.263:.313)+noise()*.018)
    kick(at,.36)
    kick(at+2.56,.23)
    for(let j=0;j<4;j++) {
      brush(at+j+.016,.036,.04)
      brush(at+j+.566,.059,j===3?.053:.030)
    }
    rim(at+1.023,.092)
    rim(at+3.018,.112)
    if(i%4===3) brush(at+3.28,.062,.1)
  })
  room(song,.103,true)
  save('music',song,.059,.53,true)
}

gavel()
victory()
music()
