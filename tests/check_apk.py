"""Offline ELF and CPU tests. Needs pyelftools 0.32 and unicorn 2.1.4."""
from zipfile import ZipFile
from pathlib import Path
from io import BytesIO
from struct import pack, unpack
from elftools.elf.elffile import ELFFile
from unicorn import *
from unicorn.arm64_const import *
from unicorn.x86_const import *
import sys,math

apk=Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).resolve().parents[2]/'FuelLog-1.2.0.apk'
z=ZipFile(apk)
assert z.testzip() is None
base=0x100000
env,table,buf,addr,cap,end=0x210000,0x220000,0x230000,0x240000,0x241000,0x242000
for arm in [True,False]:
    abi='arm64-v8a' if arm else 'x86_64'
    elf=ELFFile(BytesIO(z.read('lib/'+abi+'/libmileage.so')))
    assert elf.header.e_machine==('EM_AARCH64' if arm else 'EM_X86_64')
    prog=Uc(UC_ARCH_ARM64, UC_MODE_ARM) if arm else Uc(UC_ARCH_X86, UC_MODE_64)
    prog.mem_map(base,0x200000)
    for seg in elf.iter_segments():
        if seg.header.p_type=='PT_LOAD':
            assert seg.header.p_align>=16384
            assert seg.header.p_flags & 3 != 3
            prog.mem_write(base+seg.header.p_vaddr,seg.data())
    sym=elf.get_section_by_name('.dynsym')
    assert not [x.name for x in sym.iter_symbols() if x.name and x.entry.st_shndx=='SHN_UNDEF']
    entry=base+sym.get_symbol_by_name('Java_app_milenote_Engine_analyze')[0].entry.st_value
    ret=bytes.fromhex('c0035fd6' if arm else 'c3')
    prog.mem_write(addr,ret);prog.mem_write(cap,ret)
    prog.mem_write(env,pack('<Q',table));prog.mem_write(table+230*8,pack('<QQ',addr,cap))
    def cb(cpu,pc,size,user):
        if pc in (addr,cap):
            cpu.reg_write(UC_ARM64_REG_X0 if arm else UC_X86_REG_RAX,buf if pc==addr else length)
    prog.hook_add(UC_HOOK_CODE,cb,begin=addr,end=cap)
    def run(data,short=False):
        global length
        length=len(data)*32-int(short)
        prog.mem_write(buf,b''.join(pack('<dddd',k,l,f,0) for k,l,f in data))
        stack=0x2ff000
        if arm:
            prog.reg_write(UC_ARM64_REG_SP,stack)
            prog.reg_write(UC_ARM64_REG_LR,end)
            regs=[UC_ARM64_REG_X0,UC_ARM64_REG_X1,UC_ARM64_REG_X2,UC_ARM64_REG_X3]
        else:
            prog.reg_write(UC_X86_REG_RSP,stack-8)
            prog.mem_write(stack-8,pack('<Q',end))
            regs=[UC_X86_REG_RDI,UC_X86_REG_RSI,UC_X86_REG_RDX,UC_X86_REG_RCX]
        for reg,val in zip(regs,[env,0,buf,len(data)]):prog.reg_write(reg,val)
        prog.emu_start(entry,end,count=1000000)
        assert prog.reg_read(UC_ARM64_REG_PC if arm else UC_X86_REG_RIP)==end
        value=prog.reg_read(UC_ARM64_REG_D0 if arm else UC_X86_REG_XMM0)
        return unpack('<d',pack('<Q',value&((1<<64)-1)))[0]
    assert run([(0,30,1),(200,10,0),(500,30,1)])==8
    assert unpack('<d',prog.mem_read(buf+24,8))[0]==8
    assert run([(0,20,2),(200,10,0),(500,40,2)])==6
    assert run([(0,30,1),(200,10,4),(500,30,1)])==0
    assert run([(0,35,3),(500,30,7),(800,24,1)])==8
    assert run([(0,20,3),(500,40,3)])==8
    assert math.isclose(run([(0,20,1),(200,10,1),(600,40,1),(800,10,0)]),50/6)
    assert run([(0,35,1),(0,40,1)])==-1
    assert run([(0,30,1)],True)==-1
    print(abi,'APK payload PASS: 16 KiB alignment, no unresolved symbols, JNI entry, fuel and bounds cases')
