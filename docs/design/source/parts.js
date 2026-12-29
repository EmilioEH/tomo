const L=require('./lib.js');const {K,Pen,peb,Path2D,PathOp,mix}=L;
const P=Pen.prototype;
// ---- glyphs, drawn from the icon's own shapes, centred on x,y, about z tall
P.g=function(n,x,y,z,c,cut=K.bg){const u=z/24,r=(a,b,w,h,q)=>this.fill(this.rr(x+a*u,y+b*u,w*u,h*u,q*u),c,{g:0}),o=(a,b,q,k=c)=>this.fill(this.circ(x+a*u,y+b*u,q*u),k,{g:0});
 const ln=(pts,w,k=c)=>{const p=new Path2D();pts.forEach(([a,b],i)=>i?p.lineTo(x+a*u,y+b*u):p.moveTo(x+a*u,y+b*u));this.stroke(p,k,w*u)};
 switch(n){
 case'Play':this.fill(this.pickP(x,y+1.2*u,11.5*u,0),c,{g:0});break;
 case'Tape':o(-6,-1,6.2);o(6,-1,6.2);o(-6,-1,2.2,cut);o(6,-1,2.2,cut);r(-6,3,12,2.4,0);break;
 case'FX':[5,11,18,9,14].forEach((h,i)=>r(-11+i*4.9,-h/2,3.1,h,1.55));break;
 case'FM':r(-12,-8,24,16,4.5);this.fill(this.rr(x-3.4*u,y-5.6*u,6.8*u,5.4*u,1.6*u),cut,{g:0});[-8,8].forEach(a=>o(a,-3,1.9,cut));for(let i=0;i<6;i++)this.fill(this.rr(x+(-9.4+i*3.35)*u,y+1.8*u,2*u,4*u,1*u),cut,{g:0});break;
 case'Lock':{const p=new Path2D();p.arc(x,y-3.4*u,5*u,Math.PI,0);p.lineTo(x+5*u,y+1*u);p.moveTo(x-5*u,y-3.4*u);p.lineTo(x-5*u,y+1*u);this.stroke(p,c,2.6*u);r(-9,-1.5,18,13,5);o(0,5,2,cut);break}
 case'play':{const p=this.pickP(x+.5*u,y,10.5*u,90);this.fill(p,c,{g:0});break}
 case'pause':r(-8,-9,6,18,2.6);r(2,-9,6,18,2.6);break;
 case'stop':r(-8,-8,16,16,4);break;
 case'plus':r(-1.7,-9,3.4,18,1.7);r(-9,-1.7,18,3.4,1.7);break;
 case'mute':case'sound':{const p=new Path2D(`M${x-11*u} ${y-4*u}H${x-6*u}L${x+0*u} ${y-9*u}V${y+9*u}L${x-6*u} ${y+4*u}H${x-11*u}Z`);this.fill(p,c,{g:0});this.stroke(p,c,1.6*u);if(n==='mute'){ln([[5,-4],[12,4]],2.4);ln([[12,-4],[5,4]],2.4)}else{for(const q of[5.5,10]){const a=new Path2D();a.arc(x+1*u,y,q*u,-.8,.8);this.stroke(a,c,2.3*u)}}break}
 case'mic':r(-4.2,-12,8.4,15,4.2);{const p=new Path2D();p.arc(x,y-1*u,7.6*u,0,Math.PI);this.stroke(p,c,2.4*u)}ln([[0,7],[0,11]],2.4);break;
 case'file':r(-8,-11,16,22,4);r(0,0,0,0,0);ln([[-3.5,-3],[3.5,-3]],2.2,cut);ln([[-3.5,2],[3.5,2]],2.2,cut);break;
 case'phone':r(-10.5,-11,10,22,3);r(.5,-11,10,22,3);break;
 case'undo':{const p=new Path2D();p.arc(x+1*u,y+1*u,7.6*u,-2.5,2.2);this.stroke(p,c,2.8*u);this.fill(this.pickP(x-6.6*u,y-4.8*u,4.6*u,-125),c,{g:0});break}
 case'layer':o(-4,3,7.4);{const p=this.circ(x+4*u,y-3*u,7*u);this.stroke(p,c,2.4*u)}break;
 case'more':[-7,0,7].forEach(a=>o(a,0,2.5));break;
 case'note':o(-4,7,4.4);ln([[-.8,7],[-.8,-10],[7,-7]],2.8);break;
 case'keys':r(-11,-8,22,16,3.6);for(let i=0;i<3;i++)this.fill(this.rr(x+(-7.4+i*5.6)*u,y-8*u,3.4*u,9*u,1.4*u),cut,{g:0});break;
 case'pads':[[-5.5,-5.5],[5.5,-5.5],[-5.5,5.5],[5.5,5.5]].forEach(([a,b])=>r(a-4.4,b-4.4,8.8,8.8,3.6));break;
 case'save':ln([[0,-10],[0,3]],2.8);this.fill(this.pickP(x,y+2.4*u,5.6*u,180),c,{g:0});ln([[-9,6],[-9,10],[9,10],[9,6]],2.8);break;
 case'share':ln([[0,-6],[0,6]],2.8);this.fill(this.pickP(x,y-6*u,5.4*u,0),c,{g:0});ln([[-9,3],[-9,10],[9,10],[9,3]],2.8);break;
 case'usb':ln([[0,-12],[0,-5]],2.6);r(-5.5,-5,11,12,3.4);ln([[0,7],[0,12]],3.2);break;
 case'back':ln([[4,-8],[-4,0],[4,8]],3.2);break;
 case'mix':ln([[-10,-5],[10,-5]],2.4);ln([[-10,5],[10,5]],2.4);o(3,-5,4);o(-4,5,4);break;
 }};
