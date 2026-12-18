// No bundler or runtime services. Combine the classic Kotlin/JS modules in dependency order.
import { readFileSync, writeFileSync, copyFileSync, mkdirSync, readdirSync } from 'node:fs'
import { createHash } from 'node:crypto'
import { fileURLToPath } from 'node:url'
import { resolve } from 'node:path'
const root = fileURLToPath(new URL('../',import.meta.url))
const compiled = root + 'shared/build/compileSync/js/main/productionExecutable/kotlin/'
const output = resolve(root, process.argv[2] || 'build/site') + '/'
const loaded = new Set()
let js = ''
function append(name) {
  if (loaded.has(name)) return
  const text = readFileSync(compiled + name + '.js','utf8')
  for (const [, dep] of text.matchAll(/Its dependency '([^']+)' was not found/g)) append(dep)
  js += text.replace(/^\/\/# sourceMappingURL=.*$/gm,'') + '\n;\n'
  loaded.add(name)
}
append('Muzayede-shared')
mkdirSync(output,{recursive:true})
const files = readdirSync(root + 'web/').filter(file=>!file.endsWith('.md'))
for (const file of files) copyFileSync(root + 'web/' + file,output + file)
writeFileSync(output + 'engine.js',js)
files.push('engine.js')
for (const file of ['categories.json','categories_en.json','judge.bin']) {
  copyFileSync(root + 'app/src/main/assets/' + file,output + file)
  files.push(file)
}
for (const file of ['gavel.wav','victory.wav','music.wav']) {
  copyFileSync(root + 'app/src/main/res/raw/' + file,output + file)
  files.push(file)
}
// One fingerprint for the whole game, including the worker. Verify the actual
// distributed bytes before switching a previously installed offline copy.
const hash = createHash('sha256')
for (const file of files.sort()) hash.update(file).update(readFileSync(output + file))
const version = hash.digest('hex').slice(0,16)
const index = readFileSync(output+'index.html','utf8').replaceAll('__BUILD__',version)
writeFileSync(output+'index.html',index)
const integrity = {}
for (const file of files) {
  if (file==='sw.js' || file==='update.html') continue
  integrity[file]='sha256-'+createHash('sha256').update(readFileSync(output+file)).digest('base64')
}
const sw = readFileSync(output+'sw.js','utf8')
  .replace('__BUILD__',version).replace('__INTEGRITY__',JSON.stringify(integrity,null,2))
writeFileSync(output+'sw.js',sw)
console.log('Müzayede',version,output)
