const L=require('./parts.js');const {K,Pen,peb,mix,Path2D}=L;const OUT=process.argv[2]||'..';const only=process.argv[3];
const U=[2448,1848],V=[1248,1972];
const NAV=[['Play','Play',K.coral],['Tape','Tape',K.gold],['FX','Sound',K.violet],['FM','FM-1',K.mint]];
function openShell(sel,{fm='on',name='FoMni-1',beat=0,out=292}={}){const p=new Pen(...U);
 NAV.forEach(([g,l,c],i)=>{const y=172+i*106;if(i===sel){p.fill(peb(i%2?'R':'L',i*3+2,46,y+3,74,92),c)}const ink=i===sel?K.ink:K.soft;p.g(g,46,y-9,27,ink,i===sel?c:K.bg);p.T(l,46,y+27,15,{w:700,c:ink,a:'center'})});
 p.g('Lock',46,664,27,K.soft);p.T('Kid Lock',46,703,15,{w:700,c:K.soft,a:'center'});
 const on=fm==='on';p.pair(46,54,on?76:58,on?{}:{gap:1.05,r:mix(K.mint,K.bg,.55)});p.fm=on;p.hot=on?K.gold:K.coral;
 p.T(on?name:'No FM-1',104,51,21,{w:700});p.T(on?'Plugged in':'Playing on your phone',104,72,15,{w:500,c:K.soft});
 if(sel<3&&out){p.g('sound',out,46,20,K.soft);p.T('Phone',out+18,45,15,{w:700});p.T('speaker',out+18,63,15,{w:500,c:K.soft})}
 return p}
function tempo(p,x,y,{bpm=96,beat=0,lead='Tomo keeps time'}={}){p.T(String(bpm),x,y+10,31,{w:800});const w=p.W(String(bpm),31,800);p.T('beats a minute',x,y+29,13,{w:500,c:K.soft});p.beats(x+112,y+1,9.5,beat,25,K.slab2,p.hot)}
const CH=['F','C','G','Bb','Dm','Am','Em','G7'];
function slab(p,x,{t=6,side='R',c=K.slab}={}){p.fill(peb(side,t,x+430,p.h*.5,900,p.h*2.3),c,{g:.1})}

// ---------- PLAY, open
function playOpen({fm=true}={}){const p=openShell(0,{fm:fm?'on':'off'});slab(p,676);
 tempo(p,430,50);
 const X=100,W=560,cw=W/4;CH.forEach((c,i)=>p.pad(X+cw*(i%4+.5),176+Math.floor(i/4)*152,116,138,c,i,{down:c==='C',fm}));
 const y=418;p.btn(X+4,y,122,54,{label:'Minor',z:18});p.btn(X+136,y,122,54,{label:'+7th',z:18});p.btn(X+268,y,122,54,{label:'Hold',z:18,fill:K.violet,c:K.ink});p.btn(X+400,y,152,54,{g:'play',label:'Drums',z:18});
 p.harp(X,492,W,222,16,{at:9,hot:p.hot});
 const sx=700,sw=250;p.T('Tape',sx+4,60,24,{w:800});p.T('4 bars',sx+sw-4,60,16,{w:600,c:K.soft,a:'right'});
 bars(p,sx+4,82,sw-8,4,2,.35,K.slab2);
 const src=fm?'both':'phone';const st=[['playing',src],['playing',fm?'fm1':'phone'],['muted',src],['empty',src]];
 st.forEach(([s,r],i)=>p.loop(sx+63+(i%2)*126,164+Math.floor(i/2)*166,122,s,{src:r,seed:i+1,pos:.58,on:K.slab,lz:15}));
 p.T('Your sounds',sx+4,488,20,{w:800});['Hello','Dog','Spoon','Bell'].forEach((s,i)=>{const cx=sx+62+(i%2)*126,cy=550+Math.floor(i/2)*106;p.fill(peb(i%2?'R':'L',i*6+2.4,cx,cy,116,92,0),K.coral);p.T(s,cx,cy+6,19,{w:700,c:K.ink,a:'center'})});
 return p}
