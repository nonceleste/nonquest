const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const APP = path.join(__dirname, '..', 'app', 'src', 'main');
const readFile = (file) => fs.readFileSync(file, 'utf8').replace(/\r\n/g, '\n');
const read = (name) => readFile(path.join(__dirname, 'src', name));

function inject(source, marker, content) {
  if (source.split(marker).length !== 2) throw new Error(`expected ${marker} exactly once`);
  return source.replace(marker, () => content);
}

function checked(source, filename) {
  new vm.Script(source, { filename });
  return source;
}

function buildEngine() {
  const quests = read('quests.js').replace(/\nmodule\.exports = .*\n?$/, '').trim();
  return checked(inject(read('main.js'), '/*__QUESTS__*/', quests), 'engine.js');
}

function logoParts() {
  const drawable = readFile(path.join(APP, 'res', 'drawable', 'ic_launcher_foreground.xml'));
  const parts = [...drawable.matchAll(/fillColor="([^"]+)" android:pathData="([^"]+)"/g)].map(([, fill, d]) => ({ fill, d }));
  if (parts.length !== 3) throw new Error('expected three parts in the logo drawable');
  return JSON.stringify(parts);
}

function buildLayout() {
  const source = inject(read('layout.js'), '__LOGO__', logoParts());
  return checked(inject(source, '__CSS__', JSON.stringify(read('layout.css'))), 'layout.js');
}

const OUTPUTS = { 'engine.js': buildEngine, 'layout.js': buildLayout };
const outputPath = (name) => path.join(APP, 'assets', name);

if (require.main === module) {
  fs.mkdirSync(path.join(APP, 'assets'), { recursive: true });
  for (const [name, build] of Object.entries(OUTPUTS)) fs.writeFileSync(outputPath(name), build());
}

module.exports = { OUTPUTS, outputPath };
