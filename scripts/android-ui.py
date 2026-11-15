"""Small ADB UI test helper restricted to the app task's connected phone."""
import os,sys,subprocess,re,xml.etree.ElementTree as ET,shlex,time
serial=os.environ['ANDROID_SERIAL']
def adb(*args):return subprocess.check_output(['adb','-s',serial,*args],text=True)
def snapshot():
    for attempt in range(3):
        try:
            adb('shell','uiautomator','dump','/sdcard/peqdblive-ui.xml')
            return ET.fromstring(adb('shell','cat','/sdcard/peqdblive-ui.xml'))
        except subprocess.CalledProcessError:
            if attempt==2:raise
            time.sleep(.5)
action=sys.argv[1]
if action=='snapshot':
    for n in snapshot().iter('node'):
        if n.get('text') or n.get('class')=='android.widget.EditText':print(n.get('text'),n.get('bounds'),n.get('class'),n.get('checked'))
elif action in ['tap','contains']:
    target=sys.argv[2].casefold();matches=[n for n in snapshot().iter('node') if n.get('package')=='app.peqdblive' and (n.get('text','').casefold()==target if action=='tap' else target in n.get('text','').casefold())]
    if not matches:raise SystemExit('UI text not found: '+sys.argv[2])
    matches=[n for n in matches if n.get('class')!='android.widget.EditText' and (lambda b:b[2]>b[0] and b[3]>b[1])(list(map(int,re.findall(r'\d+',n.get('bounds')))))]
    if not matches:raise SystemExit('No visible UI target: '+sys.argv[2])
    n=matches[-1];x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')));adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
elif action=='text':
    nodes=[n for n in snapshot().iter('node') if n.get('package')=='app.peqdblive' and n.get('class')=='android.widget.EditText']
    if not nodes:raise SystemExit('No text field')
    x1,y1,x2,y2=map(int,re.findall(r'\d+',nodes[-1].get('bounds')));adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2));adb('shell','input','keycombination','113','29')
    adb('shell','input text '+shlex.quote(sys.argv[2].replace(' ','%s')))
else:raise SystemExit('Unknown action')