P.beats=function(x,y,z,n,gap=z*2.3,dim=K.slab2,on=K.gold){for(let i=0;i<4;i++)this.pick(x+i*gap,y,i===n?z*1.28:z,0,i===n?on:dim,{g:i===n?.17:0})};
P.btn=function(x,y,w,h,{fill=K.slab2,g,label,sub,c=K.text,z=17,side='L',t=2,line,dash,gz=22,wgt=700,gap=9}={}){const p=peb(side,t,x+w/2,y+h/2,w,h);
 // long buttons: soft lozenge with uneven ends so they stay kin to the pebbles
 const q=w/h>1.7?this.loz(x,y,w,h):p;if(fill)this.fill(q,fill,{g:fill===K.slab2||fill===K.slab?0:.17});if(line)this.stroke(q,line,2.2,dash);
 const tw=label?this.W(label,z,wgt):0,gw=g?gz:0,tot=tw+gw+(g&&label?gap:0);let sx=x+w/2-tot/2;const by=y+h/2+(sub?-10:0);
 if(tot>w-10)throw Error(`button "${label}" too narrow: ${tot|0} in ${w|0}`);
 if(g){this.g(g,sx+gw/2,by,gz,c,fill||K.bg);sx+=gw+gap}if(label)this.T(label,sx,by+z*.35,z,{w:wgt,c});if(sub)this.T(sub,x+w/2,y+h/2+21,14,{w:500,c:mix(c,fill||K.bg,.25),a:'center'});return q};
