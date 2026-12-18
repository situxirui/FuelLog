package app.milenote;
import java.nio.*;
import java.util.*;
import app.milenote.Book.Row;
public class Check {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void near(double a,double b){check(Math.abs(a-b)<1e-6);}
    static double mean(double... triples){
        ByteBuffer buf=ByteBuffer.allocateDirect(triples.length/3*32).order(ByteOrder.nativeOrder());
        for(int i=0;i<triples.length;i+=3)buf.putDouble(triples[i]).putDouble(triples[i+1]).putDouble(triples[i+2]).putDouble(0);
        return Engine.analyze(buf,triples.length/3);
    }
    static Row make(String kind,String device,String parent,long v){
        Row r=new Row(kind);r.node=device;r.car=parent;r.name="测试车辆";r.km=0;r.gen=v;
        if(!parent.isEmpty())r.date="2026-01-01";return r;
    }
    public static void main(String[] args)throws Exception{
        near(mean(0,30,1,200,10,0,500,30,1),8);
        near(mean(0,20,2,200,10,0,500,40,2),6);
        near(mean(0,30,1,200,10,4,500,30,1),0);
        near(mean(0,20,3,500,40,3),8);
        near(mean(0,20,1,200,10,1,600,40,1,800,10,0),50.0/6);
        near(mean(0,35,3,500,30,7,800,24,1),8);
        near(mean(0,30,1,0,10,1),-1);
        near(Engine.analyze(ByteBuffer.allocateDirect(4),1),-1);
        near(Engine.analyze(ByteBuffer.allocate(32),1),-1);
        String a=Book.uuid(),b=Book.uuid();
        Book x=new Book(),y=new Book();Row car=make("car",a,"",1);x.accept(car);
        y.merge(Book.unpack(x.pack()));check(y.merge(x)==0);
        Row fuel=make("fuel",a,car.id,2);fuel.ml=30000;fuel.cents=20000;fuel.flags=1;x.accept(fuel);
        Row cost=make("cost",b,car.id,2);cost.cents=6000;y.accept(cost);
        check(x.merge(y)==1 && y.merge(x)==1);check(Arrays.equals(x.pack(),y.pack()));
        Row edit1=new Row(fuel), edit2=new Row(fuel);edit1.gen=3;edit2.gen=3;edit2.node=b;edit2.ml=25000;
        x.accept(edit1);y.accept(edit2);x.merge(y);y.merge(x);check(Arrays.equals(x.pack(),y.pack()));
        Row remove=new Row(cost);remove.deleted=true;remove.gen=4;y.accept(remove);x.merge(y);check(x.rows(car.id).size()==1);
        check(!x.accept(cost));check(x.rows(car.id).size()==1);
        byte[] bad=x.pack(); bad[bad.length-9]^=1;
        boolean caught=false;try{Book.unpack(bad);}catch(Exception e){caught=true;}check(caught);
        Row task=make("care",a,car.id,5);task.km=500;
        check(task.due(500,"2025-12-31"));check(task.due(0,"2026-01-01"));check(!task.due(499,"2025-12-31"));
        task.done=true;check(!task.due(500,"2026-01-01"));
        Fuel f=Fuel.resolve("231.19","30.5");
        check(f.cents==23119 && f.ml==30500 && f.price==758);
        check(Fuel.resolve("300","40").price==750);
        check(Fuel.resolve("210.00","30").price==700);
        check(Fuel.resolve("213.45","30").price==712);
        check(Fuel.resolve("100","13.333").price==750);
        check(Fuel.resolve("280","40").price==700);
        check(Fuel.resolve("280","35").price==800);
        for(String[] badInput:new String[][]{{"","12"},{"5",""},{"0","3"},{"2","0"},{"1.005","10"},{"10","0.0001"},{"-1","2"}}){
            boolean rejected=false;try{Fuel.resolve(badInput[0],badInput[1]);}catch(RuntimeException e){rejected=true;}
            check(rejected);
        }
        Book legacy=Book.unpack(x.pack());Row old=legacy.entries.get(fuel.id);
        check(old.fuelType.isEmpty());check(old.station.equals("") && old.price==0 && Fuel.unit(old)>0);
        Row r1=new Row(fuel);r1.gen=10;r1.station="河东站";r1.price=758;legacy.accept(r1);
        Row r2=new Row(r1);r2.id=Book.uuid();r2.gen=11;r2.station="河西站";r2.fuelType="柴油";legacy.accept(r2);
        Row r3=new Row(r1);r3.id=Book.uuid();r3.gen=12;r3.fuelType="汽油";legacy.accept(r3);
        Book restored=Book.unpack(legacy.pack());
        check(Fuel.stations(restored).equals(Arrays.asList("河东站","河西站")));
        check(restored.entries.get(r1.id).price==758);
        check(Fuel.unit(restored.entries.get(r1.id))==667);
        check(restored.entries.get(r2.id).fuelType.equals("柴油"));
        check(Fuel.recentType(restored.rows(car.id)).equals("汽油"));
        check(Fuel.recentType(restored.rows(Book.uuid())).isEmpty());
        Row r4=new Row(r3);r4.deleted=true;r4.gen=13;restored.accept(r4);
        check(Fuel.stations(restored).equals(Arrays.asList("河西站","河东站")));
        check(Fuel.recentType(restored.rows(car.id)).equals("柴油"));
        Row other=new Row(r2);other.gen=14;other.fuelType="其他";restored.accept(other);
        check(Fuel.recentType(Book.unpack(restored.pack()).rows(car.id)).equals("其他"));
        System.out.println("PASS derived price only, legacy manual override ignored, fuel types, per-car recent choice");
        System.out.println("PASS legacy data, station deduplication & order, prices, rounding, discounts, validation and backups");
        System.out.println("PASS native fuel, direct-buffer checks, two-device convergence, deletes, backup integrity, date/km alerts");
    }
}
