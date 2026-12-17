// The same vector marks and stage proportions as the Compose app.
const marks = {
  Play: 'M7 4 L20 12 7 20Z',
  Cup: 'M6 4 H18 V10 Q18 16 12 16 Q6 16 6 10 Z M6 6 H2 Q2 13 7 13 M18 6 H22 Q22 13 17 13 M12 16 V20 M7 21 H17',
  Clock: 'M3 11 A9 9 0 1 1 5 18 M3 5 V11 H9 M12 7 V12 L16 14',
  Book: 'M12 6 Q8 3 2 5 V19 Q7 17 12 20 Q17 17 22 19 V5 Q16 3 12 6 V20',
  Back: 'M20 12 H4 M11 5 L4 12 11 19',
  Next: 'M9 5 L16 12 9 19',
  Plus: 'M5 12 H19 M12 5 V19',
  Minus: 'M5 12 H19',
  Cross: 'M5 5 L19 19 M19 5 L5 19',
  Dice: 'M5 3 H19 Q21 3 21 5 V19 Q21 21 19 21 H5 Q3 21 3 19 V5 Q3 3 5 3 Z M8 8h.2 M16 8h.2 M12 12h.2 M8 16h.2 M16 16h.2',
  Check: 'M4 12 L10 18 L20 6',
  Sound: 'M3 9 H7 L13 4 V20 L7 15 H3 Z M16 9 Q19 12 16 15 M19 5 Q25 12 19 19',
  Mute: 'M3 9 H7 L13 4 V20 L7 15 H3 Z M17 10 L22 15 M22 10 L17 15',
  Edit: 'M4 16 L16 4 Q18 2 20 4 Q22 6 20 8 L8 20 3 21 Z M14 6 L18 10',
  Share: 'M9 12 A3 3 0 1 1 3 12 A3 3 0 1 1 9 12 M21 5 A3 3 0 1 1 15 5 A3 3 0 1 1 21 5 M21 19 A3 3 0 1 1 15 19 A3 3 0 1 1 21 19 M9 10 L15 6 M9 14 L15 18',
  Coin: 'M21 12 A9 9 0 1 1 3 12 A9 9 0 1 1 21 12 M12 8 L15 12 L12 16 L9 12 Z',
  Gavel: 'M3 9 L11 2 17 9 9 16 Z M14 12 L21 20 M3 21 H13 M4 7 L11 15 M9 3 L16 11',
  Sliders: 'M3 7 H8 M12 7 H21 M3 17 H13 M17 17 H21 M12 7 A2 2 0 1 1 8 7 A2 2 0 1 1 12 7 M17 17 A2 2 0 1 1 13 17 A2 2 0 1 1 17 17',
  Install: 'M5 14V20H19V14 M12 3V15 M7 8L12 3 17 8',
  More: 'M5 7H19 M5 12H19 M5 17H19',
  Reload: 'M21 11A9 9 0 1 0 19 18 M16 11H21V6',
  Search: 'M18 10A7 7 0 1 1 4 10A7 7 0 1 1 18 10 M16 15L21 20'
}

function icon(name) {
  return `<svg viewBox="0 0 24 24" class="icon" aria-hidden="true"><path d="${marks[name]}" ${name === 'Play' ? 'fill="currentColor" stroke="none"' : ''}/></svg>`
}