function bars(p,x,y,w,n,cur,k,base=K.slab2,h=12){const g=6,bw=(w-g*(n-1))/n;for(let i=0;i<n;i++){const X=x+i*(bw+g);p.fill(p.rr(X,y,bw,h,h/2),base,{g:0});if(i<cur)p.fill(p.rr(X,y,bw,h,h/2),p.hot||K.gold,{g:.1});else if(i===cur)p.fill(p.rr(X,y,Math.max(h,bw*k),h,h/2),p.hot||K.gold,{g:.1})}}

// ---------- TAPE, open
function tapeOpen(){const p=openShell(1);slab(p,684,{t:11});tempo(p,430,50,{beat:1});
 const X=112,W=548;p.T('Loop',X,133,22,{w:800});p.seg(X+66,105,232,44,['2','4','8','16'],1,{z:19});p.T('bars',X+308,133,18,{w:600,c:K.soft});p.btn(X+362,105,88,44,{g:'save',gz:17,gap:6,label:'Save',z:16});p.btn(X+458,105,92,44,{g:'share',gz:17,gap:6,label:'Share',z:16});
 bars(p,X,166,W,4,1,.55,K.slab2,16);
 [['playing','both','Chords'],['recording','both','Bar 2 of 4'],['muted','fm1','Harp'],['empty','both','']].forEach(([s,r,n],i)=>p.loop(X+W*.25+(i%2)*W*.5,276+Math.floor(i/2)*206,172,s,{src:r,seed:i+1,pos:.4,sub:n,lz:19}));
 p.btn(X-4,628,92,88,{fill:K.gold,g:'pause',gz:30,c:K.ink,t:3});
 p.btn(X+104,632,252,80,{g:'Tape',gz:30,label:'Tape Stop',sub:'Hold to slow it down',z:21});
 p.T('Warmth',X+380,654,18,{w:700});p.slide(X+382,686,160,.6);
 const sx=718,sw=236;p.T('Loop 2',sx,64,24,{w:800});p.fill(p.circ(sx+8,84,7),K.coral,{g:0});p.T('Recording',sx+22,90,17,{w:600,c:K.soft});
 p.T('Record from',sx,138,17,{w:700,c:K.soft});
 [['Both',1,1],['Phone',1,0],['FM-1',0,1]].forEach(([l,a,b],i)=>{const cx=sx+40+i*78,cy=184;if(!i)p.fill(peb('L',2,cx,cy+8,80,104),K.slab2,{g:0});p.pair(cx+(a&&b?0:a?7:-7),cy-8,64,{l:a?(i?mix(K.coral,K.slab,.35):K.coral):null,r:b?(i?mix(K.mint,K.slab,.35):K.mint):null});p.T(l,cx,cy+44,16,{w:700,c:i?K.soft:K.text,a:'center'})});
 p.btn(sx,268,sw,58,{g:'layer',label:'Add a layer',z:18,fill:K.slab2});p.btn(sx,338,sw,58,{g:'undo',label:'Undo last take',z:18});
 p.T('Loudness',sx,446,17,{w:700,c:K.soft});p.slide(sx+4,476,sw-20,.72);
 p.T('Length',sx,532,17,{w:700,c:K.soft});p.seg(sx,546,sw,48,['4 bars','8 bars'],0,{col:K.violet,z:17});
 p.btn(sx,636,sw,64,{label:'Hold to erase',z:18,fill:null,line:mix(K.coral,K.slab,.35),c:K.text});
 return p}

