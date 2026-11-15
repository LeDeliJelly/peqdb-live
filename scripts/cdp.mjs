// Debug only our APK's WebView through its ADB devtools socket.
const targets=await(await fetch('http://localhost:9223/json')).json();
const target=targets.find(t=>t.url.startsWith('https://peqdb.com/'));
if(!target)throw Error('PEQDB Live WebView is not available');
const ws=new WebSocket(target.webSocketDebuggerUrl);
await new Promise((r,j)=>{ws.onopen=r;ws.onerror=j});
let next=0;const pending=new Map();
ws.onmessage=e=>{const m=JSON.parse(e.data);if(m.id&&pending.has(m.id)){pending.get(m.id)(m);pending.delete(m.id)}};
const send=(method,params={})=>new Promise(resolve=>{const id=++next;pending.set(id,resolve);ws.send(JSON.stringify({id,method,params}))});
const expression=process.argv.slice(2).join(' ')||'({url:location.href,text:document.body.innerText,live:window.__peqLive,last:window.__peqLast})';
const result=await send('Runtime.evaluate',{expression,awaitPromise:true,returnByValue:true,userGesture:true});
console.log(JSON.stringify(result.result||result,null,2));ws.close();
