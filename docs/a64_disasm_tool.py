import struct,sys
def load(path):
    d=open(path,'rb').read()
    return d
def reg(n,sf=1,sp=False):
    if n==31: return ('sp' if sp else ('xzr' if sf else 'wzr'))
    return ('x%d' if sf else 'w%d')%n
def sx(v,b): return v-(1<<b) if v&(1<<(b-1)) else v
def dis(w,pc):
    sf=(w>>31)&1; rd=w&31; rn=(w>>5)&31; rm=(w>>16)&31
    if w==0xd65f03c0: return 'ret'
    if (w&0xfc000000)==0x94000000: return 'bl   %#x'%(pc+sx(w&0x3ffffff,26)*4)
    if (w&0xfc000000)==0x14000000: return 'b    %#x'%(pc+sx(w&0x3ffffff,26)*4)
    if (w&0xfffffc1f)==0xd63f0000: return 'blr  x%d'%rn
    if (w&0xfffffc1f)==0xd61f0000: return 'br   x%d'%rn
    if (w&0x7f000000)==0x34000000: return '%s %s, %#x'%('cbz' ,reg(rd,sf),pc+sx((w>>5)&0x7ffff,19)*4)
    if (w&0x7f000000)==0x35000000: return '%s %s, %#x'%('cbnz',reg(rd,sf),pc+sx((w>>5)&0x7ffff,19)*4)
    if (w&0xff000010)==0x54000000: return 'b.%x %#x'%(w&15,pc+sx((w>>5)&0x7ffff,19)*4)
    if (w&0x9f000000)==0x90000000:
        imm=sx(((((w>>5)&0x7ffff)<<2)|((w>>29)&3)),21); return 'adrp x%d, %#x'%(rd,((pc&~0xfff)+(imm<<12)))
    if (w&0x7f800000)==0x11000000 or (w&0x7f800000)==0x51000000:
        op='add' if (w>>30)&1==0 else 'sub'; imm=(w>>10)&0xfff
        if (w>>22)&1: imm<<=12
        return '%s  %s, %s, #%d'%(op,reg(rd,sf,True),reg(rn,sf,True),imm)
    if (w&0x7fe0ffe0)==0x2a0003e0: return 'mov  %s, %s'%(reg(rd,sf),reg(rm,sf))
    if (w&0x7f200000)==0x0a000000 or (w&0x7f200000)==0x2a000000: return 'logic %s, %s, %s'%(reg(rd,sf),reg(rn,sf),reg(rm,sf))
    if (w&0x7f200000)==0x0b000000 or (w&0x7f200000)==0x4b000000: return 'addsub %s, %s, %s'%(reg(rd,sf),reg(rn,sf),reg(rm,sf))
    if (w&0x7f800000)==0x52800000: return 'mov  %s, #%d'%(reg(rd,sf),(w>>5)&0xffff)
    if (w&0x7f800000)==0x12800000: return 'movn %s, #%d'%(reg(rd,sf),(w>>5)&0xffff)
    if (w&0x3b000000)==0x39000000:  # ldr/str unsigned imm
        sz=(w>>30)&3; opc=(w>>22)&3; imm=((w>>10)&0xfff)<<sz
        v=(w>>26)&1
        r=('s%d' if (v and sz==2) else 'd%d' if v and sz==3 else 'q%d' if v else ('x%d' if sz==3 else 'w%d'))%rd
        return '%s  %s, [%s, #%d]'%('ldr' if opc&1 else 'str',r,reg(rn,1,True),imm)
    if (w&0x7fc00000) in (0x29000000,0x29400000,0x28800000,0x28c00000,0xa9000000&0x7fc00000):
        pass
    if (w&0x3e000000)==0x28000000:
        v=(w>>26)&1; opc=(w>>30)&3; l=(w>>22)&1; rt2=(w>>10)&31; imm=sx((w>>15)&0x7f,7)*(4<<(opc if not v else opc))
        n=('x%d','x%d') if opc==2 and not v else ('w%d','w%d')
        if v: n=('s%d','s%d') if opc==0 else ('d%d','d%d')
        return '%s  %s, %s, [%s, #%d]'%('ldp' if l else 'stp',n[0]%rd,n[1]%rt2,reg(rn,1,True),imm)
    if (w&0xff000000)==0x1e000000 or (w&0x5f000000)==0x1e000000: return 'fp   %#010x (rd=%d rn=%d rm=%d)'%(w,rd,rn,rm)
    return '.word %#010x'%w
def run(path,start,n,vaoff=0):
    d=open(path,'rb').read()
    for i in range(n):
        o=start+i*4
        w=struct.unpack_from('<I',d,o)[0]
        print('%#8x: %s'%(o,dis(w,o)))
if __name__=='__main__':
    run(sys.argv[1],int(sys.argv[2],16),int(sys.argv[3]))