// ---------- SOUND (FX & Sample), open
const VIBES=['Clean','Warm tape','Dreamy harp','Big echo','Toy radio'];
function vibes(p,X,y,w,h,sel,z=16){const cw=w/5;VIBES.forEach((v,i)=>{const cx=X+cw*(i+.5),on=i===sel;p.fill(peb(i%2?'R':'L',i*5+1,cx,y+h/2,cw-7,h),on?K.violet:K.violetDim,{g:on?.17:.08});const ws=v.split(' ');ws.forEach((s,j)=>p.T(s,cx,y+h/2+z*.35+(j-(ws.length-1)/2)*z*1.12,z,{w:700,c:on?K.ink:K.text,a:'center',max:cw-12}))})}
function xy(p,x,y,w,h,px,py,{l1='Dark',l2='Bright',t='Lots of space',b='Close up'}={}){const q=peb('R',null,x+w/2,y+h/2,h,w,Math.PI/2);p.fill(q,K.violetDim,{g:.08});p.c.save();p.c.clip(q);for(let i=0;i<7;i++){const a=i*.8;p.stroke(p.circ(x+w*px,y+h*py,28+i*30),mix(K.violet,K.violetDim,.3+i*.11),2.6)}p.c.restore();
 p.T(t,x+w/2,y+30,15,{w:600,c:K.text,a:'center'});p.T(b,x+w/2,y+h-19,15,{w:600,c:K.text,a:'center'});p.T(l1,x+20,y+h/2+5,15,{w:600});p.T(l2,x+w-20,y+h/2+5,15,{w:600,a:'right'});p.pair(x+w*px,y+h*py,74)}
function wave(p,x,y,w,h,a,b,col=K.coral){const n=Math.floor(w/7.4);for(let i=0;i<n;i++){const k=i/(n-1),e=Math.sin(Math.min(1,Math.max(0,(k-.08)*1.25))*Math.PI)**.7||0;const H=Math.max(4,h*e*(.35+.65*Math.abs(Math.sin(i*1.31)*Math.cos(i*.37+.5))));const inn=k>=a&&k<=b;p.fill(p.rr(x+k*(w-4),y+h/2-H/2,4.4,H,2.2),inn?col:mix(col,K.slab,.72),{g:0})}[a,b].forEach((k,i)=>{const X=x+w*k;p.fill(p.rr(X-1.6,y-4,3.2,h+8,1.6),K.text,{g:0});p.pick(X+(i?-0:0),y+h+13,12,0,K.text,{g:0})})}
const SND=['Hello','Dog','Spoon','Bell','Laugh','Rain','',''];
function soundOpen(){const p=openShell(2,{out:0});slab(p,506,{t:2.5});tempo(p,300,50,{beat:2});
 const X=100,W=392;p.T('Effects',X+4,128,24,{w:800});p.T('On everything you hear',X+96,128,15,{w:500,c:K.soft});
 vibes(p,X,146,W,84,1);
 xy(p,X+2,250,W-18,222,.63,.42);
 const f=[['Bright',.62],['Warmth',.6],['Punch',.34],['Echo',.48],['Space',.4]];f.forEach(([n,v],i)=>{const cx=X+W*(i+.5)/5;p.vslide(cx,506,44,140,v);p.T(n,cx,680,16,{w:700,a:'center'})});
 p.T('Echo repeats every',X+146,722,15,{w:500,c:K.soft});p.T('half a beat',X+280,722,15,{w:700});
 const sx=560,sw=392;p.T('Your sounds',sx,64,24,{w:800});
 p.T('Record',sx+sw-246,63,17,{w:600,c:K.soft});[['mic','Mic'],['pads','App'],['file','File']].forEach(([g,l],i)=>{const cx=sx+sw-154+i*66;p.fill(peb(i%2?'R':'L',i*3+1,cx,58,56,62),i?K.slab2:K.coral);p.g(g,cx,50,20,i?K.text:K.ink,i?K.slab2:K.coral);p.T(l,cx,78,13,{w:700,c:i?K.text:K.ink,a:'center'})});
 SND.forEach((s,i)=>{const cw=sw/4,cx=sx+cw*(i%4+.5),cy=162+Math.floor(i/4)*122,on=i===1;if(!s){p.stroke(peb(i%2?'R':'L',i*4+2,cx,cy,82,100),mix(K.soft,K.slab,.5),2.2,[1,6.5]);p.g('plus',cx,cy,17,K.soft);return}if(on)p.fill(peb('R',6,cx,cy,102,120),K.text,{g:0});p.fill(peb(i%2?'R':'L',i*4+2,cx,cy,on?92:86,on?110:106),K.coral);p.T(s,cx,cy+6,18,{w:700,c:K.ink,a:'center'})});
 p.T('Dog',sx,384,20,{w:800});p.T('1.8 seconds',sx+44,384,15,{w:500,c:K.soft});p.seg(sx+sw-168,356,168,38,[{l:'Pads',g:'pads'},{l:'Keys',g:'keys'}],0,{col:K.coral,z:15});wave(p,sx,404,sw,84,.12,.78);
 p.seg(sx,526,sw,46,['Play once','Repeat','While held'],0,{col:K.violet,z:16});
 p.btn(sx,584,122,44,{label:'Backwards',z:15});p.btn(sx+134,584,122,44,{label:'Louder',z:15});p.btn(sx+268,584,124,44,{label:'Erase',z:15,fill:null,line:mix(K.soft,K.slab,.5)});
 p.fill(p.loz(sx-6,646,sw+8,72),K.slab2,{g:0});p.pair(sx+36,682,58);p.T('Strum it on the FM-1',sx+72,678,18,{w:700});p.T('The white keys play this sound',sx+72,699,14,{w:500,c:K.soft});sw_(p,sx+sw-62,682,true);
 return p}
