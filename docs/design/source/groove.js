// The Groove page, drawn with Tomo's approved look kit.
const L=require('./parts.js');const {K,Pen,peb,pebPts,mix,Path2D,PathOp}=L;const X_=require('./screens.js');const {openShell,cov,slab,tempo,bars,NAV}=X_;NAV[1]=['Groove','Groove',K.gold];
const OUT=process.argv[2]||'..',only=process.argv[3];const P=Pen.prototype;
// ---- glyph for the page: a few steps, some on
const g0=P.g;P.g=function(n,x,y,z,c,cut=K.bg){const u=z/24;
 if(n==='Groove'){const on=[1,0,0,1,0,1,1,0,1,0,1,0];on.forEach((v,i)=>{const a=(i%4-1.5)*7,b=(Math.floor(i/4)-1)*7.6;this.fill(this.circ(x+a*u,y+b*u,(v?3.1:1.35)*u),c,{g:0})});return}
 if(n==='next'){const p=new Path2D();p.moveTo(x-3*u,y-7*u);p.lineTo(x+4*u,y);p.lineTo(x-3*u,y+7*u);this.stroke(p,c,3*u);return}
 if(n==='dot'){this.fill(this.circ(x,y,8*u),c,{g:0});return}
 if(n==='idea'){for(let i=0;i<3;i++)this.fill(this.pickP(x+[-6,5,-1][i]*u,y+[3,5,-6][i]*u,[5,4,5.4][i]*u,[-20,25,5][i]),c,{g:0});return}
 return g0.call(this,n,x,y,z,c,cut)};
// ---- the jam in the pictures: 96 beats a minute, C major, 2 bars, C Am | F G
const DR=[[1,0,0,0,1,0,0,0,1,0,0,0,1,0,0,0],[0,0,0,0,1,0,0,0,0,0,0,0,1,0,0,0],[1,0,1,0,1,0,1,0,1,0,1,0,1,0,1,1],[0,0,0,0,0,0,0,0,0,0,0,0,0,0,1,0]]; // kick snare hat clap
const BASS=[[0,0,2],[3,0,1],[6,2,1],[8,5,2],[11,5,1],[14,4,1],[16,3,2],[19,3,1],[22,5,1],[24,4,2],[27,4,1],[30,1,1]]; // step, scale note, length
const LEAD=[[0,4],[2,5],[4,7],[7,5],[8,4],[12,2],[16,3],[18,4],[20,5],[23,4],[24,6],[28,4]];
const LIVE=[[0.15,4,1.5],[2.7,5,1],[4.0,7,2.2],[6.75,5,1],[8.1,4,1.1],[9.4,3,1.1],[10.75,2,3],[16.2,3,1.5],[18.7,4,1],[20.1,5,1.1],[21.4,6,1.1],[22.75,7,1.4],[26.8,4,3]];
const CLIVE=[[0.1,'C',2.4],[2.8,'C',1.9],[6.8,'C',1.2],[8.3,'Am',2.4],[11.0,'Am',1.9],[14.8,'Am',1.2],[16.2,'F',2.4],[18.8,'F',1.9],[22.9,'F',1.2],[24.2,'G',2.4],[27.1,'G',4]];
const FEEL=['As I played it','A little tighter','Tight','Swung'];
const SC=['C','D','E','F','G','A','B','C'];
// ---- one part, drawn as its big shape. Dots are notes, a wave is a recording.
const CHD=[['C',0],['Am',8]];
function part(p,cx,cy,z,st,{src='phone',seed=1,kind='wave',pos=.3,beat=.62,on=K.bg}={}){
 if(kind==='wave'||st==='empty'||st==='waiting')return p.loop(cx,cy,z,st,{src,seed,pos,on,label:false});
 const flat=st==='muted',H=z*(flat?.36:.76),W=z*(flat?.84:.8),oy=cy+(flat?z*.19:0),c0=src==='fm1'?K.mint:K.coral;
 p.fill(peb(seed%2?'L':'R',seed*4.3+1,cx,oy,W,H),flat?mix(c0,on,.62):c0);
 const w=W*.66,h=H*.5,cw=w/16,x=i=>cx-w/2+i*cw,al=i=>flat?.6:i/16<=beat?.95:.36;
 if(kind==='drums')DR.forEach((row,j)=>row.forEach((v,i)=>{if(v)p.fill(p.circ(x(i)+cw/2,oy+h/2-(j+.5)*h/4,cw*.46),K.ink,{g:0,a:al(i)})}));
 const bar=(i,n,len)=>{const q=h/8*1.05;p.fill(p.rr(x(i)+.4,oy+h/2-(n+1)*h/8,cw*len-.8,q,Math.min(q,cw*len-.8)/2),K.ink,{g:0,a:al(i)})};
 if(kind==='bass')BASS.filter(b=>b[0]<16).forEach(b=>bar(...b));if(kind==='lead')LEAD.filter(b=>b[0]<16).forEach(([i,n])=>bar(i,n,2));
 if(kind==='chords')CHD.forEach(([c,i])=>{p.fill(p.rr(x(i)+1,oy-h*.33,cw*8-2,h*.66,h*.2),K.ink,{g:0,a:al(i)});p.T(c,x(i)+cw*4,oy+z*.045,z*.125,{w:800,c:c0,a:'center'})});
}
const WORD={playing:['Playing','play'],muted:['Muted','mute'],recording:['Recording','dot'],empty:['Tap to start','plus'],waiting:['Get ready',null]};
// name button under a shape: the part's name, its state, and a way in
function nameBtn(p,cx,y,w,name,st,{h=50,on,sel,z=19}={}){const x=cx-w/2,base=sel?K.violet:K.slab2,c=sel?K.ink:K.text;p.fill(p.loz(x,y,w,h),base,{g:sel?.17:0});const[s,g]=WORD[st];
 p.T(name,x+22,y+h*.45,z,{w:800,c});let sx=x+22;const s2=sel?K.ink:st==='recording'?K.text:K.soft;if(g){p.g(g,sx+6,y+h*.74-4.5,12,st==='recording'?(sel?K.ink:K.coral):s2,base);sx+=17}p.T(s,sx,y+h*.74,14.5,{w:600,c:s2,max:w-62});p.g('next',x+w-22,y+h/2,15,sel?K.ink:K.soft)}
