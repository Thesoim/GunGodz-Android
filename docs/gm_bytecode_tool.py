import struct
class GM:
    def __init__(s,path):
        s.d=open(path,'rb').read(); d=s.d; pos=8; s.ch={}
        while pos<len(d):
            n=d[pos:pos+4].decode(); sz=struct.unpack_from('<I',d,pos+4)[0]; s.ch[n]=(pos+8,sz); pos+=8+sz
        s.u32=lambda o:struct.unpack_from('<I',d,o)[0]
    def str_(s,p): return s.d[p:s.d.index(b'\0',p)].decode('latin1')
    def table(s,name):
        o,_=s.ch[name]; c=s.u32(o); return [s.u32(o+4+4*i) for i in range(c)]
    def strings(s):
        o,_=s.ch['STRG']; c=s.u32(o); out=[]
        for i in range(c):
            p=s.u32(o+4+4*i); n=s.u32(p); out.append(s.d[p+4:p+4+n].decode('latin1'))
        return out

OPS={0x07:'conv',0x08:'mul',0x09:'div',0x0A:'rem',0x0B:'mod',0x0C:'add',0x0D:'sub',0x0E:'and',0x0F:'or',0x10:'xor',0x11:'neg',0x12:'not',0x13:'shl',0x14:'shr',0x15:'cmp',
     0x45:'pop',0x84:'pushim',0x86:'dup',0x9C:'ret',0x9D:'exit',0x9E:'popz',0xB6:'b',0xB7:'bt',0xB8:'bf',0xBA:'pushenv',0xBB:'popenv',0xC0:'push',0xC1:'pushloc',0xC2:'pushglb',0xC3:'pushbltn',0xD9:'call',0xFF:'break'}
DT={0:'d',1:'f',2:'i',3:'l',4:'b',5:'v',6:'s',7:'inst',8:'del',9:'undef',15:'i16'}
CMP={1:'<',2:'<=',3:'==',4:'!=',5:'>=',6:'>'}
INST={0:'self',-1:'self',-2:'other',-3:'all',-4:'noone',-5:'global',-6:'?',-7:'local'}
def setup(g):
    S=g.strings(); g.S=S; d=g.d
    # variable / function reference maps (absolute address of the instruction -> name)
    g.varref={}; g.funcref={}
    o,sz=g.ch['VARI']
    cnt=(sz-12)//20
    for i in range(cnt):
        p=o+12+20*i
        name=g.str_(g.u32(p)); inst=struct.unpack_from('<i',d,p+4)[0]; occ=g.u32(p+12); a=g.u32(p+16)
        for _ in range(occ):
            g.varref[a]=(name,inst); nxt=g.u32(a+4)&0x07FFFFFF; a+=nxt if nxt else 0
            if not nxt: break
    o,sz=g.ch['FUNC']; fc=g.u32(o)
    for i in range(fc):
        p=o+4+12*i; name=g.str_(g.u32(p)); occ=g.u32(p+4); a=g.u32(p+8)
        for _ in range(occ):
            g.funcref[a]=name; nxt=g.u32(a+4)&0x07FFFFFF
            if not nxt: break
            a+=nxt
def code_entries(g):
    out={}
    for p in g.table('CODE'):
        name=g.str_(g.u32(p)); length=g.u32(p+4); rel=struct.unpack_from('<i',g.d,p+12)[0]
        start=p+12+rel
        out[name]=(start,length)
    return out
def disasm(g,start,length):
    d=g.d; pc=start; end=start+length; lines=[]
    while pc<end:
        w=g.u32(pc); op=w>>24; name=OPS.get(op,'op%02x'%op); t1=(w>>16)&15; t2=(w>>20)&15
        txt=''; size=4
        if op in (0xB6,0xB7,0xB8,0xBA,0xBB):
            off=w&0xFFFFFF
            if off&0x800000: off-=0x1000000
            txt='-> %#x'%(pc+off*4) if not (op==0xBB and (w&0xF00000)==0xF00000) else '(break)'
        elif op==0x15: txt='%s %s,%s'%(CMP.get((w>>8)&0xFF,'?'),DT[t1],DT[t2])
        elif op==0x84: v=w&0xFFFF; v=v-65536 if v&0x8000 else v; txt=str(v)
        elif op==0xC0:
            t=t1
            if t==15: v=w&0xFFFF; v=v-65536 if v&0x8000 else v; txt='i16 %d'%v
            elif t==0: txt='d %r'%struct.unpack_from('<d',d,pc+4); size=12
            elif t==1: txt='f %r'%struct.unpack_from('<f',d,pc+4); size=8
            elif t==2: txt='i %d'%struct.unpack_from('<i',d,pc+4); size=8
            elif t==3: txt='l %d'%struct.unpack_from('<q',d,pc+4); size=12
            elif t==4: txt='b %d'%g.u32(pc+4); size=8
            elif t==6: idx=g.u32(pc+4); txt='s "%s"'%g.S[idx]; size=8
            elif t==5:
                nm=g.varref.get(pc,('?',0)); txt='v %s (%s)'%(nm[0],INST.get(struct.unpack_from('<h',d,pc)[0],struct.unpack_from('<h',d,pc)[0])); size=8
            else: txt='t%d'%t; size=8
        elif op in (0xC1,0xC2,0xC3):
            nm=g.varref.get(pc,('?',0)); txt='%s'%nm[0]; size=8
        elif op==0x45:
            nm=g.varref.get(pc,('?',0)); ins=struct.unpack_from('<h',d,pc)[0]; txt='%s inst=%s %s<-%s'%(nm[0],INST.get(ins,ins),DT[t1],DT[t2]); size=8
        elif op==0xD9: txt='%s(%d args)'%(g.funcref.get(pc,'?'),w&0xFFFF); size=8
        elif op in (0x07,0x08,0x09,0x0A,0x0B,0x0C,0x0D,0x0E,0x0F,0x10,0x11,0x12,0x13,0x14): txt='%s,%s'%(DT[t1],DT[t2])
        elif op==0x86: txt=str(w&0xFFFF)
        lines.append('%06x: %-8s %s'%(pc-start,name,txt)); pc+=size
    return lines