function sw_(p,x,y,on){p.fill(p.loz(x,y-15,54,30),on?K.mint:K.line,{g:on?.17:0});p.fill(peb('R',3,x+(on?38:16),y,24,24),on?K.ink:K.soft,{g:0})}

// ---------- FM-1, open
const PG={Play:['Shimmer','Plain harp','Ring time','Chord level']};
function knob(p,x,y,r,v,role,print,{z=15,warn,vz=14}={}){p.fill(peb('L',9,x,y,r*2,r*2.06),K.mint);const a=(-135+270*v)*Math.PI/180;const e=new Path2D();e.moveTo(x+Math.sin(a)*r*.2,y-Math.cos(a)*r*.2);e.lineTo(x+Math.sin(a)*r*.68,y-Math.cos(a)*r*.68);p.stroke(e,K.ink,r*.2);const c=new Path2D();c.arc(x,y,r+7,(135)*Math.PI/180,(135+270*v)*Math.PI/180);p.stroke(c,K.mint,3.4);const q=new Path2D();q.arc(x,y,r+7,(135+270*v)*Math.PI/180,(405)*Math.PI/180);if(v<.98)p.stroke(q,'#2B5453',3.4);}
const DEV='#1B2B3A',DEV2='#263C49',PR='#9FC4BF';
function fmOpen({on=true}={}){const p=openShell(3,{fm:on?'on':'off'});tempo(p,430,50,{beat:3});
 const x0=100,y0=92,k=860/972,dx=x=>x0+(x-234)*k,dy=y=>y0+(y-117)*k*.985;
 if(!on)return noFm(p);
 p.T('Memory chip',766,47,15,{w:500,c:K.soft});p.T('UC25HQ80, set by you',766,68,16,{w:700});
 p.fill(p.rr(x0,y0,860,512,56),DEV,{g:.08});
 const lab=(x,y,role,print,z=15)=>{p.T(role,x,y,z,{w:700,a:'center'});p.T(print,x,y+14,11.5,{w:500,c:PR,a:'center'})};
 [['Volume','Master',318,.75],['Tempo','Select',420,.32],['Key','Presets',318,.5],['Rhythm','Algorithm',420,.25]].forEach(([r,q,X,v],i)=>{const Y=i<2?188:290;knob(p,dx(X),dy(Y),20,v);lab(dx(X),dy(Y)+42,r,q)});
 // screen
 const sX=dx(487),sY=dy(152),sW=228*k,sH=242*k;p.fill(p.rr(sX,sY,sW,sH,26),'#0E0C16',{g:0});p.T('Play page',sX+18,sY+34,15,{w:600,c:PR});p.T('C',sX+18,sY+112,82,{w:800});p.T('major',sX+88,sY+112,24,{w:700,c:PR});p.T('Same as on your FM-1',sX+18,sY+148,14,{w:500,c:PR});p.beats(sX+30,sY+182,9,3,27,DEV2,K.mint);
 [['Shimmer',782,.8],['Plain harp',890,.45],['Ring time',998,.5],['Chords',1106,.6]].forEach(([r,X,v],i)=>{knob(p,dx(X)-(3-i)*2,dy(184),25,v);lab(dx(X)-(3-i)*2,dy(184)+48,r,'Knob '+(i+1),16)});
 const b=[['Sound','FX',1],['Chords','SEL',1],['Minor','ENV'],['+7th','LFO'],['','EDIT'],['Setup','GLO',1],['Play','HOME',2],['','SAVE'],['Hold','ARP'],['Rhythm','SEQ',1],['Drums','PLAY'],['Auto start','REC']];
 b.forEach(([r,q,pg],i)=>{const w=56,X=dx(752)-6+(i%6)*61.5,Y=dy(276)+18+Math.floor(i/6)*63;const on=pg===2;p.fill(p.rr(X,Y,w,56,15),on?K.mint:DEV2,{g:on?.17:0});if(r){const ws=r.split(' ');if(ws.length>1){p.T(ws[0],X+w/2,Y+19,13.5,{w:700,a:'center'});p.T(ws[1],X+w/2,Y+33,13.5,{w:700,a:'center'});p.T(q,X+w/2,Y+48,11,{w:500,c:PR,a:'center'})}else{p.T(r,X+w/2,Y+28,14.5,{w:700,c:on?K.ink:K.text,a:'center',max:w-3});p.T(q,X+w/2,Y+45,11,{w:500,c:on?K.ink:PR,a:'center'})}}else p.T(q,X+w/2,Y+33,12,{w:500,c:mix(PR,DEV2,.35),a:'center'})});
 ['Lower','Higher'].forEach((r,i)=>{const X=dx(296)+i*68,Y=dy(388);p.fill(p.rr(X,Y,64,42,13),DEV2,{g:0});p.T(r,X+32,Y+19,14,{w:700,a:'center'});p.T(i?'OCT+':'OCT-',X+32,Y+34,11,{w:500,c:PR,a:'center'})});
 // keys
 const bk=['F','C','G','Dm','Am','Em','G7','E7','D7','Bb','A7'],bx=[340,394,448,557,611,719,773,827,936,990,1099];
 bk.forEach((c,i)=>{const X=dx(bx[i]),Y=dy(462)-6,w=44,h=84,o=c==='C';p.fill(p.rr(X-w/2,Y,w,h,22),o?K.gold:mix(K.mint,DEV,.42),{g:.12});p.T(c,X,Y+h/2+7,19,{w:800,c:o?K.ink:K.text,a:'center'})});
 for(let i=0;i<16;i++){const X=dx(313+54.2*i),Y=dy(558)-1,w=44,h=90,d=i-9;p.fill(p.rr(X-w/2,Y,w,h,22),d===0?K.gold:d===-1?mix(K.gold,K.mint,.5):K.mint);p.string(X,Y+18,Y+h-18,3,10,0,.5,K.ink,{g:0,a:.55})}
 // below
 const y=622;p.T('What knobs 1 to 4 do now. Turn them on the FM-1.',104,y+26,17,{w:500,c:K.soft});p.seg(104,y+40,520,50,['Play','Rhythm','Sound','Chords','Setup'],0,{col:K.mint,z:18});
 p.fill(p.loz(652,y+6,306,86),K.slab,{g:0});p.g('sound',684,y+48,24,K.mint,K.slab);p.T('Volume also turns down',712,y+43,16,{w:700});p.T('what Tomo records',712,y+64,16,{w:700});
 return p}