let JAM=[['Drums','playing',{src:'phone',kind:'drums',seed:3}],['Bass','playing',{src:'fm1',kind:'bass',seed:2}],['Rhythm','playing',{src:'phone',kind:'chords',seed:6}],['Lead','empty',{src:'both',seed:4}]];

// ---------- MAIN, open
function mainOpen(){const p=openShell(1,{name:'Melodee'});slab(p,684,{t:11});tempo(p,430,50,{beat:2});const X=104,W=560;
 p.seg(X,103,196,46,['A','B','C','D'],0,{z:19});p.btn(X+208,103,122,46,{g:'note',gz:17,gap:7,label:'C major',z:16});p.btn(X+340,103,96,46,{label:'2 bars',z:16});p.btn(X+446,103,106,46,{g:'save',gz:17,gap:6,label:'Save',z:16});
 bars(p,X+4,166,W-12,2,0,.62,K.slab2,14);
 JAM.forEach(([n,s,o],i)=>{const cx=X+W*.25+(i%2)*W*.5,cy=268+Math.floor(i/2)*220;part(p,cx,cy,164,s,{...o,pos:.31});nameBtn(p,cx,cy+80,186,n,s,{sel:i===1,h:52})});
 p.btn(X-4,634,86,82,{fill:K.gold,g:'pause',gz:28,c:K.ink,t:3});p.btn(X+98,637,250,76,{g:'Tape',gz:28,label:'Tape Stop',sub:'Hold to slow it down',z:20});p.T('Warmth',X+376,656,18,{w:700});p.slide(X+378,688,160,.6);
 const sx=722,sw=232;p.T('Bass',sx,64,26,{w:800});p.T('12 notes, played by the FM-1',sx,87,15,{w:500,c:K.soft});
 p.btn(sx,108,sw,62,{g:'Groove',gz:24,label:'Tap steps',z:20,fill:K.violet,c:K.ink});p.btn(sx,180,sw,62,{g:'keys',gz:22,label:'Play it live',z:20,fill:K.violet,c:K.ink});p.btn(sx,252,sw,56,{g:'mic',gz:21,label:'Record a sound',z:18});
 p.T('Who plays it',sx,346,17,{w:700,c:K.soft});
 [['Phone',1],['FM-1',0]].forEach(([l,a],i)=>{const cx=sx+58+i*116,cy=398;if(i)p.fill(peb('L',2,cx,cy+8,104,104),K.slab2,{g:0});p.pair(cx+(a?7:-7),cy-8,66,{l:a?mix(K.coral,K.slab,.4):null,r:a?null:K.mint});p.T(l,cx,cy+44,16,{w:700,c:i?K.text:K.soft,a:'center'})});
 p.T('Loudness',sx,500,17,{w:700,c:K.soft});p.slide(sx+4,530,sw-20,.72);
 p.btn(sx,570,sw,56,{g:'undo',label:'Undo',z:18});p.btn(sx,640,sw,60,{label:'Hold to erase',z:18,fill:null,line:mix(K.coral,K.slab,.35)});return p}

