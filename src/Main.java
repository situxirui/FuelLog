package app.milenote;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import app.milenote.Book.Row;

public final class Main extends Activity {
    static final int INK=0xff153632, GREEN=0xff006957, MUTE=0xff536d68, BG=0xfff3f6f3, WHITE=0xffffffff,
        PALE=0xffe2f2ea, DEEP=0xff084e46, LIME=0xffd1f58c, RED=0xffab452f;
    static final int IMPORT=10, BACKUP=11, CSV=12, DIR=13;
    Store store; Book book; Row car; List<Row> rows;
    Book.Stats stats; int page=0,limit=40,filter=0,serial=0;
    LinearLayout outer,body; ScrollView scroll;
    String today;
    final AtomicBoolean syncing=new AtomicBoolean();
    boolean pending;
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    static String fmt(double x){return String.format(Locale.ROOT,"%.2f",x);}
    static String cash(long c){return fmt(c/100.0);}
    static String vol(long ml){return BigDecimal.valueOf(ml,3).stripTrailingZeros().toPlainString();}
    static String distance(int n){return String.format(Locale.US,"%,d",n);}
    boolean live(){return !isFinishing()&&!isDestroyed();}
    public void onCreate(Bundle state){
        super.onCreate(state);
        store=Store.get(this);
        outer=box(null,false);
        setContentView(outer);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        outer.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        if(getIntent().getBooleanExtra("care",false)){
            page=2;String target=getIntent().getStringExtra("car");
            if(target!=null)store.prefs.edit().putString("current",target).apply();
        }
        txt(outer,"正在打开本地账本…",16,GREEN,true).setPadding(dp(24),dp(36),0,0);
    }
    public void onResume(){super.onResume();refresh();sync(false);}
    @Override public void onBackPressed(){if(page!=0)go(0);else super.onBackPressed();}
    void ui(Runnable act){runOnUiThread(()->{if(live())act.run();});}
    void refresh(){
        int request=++serial;
        Store.local.execute(()->{
            try{
                Book b=store.read();List<Row> cars=b.cars();
                Row current=cars.isEmpty()?null:cars.get(0);
                String selected=store.prefs.getString("current","");
                for(Row v:cars)if(v.id.equals(selected))current=v;
                LocalDate date=LocalDate.now();
                List<Row> data=current==null?Collections.emptyList():b.rows(current.id);
                Book.Stats result=current==null?null:new Book.Stats(current,data,YearMonth.from(date).toString());
                Row choice=current;
                ui(()->{if(request==serial){book=b;car=choice;rows=data;stats=result;today=date.toString();render();}});
                Tasks.notifyDue(this,b);
            }catch(Exception e){ui(()->toast("暂时无法读取账本或发送提醒，请检查存储与通知权限")); }
        });
    }
    void go(int n){page=n;limit=40;filter=0;render();}
    LinearLayout box(LinearLayout parent,boolean horizontal){
        LinearLayout v=new LinearLayout(this);
        v.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(horizontal)v.setGravity(Gravity.CENTER_VERTICAL);
        if(parent!=null)parent.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;
    }
    void weight(View v){v.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));}
    void gap(LinearLayout p,int h){p.addView(new View(this),new LinearLayout.LayoutParams(1,dp(h)));}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void round(View v,int c,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(dp(r));v.setBackground(g);
    }
    TextView txt(LinearLayout p,String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setIncludeFontPadding(false);t.setLineSpacing(dp(3),1f);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        p.addView(t);return t;
    }
    void tap(View v,Runnable action){v.setFocusable(true);v.setOnClickListener(x->action.run());}
    TextView action(LinearLayout p,String s,boolean primary,Runnable a){
        TextView t=txt(p,s,15,primary?WHITE:GREEN,true);
        t.setGravity(Gravity.CENTER);round(t,primary?GREEN:PALE,14);pad(t,15,13);t.setMinHeight(dp(46));tap(t,a);
        return t;
    }
    void section(String title){
        gap(body,20);txt(body,title,18,INK,true);gap(body,10);
    }
    LinearLayout panel(){
        LinearLayout v=box(body,false);round(v,WHITE,18);pad(v,16,15);return v;
    }
    void note(LinearLayout v,String s){gap(v,6);txt(v,s,14,MUTE,false);}
    void rowLine(LinearLayout p,String name,String detail,String side,int color,Runnable click){
        LinearLayout l=box(p,true);pad(l,0,12);
        LinearLayout left=box(l,false);weight(left);left.setPadding(0,0,dp(8),0);
        txt(left,name,16,INK,true);if(!detail.isEmpty())note(left,detail);
        TextView end=txt(l,side,15,color,true);end.setGravity(Gravity.END);end.setMaxWidth(dp(145));
        tap(l,click);
        View line=new View(this);line.setBackgroundColor(0xffedf1ee);p.addView(line,new LinearLayout.LayoutParams(-1,1));
    }
    void render(){
        if(book==null)return;
        outer.removeAllViews();
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        outer.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=box(null,false);pad(body,19,18);scroll.addView(body);
        LinearLayout head=box(body,true);
        TextView title=txt(head,new String[]{"油耗小记","支出明细","保养提醒","车辆与数据"}[page],25,INK,true);weight(title);
        if(car!=null&&page!=3){
            TextView choice=action(head,car.name+"  ▾",false,this::choose);
            choice.setSingleLine();choice.setMaxWidth(dp(165));choice.setEllipsize(TextUtils.TruncateAt.END);
        }
        gap(body,16);
        if(page==3)settings();
        else if(car==null)welcome();
        else if(page==0)home();
        else if(page==1)history();
        else maintenance();
        gap(body,22);
        LinearLayout nav=box(outer,true);nav.setBackgroundColor(WHITE);pad(nav,4,7);
        String[] tabs={"概览","明细","＋","保养","管理"};
        for(int i=0;i<tabs.length;i++){
            int n=i>2?i-1:i;boolean plus=i==2,active=!plus&&n==page;
            TextView t=txt(nav,tabs[i],plus?24:15,plus?WHITE:active?GREEN:MUTE,true);
            t.setGravity(Gravity.CENTER);weight(t);t.setMinHeight(dp(48));t.setPadding(0,dp(6),0,dp(6));
            if(plus){round(t,GREEN,18);t.setContentDescription("记一笔");tap(t,this::add);}
            else {if(active)round(t,PALE,14);tap(t,()->go(n));}
        }
    }
    void welcome(){
        LinearLayout hero=box(body,false);round(hero,DEEP,22);pad(hero,22,25);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.mark);hero.addView(logo,new LinearLayout.LayoutParams(dp(58),dp(58)));
        gap(hero,22);txt(hero,"从第一辆车开始",24,WHITE,true);gap(hero,8);
        txt(hero,"记下加油、用车开支和下次保养。\n账本保存在这台手机上。",16,0xffd5ece5,false);
        gap(hero,24);TextView a=action(hero,"添加车辆",false,()->form("car",null));round(a,LIME,14);
        section("已有账本");
        LinearLayout p=panel();rowLine(p,"导入 JSON 备份","选择油耗小记导出的文件","导入",GREEN,()->pick(IMPORT));
        rowLine(p,"多台手机共用","选择已同步的专用文件夹","设置",GREEN,()->go(3));
    }
    void metric(LinearLayout p,String label,String v){
        LinearLayout x=box(p,false);weight(x);txt(x,label,13,MUTE,false);gap(x,6);txt(x,v,18,INK,true);
    }
    void home(){
        LinearLayout hero=box(body,false);round(hero,DEEP,21);pad(hero,19,19);
        txt(hero,"平均油耗   /   L/100 km",14,0xffcfe7df,true);gap(hero,5);
        txt(hero,stats.mean>0?fmt(stats.mean):"—",42,LIME,true);
        String hint=stats.mean<0?"发现重复里程，请到明细修正":stats.mean==0?"两次加满或两次亮灯后可计算":"有效里程 "+distance(stats.covered)+" km";
        txt(hero,hint,14,WHITE,false);
        if(!stats.rates.isEmpty()){
            List<Double> values=new ArrayList<>();
            for(Row r:stats.fuel)if(stats.rates.containsKey(r.id))values.add(stats.rates.get(r.id));
            int from=Math.max(0,values.size()-12);
            gap(hero,12);
            View chart=new View(this){
                final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c){
                    float max=Collections.max(values.subList(from,values.size())).floatValue();
                    float step=getWidth()/(float)(values.size()-from);
                    for(int i=from;i<values.size();i++){
                        float x=step*(i-from+.5f),w=Math.min(dp(26),step*.66f);
                        paint.setColor(i==values.size()-1?LIME:0xff72ba9f);
                        c.drawRoundRect(x-w/2,getHeight()*(1f-values.get(i).floatValue()/max),x+w/2,getHeight(),dp(4),dp(4),paint);
                    }
                }
            };
            chart.setContentDescription("最近 "+(values.size()-from)+" 段油耗，最新 "+fmt(values.get(values.size()-1)));
            hero.addView(chart,new LinearLayout.LayoutParams(-1,dp(54)));gap(hero,7);
            txt(hero,"最近 "+(values.size()-from)+" 段    ·    最新 "+fmt(values.get(values.size()-1))+" L/100 km",13,0xffd3e9df,false);
        }
        gap(body,12);LinearLayout data=panel();
        LinearLayout m=box(data,true);metric(m,"当前里程  km",distance(stats.km));metric(m,"本月支出  ¥",cash(stats.month));
        gap(data,16);m=box(data,true);metric(m,"累计油费  ¥",cash(stats.gas));metric(m,"其他费用  ¥",cash(stats.cost));
        note(data,"合计 "+cash(stats.gas+stats.cost)+" 元  ·  加油 "+vol(stats.litres)+" L");
        gap(body,12);LinearLayout actions=box(body,true);
        weight(action(actions,"＋ 记加油",true,()->form("fuel",null)));
        actions.addView(new View(this),new LinearLayout.LayoutParams(dp(10),1));
        weight(action(actions,"＋ 记费用",false,()->form("cost",null)));
        int due=0;for(Row r:rows)if(r.due(stats.km,today))due++;
        if(due>0){gap(body,12);TextView alert=action(body,due+" 项保养已到期    ›",false,()->go(2));alert.setTextColor(RED);round(alert,0xffffeddf,14);}
        section("最近记录");LinearLayout panel=panel();int count=0;
        for(Row r:rows)if(!r.kind.equals("care")){entry(panel,r);if(++count==4)break;}
        if(count==0)note(panel,"记下当前里程、加油总金额和加油量。");
        else{gap(panel,8);action(panel,"全部明细",false,()->go(1));}
    }
    void entry(LinearLayout p,Row r){
        boolean fuel=r.kind.equals("fuel");
        String s=r.date+(r.km>=0?"  ·  "+distance(r.km)+" km":"");
        if(fuel){
            if(!r.station.isEmpty())s+="\n"+r.station;
            s+="\n"+vol(r.ml)+" L  ·  "+cash(Fuel.unit(r))+" 元/L"+((r.flags&1)>0?"  加满":"")+((r.flags&2)>0?"  亮灯":"")+((r.flags&4)>0?"  漏记":"");
            Double rate=stats.rates.get(r.id);if(rate!=null)s+="\n下一段  "+fmt(rate)+" L/100 km";
        }
        rowLine(p,(fuel?(r.fuelType.isEmpty()?"加油":"加油 · "+r.fuelType):"费用")+(r.name.equals("加油")&&fuel?"":" · "+r.name),s,"¥ "+cash(r.cents),fuel?GREEN:INK,()->form(r.kind,r));
    }
    void history(){
        LinearLayout filters=box(body,true);
        for(int i=0;i<3;i++){
            int f=i;weight(action(filters,new String[]{"全部","加油","费用"}[i],filter==i,()->{filter=f;limit=40;render();}));
        }
        int count=0;long total=0;List<Row> show=new ArrayList<>();
        for(Row r:rows)if(!r.kind.equals("care")&&(filter==0||r.kind.equals(filter==1?"fuel":"cost"))){
            count++;total+=r.cents;if(count<=limit)show.add(r);
        }
        note(body,count+" 笔  ·  合计 "+cash(total)+" 元  ·  点记录可编辑");
        gap(body,10);LinearLayout p=panel();for(Row r:show)entry(p,r);
        if(count==0)note(p,"还没有记录，点下方 ＋ 新增。");
        if(count>limit){gap(body,10);action(body,"再看 40 条",false,()->{int y=scroll.getScrollY();limit+=40;render();scroll.post(()->scroll.scrollTo(0,y));});}
    }
    void maintenance(){
        action(body,"＋ 新建保养提醒",true,()->form("care",null));
        note(body,"当前 "+distance(stats.km)+" km。日期或里程任一达到即提醒，里程来自手动记录。");
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED){
            gap(body,10);action(body,"允许系统通知",false,this::permission);
        }
        for(int state=0;state<3;state++){
            LinearLayout p=null;
            for(Row r:rows)if(r.kind.equals("care")&&(r.done?2:r.due(stats.km,today)?0:1)==state){
                if(p==null){section(new String[]{"已到期","计划中","已完成"}[state]);p=panel();}
                String when=r.date+(r.km>0?(r.date.isEmpty()?"":"  /  ")+distance(r.km)+" km":"");
                rowLine(p,r.name,when,"编辑  ›",state==0?RED:GREEN,()->form("care",r));
            }
        }
        note(body,"点提醒可标为已完成。系统后台检查可能延后，打开应用也会检查。");
    }
    void settings(){
        LinearLayout p=panel();
        for(Row r:book.cars())rowLine(p,r.name+(car!=null&&r.id.equals(car.id)?"  ·  当前":""),distance(Book.odometer(r,book.rows(r.id)))+" km","管理  ›",GREEN,()->manage(r));
        gap(p,6);action(p,"＋ 添加车辆",false,()->form("car",null));
        section("备份与迁移");p=panel();
        rowLine(p,"导出完整备份","全部车辆及记录，含删除标记","JSON",GREEN,()->pick(BACKUP));
        rowLine(p,"导入并合并","仅接受本应用的 JSON 备份","选择",GREEN,()->pick(IMPORT));
        rowLine(p,"导出表格","当前所有车辆的有效记录","CSV",GREEN,()->pick(CSV));
        note(p,"备份为明文，请妥善保存。卸载前先导出备份。");
        section("多机同步");p=panel();
        boolean enabled=!store.prefs.getString("dir","").isEmpty();
        txt(p,enabled?"已启用文件夹同步":"默认仅存本机",17,INK,true);
        note(p,"两部手机各自选中由网盘或 NAS 保持双向同步的专用文件夹。打开、保存及系统定期检查时合并。应用不直接联网。");
        if(enabled){
            note(p,store.prefs.getString("status","等待首次同步"));
            gap(p,12);action(p,syncing.get()?"正在同步…":"立即同步",true,()->sync(true));
            rowLine(p,"停止同步","保留本机和文件夹里的数据","停用",RED,()->confirm("停用同步","其他手机仍能读取文件夹中的已有备份。",this::disconnect));
        }else{gap(p,12);action(p,"选择同步文件夹",true,()->confirm("启用共享账本","将把所有车辆及记录以明文写入此文件夹，并合并其他设备的改动，含删除。请只选你信任的专用文件夹，首次连接前建议先备份。",()->pick(DIR)));}
        note(p,"不同记录可合并。同一条以较高版本为准，同版本按设备标识决定。删除也会同步。");
        gap(body,20);TextView about=txt(body,"油耗小记   1.2.0    ·    本地优先",13,MUTE,false);about.setGravity(Gravity.CENTER);
    }
    void choose(){
        List<Row> cars=book.cars();String[] names=new String[cars.size()+1];
        for(int i=0;i<cars.size();i++)names[i]=cars.get(i).name;
        names[cars.size()]="＋ 添加车辆";
        new AlertDialog.Builder(this).setTitle("切换车辆").setItems(names,(d,i)->{if(i==cars.size())form("car",null);else select(cars.get(i));}).show();
    }
    void select(Row r){store.prefs.edit().putString("current",r.id).apply();limit=40;refresh();}
    void manage(Row r){
        new AlertDialog.Builder(this).setTitle(r.name).setItems(new String[]{"切换到这辆车","编辑车辆与里程"},(d,i)->{
            if(i==0){page=0;select(r);}else form("car",r);
        }).show();
    }
    void add(){
        if(car==null){form("car",null);return;}
        new AlertDialog.Builder(this).setTitle("记一笔 · "+car.name).setItems(new String[]{"加油记录","用车费用","保养提醒"},(d,i)->form(new String[]{"fuel","cost","care"}[i],null)).show();
    }
    EditText input(LinearLayout p,String label,String val,String hint,int type){
        gap(p,10);txt(p,label,14,MUTE,true);
        EditText e=new EditText(this);e.setTextSize(17);e.setSingleLine();e.setHint(hint);e.setText(val);
        e.setInputType(type);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(type==1?80:14)});
        e.setTextColor(INK);e.setMinHeight(dp(48));p.addView(e);return e;
    }
    CheckBox check(LinearLayout p,String s,boolean state){
        CheckBox c=new CheckBox(this);c.setText(s);c.setChecked(state);c.setTextColor(INK);c.setMinHeight(dp(44));p.addView(c);return c;
    }
    String str(EditText e){return e.getText().toString().trim();}
    long decimal(EditText e,int scale){return new BigDecimal(str(e).replace(',','.')).movePointRight(scale).longValueExact();}
    EditText stationField(LinearLayout p,String current,boolean fresh){
        gap(p,10);txt(p,"加油站名称（可选）",14,MUTE,true);
        AutoCompleteTextView e=new AutoCompleteTextView(this){
            @Override public boolean enoughToFilter(){return true;}
        };
        e.setSingleLine();e.setTextSize(17);e.setTextColor(INK);e.setMinHeight(dp(48));
        e.setHint("输入站名或选择历史记录");
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});
        p.addView(e);
        List<String> names=Fuel.stations(book);
        if(!names.isEmpty()){
            ArrayAdapter<String> choices=new ArrayAdapter<String>(this,android.R.layout.simple_dropdown_item_1line,new ArrayList<>(names)){
                private final Filter matcher=new Filter(){
                    @Override protected FilterResults performFiltering(CharSequence constraint){
                        String q=constraint==null?"":constraint.toString().trim().toLowerCase(Locale.ROOT);
                        List<String> hits=new ArrayList<>();
                        for(String n:names)if(n.toLowerCase(Locale.ROOT).contains(q))hits.add(n);
                        FilterResults result=new FilterResults();result.values=hits;result.count=hits.size();return result;
                    }
                    @Override @SuppressWarnings("unchecked") protected void publishResults(CharSequence q,FilterResults results){
                        setNotifyOnChange(false);clear();addAll((List<String>)results.values);notifyDataSetChanged();
                    }
                };
                @Override public Filter getFilter(){return matcher;}
            };
            e.setAdapter(choices);
            e.setDropDownHeight(dp(48*Math.min(4,names.size())));
            Runnable show=()->{if(e.isShown()&&e.hasFocus())choices.getFilter().filter(e.getText(),count->{
                if(count>0&&e.hasFocus()&&e.isShown())e.showDropDown();
            });};
            e.setOnFocusChangeListener((v,focus)->{if(focus)e.post(show);});
            e.setOnClickListener(v->e.post(show));
            if(fresh){
                String last=names.get(0);
                TextView recent=txt(p,"上次  ·  "+last+"    使用",14,GREEN,true);
                recent.setMaxLines(2);recent.setEllipsize(TextUtils.TruncateAt.END);pad(recent,10,10);round(recent,PALE,10);
                tap(recent,()->{e.setText(last,false);e.setSelection(last.length());e.dismissDropDown();});
            }
        }
        e.setText(current,false);
        return e;
    }
    Spinner typeField(LinearLayout p,String current){
        gap(p,10);txt(p,"燃油类型",14,MUTE,true);
        Spinner field=new Spinner(this,Spinner.MODE_DROPDOWN);
        List<String> options=new ArrayList<>(Fuel.TYPES);
        options.add(0,"未指定");
        ArrayAdapter<String> values=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,options);
        values.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        field.setAdapter(values);
        field.setSelection(Math.max(0,options.indexOf(current)));
        field.setContentDescription("燃油类型");
        p.addView(field,new LinearLayout.LayoutParams(-1,dp(48)));
        return field;
    }
    void showUnitPrice(LinearLayout p,EditText amount,EditText ml){
        gap(p,8);
        LinearLayout card=box(p,false);round(card,PALE,12);pad(card,14,10);
        txt(card,"燃油单价  ·  自动计算",13,GREEN,false);
        TextView price=txt(card,"",20,DEEP,true);
        TextWatcher watch=new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable text){
                String a=str(amount),l=str(ml);
                if(a.isEmpty()||l.isEmpty()){price.setText("— 元/升");return;}
                try{price.setText(Fuel.money(Fuel.resolve(a,l).price)+" 元/升");}
                catch(RuntimeException bad){price.setText("— 元/升");}
            }
        };
        ml.addTextChangedListener(watch);amount.addTextChangedListener(watch);
        watch.afterTextChanged(null);
    }
    void form(String type,Row old){
        boolean vehicle=type.equals("car"),fuel=type.equals("fuel"),care=type.equals("care"),fresh=old==null;
        Row r=fresh?new Row(type):new Row(old);
        if(fresh&&!vehicle)r.car=car.id;
        LinearLayout p=box(null,false);pad(p,22,6);
        ScrollView sv=new ScrollView(this);sv.addView(p);
        Spinner fuelType=fuel?typeField(p,fresh?Fuel.recentType(rows):r.fuelType):null;
        EditText name=input(p,vehicle?"车辆名称":fuel?"标号或备注（可选）":care?"保养项目":"费用项目",r.name,vehicle?"例如 家用车":fuel?"例如 92 号、0 号或 -10 号":care?"例如 更换机油":"例如 停车、过路费",1);
        EditText station=fuel?stationField(p,r.station,fresh):null;
        EditText date=vehicle?null:input(p,care?"到期日（可选）":"记录日期",fresh&&!care?today:r.date,"点选日期",1);
        if(date!=null){
            date.setFocusable(false);
            tap(date,()->{
                LocalDate start=str(date).isEmpty()?LocalDate.now():LocalDate.parse(str(date));
                DatePickerDialog dialog=new DatePickerDialog(this,(v,y,m,d)->date.setText(LocalDate.of(y,m+1,d).toString()),start.getYear(),start.getMonthValue()-1,start.getDayOfMonth());
                if(care)dialog.setButton(DialogInterface.BUTTON_NEUTRAL,"清除",(d,i)->date.setText(""));
                dialog.show();
            });
        }
        EditText km=input(p,care?"到期里程（km，可选）":vehicle?"当前里程（km，选填）":fuel?"当前里程（km）":"当前里程（km，可选）",r.km<0?"":""+r.km,
            vehicle?"默认 0":"当前 "+stats.km+" km",2);
        if(care)note(p,"到期日和里程至少填一项。");
        if(vehicle)note(p,"当前里程取这里与所有加油、费用记录中的最大值。");
        EditText amount=vehicle||care?null:input(p,fuel?"加油总金额（元）":"实付金额（元）",fresh?"":cash(r.cents),fuel?"优惠后实际支付的金额":"0.00",8194);
        EditText ml=fuel?input(p,"加油量（升）",fresh?"":vol(r.ml),"最多 3 位小数",8194):null;
        if(fuel)showUnitPrice(p,amount,ml);
        CheckBox full=fuel?check(p,"本次加满",(r.flags&1)!=0):null;
        CheckBox light=fuel?check(p,"加油前已亮灯",(r.flags&2)!=0):null;
        CheckBox missed=fuel?check(p,"上次漏记，断开油耗计算",(r.flags&4)!=0):null;
        CheckBox done=care?check(p,"已完成本次保养",r.done):null;
        TextView error=txt(p,"",14,RED,false);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle((fresh?"新增":"编辑")+(vehicle?"车辆":fuel?"加油记录":care?"保养提醒":"费用"))
            .setView(sv).setNegativeButton("取消",null).setPositiveButton("保存",null).setNeutralButton(fresh?null:"删除",null).create();
        dialog.show();
        if(!fresh){
            Button del=dialog.getButton(-3);del.setTextColor(RED);tap(del,()->confirm("确认删除",vehicle?"这辆车及其全部记录将被删除。已启用同步时，删除会传至其他手机。":"此记录会从账本删除。已启用同步时，删除会传至其他手机。",()->{
                Row remove=new Row(old);remove.deleted=true;persist(remove,dialog);
            }));
        }
        tap(dialog.getButton(-1),()->{
            try{
                r.name=str(name);if(fuel&&r.name.isEmpty())r.name="加油";
                if(r.name.isEmpty()){name.setError("请输入名称");return;}
                if(vehicle)for(Row v:book.cars())if(!v.id.equals(r.id)&&v.name.equals(r.name)){name.setError("车辆名称已存在");return;}
                r.date=date==null?"":str(date);
                r.km=str(km).isEmpty()?(vehicle?0:-1):Integer.parseInt(str(km));
                if(r.km>99999999 || (fuel&&r.km<0)){km.setError("当前里程应在 0 到 99999999 km 之间");return;}
                if(fuel){
                    Fuel f;
                    try{f=Fuel.resolve(str(amount),str(ml));}
                    catch(IllegalArgumentException ex){toast(ex instanceof NumberFormatException?"请检查升数和金额格式":ex.getMessage());return;}
                    catch(ArithmeticException ex){toast("加油总金额最多两位小数，加油量最多三位小数");return;}
                    r.station=str(station);
                    r.fuelType=fuelType.getSelectedItemPosition()>0?(String)fuelType.getSelectedItem():"";
                    if(r.cents!=f.cents||r.ml!=f.ml)r.price=0;
                    r.cents=f.cents;r.ml=f.ml;
                    r.flags=(full.isChecked()?1:0)|(light.isChecked()?2:0)|(missed.isChecked()?4:0);
                }
                if(care){if(r.date.isEmpty()&&r.km<=0){km.setError("请选择日期或输入正里程");return;} r.done=done.isChecked();}
                if(amount!=null&&!fuel){r.cents=decimal(amount,2);if(r.cents<=0||r.cents>9999999999L){amount.setError("金额应大于 0 且小于 1 亿元");return;}}
                persist(new Row(r),dialog);
            }catch(Exception e){error.setText("请检查必填数字、金额两位小数和升数三位小数。");sv.post(()->sv.fullScroll(View.FOCUS_DOWN));}
        });
    }
    void persist(Row r,AlertDialog dlg){
        dlg.getButton(-1).setEnabled(false);if(dlg.getButton(-3)!=null)dlg.getButton(-3).setEnabled(false);
        Store.local.execute(()->{
            try{
                store.save(r);
                if(r.kind.equals("car")&&!r.deleted)store.prefs.edit().putString("current",r.id).apply();
                ui(()->{
                    dlg.dismiss();if(r.kind.equals("car")&&!r.deleted)page=0;
                    if(r.kind.equals("care")&&!r.deleted&&!r.done)permission();
                    refresh();sync(false);
                });
            }catch(Exception e){ui(()->{dlg.getButton(-1).setEnabled(true);if(dlg.getButton(-3)!=null)dlg.getButton(-3).setEnabled(true);
                toast(e instanceof IllegalArgumentException?e.getMessage():"保存失败，请检查手机存储空间");});}
        });
    }
    void permission(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},41);
    }
    public void onRequestPermissionsResult(int code,String[] perms,int[] results){super.onRequestPermissionsResult(code,perms,results);refresh();}
    void confirm(String title,String message,Runnable yes){
        new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("取消",null).setPositiveButton("确定",(d,i)->yes.run()).show();
    }
    void pick(int code){
        Intent i;
        if(code==DIR){
            i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        }else{
            i=new Intent(code==IMPORT?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType(code==IMPORT?"*/*":code==CSV?"text/csv":"application/json");
            if(code!=IMPORT)i.putExtra(Intent.EXTRA_TITLE,"油耗小记-"+today+(code==CSV?".csv":".json"));
        }
        try{startActivityForResult(i,code);}catch(Exception e){toast("系统未提供相应的文件选择器");}
    }
    public void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        if(code==DIR){
            try{
                getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                store.prefs.edit().putString("dir",uri.toString()).remove("hash").remove("status").apply();refresh();
            }catch(Exception e){toast("无法取得持久读写权限，请选择其他专用文件夹");}
            return;
        }
        Store.files.execute(()->{
            try{
                if(code==IMPORT){
                    Book incoming=Book.unpack(Exchange.read(getContentResolver(),uri));
                    Book preview=store.read().copy();int changes=preview.merge(incoming);
                    if(changes==0){ui(()->toast("没有较新的记录可合并"));return;}
                    int deleted=0;for(Row r:incoming.entries.values())if(r.deleted)deleted++;
                    String msg="备份中有 "+incoming.cars().size()+" 辆车，含 "+deleted+" 条删除标记。预计合并 "+changes+" 条变化，保留本机更新的版本。";
                    ui(()->confirm("合并备份",msg,()->Store.local.execute(()->{
                        try{int n=store.merge(incoming);ui(()->{toast("已合并 "+n+" 条");refresh();sync(false);});}
                        catch(Exception e){ui(()->toast("合并失败，原数据已保留"));}
                    })));
                }else if(code==BACKUP||code==CSV){
                    Book b=store.read();Exchange.write(getContentResolver(),uri,code==CSV?Exchange.csv(b):b.pack());
                    ui(()->toast("文件已导出"));
                }
            }catch(Exception e){ui(()->toast(code==IMPORT?"导入失败，请选择本应用导出的完整 JSON 文件":"文件写入失败，请检查目录权限和存储空间"));}
        });
    }
    void disconnect(){
        String old=store.prefs.getString("dir","");
        store.prefs.edit().remove("dir").remove("hash").remove("status").apply();
        try{getContentResolver().releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(Exception ignored){}
        refresh();
    }
    void sync(boolean manual){
        if(store.prefs.getString("dir","").isEmpty())return;
        if(!syncing.compareAndSet(false,true)){pending=true;return;}
        if(manual)toast("正在读取同步文件夹");
        Store.files.execute(()->{
            int n=0;
            try{n=Exchange.sync(this);}catch(Exception e){
                store.prefs.edit().putString("status",Exchange.now()+"  ·  同步未完成，请检查目录权限或可用空间").apply();
            }
            boolean changed=n>0;syncing.set(false);
            ui(()->{
                if(changed||manual||page==3)refresh();
                if(manual)toast(store.prefs.getString("status","同步已停止"));
                if(pending){pending=false;sync(false);}
            });
        });
    }
}