function noFm(p){const z=400,k=z/256;p.pair(530,316,z,{gap:.95,r:null});p.c.save();p.pair(530,316,z,{gap:.95,l:null,line:K.mint});p.c.restore();const d=(30+.95*62)*k;p.T('Your',530-d,312,30,{w:800,c:K.ink,a:'center'});p.T('phone',530-d,344,30,{w:800,c:K.ink,a:'center'});p.g('FM',530+d,298,76,K.mint);p.T('FM-1',530+d,362,30,{w:800,c:K.mint,a:'center'});
 p.T('Plug in your FM-1',530,566,38,{w:800,a:'center'});p.T('Use the USB-C cable. Its real buttons will show up here.',530,602,19,{w:500,c:K.soft,a:'center'});p.btn(420,634,220,64,{fill:K.coral,c:K.ink,label:'Play without it',z:21});return p}

// ---------- KID LOCK
const HUE=[{l:'#F26A63',r:'#36D3A3',o:'#FFD15C'},{l:'#F2A33C',r:'#5C8DF6',o:'#FF86B4'},{l:'#C264F0',r:'#3FD6E6',o:'#F4F07A'}];
function lockCorner(p){const x=p.w-40,y=p.w>600?484:562;p.stroke(p.circ(x,y,18),K.line,4);p.g('Lock',x,y,15,mix(K.soft,K.bg,.2))}
function kidPair(p,cx,cy,w,h,a,b,i,z){const c=HUE[i];p.fit(cx,cy,w,h,{l:c.l,r:c.r,o:c.o,t:[1,5.3,12][i],gap:.26});p.T(a,cx-w*.335,cy+z*.36,z,{w:900,c:K.ink,a:'center'});p.T(b,cx+w*.32,cy+z*.36,z,{w:900,c:K.ink,a:'center'})}
function kidOpen(){const p=new Pen(...U);const w=p.w;[['C','Am'],['F','Dm'],['G','Em']].forEach(([a,b],i)=>kidPair(p,w*(i+.5)/3,[236,248,232][i],i===1?330:312,i===1?420:372,a,b,i,40));
 kidHarp(p,22,474,w-44,242,9,5);lockCorner(p);return p}