// ---------- MAIN, cover
function mainCover(){const p=cov(1,{name:'Melodee',beat:2});const JAM0=[...JAM.slice(0,3),['Lead','playing',{src:'both',kind:'wave',seed:1}]];const X=16,W=p.w-32;p.seg(X,80,196,44,['A','B','C','D'],0,{z:18});p.btn(X+206,80,142,44,{g:'note',gz:17,gap:7,label:'C major',z:16});p.btn(X+358,80,W-358,44,{label:'2 bars',z:16});bars(p,X+2,136,W-4,2,0,.62,K.slab2,13);
 JAM0.forEach(([n,s,o],i)=>{const cx=X+W*.25+(i%2)*W*.5,cy=228+Math.floor(i/2)*212;part(p,cx,cy,156,s,{...o,pos:.31});nameBtn(p,cx,cy+75,204,n,s,{h:52,z:19})});
 p.btn(X-2,584,82,80,{fill:K.gold,g:'pause',gz:27,c:K.ink,t:3});p.btn(X+92,587,W-92,74,{g:'Tape',gz:28,label:'Tape Stop',sub:'Hold to slow it down',z:20});p.T('Warmth',X+4,694,17,{w:700});p.slide(X+84,688,W-100,.6);return p}

// four parts to switch between, the chosen one lit
function tabs(p,x,y,w,h,sel,{z=17,ic=1}={}){const n=JAM.length,cw=w/n;p.fill(p.loz(x,y,w,h),K.slab,{g:0});JAM.forEach(([l,,o],i)=>{const on=i===sel;if(on)p.fill(p.loz(x+i*cw+3,y+3,cw-6,h-6),K.violet);const tw=p.W(l,z,700)+(ic?26:0);let sx=x+i*cw+cw/2-tw/2;
 if(ic){const e=i===3&&!on,q=peb(i%2?'R':'L',i*4+2,sx+9,y+h/2,h*.4,h*.5);if(e)p.stroke(q,K.soft,1.8,[.8,3.6]);else p.fill(q,o.src==='fm1'?K.mint:K.coral,{g:0});sx+=26}p.T(l,sx,y+h/2+z*.35,z,{w:700,c:on?K.ink:K.soft})})}
const cellP=(p,x,y,w,h)=>p.rr(x,y,w,h,Math.min(w,h)*.36);

// ---------- TAP STEPS, open: bass
function stepsOpen(){const p=openShell(1,{name:'Melodee'});tempo(p,430,50,{beat:2});
 p.btn(716,24,116,50,{g:'note',gz:17,gap:7,label:'C major',z:16});p.btn(842,24,116,50,{g:'undo',gz:19,gap:7,label:'Undo',z:16});
 tabs(p,100,92,520,50,1);p.seg(716,92,242,50,['Tap steps','Play live'],0,{col:K.violet,z:16});
 const x0=136,cw=50,gp=8,cx=i=>x0+i*cw+Math.floor(i/4)*gp,y0=204,rh=48,now=8;
 // chords of the Rhythm part above the steps
 [['C',0],['Am',8]].forEach(([c,s],i)=>{const a=cx(s),b=cx(s+7)+cw-6;p.fill(p.rr(a,156,b-a,32,14),mix(K.coral,K.bg,.72),{g:0});p.T(c,a+14,178.5,18,{w:800})});p.T('from your Rhythm part',cx(0)+36,178,15,{w:500,c:K.soft});
 // the step being heard
 p.fill(p.rr(cx(now)-4,y0-6,cw+2,rh*8+6,16),mix(K.gold,K.bg,.78),{g:0});
 const fit=(n,i)=>(i<8?[0,2,4,7]:[5,0,2,7]).includes(n);
 for(let n=0;n<8;n++){const y=y0+(7-n)*rh;p.T(SC[n],116,y+29,18,{w:n%7?700:800,c:n%7?K.soft:K.text,a:'center'});for(let i=0;i<16;i++)if(!BASS.some(b=>b[1]===n&&i>=b[0]&&i<b[0]+b[2]))p.fill(cellP(p,cx(i),y,cw-6,rh-6),fit(n,i)?'#4B4373':'#241F38',{g:0})}
 BASS.filter(b=>b[0]<16).forEach(([i,n,len],k)=>{const y=y0+(7-n)*rh,w=cw*len-6,hot=i===now;if(len>1)p.fill(p.loz(cx(i)-1,y-1,w+2,rh-4),hot?K.gold:K.mint);else p.fill(peb(k%2?'R':'L',k*4+2,cx(i)+w/2,y+(rh-6)/2,w+3,rh-3),hot?K.gold:K.mint)});
 p.T('Lighter squares always fit the chord. The others can work too.',136,612,16,{w:500,c:K.soft});
 p.btn(98,628,88,84,{fill:K.gold,g:'pause',gz:28,c:K.ink,t:3});
 p.seg(204,640,270,58,['Bar 1','Bar 2',{l:'Add',g:'plus'}],0,{col:K.gold,z:17});
 p.btn(490,640,172,58,{g:'idea',gz:22,label:'Try an idea',z:18});
 p.fill(p.loz(678,634,282,70),K.slab,{g:0});p.pair(708,669,48,{l:null,r:K.mint});p.T('Played by the FM-1',738,664,17,{w:700});p.T('Track 2, whatever sound is on it',738,684,13.5,{w:500,c:K.soft});
 return p}

