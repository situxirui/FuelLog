#![no_std]
use core::ffi::c_void;
type Ptr = *mut c_void;
#[panic_handler]
fn panic(_: &core::panic::PanicInfo) -> ! { loop {core::hint::spin_loop()} }

// Each row: odometer, litres bought, flags (full / low / missing), result.
// The Java caller owns a direct ByteBuffer in native byte order.
#[repr(C)]
struct Row { km:f64, litres:f64, flags:f64, rate:f64 }

unsafe fn compute(p:*mut Row, n:usize) -> f64 {
    let mut full = n;
    let mut low = n;
    let (mut tank,mut light)=(0.0,0.0);
    let (mut sum,mut dist)=(0.0,0.0);
    for i in 0..n {
        let row=p.add(i);
        (*row).rate=0.0;
        if !((*row).litres>0.0 && (*row).litres<1e9 && (*row).km>=0.0 && (*row).km<1e9) {return -1.0}
        if i==0 {continue}
        let prev=row.sub(1);
        if (*row).km<=(*prev).km {return -1.0}
        let a=(*prev).flags as u32;
        let b=(*row).flags as u32;
        if b&4!=0 { full=n;low=n;continue }
        if a&1!=0 {full=i-1;tank=0.0}
        if a&2!=0 {low=i-1;light=0.0}
        tank+=(*row).litres;
        light+=(*prev).litres;
        let (start,total)=if b&1!=0 && full<n {(full,tank)}
            else if b&2!=0 && low<n {(low,light)}
            else {continue};
        let rate=100.0*total/((*row).km-(*p.add(start)).km);
        for j in start..i {
            let seg=p.add(j);
            if (*seg).rate==0.0 {
                let km=(*seg.add(1)).km-(*seg).km;
                (*seg).rate=rate;
                sum+=rate*km;
                dist+=km;
            }
        }
    }
    if dist>0.0 {sum/dist} else {0.0}
}

// JNI specification: GetDirectBufferAddress and GetDirectBufferCapacity.
// Both supported Android ABIs use 64-bit pointers and jlong.
#[no_mangle]
pub unsafe extern "system" fn Java_app_milenote_Engine_analyze(env:*const *const Ptr,_class:Ptr,buffer:Ptr,count:i32)->f64{
    if env.is_null() || buffer.is_null() || count<0 {return -1.0}
    let addr:unsafe extern "system" fn(*const *const Ptr,Ptr)->*mut Row=core::mem::transmute(*(*env).add(230));
    let size:unsafe extern "system" fn(*const *const Ptr,Ptr)->i64=core::mem::transmute(*(*env).add(231));
    let p=addr(env,buffer);
    if p.is_null() || (p as usize)%8 != 0 || size(env,buffer)<count as i64*32 {return -1.0}
    compute(p,count as usize)
}
#[cfg(windows)] #[no_mangle] pub static _fltused:i32=0;
