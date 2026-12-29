// Tomo look kit: shapes come straight from the icon's own blob maths (see ../motion-lab/index.html).
const path=require('path');
const C=require(process.env.CANVAS||'@napi-rs/canvas');
const {createCanvas,Path2D,PathOp,GlobalFonts}=C;
const FD=process.env.FONTS||path.join(__dirname,'fonts');
for(const w of [400,500,600,700,800,900])GlobalFonts.registerFromPath(path.join(FD,`gab${w}.ttf`),'Gab'+w);
const K={bg:'#161324',slab:'#211C35',slab2:'#2D2747',line:'#443C66',coral:'#F26A63',mint:'#36D3A3',gold:'#FFD15C',violet:'#9B90F5',
 text:'#F6F2FB',soft:'#B9B1D0',ink:'#1B1020',rose:'#D94F5C',peach:'#F88F72',coralDim:'#5A2E40',mintDim:'#1F4A4A',goldDim:'#5C4A35',violetDim:'#3E3768'};
const S=2.5;
const defs={
L:[{x:96,y:72,r:31,role:'top',aX:5,aY:8.5,fX:.55,fY:.42,p:.2},{x:112,y:108,r:32,aX:5.5,aY:7,fX:.48,fY:.56,p:1.3},{x:116,y:142,r:33,aX:6,aY:7.5,fX:.42,fY:.49,p:2.5},{x:86,y:176,r:37,aX:5.5,aY:7,fX:.38,fY:.45,p:3.9},{x:98,y:136,r:18,run:1,aX:11,aY:42,fX:.32,fY:.38,p:5}],
R:[{x:172,y:80,r:37,role:'top',aX:5.5,aY:7.5,fX:.4,fY:.44,p:.9},{x:146,y:110,r:32,aX:5.5,aY:7,fX:.5,fY:.52,p:2},{x:140,y:144,r:33,aX:6,aY:7.5,fX:.44,fY:.48,p:3.2},{x:158,y:180,r:31,aX:5,aY:8.5,fX:.54,fY:.41,p:4.6},{x:158,y:126,r:18,run:1,aX:11,aY:42,fX:.34,fY:.36,p:1.9}]};
function cluster(side,t,mode){const right=side==='R';
 return defs[side].map(b=>{let x=b.x,y=b.y,r=b.r,amp=t==null?0:(mode?.42:1);const tt=t||0;
  if(b.run){if(t!=null){const rise=Math.sin(tt*b.fY+b.p+(right?1.8:0));x+=Math.cos(tt*b.fX+b.p*1.3)*b.aX*amp+(right?-rise*7:rise*7)*amp;y+=rise*b.aY*amp;}}
  else{x+=Math.sin(tt*b.fX+b.p)*b.aX*amp;y+=Math.cos(tt*b.fY+b.p*.8)*b.aY*amp;}
  if(mode==='tall'){y+=(b.y-13+(b.y-128)*.28+(b.role?-11:0))-b.y}
  if(mode==='puddle'){y+=(160+(b.y-128)*.36)-b.y;x+=(b.x-128)*.14}
  return{x,y,r}})}
function contour(side,t,mode,n=96){const c=cluster(side,t,mode);let cx=0,cy=0;c.slice(0,4).forEach(b=>{cx+=b.x/4;cy+=b.y/4});
 const f=(x,y)=>c.reduce((s,b)=>s+b.r*b.r*1.15/((x-b.x)**2+(y-b.y)**2+18),0);const P=[];
 for(let i=0;i<n;i++){const a=i/n*Math.PI*2,ux=Math.cos(a),uy=Math.sin(a);let r=200;while(r>4&&f(cx+ux*r,cy+uy*r)<1)r-=1;let lo=r,hi=r+1;for(let k=0;k<18;k++){const m=(lo+hi)/2;f(cx+ux*m,cy+uy*m)>=1?lo=m:hi=m}P.push([cx+ux*lo,cy+uy*lo])}
 return P}
