import fs from 'node:fs';import vm from 'node:vm';import assert from 'node:assert/strict';
let source=fs.readFileSync('research/peqdb-index.js','utf8');
for(const p of JSON.parse(fs.readFileSync('app/assets/adapter.json','utf8')).patches){assert.equal(source.split(p.from).length,2,p.name);source=source.replace(p.from,p.to);}
const start=source.indexOf('async function te(',source.indexOf('function JG('));const end=source.indexOf('function ne()',start);
const sent=[];const context={window:{},n:{getSelected:()=>({l:{fft:[]}})},ee:async()=>[[{type:'PK',f0:3000,gain:2,Q:1}],1,.5],
  I:()=>{},C:{},w:{},t:{comp:[{type:'PK',f0:1000,gain:-3,Q:2}],loud:{},sys:{}},E:[],T:null,
  Ew:()=>0,o:Promise.resolve([]),s:Promise.resolve([]),ES:()=>[],m:[],TS:(_sys,filters)=>sent.push(filters)};
vm.createContext(context);await vm.runInContext(source.slice(start,end)+'te(.7,-.4,true,1.2)',context);
assert.equal(sent.length,1);assert.equal(sent[0].length,2);assert.equal(sent[0][0].f0,1000);assert.equal(sent[0][1].f0,3000);
assert.equal(context.window.__peqPosition.x,.7);assert.equal(context.window.__peqPosition.mirror,true);
console.log('Adapted Neural Circle inference path sends correction + preference and saves coordinates');
