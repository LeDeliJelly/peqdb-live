// The native prompt validates the page origin; no Java object is exposed to frames.
window.__peqLive=true;
window.__peqNative=(type,data={})=>{const reply=window.prompt('__PEQDB_LIVE__',JSON.stringify({type,...data}));try{return JSON.parse(reply||'{}')}catch{return {}}};
const __peqInitial=window.__peqNative('profile');
window.__peqRoute=__peqInitial.routeKey||'';
window.__peqRestore=__peqInitial.profile||null;
window.__peqComp=window.__peqRestore?.correction||[];
window.__peqPreference=window.__peqRestore?.preference||[];
window.__peqSelection=window.__peqRestore?.selection||null;
window.__peqHeadphone=window.__peqRestore?.headphone||'';
window.__peqMode='circle';
window.__peqView=window.__peqRestore?.view||'circle';
window.__peqResult=window.__peqRestore?.result||null;
window.__peqLast=window.__peqRestore||null;
window.__peqSourceSavedId=window.__peqRestore?.savedId||'';
const __peqClone=value=>JSON.parse(JSON.stringify(value));
const __peqSignature=state=>JSON.stringify([state?.selection,state?.correction,state?.preference,state?.position]);
window.__peqResultSignature=window.__peqResult?__peqSignature(window.__peqLast):'';
window.__peqRestoreCircle=controls=>{const p=window.__peqRestore?.position;if(!p||typeof p.mirror!=='boolean'||!Number.isFinite(p.rotation))return;controls.mirror(p.mirror);controls.rotation(p.rotation);controls.visual(p.visualRotation||0);controls.x(p.x);controls.y(p.y)};
window.__peqSetCorrection=(filters,headphone,mode='circle')=>{window.__peqComp=filters||[];window.__peqHeadphone=headphone||'';window.__peqMode=mode};
window.__peqCacheResult=(result,state=window.__peqLast)=>{window.__peqResult=result;window.__peqResultSignature=__peqSignature(state)};
window.__peqShowResult=(result,personalized,headphone)=>{
  if(!personalized){window.__peqComp=result.filters;window.__peqPreference=[];window.__peqHeadphone=headphone;window.__peqMode='preset'}
  window.__peqCacheResult(result);window.__peqView='result';
};
window.__peqApply=filters=>{
  const same=(a,b)=>a&&b&&['type','f0','gain','Q'].every(k=>a[k]===b[k]);
  const equal=(a,b)=>a?.length===b?.length&&a.every((f,i)=>same(f,b[i]));
  let comp=window.__peqComp,preference=window.__peqPreference,finalized=null;
  if(filters.length){
    if(window.__peqView==='result'&&window.__peqResult&&equal(filters,window.__peqResult.filters))finalized=filters;
    else{
      if(!comp.every((f,i)=>same(f,filters[i]))){if(window.__peqMode==='circle')throw Error('PEQDB filter grouping changed; refusing ambiguous correction');comp=filters}
      preference=filters.slice(comp.length);
    }
  }
  if(!window.__peqRoute)window.__peqRoute=window.__peqNative('profile').routeKey||'';
  const state={correction:comp,preference,headphone:window.__peqHeadphone,selection:window.__peqSelection,position:window.__peqPosition||window.__peqRestore?.position||null,routeKey:window.__peqRoute,view:window.__peqView,finalizedFilters:finalized,siteEnabled:filters.length>0};
  const signature=__peqSignature(state);
  if(signature!==__peqSignature(window.__peqLast))window.__peqSourceSavedId='';
  if(window.__peqResult&&signature===window.__peqResultSignature)state.result=window.__peqResult;
  else if(window.__peqView==='result'&&window.__peqResult)state.result=window.__peqResult;
  state.savedId=window.__peqSourceSavedId;
  state.savedName=state.savedId?(window.__peqRestore?.savedName||''):'';
  window.__peqPreference=preference;window.__peqLast=state;
  window.__peqNative('apply',state);
};
window.__peqExternalPlayer=(anchor,props)=>{
  const song={filename:'System audio',l:{fft:[],lufs:0},volume:1,pos:0};props.setInst?.({getPlaying:()=>song,getSelected:()=>song});
  const card=document.createElement('div');card.style.cssText='padding:10px 14px;border:1px solid #3c485b;border-radius:16px;font:12px system-ui;background:#172130;color:#dce6f5';
  card.textContent='Play music in another app. Finalize opens PEQDB’s results; Save adds all exports to your library.';anchor.before(card);
};
window.__peqManualSave=async()=>{
  try{
    await window.__peqPending;
    if(!window.__peqLast?.correction?.length&&!window.__peqLast?.preference?.length)throw Error('Select headphones and start an EQ first.');
    let state=__peqClone(window.__peqLast),result;
    if(window.__peqResult&&__peqSignature(state)===window.__peqResultSignature)result=window.__peqResult;
    else if(window.__peqView==='result'&&window.__peqResult)result=window.__peqResult;
    else{
      if(!window.__peqMakeResult)throw Error('Finalize an EQ before saving exports.');
      const prepared=await window.__peqMakeResult();state=prepared.state;result=prepared.result;
      window.__peqCacheResult(result,state);
    }
    state.result=result;
    const reply=window.__peqNative('manualSaveBundle',{bundle:{schemaVersion:1,state,result}});
    if(!reply.ok)throw Error(reply.error||'The app could not receive this EQ.');
  }catch(error){window.__peqNative('manualSaveError',{message:String(error.message||error)})}
};
window.__peqDownload=async(blob,name)=>{
  try{window.__peqNative('download',{name,text:await blob.text(),mime:blob.type||'text/plain'})}
  catch(error){window.__peqNative('downloadError',{message:String(error.message||error)})}
};