function kidHarp(p,x,y,w,h,n,at){const s=w/n;const cs=['#F26A63','#F2A33C','#FFD15C','#36D3A3','#3FD6E6','#5C8DF6','#9B90F5','#C264F0','#FF86B4'];for(const i of [...Array(n).keys()].sort((a,b)=>(a===at)-(b===at))){const H=h*(1-.34*i/(n-1)),cx=x+s*(i+.5),hot=i===at,c=n<9?cs[[0,1,2,3,4,7][i]]:cs[i];if(i===at-1)p.string(cx,y+h-H,y+h,s*.2,s*.76,-s*.12,.5,mix(c,K.bg,.7),{g:0});p.string(cx,y+h-H,y+h,s*.2,s*.76,hot?s*.34:i===at-1?s*.1:0,.5,c)}}
function kidCover(){const p=new Pen(...V);const w=p.w;[['C','Am'],['F','Dm']].forEach(([a,b],i)=>kidPair(p,w/2,[146,402][i],w-(i?56:28),i?234:254,a,b,i,52));kidHarp(p,12,548,w-24,226,6,3);lockCorner(p);return p}

// ---------- COVER SHELL
function cov(sel,{fm=true,name='FoMni-1',beat=0,plain}={}){const p=new Pen(...V);p.pair(fm?36:40,40,fm?60:50,fm?{}:{gap:1.05,r:mix(K.mint,K.bg,.55)});p.hot=fm?K.gold:K.coral;p.T(fm?name:'No FM-1',fm?72:88,37,18,{w:700});p.T(fm?'Plugged in':'On your phone',fm?72:88,55,14,{w:500,c:K.soft});
 p.T('96',258,49,27,{w:800});p.beats(312,40,8.5,beat,23,K.slab2,p.hot);p.g('Lock',p.w-46,32,20,K.soft);p.T('Kid Lock',p.w-46,58,13,{w:700,c:K.soft,a:'center'});
 const y=p.h-42;NAV.forEach(([g,l,c],i)=>{const cx=p.w*(i+.5)/4,on=i===sel;if(on)p.fill(p.loz(cx-54,y-30,108,62),c);p.g(g,cx,y-9,23,on?K.ink:K.soft,on?c:K.bg);p.T(l,cx,y+22,15,{w:700,c:on?K.ink:K.soft,a:'center'})});return p}
function playCover({fm=true}={}){const p=cov(0,{fm});const X=8,W=p.w-16,cw=W/4;CH.forEach((c,i)=>p.pad(X+cw*(i%4+.5),150+Math.floor(i/4)*142,106,128,c,i,{down:c==='C',fm,z:36}));
 const y=378,b=(W-8-24)/4;p.btn(X+4,y,b,54,{label:'Minor',z:17});p.btn(X+12+b,y,b,54,{label:'+7th',z:17});p.btn(X+20+2*b,y,b,54,{label:'Hold',z:17,fill:K.violet,c:K.ink});p.btn(X+28+3*b,y,b,54,{g:'play',gz:17,gap:6,label:'Drums',z:17});
 p.harp(X,452,W,244,16,{at:9,hot:fm?K.gold:K.coral});return p}
