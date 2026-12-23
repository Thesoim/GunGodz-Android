"""Minimal ASTC LDR 4x4 decoder (2D, 8-bit output). Written from the ASTC spec; validated by self-tests + visual check."""
import struct
LEVELS=[2,3,4,5,6,8,10,12,16,20,24,32,40,48,64,80,96,128,160,192,256]
KIND={2:(0,1),3:(1,0),4:(0,2),5:(2,0),6:(1,1),8:(0,3),10:(2,1),12:(1,2),16:(0,4),20:(2,2),24:(1,3),32:(0,5),
      40:(2,3),48:(1,4),64:(0,6),80:(2,4),96:(1,5),128:(0,7),160:(2,5),192:(1,6),256:(0,8)}  # kind 0 bits,1 trit,2 quint
def ise_bits(n,lv):
    k,m=KIND[lv]
    return m*n+(0 if k==0 else ((8*n+4)//5 if k==1 else (7*n+2)//3))
class BR:
    def __init__(s,v,pos): s.v=v; s.p=pos
    def rd(s,n):
        r=(s.v>>s.p)&((1<<n)-1); s.p+=n; return r
def tritdec(T):
    b=lambda i:(T>>i)&1
    if (T>>2)&7==7: C=(((T>>5)&7)<<2)|(T&3); t4=t3=2
    else:
        C=T&31
        if (T>>5)&3==3: t4=2; t3=b(7)
        else: t4=b(7); t3=(T>>5)&3
    if C&3==3: t2=2; t1=(C>>4)&1; c3=(C>>3)&1; t0=(c3<<1)|(((C>>2)&1)&(1-c3))
    elif (C>>2)&3==3: t2=2; t1=2; t0=C&3
    else: t2=(C>>4)&1; t1=(C>>2)&3; t0=C&3
    return [t0,t1,t2,t3,t4]
def quintdec(Q):
    b=lambda i:(Q>>i)&1
    if (Q>>1)&3==3 and (Q>>5)&3==0:
        q2=(b(0)<<2)|((b(4)&(1-b(0)))<<1)|(b(3)&(1-b(0))); return [4,4,q2]
    if (Q>>1)&3==3: q2=4; C=(((Q>>3)&3)<<3)|(((~(Q>>5))&3)<<1)|b(0)
    else: q2=(Q>>5)&3; C=Q&31
    if C&7==5: q1=4; q0=(C>>3)&3
    else: q1=(C>>3)&3; q0=C&7
    return [q0,q1,q2]
def ise_read(br,n,lv):
    k,m=KIND[lv]; out=[]  # returns list of (digit, bits)
    if k==0:
        for _ in range(n): out.append((0,br.rd(m)))
        return out
    cnt=5 if k==1 else 3
    layout=[(2,),(2,),(1,),(2,),(1,)] if k==1 else [(3,),(2,),(2,)]
    i=0
    while i<n:
        kk=min(cnt,n-i); bits=[];ex=0;exp=0
        for j in range(kk):
            bits.append(br.rd(m))
            nb=layout[j][0]
            ex|=br.rd(nb)<<exp; exp+=nb
        digs=(tritdec(ex) if k==1 else quintdec(ex))
        for j in range(kk): out.append((digs[j],bits[j]))
        i+=kk
    return out
# unquantisation ---------------------------------------------------------------
CB={ (1,1):(0b000000000,204),(1,2):(None,93),(1,3):(None,44),(1,4):(None,22),(1,5):(None,11),(1,6):(None,5),
     (2,1):(0,113),(2,2):(None,54),(2,3):(None,26),(2,4):(None,13),(2,5):(None,6)}
def _bits(v,i): return (v>>i)&1
def colB(k,m,v):
    a=_bits(v,0);b=_bits(v,1);c=_bits(v,2);d=_bits(v,3);e=_bits(v,4);f=_bits(v,5)
    def pack(s): 
        r=0
        for ch in s: r=(r<<1)|{'0':0,'a':a,'b':b,'c':c,'d':d,'e':e,'f':f}[ch]
        return r
    if k==1: return pack({1:'000000000',2:'b000b0bb0',3:'cb000cbcb',4:'dcb000dcb',5:'edcb000ed',6:'fedcb000f'}[m])
    return pack({1:'000000000',2:'b0000bb00',3:'cb0000cbc',4:'dcb0000dc',5:'edcb0000e'}[m])
def unq_color(dig,bits,lv):
    k,m=KIND[lv]
    if k==0:
        v=bits
        if m==8: return v
        r=0; sh=8
        # replicate m bits to 8
        out=0; n=0
        while n<8: out=(out<<m)|v; n+=m
        return (out>>(n-8))&255
    if m==0: return [0,128,255][dig] if k==1 else [0,64,128,191,255][dig]
    C=CB[(k,m)][1]; B=colB(k,m,bits); A=0x1FF if bits&1 else 0
    T=dig*C+B; T^=A; return (A&0x80)|(T>>2)
def wB(k,m,v):
    a=_bits(v,0);b=_bits(v,1);c=_bits(v,2)
    if k==1: return {1:0,2:(b<<6)|(b<<2),3:(c<<6)|(b<<5)|(c<<1)|b}[m]
    return {1:0,2:(b<<6)|(b<<1)}[m]
WC={(1,1):50,(1,2):23,(1,3):11,(2,1):28,(2,2):13}
def unq_weight(dig,bits,lv):
    k,m=KIND[lv]
    if k==0:
        v=bits
        return {1:63*v,2:21*v,3:9*v,4:(v<<2)|(v>>2),5:(v<<1)|(v>>4)}[m]
    if m==0: return [0,32,63][dig] if k==1 else [0,16,32,47,63][dig]
    A=0x7F if bits&1 else 0; T=dig*WC[(k,m)]+wB(k,m,bits); T^=A
    return (A&0x20)|(T>>2)
def selftest():
    for lv in LEVELS:
        k,m=KIND[lv]
        vals=[]
        for q in range(lv):
            if k==0: d,b=0,q
            else:
                base=3 if k==1 else 5; d,b=q%base,q//base   # ordering digit low, bits high
            vals.append(unq_color(d,b,lv))
        s=sorted(vals); ok=len(set(s))==lv and all(abs(s[i]-255*i/(lv-1))<=2.6 for i in range(lv))
        print('color',lv,'ok' if ok else 'BAD',s if not ok else '')
    for lv in LEVELS[:12]:
        k,m=KIND[lv]; vals=[]
        for q in range(lv):
            if k==0: d,b=0,q
            else:
                base=3 if k==1 else 5; d,b=q%base,q//base
            vals.append(unq_weight(d,b,lv))
        s=sorted(vals); ok=len(set(s))==lv and all(abs(s[i]-63*i/(lv-1))<=2.2 for i in range(lv))
        print('weight',lv,'ok' if ok else 'BAD',s if not ok else '')
if __name__=='__main__': selftest()

# ---------------------------------------------------------------- block decoding (4x4)
def _hash52(p):
    M=0xFFFFFFFF
    p^=p>>15; p=(p*0xEEDE0891)&M; p^=p>>5; p=(p+((p<<16)&M))&M; p^=p>>7; p^=p>>3; p^=(p<<6)&M; p^=p>>17
    return p&M
_PART={}
def partition(seed,count,x,y):
    key=(seed,count)
    t=_PART.get(key)
    if t is None:
        t=[0]*16
        for yy in range(4):
            for xx in range(4):
                X=xx<<1; Y=yy<<1; Z=0
                sd=seed+(count-1)*1024
                r=_hash52(sd)
                s=[r&15,(r>>4)&15,(r>>8)&15,(r>>12)&15,(r>>16)&15,(r>>20)&15,(r>>24)&15,(r>>28)&15,
                   (r>>18)&15,(r>>22)&15,(r>>26)&15,((r>>30)|(r<<2))&15]
                s=[v*v for v in s]
                if sd&1: sh1=4 if sd&2 else 5; sh2=6 if count==3 else 5
                else: sh1=6 if count==3 else 5; sh2=4 if sd&2 else 5
                sh3=sh1 if sd&0x10 else sh2
                shs=[sh1,sh2,sh1,sh2,sh1,sh2,sh1,sh2,sh3,sh3,sh3,sh3]
                s=[v>>h for v,h in zip(s,shs)]
                a=(s[0]*X+s[1]*Y+(r>>14))&63; b=(s[3]*X+s[4]*Y+(r>>10))&63
                c=(s[6]*X+s[7]*Y+(r>>6))&63;  d=(s[9]*X+s[10]*Y+(r>>2))&63
                if count<=3: d=0
                if count<=2: c=0
                if a>=b and a>=c and a>=d: p=0
                elif b>=c and b>=d: p=1
                elif c>=d: p=2
                else: p=3
                t[yy*4+xx]=p
        _PART[key]=t
    return t[y*4+x]
def _clamp(v): return 0 if v<0 else (255 if v>255 else v)
def _bts(a,b):
    b=(b>>1)|(a&0x80); a=(a>>1)&0x3F
    if a&0x20: a-=0x40
    return a,b
def _bc(r,g,b): return ((r+b)>>1,(g+b)>>1,b)
def endpoints(cem,v):
    if cem==0: return (v[0],v[0],v[0],255),(v[1],v[1],v[1],255)
    if cem==1:
        l0=(v[0]>>2)|(v[1]&0xC0); l1=min(255,l0+(v[1]&0x3F)); return (l0,l0,l0,255),(l1,l1,l1,255)
    if cem==4: return (v[0],v[0],v[0],v[2]),(v[1],v[1],v[1],v[3])
    if cem==5:
        o1,b0=_bts(v[1],v[0]); o3,b2=_bts(v[3],v[2])
        return (b0,b0,b0,b2),(_clamp(b0+o1),)*3+(_clamp(b2+o3),)
    if cem==6: return (v[0]*v[3]>>8,v[1]*v[3]>>8,v[2]*v[3]>>8,255),(v[0],v[1],v[2],255)
    if cem==10: return (v[0]*v[3]>>8,v[1]*v[3]>>8,v[2]*v[3]>>8,v[4]),(v[0],v[1],v[2],v[5])
    if cem in (8,12):
        a0,a1=(255,255) if cem==8 else (v[6],v[7])
        if v[1]+v[3]+v[5]>=v[0]+v[2]+v[4]: return (v[0],v[2],v[4],a0),(v[1],v[3],v[5],a1)
        return _bc(v[1],v[3],v[5])+(a1,),_bc(v[0],v[2],v[4])+(a0,)
    if cem in (9,13):
        o0,b0=_bts(v[1],v[0]); o1,b1=_bts(v[3],v[2]); o2,b2=_bts(v[5],v[4])
        a0=a1=255
        if cem==13:
            oa,ba=_bts(v[7],v[6]); a0=_clamp(ba); a1=_clamp(ba+oa)
        e1=(_clamp(b0+o0),_clamp(b1+o1),_clamp(b2+o2)); e0=(_clamp(b0),_clamp(b1),_clamp(b2))
        if o0+o1+o2>=0: return e0+(a0,),e1+(a1,)
        return _bc(*e1)+(a1,),_bc(*e0)+(a0,)
    return None
def decode_block(blk):
    v=int.from_bytes(blk,'little'); ERR=[(255,0,255,255)]*16
    mode=v&0x7FF
    if (v&0x1FF)==0x1FC:
        if (v>>9)&1: return ERR
        r,g,b,a=[((v>>(64+16*i))&0xFFFF)>>8 for i in range(4)]
        return [(r,g,b,a)]*16
    # --- block mode
    D=(mode>>10)&1; H=(mode>>9)&1; A=(mode>>5)&3; q=(mode>>4)&1
    if mode&3:
        q|=(mode&3)<<1; B=(mode>>7)&3; c=(mode>>2)&3
        if c==0: wx,wy=B+4,A+2
        elif c==1: wx,wy=B+8,A+2
        elif c==2: wx,wy=A+2,B+8
        else:
            B&=1
            if mode&0x100: wx,wy=B+2,A+2
            else: wx,wy=A+2,B+6
    else:
        c=(mode>>2)&3
        if c==0: return ERR
        q|=c<<1; B=(mode>>9)&3; s=(mode>>7)&3
        if s==0: wx,wy=12,A+2
        elif s==1: wx,wy=A+2,12
        elif s==2: wx,wy=A+6,B+6; D=0; H=0
        else:
            wx,wy=(6,10) if mode&0x100 else (10,6); D=0; H=0 if False else 0
    if wx>4 or wy>4: return ERR
    nw=wx*wy*(D+1)
    wlv=[2,3,4,5,6,8,10,12,16,20,24,32][(q-2)+6*H]
    wbits=ise_bits(nw,wlv)
    if nw>64 or wbits<24 or wbits>96: return ERR
    # --- partitions / CEMs
    nparts=((v>>11)&3)+1
    if nparts==4 and D: return ERR
    cems=[]; cstart=17 if nparts==1 else 29; extra=0
    dp=2 if D else 0
    if nparts==1:
        cems=[(v>>13)&15]
    else:
        enc=(v>>23)&63; base=enc&3
        if base==0: cems=[(enc>>2)&15]*nparts
        else:
            extra=3*nparts-4
            hi=(v>>(128-wbits-dp-extra))&((1<<extra)-1)
            enc|=hi<<6; enc>>=2
            cems=[((((enc>>i)&1)+base-1)<<2)|((enc>>(nparts+2*i))&3) for i in range(nparts)]
    if any(c in (2,3,7,11,14,15) for c in cems): return ERR
    ncv=sum(((c>>2)+1)*2 for c in cems)
    if ncv>18: return ERR
    avail=128-wbits-dp-extra-cstart
    clv=None
    for lv in reversed(LEVELS):
        if ise_bits(ncv,lv)<=avail: clv=lv; break
    if clv is None: return ERR
    br=BR(v,cstart); raw=ise_read(br,ncv,clv)
    cvals=[unq_color(d,b,clv) for d,b in raw]
    ccs=0
    if D: ccs=(v>>(128-wbits-2))&3
    # --- weights (stream stored bit-reversed from the top)
    rev=int(format(v,'0128b')[::-1],2)
    wr=ise_read(BR(rev,0),nw,wlv)
    ws=[unq_weight(d,b,wlv) for d,b in wr]
    ws=[w+1 if w>32 else w for w in ws]
    def grid(plane):
        g=ws[plane::(D+1)] if D else ws
        out=[]
        if wx==4 and wy==4: return list(g)
        Ds=(1024+2)//3
        for y in range(4):
            for x in range(4):
                gs=(Ds*x*(wx-1)+32)>>6; gt=(Ds*y*(wy-1)+32)>>6
                js=gs>>4; jt=gt>>4; fs=gs&15; ft=gt&15
                def G(ix,iy): return g[min(iy,wy-1)*wx+min(ix,wx-1)]
                w11=(fs*ft+8)>>4; w10=ft-w11; w01=fs-w11; w00=16-fs-ft+w11
                p00=G(js,jt); p01=G(js+1,jt); p10=G(js,jt+1); p11=G(js+1,jt+1)
                out.append((p00*w00+p01*w01+p10*w10+p11*w11+8)>>4)
        return out
    g0=grid(0); g1=grid(1) if D else None
    # --- endpoints per partition
    eps=[]; pos=0
    for c in cems:
        n=((c>>2)+1)*2; e=endpoints(c,cvals[pos:pos+n]); pos+=n
        if e is None: return ERR
        eps.append(e)
    out=[]
    for i in range(16):
        x=i&3; y=i>>2
        p=0 if nparts==1 else partition((v>>13)&0x3FF,nparts,x,y)
        e0,e1=eps[p]; px=[]
        for ch in range(4):
            w=g1[i] if (D and ch==ccs) else g0[i]
            c0=e0[ch]*257; c1=e1[ch]*257
            px.append((((c0*(64-w)+c1*w+32)>>6))>>8)
        out.append(tuple(px))
    return out
def decode_image(data,w,h):
    bw=(w+3)//4; bh=(h+3)//4
    img=bytearray(w*h*4); o=0
    for by in range(bh):
        for bx in range(bw):
            px=decode_block(data[o:o+16]); o+=16
            for i,(r,g,b,a) in enumerate(px):
                x=bx*4+(i&3); y=by*4+(i>>2)
                if x<w and y<h:
                    k=(y*w+x)*4; img[k]=r; img[k+1]=g; img[k+2]=b; img[k+3]=a
    return bytes(img)
def read_pvr(path):
    d=open(path,'rb').read()
    assert d[:4]==b'PVR\x03'
    pf=struct.unpack_from('<Q',d,8)[0]; h,w=struct.unpack_from('<II',d,24); ml=struct.unpack_from('<I',d,48)[0]
    assert pf==27
    return w,h,d[52+ml:]