// ---------- TAP STEPS, cover
const SEG=['Tap steps','Play live','Sound'];
function stepsCover(bass){const p=cov(1,{name:'Melodee',beat:bass?2:1});const X=16,W=p.w-32,me=bass?K.mint:K.coral;tabs(p,X,78,W,46,bass?1:0,{z:16});p.seg(X,134,W,42,SEG,0,{col:K.violet,z:16});
 const lx=34,x0=X+lx,cw=(W-lx)/4,y0=188,rh=82,now=bass?8:4;const at=i=>BASS.find(b=>b[0]===i),held=i=>BASS.find(b=>i>b[0]&&i<b[0]+b[2]);const pick=5;const fits=i=>i>=8; // A fits Am, not C
 for(let i=0;i<16;i++){const c=i%4,r=Math.floor(i/4),x=x0+c*cw+4,y=y0+r*rh+4,w=cw-8,h=rh-9,hot=i===now;const n=bass&&at(i),on=bass?!!n:DR[0][i];
  if(!c)p.T(String(r+1),X+13,y+h/2+8,23,{w:800,c:Math.floor(now/4)===r?K.gold:K.soft,a:'center'});
  if(bass&&held(i))continue;
  if(hot)p.fill(p.rr(x-4,y-4,(on&&bass?w+cw:w)+8,h+8,28),mix(K.gold,K.bg,.62),{g:0});
  if(on){if(bass&&n[2]>1)p.fill(p.loz(x,y,w+cw,h),hot?K.gold:me);else p.fill(peb(r%2?'R':'L',r*4+2+c*3,x+w/2,y+h/2,w,h),hot?K.gold:me)}
  else p.fill(p.rr(x,y,w,h,24),bass?(fits(i)?'#4B4373':'#241F38'):c?'#2A2443':'#332C50',{g:0});
  if(bass){if(on)p.T(SC[n[1]],x+(n[2]>1?w+cw:w)/2,y+h/2+10,28,{w:800,c:K.ink,a:'center'})}
  else{const o=[1,2,3].filter(d=>DR[d][i]).map(d=>'KSHC'[d]).join('  ');if(o)p.T(o,x+w/2,on?y+h-14:y+h/2+7,on?16:19,{w:800,c:on?K.ink:K.violet,a:'center'})}}
 const py=544;p.T(bass?'Pick a note, tap where it goes':'Pick a drum, tap where it goes',X+4,py,17,{w:700});if(bass)p.T('Lighter squares fit the chord',X+4,py+20,14.5,{w:500,c:K.soft});p.btn(X+W-104,py-24,104,42,{g:'undo',gz:17,gap:7,label:'Undo',z:15});
 const names=bass?SC:['Kick','Snare','Hat','Clap'],nn=names.length,sel=bass?pick:0;
 names.forEach((d,i)=>{const w=W/nn,cx=X+w*(i+.5),on=i===sel,h=bass?66:70;if(on)p.fill(peb(i%2?'R':'L',i*7+3,cx,py+64,w+(bass?4:-1),h+10),K.text,{g:0});p.fill(peb(i%2?'R':'L',i*7+3,cx,py+64,w-(on?6:bass?5:10),h-(on?0:4)),on?me:K.slab2,{g:on?.17:0});p.T(d,cx,py+71,bass?21:19,{w:800,c:on?K.ink:K.text,a:'center'})});
 p.btn(X-2,652,64,58,{fill:K.gold,g:'pause',gz:21,c:K.ink,t:3});p.seg(X+72,656,238,50,['Bar 1','Bar 2',{l:'Add',g:'plus'}],0,{col:K.gold,z:15});p.btn(X+320,656,W-320,50,{g:'idea',gz:18,gap:6,label:'Try an idea',z:15});return p}