function tapeCover(){const p=cov(1,{beat:1});const X=20,W=p.w-40;p.seg(X,84,250,44,['2','4','8','16'],1,{z:18});p.T('bars',X+262,113,17,{w:600,c:K.soft});p.btn(X+W-122,84,122,44,{g:'undo',gz:18,label:'Undo',z:16});bars(p,X,142,W,4,1,.55,K.slab2,14);
 [['playing','both','Chords'],['recording','both','Bar 2 of 4'],['muted','fm1','Harp'],['waiting','both','Next bar 1']].forEach(([s,r,n],i)=>p.loop(X+W*.25+(i%2)*W*.5,246+Math.floor(i/2)*204,166,i===3?'empty':s,{src:r,seed:i+1,pos:.4,sub:i===3?'':n,lz:18}));
 p.btn(X-2,582,84,82,{fill:K.gold,g:'pause',gz:28,c:K.ink,t:3});p.btn(X+94,586,W-94,74,{g:'Tape',gz:28,label:'Tape Stop',sub:'Hold to slow it down',z:20});
 p.T('Warmth',X,694,17,{w:700});p.slide(X+80,688,W-96,.6);return p}
function fxCover(){const p=cov(2,{beat:2});const X=16,W=p.w-32;p.seg(X,82,W,46,[{l:'Effects',g:'mix'},{l:'Your sounds',g:'pads'}],0,{col:K.violet,z:18});vibes(p,X,142,W,92,1,17);xy(p,X,248,W,212,.63,.42);
 [['Bright',.62],['Warmth',.6],['Punch',.34],['Echo',.48],['Space',.4]].forEach(([n,v],i)=>{const cx=X+W*(i+.5)/5;p.vslide(cx,496,46,158,v);p.T(n,cx,692,16,{w:700,a:'center'})});return p}
function sampCover(){const p=cov(2,{beat:2});const X=16,W=p.w-32,cx=p.w/2;p.seg(X,82,W,46,[{l:'Effects',g:'mix'},{l:'Your sounds',g:'pads'}],1,{col:K.violet,z:18});
 for(let i=3;i>0;i--)p.fill(peb('L',7+i,cx,330,292+i*32,298+i*24),mix(K.coral,K.bg,.58+i*.11),{g:.1});p.fill(peb('L',7,cx,330,290,296),K.coral);
 const n=17;for(let i=0;i<n;i++){const h=12+86*Math.abs(Math.sin(i*1.4)*Math.cos(i*.45+.4));p.fill(p.rr(cx-96+i*12-3,286-h/2,6.6,h,3.3),K.ink,{g:0})}
 p.T('0:04',cx,398,50,{w:900,c:K.ink,a:'center'});p.T('Recording from the mic',cx,546,23,{w:800,a:'center'});p.T('The FM-1 is quiet for now. 30 seconds at most.',cx,570,16,{w:500,c:K.soft,a:'center'});
 p.btn(cx-190,592,232,88,{fill:K.text,c:K.ink,g:'stop',gz:26,label:'Keep it',z:25});p.btn(cx+58,592,132,88,{label:'Throw away',z:17,t:2,wgt:700});return p}
