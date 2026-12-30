import subprocess,time,re,glob,base64,sys
APP='com.emilioeh.tomo'
def sh(*a,b=False):
    r=subprocess.run(['adb',*a],capture_output=True); return r.stdout if b else (r.stdout+r.stderr).decode(errors='replace')
def install(tag):
    f=glob.glob(f'apk/{tag}/*.apk')[0]
    for _ in range(6):
        o=sh('install','-r',f); print(tag,o.strip().splitlines()[-1],flush=True)
        if 'Success' in o: return
        time.sleep(10)
    sys.exit('no install')
def version(): return re.findall(r'version(?:Name|Code)=\S+',sh('shell','dumpsys','package',APP))[:2]
def nodes():
    sh('shell','uiautomator','dump','/sdcard/u.xml'); x=sh('exec-out','cat','/sdcard/u.xml')
    return [(m[1] or m[0],[int(v) for v in re.findall(r'\d+',m[2])]) for m in re.findall(r'text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="([^"]*)"',x)]
def tap(name):
    for _ in range(5):
        for t,b in nodes():
            if name in t: sh('shell','input','tap',str((b[0]+b[2])//2),str((b[1]+b[3])//2)); time.sleep(2); return
        time.sleep(2)
    print([t for t,_ in nodes() if t]); shot('lost'); sys.exit('no '+name)
def shot(n):
    open('s.png','wb').write(sh('exec-out','screencap','-p',b=True)); subprocess.run('which convert >/dev/null || (sudo apt-get update -q && sudo apt-get install -yq imagemagick) >/dev/null 2>&1; convert s.png -resize 620x620 -quality 60 s.jpg',shell=True)
    print('PICTURE',n+'.png',base64.b64encode(open('s.jpg','rb').read()).decode(),flush=True)
def start(): sh('shell','monkey','-p',APP,'-c','android.intent.category.LAUNCHER','1'); time.sleep(8)
install('stage-2-build-7'); print(version()); start(); shot('build7')
print([t for t,_ in nodes() if t])
tap('Sound: '); tap('Music box'); shot('build7-music-box')
sh('shell','input','keyevent','4'); time.sleep(1)
print('before:',[t for t,_ in nodes() if 'usic box' in t])
time.sleep(3); sh('shell','am','force-stop',APP)
install('stage-6-build-8'); print(version()); start(); shot('new')
after=[t for t,_ in nodes() if t]; print('after:',after)
print('KEPT' if any('usic box' in t for t in after) else 'LOST')
tap('Tape'); tap('Loop 1'); time.sleep(5); shot('new-recording')
print(sh('shell','logcat','-d','-s','AndroidRuntime:E')[-1500:])