P.loz=function(x,y,w,h){const r=h/2;return new Path2D(`M${x+r*.95} ${y+h*.02}C${x+w*.4} ${y-h*.015} ${x+w*.7} ${y+h*.02} ${x+w-r} ${y}C${x+w-r*.3} ${y} ${x+w} ${y+h*.2} ${x+w} ${y+h*.46}C${x+w} ${y+h*.82} ${x+w-r*.42} ${y+h} ${x+w-r*1.08} ${y+h*.985}C${x+w*.6} ${y+h*1.01} ${x+w*.35} ${y+h*.98} ${x+r} ${y+h}C${x+r*.36} ${y+h} ${x} ${y+h*.82} ${x} ${y+h*.55}C${x} ${y+h*.2} ${x+r*.3} ${y+h*.02} ${x+r*.95} ${y+h*.02}Z`)};
// segmented choice: words on a dark lozenge, picked one sits on a pebble
P.seg=function(x,y,w,h,items,sel,{col=K.gold,z=17,ink=K.ink,base=K.slab2}={}){this.fill(this.loz(x,y,w,h),base,{g:0});const n=items.length,cw=w/n;items.forEach((s,i)=>{if(i===sel)this.fill(this.loz(x+i*cw+3,y+3,cw-6,h-6),col);const it=typeof s==='string'?{l:s}:s;const tw=this.W(it.l,z,700)+(it.g?z*1.2+7:0);if(tw>cw-8)throw Error('seg '+it.l+' '+tw+' '+cw);let sx=x+i*cw+cw/2-tw/2;if(it.g){this.g(it.g,sx+z*.6,y+h/2,z*1.15,i===sel?ink:K.soft,i===sel?col:base);sx+=z*1.2+7}this.T(it.l,sx,y+h/2+z*.35,z,{w:700,c:i===sel?ink:K.soft})})};
// slider: a string lying down; thin at the quiet end, fat at the loud end, pick for a thumb
P.slide=function(x,y,w,v,col=K.violet,h=18,base=K.slab2){const sh=(k)=>{const e=x+w*k,a=2.5,b=a+(h/2-a)*k;return new Path2D(`M${x} ${y-a}C${x+w*k*.4} ${y-a} ${x+w*k*.7} ${y-b} ${e} ${y-b}A${b} ${b} 0 0 1 ${e} ${y+b}C${x+w*k*.7} ${y+b} ${x+w*k*.4} ${y+a} ${x} ${y+a}A${a} ${a} 0 0 1 ${x} ${y-a}Z`)};this.fill(sh(1),base,{g:0});this.fill(sh(v),col);this.pick(x+w*v,y,h*.92,90,K.text,{g:0})};
P.vslide=function(x,y,w,h,v,col=K.violet,base=K.slab2){const sh=k=>{const a=3,b=a+(w/2-a)*k,t=y+h-h*k;return new Path2D(`M${x-a} ${y+h}C${x-a} ${y+h-h*k*.4} ${x-b} ${y+h-h*k*.6} ${x-b} ${t}A${b} ${b} 0 0 1 ${x+b} ${t}C${x+b} ${y+h-h*k*.6} ${x+a} ${y+h-h*k*.4} ${x+a} ${y+h}A${a} ${a} 0 0 1 ${x-a} ${y+h}Z`)};this.fill(sh(1),base,{g:0});this.fill(sh(v),col);this.pick(x,y+h-h*v,w*.44,0,K.text,{g:0})};
// one loop. st: playing recording muted empty waiting. src: both phone fm1
P.loop=function(cx,cy,z,st,{src='both',seed=0,pos=.4,on=K.bg,count=3,label=true,num,sub,lz=17,sel}={}){
 const l=src==='fm1'?null:K.coral,r=src==='phone'?null:K.mint,solo=src!=='both';const t=seed*5.3+1;let geo;const off=solo?(src==='fm1'?-29:29)*z/256:0;const X=cx+off;
 if(st==='playing')geo=this.pair(X,cy,z,{l,r,t,mode:null});
 if(st==='muted')geo=this.pair(X,cy+z*.19,z,{l,r,t,dim:.62,on,sy:.56,sx:1.08});
 if(st==='recording')geo=this.pair(X,cy,z,{l,r,t,gap:solo?0:.62*(1-pos)});
 if(st==='waiting'){geo=this.pair(X,cy,z*.84,{l:l&&mix(l,on,.7),r:r&&mix(r,on,.7),t,gap:solo?0:.95,o:on});}
 if(st==='empty'){this.pair(solo?cx+off:cx,cy,z,{l,r,t,line:mix(K.soft,on,.45)});this.g('plus',cx,cy,z*.2,K.text)}
 if(st==='playing'||st==='muted'||st==='recording'){ // the loop's own sound, drawn across it
  const n=15,w=z*(solo?.36:.56),A=geo.A,B=geo.B,u=new Path2D(l?A:B);if(l&&r)u.op(B,PathOp.Union);const flat=st==='muted';const oy=flat?cy+z*.19:cy;this.c.save();this.c.clip(u);const x0=solo?cx-w/2:cx-w/2;
  for(let i=0;i<n;i++){const k=i/(n-1),h=z*(flat?.035:(.07+.3*Math.abs(Math.sin(i*1.7+seed*2.1)*Math.cos(i*.6+seed))));const past=k<=pos;if(st==='recording'&&!past)continue;const b=w/n*.56;this.fill(this.rr(x0+k*w-b/2,oy-h/2,b,Math.max(h,b),b/2),K.ink,{g:0,a:past?.92:.32})}this.c.restore();
 }
 if(st==='waiting'){this.T(String(count),cx,cy+z*.125,z*.36,{w:900,c:K.text,a:'center'})}
 if(label){const word={playing:'Playing',recording:'Recording',muted:'Muted',empty:'Tap to record',waiting:'Get ready'}[st];const y=cy+z*.5+lz*.55,gz=lz*1.0;const gl={playing:'play',muted:'mute',recording:null,waiting:null,empty:null}[st];const tw=this.W(word,lz,700),tot=tw+(gl||st==='recording'?gz+6:0);let x=cx-tot/2;if(gl){this.g(gl,x+gz/2,y-lz*.34,gz*.9,st==='muted'?K.soft:K.text,on);x+=gz+6}if(st==='recording'){this.fill(this.circ(x+gz/2,y-lz*.34,gz*.48),K.coral,{g:0});x+=gz+6}this.T(word,x,y,lz,{w:700,c:st==='muted'||st==='empty'?K.soft:K.text});if(sub)this.T(sub,cx,y+lz*1.15,lz*.82,{w:500,c:K.soft,a:'center'})}
 return geo};