const mix=(a,b,k)=>{const h=x=>[1,3,5].map(i=>parseInt(x.slice(i,i+2),16));const A=h(a),B=h(b);return'#'+A.map((v,i)=>Math.round(v+(B[i]-v)*k).toString(16).padStart(2,'0')).join('')};
const cache={};const pts=(s,t,m)=>cache[s+t+m]||(cache[s+t+m]=contour(s,t,m));
function smooth(P){const n=P.length;let d=`M${P[0][0].toFixed(2)} ${P[0][1].toFixed(2)}`;for(let i=0;i<n;i++){const a=P[(i-1+n)%n],b=P[i],c=P[(i+1)%n],e=P[(i+2)%n];
 d+=`C${(b[0]+(c[0]-a[0])/6).toFixed(2)} ${(b[1]+(c[1]-a[1])/6).toFixed(2)} ${(c[0]-(e[0]-b[0])/6).toFixed(2)} ${(c[1]-(e[1]-b[1])/6).toFixed(2)} ${c[0].toFixed(2)} ${c[1].toFixed(2)}`}return d+'Z'}
const box=P=>{let a=1e9,b=1e9,c=-1e9,d=-1e9;P.forEach(([x,y])=>{a=Math.min(a,x);b=Math.min(b,y);c=Math.max(c,x);d=Math.max(d,y)});return{x:a,y:b,w:c-a,h:d-b,cx:(a+c)/2,cy:(b+d)/2}};
// one pebble, stretched to w x h around (cx,cy)
function pebPts(side,t,cx,cy,w,h,rot=0,mode){const P=pts(side,t,mode),b=box(P),c=Math.cos(rot),s=Math.sin(rot);return P.map(([x,y])=>{const u=(x-b.cx)/b.w*w,v=(y-b.cy)/b.h*h;return[cx+u*c-v*s,cy+u*s+v*c]})}
const peb=(...a)=>new Path2D(smooth(pebPts(...a)));
// grain tile, same recipe as the icon
const grain=createCanvas(256,256);{const g=grain.getContext('2d'),im=g.createImageData(256,256),d=im.data;let s=4219;const r=()=>(s=s*16807%2147483647,(s-1)/2147483646);for(let i=0;i<d.length;i+=4){const n=r()*255,v=n>128?128+(n-128)*.72:128-(128-n)*.68;d[i]=d[i+1]=d[i+2]=v;d[i+3]=255}g.putImageData(im,0,0)}
class Pen{
 constructor(wpx,hpx,scale=S,bg=K.bg){this.cv=createCanvas(wpx,hpx);const c=this.c=this.cv.getContext('2d');this.s=scale;c.fillStyle=bg;c.fillRect(0,0,wpx,hpx);c.scale(scale,scale);this.w=wpx/scale;this.h=hpx/scale;this.grainPat=c.createPattern(grain,'repeat');this.gk=.62}
 fill(p,col,{g=.17,a=1}={}){const c=this.c;c.save();c.globalAlpha=a;c.fillStyle=col;c.fill(p);if(g){c.clip(p);c.globalCompositeOperation='overlay';c.globalAlpha=g*a;c.scale(this.gk,this.gk);c.fillStyle=this.grainPat;c.fillRect(-4000,-4000,9000,9000)}c.restore()}
 stroke(p,col,w=2,dash,a=1){const c=this.c;c.save();c.globalAlpha=a;c.strokeStyle=col;c.lineWidth=w;c.lineJoin='round';c.lineCap='round';if(dash)c.setLineDash(dash);c.stroke(p);c.restore()}
 T(s,x,y,z,{w=600,c=K.text,a='left',al=1,max}={}){const k=this.c;k.save();k.globalAlpha=al;k.font=`${z}px Gab${w}`;k.fillStyle=c;k.textAlign=a;k.textBaseline='alphabetic';if(max){const m=k.measureText(s).width;if(m>max)throw Error(`"${s}" is ${m|0} wide, room ${max|0}`)}k.fillText(s,x,y);k.restore()}
 W(s,z,w=600){this.c.font=`${z}px Gab${w}`;return this.c.measureText(s).width}
 rr(x,y,w,h,r){const p=new Path2D();p.roundRect(x,y,w,h,r);return p}
 circ(x,y,r){const p=new Path2D();p.arc(x,y,r,0,Math.PI*2);return p}
 pickP(x,y,r,rot=0){const m=new C.DOMMatrix().translate(x,y).rotate(rot).scale(r,r);const q=new Path2D();q.addPath(new Path2D('M0 -1.08C.34 -1.08 1.04 .18 .96 .52C.88 .86 .36 .84 0 .84C-.42 .84 -.92 .84 -.98 .46C-1.04 .08 -.34 -1.08 0 -1.08Z'),m);return q}
 pick(x,y,r,rot,col,o){this.fill(this.pickP(x,y,r,rot),col,o)}
 // the pair. size = icon units box (256) in dp. gap 0 = icon, 1 = apart
 pair(cx,cy,size,{gap=0,l=K.coral,r=K.mint,o=K.gold,picks=false,pc=K.violet,t=null,mode,dim=0,on=K.bg,sx=1,sy=1,g=.17,line}={}){
  if(dim){if(l)l=mix(l,on,dim);if(r)r=mix(r,on,dim);o=mix(o,on,dim);pc=mix(pc,on,dim)}const a=1;
  const k=size/256,map=(P,dx)=>P.map(([x,y])=>[cx+((x-128)+dx)*k*sx,cy+(y-128)*k*sy]);
  const d=gap*62,A=new Path2D(smooth(map(pts('L',t,mode),-d))),B=new Path2D(smooth(map(pts('R',t,mode),d)));
  if(line){const lw=Math.max(2.2,size*.009),da=[1,lw*3];if(l)this.stroke(A,line,lw,da);if(r)this.stroke(B,line,lw,da);return{A,B}}
  const O=new Path2D(A);O.op(B,PathOp.Intersect);
  if(l)this.fill(A,l,{a,g});if(r)this.fill(B,r,{a,g});if(l&&r)this.fill(O,o,{a,g});
  if(picks){this.pick(cx-(99+d)*k,cy-31*k,13.2*k,-20,pc,{a});this.pick(cx+(99+d)*k,cy+29*k,13.4*k,22,pc,{a})}
  return{A,B,O}}
 // a harp string: thin at the top, fat at the foot, bends where it is plucked
 string(x,y0,y1,wt,wb,bend,at,col,o){const n=40,R=wb/2,r=wt/2,yb=y1-R,yt=y0+r,L=[],Q=[];const cx=p=>{const q=p<at?p/at:(1-p)/(1-at);return x+bend*Math.sin(Math.max(0,q)*Math.PI/2)**1.6};
  for(let i=0;i<=n;i++){const p=i/n,y=yt+(yb-yt)*p,hw=r+(R-r)*(p*p*(3-2*p))**.85;L.push([cx(p)-hw,y]);Q.unshift([cx(p)+hw,y])}
  const f=q=>q[0].toFixed(2)+' '+q[1].toFixed(2);const d='M'+L.map(f).join('L')+`A${R} ${R} 0 0 0 ${f(Q[0])}L`+Q.slice(1).map(f).join('L')+`A${r} ${r} 0 0 0 ${f(L[0])}Z`;this.fill(new Path2D(d),col,o)}
 // the pair squeezed into an exact w x h box
 fit(cx,cy,w,h,{gap=0,l=K.coral,r=K.mint,o=K.gold,t=null,g=.17}={}){const d=gap*62,a=pts('L',t).map(([x,y])=>[x-d,y]),b=pts('R',t).map(([x,y])=>[x+d,y]),q=box([...a,...b]),m=P=>new Path2D(smooth(P.map(([x,y])=>[cx+(x-q.cx)/q.w*w,cy+(y-q.cy)/q.h*h])));const A=m(a),B=m(b),O=new Path2D(A);O.op(B,PathOp.Intersect);this.fill(A,l,{g});this.fill(B,r,{g});this.fill(O,o,{g});return{A,B,O}}
 save(f){require('fs').writeFileSync(f,this.cv.toBuffer('image/png'));console.log(f,this.cv.width,this.cv.height)}
}
module.exports={mix,C,K,S,Pen,Path2D,PathOp,createCanvas,pts,smooth,box,peb,pebPts,contour,cluster};
