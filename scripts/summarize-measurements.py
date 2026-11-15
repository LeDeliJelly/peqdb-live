"""Summarize downstream Spotify measurements and preserve reviewable evidence."""
from pathlib import Path
import json,math,shutil,sys
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
import numpy as np

root=Path(__file__).resolve().parents[1]
out=root/'verification';out.mkdir(exist_ok=True)
prefixes=sys.argv[1:] or ['buds','qudelix-final']
bands=[(50,300),(300,1000),(1000,3000),(3000,8000),(8000,16000)]
labels=['50–300 Hz','300 Hz–1 kHz','1–3 kHz','3–8 kHz','8–16 kHz']
results=[]
fig,axes=plt.subplots(len(prefixes),1,figsize=(10,4.2*len(prefixes)),squeeze=False,constrained_layout=True)
for index,prefix in enumerate(prefixes):
    states={};meters={};level={}
    for name in ['a','b','correction-only','preference-only','bypass','a-repeat']:
        for kind in ['state','meter']:
            source=root/f'research/{prefix}-{name}-{kind}.json'
            data=json.loads(source.read_text());shutil.copy2(source,out/source.name)
            (states if kind=='state' else meters)[name]=data
        m=meters[name];rate=m['samplingRateMilliHz']/1000;size=m['captureSize']
        level[name]=[10*math.log10(max(1e-30,sum(p for k,p in enumerate(m['fftPower']) if lo<=k*rate/size<hi))) for lo,hi in bands]
    a=states['a'];b=states['b'];assert a['filters']['correction']==b['filters']['correction']
    item={'device':a['route'],'headphones':a['headphone'],'rateHz':meters['a']['samplingRateMilliHz']/1000,
        'correctionFilters':a['correctionCount'],'preferenceFilters':a['preferenceCount'],
        'correctionUnchangedOnCircleMove':True,'preferenceChanged':a['filters']['preference']!=b['filters']['preference'],
        'bandsHz':bands,'bandPowerDb':level,
        'repeatRmsDifferenceDb':(meters['a-repeat']['rmsMilliBel']-meters['a']['rmsMilliBel'])/100,
        'circleBandChangeDb':[y-x for x,y in zip(level['a'],level['b'])],
        'repeatBandChangeDb':[y-x for x,y in zip(level['a'],level['a-repeat'])],
        'rmsDb':{name:m['rmsMilliBel']/100 for name,m in meters.items()}}
    results.append(item)
    ax=axes[index,0];x=np.arange(len(bands));width=.19
    for j,(name,title,color) in enumerate([('b','Circle moved','#126e82'),('correction-only','Preference disabled','#de9a29'),('preference-only','Correction disabled','#9556a6'),('a-repeat','Repeat reference','#8b949e')]):
        ax.bar(x+(j-1.5)*width,np.array(level[name])-np.array(level['a']),width,label=title,color=color)
    ax.axhline(0,color='#344054',linewidth=.8);ax.set_xticks(x,labels);ax.set_ylabel('Band power change from reference (dB)')
    ax.set_title(f"{a['headphone']} · {item['rateHz']/1000:g} kHz mixer",loc='left',weight='bold');ax.grid(axis='y',alpha=.18);ax.set_axisbelow(True)
    ax.legend(loc='best',ncol=2,fontsize=8)
fig.suptitle('Repeated Spotify passage: measured after the session DSP, before Bluetooth encoding\nThese are digital signal measurements, not acoustic headphone frequency responses.',fontsize=11)
fig.savefig(out/'spotify-output-checks.png',dpi=160)
(out/'summary.json').write_text(json.dumps(results,indent=2))
print(json.dumps(results,indent=2))