// notes written down while he plays
function strip(p,x,y,w,h,notes,upto,{lo=0,hi=7,col=K.coral,n=32,chords}={}){const bw=(w-8)/2,sx=i=>x+(i/n)*(w-8)+(i>=n/2?8:0);for(let b=0;b<2;b++)p.fill(p.rr(x+b*(bw+8),y,bw,h,18),K.slab2,{g:0});
 for(let i=0;i<n;i+=4)if(i%16)p.fill(p.rr(sx(i)-1,y+8,2,h-16,1),mix(K.line,K.slab2,.3),{g:0});
 let last;notes.forEach(([i,v,len=2])=>{const old=i>upto,X=sx(i)+3,cw=(w-8)/n*len-5;if(chords){p.fill(p.rr(X,y+9,cw,h-18,Math.min(14,cw*.4)),old?mix(col,K.slab2,.6):col,{g:old?0:.17});if(v!==last)p.T(v,X+cw/2,y+h/2+6,18,{w:800,c:old?K.text:K.ink,a:'center'});last=v}else{const Y=y+h-12-(v-lo)/(hi-lo)*(h-24);p.fill(p.rr(X,Y-5,cw,10,5),old?mix(col,K.slab2,.55):col,{g:0})}});
 const px=sx(upto+.6);p.fill(p.rr(px-2,y-6,4,h+12,2),p.hot,{g:0});p.pick(px,y-9,9,180,p.hot,{g:0})}

// ---------- PLAY LIVE, open: lead, a take just made
function liveOpen(){const p=openShell(1,{name:'Melodee'});slab(p,684,{t:6});tempo(p,430,50,{beat:1});const X=100,W=560;
 tabs(p,X,92,W,48,3,{ic:0});strip(p,X+2,166,W-4,78,LIVE,5.2);
 SC.forEach((c,i)=>{const cw=W/4;p.pad(X+cw*(i%4+.5),318+Math.floor(i/4)*136,120,126,c,i+3,{})});
 p.btn(X-2,536,84,80,{fill:K.coral,g:'dot',gz:32,c:K.ink,t:3});p.T('Your take is looping',X+98,572,22,{w:800});p.T('Tap to play more on top',X+98,594,15.5,{w:500,c:K.soft});p.btn(X+384,548,176,58,{g:'undo',label:'Undo take',z:18});
 p.T('Pick by ear. Your own timing is always kept.',X+4,644,16.5,{w:600});p.seg(X,656,W,54,FEEL,0,{col:K.violet,z:16});
 const sx=722,sw=232;p.seg(sx,30,sw,48,['Tap steps','Play live'],1,{col:K.violet,z:15.5});p.T('Playing along',sx,122,20,{w:800});
 JAM.slice(0,3).forEach(([n,s,o],i)=>{const y=192+i*112;part(p,sx+52,y,104,s,{...o,on:K.slab,beat:.34});p.T(n,sx+118,y-1,20,{w:800});p.g('play',sx+124,y+17,12,K.soft,K.slab);p.T('Playing',sx+135,y+22,15,{w:600,c:K.soft})});
 p.T('Sound',sx,524,17,{w:700,c:K.soft});p.fill(p.loz(sx,536,sw,56),K.slab2,{g:0});p.pair(sx+30,564,44,{l:K.coral,r:null});p.T('Bright whistle',sx+56,570,18,{w:700});p.g('next',sx+sw-22,564,15,K.soft);
 p.T('Loudness',sx,638,17,{w:700,c:K.soft});p.slide(sx+4,668,sw-20,.66);return p}