function fmCover(){const p=cov(3,{beat:3});const X=14,W=p.w-28;p.fill(p.loz(X,84,W,92),DEV,{g:.08});p.T('C',X+34,150,56,{w:800});p.T('major',X+78,150,21,{w:700,c:PR});p.T('Play page',X+W-34,124,17,{w:700,a:'right'});p.T('Same as on your FM-1',X+W-34,146,14,{w:500,c:PR,a:'right'});
 p.seg(X,188,W,48,['Play','Rhythm','Sound','Chords','Setup'],0,{col:K.mint,z:17});
 [['Shimmer','Knob 1',.8,'80'],['Plain harp','Knob 2',.45,'45'],['Ring time','Knob 3',.5,'50'],['Chords','Knob 4',.6,'60']].forEach(([r,q,v,n],i)=>{const cx=X+W*(i+.5)/4;knob(p,cx,292,35,v);p.T(r,cx,360,17,{w:700,a:'center'});p.T(q,cx,379,14,{w:500,c:PR,a:'center'})});
 const b=[['Minor','ENV'],['+7th','LFO'],['Hold','ARP'],['Drums','PLAY'],['Tempo','SELECT'],['Rhythm','ALGORITHM'],['Key','PRESETS'],['Volume','MASTER']];p.T('Hold or press on the FM-1',X+4,418,16,{w:600,c:K.soft});
 b.forEach(([r,q],i)=>{const w=(W-24)/4,x=X+(i%4)*(w+8),y=430+Math.floor(i/4)*70;p.fill(p.rr(x,y,w,62,i<4?17:31),DEV2,{g:0});p.T(r,x+w/2,y+29,17,{w:700,a:'center'});p.T(q,x+w/2,y+48,12.5,{w:500,c:PR,a:'center'})});
 ['F','C','G','Am'].forEach((c,i)=>p.pad(X+W*(i+.5)/4,632,104,104,c,i+2,{down:c==='C',fm:true,z:32,col:K.coral}));return p}

// ---------- PLAY with Melodee (keys firmware)
function melOpen(){const p=openShell(0,{name:'Melodee'});slab(p,668);tempo(p,430,50);const X=100,W=560;
 p.btn(X+4,100,190,50,{g:'note',gz:20,label:'C major',z:18});p.T('Every pad fits together',X+212,131,16,{w:500,c:K.soft});
 ['C','D','E','F','G','A','B','C'].forEach((c,i)=>{const cw=W/4;p.pad(X+cw*(i%4+.5),238+Math.floor(i/4)*156,118,142,c,i+3,{down:i===4,fm:true})});
 [['Kick',1],['Snare',0],['Hat',0],['Clap',0]].forEach(([d],i)=>{const cw=W/4,cx=X+cw*(i+.5);const hit=i===0;hit?p.fit(cx,602,140,204,{l:K.violet,t:3}):p.fill(peb(i%2?'R':'L',i*7+3,cx,602,122,190),K.violet);p.T(d,cx,610,26,{w:800,c:K.ink,a:'center'})});
 side(p);return p}
function side(p){const sx=700,sw=250;p.T('Tape',sx+4,60,24,{w:800});p.T('4 bars',sx+sw-4,60,16,{w:600,c:K.soft,a:'right'});bars(p,sx+4,82,sw-8,4,0,.3,K.slab2);[['playing','both'],['waiting','both'],['empty','both'],['empty','both']].forEach(([s,r],i)=>p.loop(sx+63+(i%2)*126,164+Math.floor(i/2)*166,122,s,{src:r,seed:i+1,pos:.1,on:K.slab,lz:15}));
 p.T('Your sounds',sx+4,488,20,{w:800});['Hello','Dog','Spoon','Bell'].forEach((s,i)=>{const cx=sx+62+(i%2)*126,cy=550+Math.floor(i/2)*106;p.fill(peb(i%2?'R':'L',i*6+2.4,cx,cy,116,92,0),K.coral);p.T(s,cx,cy+6,19,{w:700,c:K.ink,a:'center'})})}

const ALL={'play-open':playOpen,'play-cover':playCover,'tape-open':tapeOpen,'tape-cover':tapeCover,'sound-open':soundOpen,'sound-cover-effects':fxCover,'sound-cover-recording':sampCover,'fm1-open':fmOpen,'fm1-cover':fmCover,'kidlock-open':kidOpen,'kidlock-cover':kidCover,'play-open-no-fm1':()=>playOpen({fm:false}),'play-cover-no-fm1':()=>playCover({fm:false}),'fm1-open-no-fm1':()=>fmOpen({on:false}),'play-open-melodee':melOpen};
if(require.main===module)for(const[k,f]of Object.entries(ALL))if(!only||k.includes(only))f().save(`${OUT}/${k}.png`);
module.exports={ALL,openShell,cov,slab,tempo,bars,NAV};
