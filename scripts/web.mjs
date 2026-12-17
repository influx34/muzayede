// No bundler or runtime services. Combine the classic Kotlin/JS modules in dependency order.
import { readFileSync, writeFileSync, copyFileSync, cpSync, mkdirSync, readdirSync } from 'node:fs'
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
cpSync(root + 'web/',output,{ recursive:true, filter: file => !file.endsWith('.md') })
writeFileSync(output + 'engine.js',js)
for(const file of ['categories.json','categories_en.json','judge.bin']) {
  copyFileSync(root + 'app/src/main/assets/' + file,output + file)
}
for (const file of ['gavel.wav','victory.wav','music.wav']) {
  copyFileSync(root + 'app/src/main/res/raw/' + file,output + file)
}
const hash = createHash('sha256')
for (const file of readdirSync(output).sort()) hash.update(readFileSync(output + file))
const version = hash.digest('hex').slice(0,16)
const sw = readFileSync(output + 'sw.js','utf8')
writeFileSync(output + 'sw.js',sw.replace(/const cacheName = prefix [^\n]+/, "const cacheName = prefix + '"+version+"'"))
console.log('Müzayede',version,output)
