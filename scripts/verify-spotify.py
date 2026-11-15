"""Repeat a Spotify passage and collect downstream spectral statistics, never PCM."""
import json,os,pathlib,subprocess,time,sys,re,xml.etree.ElementTree as ET
ROOT=pathlib.Path(__file__).resolve().parents[1]
os.chdir(ROOT)
SERIAL=os.environ['ANDROID_SERIAL']
prefix=sys.argv[1] if len(sys.argv)>1 else 'buds'
def adb(*args):
    return subprocess.check_output(['adb','-s',SERIAL,*args],text=True)
def cdp(js):
    return subprocess.check_output(['node','scripts/cdp.mjs',js],text=True)
def state():
    return json.loads(adb('shell','run-as','app.peqdblive','cat','files/state.json'))
def toggle(label):
    adb('shell','uiautomator','dump','/sdcard/peq-window.xml')
    root=ET.fromstring(adb('shell','cat','/sdcard/peq-window.xml'))
    for n in root.iter('node'):
        if n.get('text') in ([label] if label=='Correction' else ['Preference','Circle preference']):
            x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')))
            adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2));return
    raise RuntimeError('Cannot find '+label+' checkbox')
def measure(name):
    time.sleep(.6)
    value=state()
    assert value['mode']=='sessions' and not value['globalEnabled'], 'Meter must be downstream of session DSP'
    pathlib.Path(f'research/{prefix}-{name}-state.json').write_text(json.dumps(value,indent=2))
    print(name,adb('shell','CLASSPATH=/data/local/tmp/peqdb-probe.jar app_process /system/bin app.peqdblive.AudioProbe spotify 45000 play').strip(),flush=True)
    print(adb('shell',f'CLASSPATH=/data/local/tmp/peqdb-probe.jar app_process /system/bin app.peqdblive.AudioProbe meter 0 /data/local/tmp/peq-measure.json 8').strip(),flush=True)
    measured=adb('shell','cat','/data/local/tmp/peq-measure.json')
    pathlib.Path(f'research/{prefix}-{name}-meter.json').write_text(measured)
    assert json.loads(measured)['samples']>=75

cdp('window.__peqMove(0,0); "point A"');measure('a')
cdp('window.__peqMove(1.2,0); "point B"');measure('b')
assert state()['correctionCount']>0 and state()['preferenceCount']==3
a=json.loads(pathlib.Path(f'research/{prefix}-a-state.json').read_text())
b=json.loads(pathlib.Path(f'research/{prefix}-b-state.json').read_text())
assert a['filters']['correction']==b['filters']['correction'], 'Correction changed while moving circle'
assert a['filters']['preference']!=b['filters']['preference'], 'Circle did not change preference'
cdp('window.__peqMove(0,0); "point A restored"')
toggle('Preference');measure('correction-only')
assert state()['correctionOn'] and not state()['preferenceOn']
toggle('Correction')
toggle('Preference');measure('preference-only')
assert not state()['correctionOn'] and state()['preferenceOn']
toggle('Preference');measure('bypass')
assert not state()['correctionOn'] and not state()['preferenceOn']
toggle('Correction')
toggle('Preference');measure('a-repeat')
print('Filter-group assertions passed. Measurements require spectral analysis.',flush=True)
