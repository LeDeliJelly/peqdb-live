// Independent oracle: compare the bridge's coefficients to the downloaded site's actual functions.
import fs from 'node:fs';
import vm from 'node:vm';
import {execFileSync} from 'node:child_process';
const source=fs.readFileSync('research/peqdb-index.js','utf8');
const sandbox={Math};vm.createContext(sandbox);
for(const name of ['hS','gS','_S']){
  const start=source.indexOf(`function ${name}(`),end=source.indexOf('function ',start+10);
  vm.runInContext(source.slice(start,end),sandbox);
}
const output=execFileSync('java',['-cp','build/math-tests','app.peqdblive.EqMathOracle'],{encoding:'utf8'});
let worst=0,count=0;
for(const row of output.trim().split('\n')){
  const [type,...values]=row.split(',');const [f,g,q,...actual]=values.map(Number);
  const expected=sandbox[{PK:'hS',LSC:'gS',HSC:'_S'}[type]](f,g,q,48000);
  actual.forEach((v,i)=>{worst=Math.max(worst,Math.abs(v-expected[i]));});count++;
}
if(worst>1e-11)throw Error(`PEQDB coefficient mismatch ${worst}`);
console.log(`${count} original-site coefficient comparisons passed; maximum absolute difference ${worst}`);
