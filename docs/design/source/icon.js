// The still launcher icon: Android layers (vector), PNGs and a preview board.
const fs=require('fs');const L=require('./parts.js');const {K,Pen,Path2D,PathOp,contour,smooth,createCanvas,C,mix}=L;
const O=process.argv[2]+'/icon',A=O+'/android';
const u=.283,M=(P,cx=54,cy=54,k=u)=>P.map(([x,y])=>[cx+(x-128)*k,cy+(y-126)*k]);
const lp=smooth(M(contour('L',null,null,48))),rp=smooth(M(contour('R',null,null,48)));
const a=new Path2D(lp),b=new Path2D(rp),lens=new Path2D(a);lens.op(b,PathOp.Intersect);
const pen=new Pen(10,10);const pk=[pen.pickP(54-97*u,54-31*u,13.6*u,-20),pen.pickP(54+97*u,54+31*u,13.6*u,22)];
const round=d=>d.replace(/-?\d+\.\d+/g,v=>String(+(+v).toFixed(2)));const D=p=>round(typeof p==='string'?p:p.toSVGString());
// one-color version: the same picture cut into five solid pieces with thin gaps, so it reads with no color at all
const gap=2.6,fat=q=>{const s=new Path2D(q);s.stroke({width:gap,cap:C.StrokeCap.Round,join:C.StrokeJoin.Round});return s};
const cut=(q,...m)=>{const r=new Path2D(q);m.forEach(z=>r.op(z,PathOp.Difference));return r};
const mono=[cut(a,b,fat(b),pk[0],fat(pk[0])),cut(b,a,fat(a),pk[1],fat(pk[1])),cut(lens,fat(a),fat(b)),...pk];
const vec=(items,note)=>`<?xml version="1.0" encoding="utf-8"?>\n<!-- ${note} -->\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp" android:height="108dp"\n    android:viewportWidth="108" android:viewportHeight="108">\n${items.map(([p,c])=>`    <path android:fillColor="${c}" android:pathData="${D(p)}"/>`).join('\n')}\n</vector>\n`;
const fg=[[lp,K.coral],[rp,K.mint],[lens,K.gold],[pk[0],K.violet],[pk[1],K.violet]];
fs.writeFileSync(A+'/ic_launcher_foreground.xml',vec(fg,'Tomo icon, front layer'));
fs.writeFileSync(A+'/ic_launcher_monochrome.xml',vec(mono.map(p=>[p,'#FFFFFFFF']),'Tomo icon, one-color layer for themed icons'));
fs.writeFileSync(A+'/ic_launcher_background.xml',`<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="ic_launcher_background">${K.bg}</color>\n</resources>\n`);
fs.writeFileSync(A+'/ic_launcher.xml',`<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@color/ic_launcher_background"/>\n    <foreground android:drawable="@drawable/ic_launcher_foreground"/>\n    <monochrome android:drawable="@drawable/ic_launcher_monochrome"/>\n</adaptive-icon>\n`);
// safe zone: everything must sit inside the 66 circle
let far=0;[M(contour('L',null,null,96)),M(contour('R',null,null,96))].flat().forEach(([x,y])=>far=Math.max(far,Math.hypot(x-54,y-54)));let pf=0;pk.forEach(q=>{const t=q.computeTightBounds();[[t[0],t[1]],[t[2],t[1]],[t[0],t[3]],[t[2],t[3]]].forEach(([x,y])=>pf=Math.max(pf,Math.hypot(x-54,y-54)))});console.log('farthest blob point',far.toFixed(1),'pick corner',pf.toFixed(1),'(safe 33)');
const P2=p=>typeof p==='string'?new Path2D(p):p;
function layer(px,items,bg,g=.17){const p=new Pen(px,px,px/108);p.c.clearRect(0,0,108,108);if(bg){p.c.fillStyle=bg;p.c.fillRect(0,0,108,108)}p.gk=.24;items.forEach(([q,c])=>p.fill(P2(q),c,{g}));return p}
layer(1024,fg,null).save(A+'/foreground-with-grain-1024.png');layer(1024,mono.map(q=>[q,'#FFFFFF']),null,0).save(A+'/one-color-1024.png');
function masked(px,items,bg,shape,g){const full=layer(Math.round(px*108/72),items,bg,g).cv,c=createCanvas(px,px),x=c.getContext('2d');const q=new Path2D();if(shape==='circle')q.arc(px/2,px/2,px/2,0,7);else if(shape==='squircle'){for(let i=0;i<=200;i++){const t=i/200*Math.PI*2,n=2/4.6,f=v=>Math.sign(v)*Math.abs(v)**n;const X=px/2+px/2*f(Math.cos(t)),Y=px/2+px/2*f(Math.sin(t));i?q.lineTo(X,Y):q.moveTo(X,Y)}}else q.roundRect(0,0,px,px,shape==='square'?0:px*.22);x.clip(q);x.drawImage(full,-px*18/72,-px*18/72);return c}
fs.writeFileSync(O+'/tomo-icon-512.png',masked(512,fg,K.bg,'square').toBuffer('image/png'));
// board
const p=new Pen(2448,1848,2.5,'#0B0A12');const put=(cv,x,y,s)=>p.c.drawImage(cv,x,y,s,s);
p.T('The still app icon',40,58,34,{w:800});
put(masked(1000,fg,K.bg,'squircle'),40,96,400);p.T('On your Fold',40,528,20,{w:700});p.T('Close to the shape Samsung uses',40,552,17,{w:500,c:K.soft});
put(masked(480,fg,K.bg,'circle'),500,96,190);p.T('Cut to a circle',500,316,20,{w:700});p.T('Nothing gets clipped',500,339,17,{w:500,c:K.soft});

put(masked(480,mono.map(q=>[q,'#1B2F5B']),'#D9E2FF','squircle',0),740,96,190);
p.T('One color, light',740,316,20,{w:700});p.T('For themed icons',740,339,17,{w:500,c:K.soft});
put(masked(480,mono.map(q=>[q,'#F4D8C8']),'#4A2F2A','squircle',0),500,372,190);p.T('One color, dark',500,592,20,{w:700});p.T('Your wallpaper picks the color',500,615,17,{w:500,c:K.soft});
put(masked(480,fg,K.bg,'round'),740,372,190);p.T('Rounded square',740,592,20,{w:700});
p.T('At real size',40,616,20,{w:700});[60,48,36,24].forEach((s,i)=>put(masked(Math.round(s*2.5),fg,K.bg,'squircle'),40+[0,78,144,198][i],640+(60-s)/2,s));[60,48,36,24].forEach((s,i)=>put(masked(Math.round(s*2.5),mono.map(q=>[q,'#1B2F5B']),'#D9E2FF','squircle',0),290+[0,78,144,198][i],640+(60-s)/2,s));
p.save(O+'/tomo-icon-board.png');
