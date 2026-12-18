package app.milenote;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

final class Fuel {
    static final List<String> TYPES=Collections.unmodifiableList(Arrays.asList("汽油","柴油","其他"));
    final int ml;
    final long cents, price;
    private Fuel(int ml,long cents){this.ml=ml;this.cents=cents;this.price=ratio(cents*1000,ml);}
    static String money(long value){return BigDecimal.valueOf(value,2).toPlainString();}
    static String litres(long ml){return BigDecimal.valueOf(ml,3).stripTrailingZeros().toPlainString();}
    static long ratio(long numerator,long denominator){
        return BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator),0,RoundingMode.HALF_UP).longValueExact();
    }
    static long parse(String raw,int scale){
        if(raw.isEmpty())return 0;
        if(!raw.matches("[0-9]*[.,]?[0-9]*"))throw new IllegalArgumentException("请填写有效数字");
        long n=new BigDecimal(raw.replace(',','.')).movePointRight(scale).longValueExact();
        if(n<=0)throw new IllegalArgumentException("加油总金额和加油量都必须大于零");
        return n;
    }
    static Fuel resolve(String payment,String litres){
        if(payment.isEmpty()||litres.isEmpty())throw new IllegalArgumentException("请填写加油总金额和加油量");
        long cents=parse(payment,2),ml=parse(litres,3);
        if(ml>9999999 || cents>9999999999L)
            throw new IllegalArgumentException("输入超出范围，请检查金额与加油量");
        return new Fuel((int)ml,cents);
    }
    // Price is always derived, even when a 1.1 backup contains a manually entered price.
    static long unit(Book.Row row){return ratio(row.cents*1000,row.ml);}
    static String recentType(List<Book.Row> rows){
        for(Book.Row r:rows)if("fuel".equals(r.kind)&&!r.deleted&&!r.fuelType.isEmpty())return r.fuelType;
        return "";
    }
    static List<String> stations(Book b){
        Map<String,Long> ranked=new HashMap<>();
        for(Book.Row r:b.entries.values()){
            if(!r.kind.equals("fuel")||r.deleted||r.station.isEmpty())continue;
            Book.Row parent=b.entries.get(r.car);
            if(parent!=null&&!parent.deleted)ranked.merge(r.station,r.gen,Math::max);
        }
        List<String> names=new ArrayList<>(ranked.keySet());
        names.sort(Comparator.<String>comparingLong(n->ranked.get(n)).reversed().thenComparing(Comparator.naturalOrder()));
        return names;
    }
}