// ---------- PLAY LIVE, cover: rhythm. recording, and after the take
function liveCover(done){const p=cov(1,{name:'Melodee',beat:2});const X=16,W=p.w-32;tabs(p,X,78,W,46,2,{z:16});p.seg(X,134,W,42,SEG,1,{col:K.violet,z:16});
 strip(p,X,202,W,58,CLIVE.filter(c=>done||c[0]<9),9,{chords:1});const ph=done?122:136,dy=done?130:146,y0=done?350:358;
 ['F','C','G','Bb','Dm','Am','Em','G7'].forEach((c,i)=>{const cw=(W+8)/4;p.pad(X-4+cw*(i%4+.5),y0+Math.floor(i/4)*dy,106,ph-6,c,i,{down:!done&&c==='Am',z:36})});
 if(done){p.btn(X-2,556,72,66,{fill:K.coral,g:'dot',gz:27,c:K.ink,t:3});p.T('Your take is looping',X+84,586,20,{w:800});p.T('Tap to play more on top',X+84,607,15,{w:500,c:K.soft});p.btn(X+W-128,566,128,48,{g:'undo',gz:17,gap:7,label:'Undo take',z:15});
  p.T('Pick by ear. Your own timing is always kept.',X+4,644,15.5,{w:600});p.seg(X,656,W,50,FEEL,0,{col:K.violet,z:14.5})}
 else{p.btn(X-2,602,96,92,{fill:K.coral,g:'stop',gz:30,c:K.ink,t:3});p.T('Recording',X+110,640,24,{w:800});p.T('Loops exactly as you play it',X+110,663,16,{w:600,c:K.soft});p.btn(X+W-128,612,128,48,{g:'undo',gz:17,gap:7,label:'Undo take',z:15})}
 return p}

// ---------- TAP STEPS on a part that was played by hand
function playedCover(){const p=cov(1,{name:'Melodee',beat:1});const X=16,W=p.w-32;tabs(p,X,78,W,46,0,{z:16});p.seg(X,134,W,42,SEG,0,{col:K.violet,z:16});
 const lx=34,x0=X+lx,fw=W-lx,y0=188,rh=82;const beats=[{n:4,h:[.03,.72]},{n:3,h:[.02,.35,.68]},{n:4,h:[.54]},{n:3,h:[.01,.69]}];
 beats.forEach((b,r)=>{const y=y0+r*rh+4,h=rh-9,cw=fw/b.n;p.T(String(r+1),X+13,y+h/2+8,23,{w:800,c:r===1?K.gold:K.soft,a:'center'});
  for(let i=0;i<b.n;i++)p.fill(p.rr(x0+i*cw+4,y,cw-8,h,24),i?'#2A2443':'#332C50',{g:0});
  b.h.forEach((t,i)=>{const w=92,hot=r===1&&i===1,cx=x0+t*fw+4+w/2;if(hot)p.fill(p.rr(cx-w/2-5,y-4,w+10,h+8,28),mix(K.gold,K.bg,.62),{g:0});p.fill(peb((r+i)%2?'R':'L',r*4+2+i*3,cx,y+h/2,w,h-4),hot?K.gold:K.coral)})});
 const py=544;p.T('Notes sit where you played them',X+4,py,17,{w:700});p.T('Nothing moves unless you move it',X+4,py+20,14.5,{w:500,c:K.soft});p.btn(X+W-104,py-24,104,42,{g:'undo',gz:17,gap:7,label:'Undo',z:15});
 ['Kick','Snare','Hat','Clap'].forEach((d,i)=>{const w=W/4,cx=X+w*(i+.5),on=i===1;if(on)p.fill(peb('R',i*7+3,cx,py+64,w-1,80),K.text,{g:0});p.fill(peb(i%2?'R':'L',i*7+3,cx,py+64,w-(on?6:10),on?70:66),on?K.coral:K.slab2,{g:on?.17:0});p.T(d,cx,py+71,19,{w:800,c:on?K.ink:K.text,a:'center'})});
 p.btn(X-2,652,64,58,{fill:K.gold,g:'pause',gz:21,c:K.ink,t:3});p.seg(X+72,656,238,50,['Bar 1','Bar 2',{l:'Add',g:'plus'}],0,{col:K.gold,z:15});p.btn(X+320,656,W-320,50,{g:'idea',gz:18,gap:6,label:'Try an idea',z:15});return p}

const ALL={'1-groove-open':mainOpen,'2-groove-cover':mainCover,'3-tap-steps-open':stepsOpen,'4-tap-steps-cover-drums':()=>stepsCover(false),'5-tap-steps-cover-bass':()=>stepsCover(true),'6-play-live-open':liveOpen,'7-play-live-cover':()=>liveCover(false),'8-after-a-take-cover':()=>liveCover(true),'9-steps-played-by-hand-cover':playedCover};
for(const[k,f]of Object.entries(ALL))if(!only||k.includes(only))f().save(`${OUT}/${k}.png`);