// a pad. down+fm = it becomes the icon: you (coral) and the FM-1 (mint) make gold
P.pad=function(cx,cy,w,h,label,seed,{down,fm,col=K.coral,z=38,kid,side}={}){const s=side||(seed%2?'R':'L');
 if(down&&fm){this.fit(cx,cy,w*1.2,h*1.07,{t:seed*4.3+1,l:col});this.T(label,cx,cy+z*.36,z,{w:800,c:K.ink,a:'center'});return}
 const p=peb(s,seed*4.3+1,cx,cy,down?w*1.13:w,down?h*1.05:h);if(down){this.fill(peb(s,seed*4.3+1,cx,cy,w*1.13+13,h*1.05+13),mix(col,K.bg,.6),{g:0})}this.fill(p,down?mix(col,'#FFFFFF',.16):col);this.T(label,cx,cy+z*.36,z,{w:800,c:K.ink,a:'center'})};
P.harp=function(x,y,w,h,n,{at=-1,col=K.violet,hot=K.gold,min=.62,fat=.62}={}){const p=w/n;const ord=[...Array(n).keys()].sort((q,w)=>(q===at)-(w===at));for(const i of ord){const cx=x+p*(i+.5),H=h*(1-(1-min)*i/(n-1)),d=i-at;let b=0,c=col;if(at>=0){if(d===0){b=p*.5;c=hot}else if(d===-1){b=-p*.2;c=mix(hot,col,.35)}else if(d===-2){b=p*.1;c=mix(hot,col,.75)}}
  if(d===-1||d===-2)this.string(cx,y+h-H,y+h,p*.13,p*fat,-b,.55,mix(c,K.bg,.72),{g:0});this.string(cx,y+h-H,y+h,p*.13,p*fat,b,.55,c)}};
module.exports=L;
