# Would "Tight" find the rhythm he meant? Pretend player with human wobble; per beat choose 4 or 3 squares.
import random,statistics as st
random.seed(4)
P={'straight 16ths':[[0,.25,.5,.75],[0,.5,.75],[0,.25,.75],[.25,.5]],
 'triplets':[[0,1/3,2/3],[0,1/3,2/3],[0,2/3],[1/3,2/3]],
 'shuffle':[[0,2/3]]*4,
 'mixed':[[0,.25,.5,.75],[0,1/3,2/3],[0,.5],[0,1/3,2/3]],
 'syncopated':[[0,.75],[.5],[.25,.75],[.5,.75]]}
def near(x,n): return round(x*n)/n
def cost(b,n): return sum((x-near(x,n))**2 for x in b)
def pick(beats,sig,rule):
    # rule: per beat evidence plus what the whole take leans to. returns 4,3,or 0 (unsure)
    D=[(cost(b,3)-cost(b,4))/(2*sig*sig) for b in beats]; lean=max(-2.0,min(2.0,sum(D)/6)) if rule else 0
    out=[]
    for d in D:
        s=d+lean; out.append(4 if s>1.5 else 3 if s<-1.5 else 0)
    return out
for bpm in (80,96,120,140):
  for ms in (12,20):
    sig=ms/1000*bpm/60; row=[]
    for name,pat in P.items():
      old=new=left=tot=0
      for _ in range(1500):
        take=[[max(-.12,x+random.gauss(0,sig)) for x in b] for b in pat*2]
        g=pick(take,sig,True)
        for b,t,n in zip(pat*2,take,g):
          for x,y in zip(b,t):
            tot+=1; old+=abs(near(y,4)-x)>.02
            if n==0:left+=1
            else:new+=abs(near(y,n)-x)>.02
      row.append(f"{name}: 16-step {100*old/tot:.0f}% wrong | new {100*new/tot:.0f}% wrong, {100*left/tot:.0f}% left alone")
    print(bpm,'bpm, wobble',ms,'ms'); print('   '+'\n   '.join(row))