function stage(trophy = false) {
  const stops = colors => colors.map((v,i) => `<stop offset="${i/(colors.length-1)}" stop-color="#${v}"/>`).join('')
  const metal = stops(['aa4b16','ffaa24','ffea87','fff4c0','ffc137','d96b0d','ffd760'])
  const block = (x,y,w,h,r,paint='metal') => `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}" fill="url(#${paint})"/>`
  const spark = (x,y,r,fill) => `<path fill="${fill}" transform="translate(${x} ${y}) scale(${r/10})" d="M0 -10L2 -2L8 0L2 2L0 10L-2 2L-8 0L-2 -2Z"/>`
  const lights = ['#69b0ff','#ff82ba'].map((color,i) => `
    <g transform="${i ? 'translate(340 0) scale(-1 1)' : ''}">
      <path fill="url(#ray${i})" d="M18 2L96 170H30Z M45 2L128 170H62Z M72 2L203 170H118Z"/>
      ${[0,1,2].map(n => `<g transform="translate(${37-n*11} ${77-n*4})">
        <circle r="17" fill="url(#light${i})"/><circle r="3" fill="${color}"/><circle r="1.7" fill="#fff"/>
        <path d="M5 8L20 29" stroke="${color}" stroke-width="4" stroke-dasharray=".4 8" stroke-linecap="round" opacity=".35"/>
      </g>`).join('')}
    </g>`).join('')
  return `<svg class="stage" viewBox="0 0 340 192" aria-hidden="true">
    <defs>
      <linearGradient id="metal">${metal}</linearGradient>
      <linearGradient id="wood">${stops(['422038','954428','57243a','241936'])}</linearGradient>
      <linearGradient id="band" x1="0" y1="0" x2="0" y2="1">${stops(['fff69c','ffb527','be540a','f69114'])}</linearGradient>
      <linearGradient id="rim">${stops(['69b0ff','5d5186','ff82ba'])}</linearGradient>
      <radialGradient id="floor"><stop stop-color="#524d85"/><stop offset="1" stop-color="#25263f" stop-opacity=".3"/></radialGradient>
      <radialGradient id="halo"><stop stop-color="#574283" stop-opacity=".45"/><stop offset="1" stop-color="#574283" stop-opacity="0"/></radialGradient>
      ${['#69b0ff','#ff82ba'].map((h,i) => `<linearGradient id="ray${i}" x1="0" y1="0" x2="0" y2="1">
        <stop stop-color="${h}" stop-opacity="0"/><stop offset=".6" stop-color="${h}" stop-opacity=".11"/><stop offset="1" stop-color="${h}" stop-opacity="0"/>
      </linearGradient><radialGradient id="light${i}"><stop stop-color="${h}" stop-opacity=".66"/><stop offset="1" stop-color="${h}" stop-opacity="0"/></radialGradient>`).join('')}
    </defs>
    <circle cx="170" cy="100" r="120" fill="url(#halo)"/>
    ${lights}
    <ellipse cx="170" cy="161" rx="162" ry="24" fill="url(#floor)"/>
    <g fill="none" stroke="url(#rim)"><ellipse cx="170" cy="160" rx="145" ry="19.5" stroke-width="1.4"/><ellipse cx="170" cy="160" rx="128" ry="14" stroke-width=".6"/></g>
    ${block(109,146,122,19,7,'wood')}${block(107,155,126,6,3)}${block(117,138,106,16,5)}${block(119,140,102,9,4,'wood')}
    ${trophy ? `<g class="cup">
      <path d="M131 43C72 31 109 94 145 88 M209 43C268 31 231 94 195 88" fill="none" stroke="#ffd05b" stroke-width="9"/>
      ${block(159,88,22,42,6)}${block(141,124,58,12,5)}
      <path d="M121 26H219C215 137 125 137 121 26Z" fill="url(#metal)"/>
      ${block(116,22,108,12,5)}${spark(170,64,22,'#ac5818')}${spark(169,62,21,'white')}
    </g>` : `<g transform="rotate(-36 161 75)"><g class="hammer">
      ${block(153,73,21,101,8,'wood')}${block(155,82,5,80,2,'band')}${block(151,95,25,10,3)}${block(151,157,25,14,5)}
      ${block(112,37,102,57,10,'wood')}${block(119,37,88,57,7,'band')}
      ${block(104,32,20,68,6)}${block(202,32,20,68,6)}${block(126,38,7,55,1)}${block(193,38,7,55,1)}
      <path d="M136 43H192" stroke="#fffacd" stroke-width="3" stroke-linecap="round"/>
      <circle cx="163" cy="66" r="15" fill="#c66e14"/><circle cx="163" cy="66" r="13.5" fill="none" stroke="#ffd05b" stroke-width="1.6"/>
      ${spark(163,66,10,'#ffed97')}
    </g></g>`}
    <g class="spark">${spark(80,74,6,'#ffd05b')}${spark(115,26,9,'#fff')}${spark(241,39,7,'#ffd05b')}${spark(260,111,9,'white')}${spark(88,128,7,'#ffd05b')}</g>
  </svg>`
}
