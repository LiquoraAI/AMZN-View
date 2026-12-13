package tv.local.usview;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class Home extends Activity {
 static final int BG=0xff07121e,MINT=0xff48e7ce,WHITE=0xfff6f9ff,MUTED=0xffadbed1;
 final ExecutorService api=Executors.newSingleThreadExecutor(),pics=Executors.newFixedThreadPool(3);
 final ArrayDeque<Page> stack=new ArrayDeque<>();
 final String[] langs={"en","zh","off"},labels={"English CC","简体中文","关闭"};
 Covers covers;
 int language;volatile int gen;float scale;String key;boolean busy;
 LinearLayout rail;TextView title,desc,tag,section,cc; ImageView hero;
 Page page; SharedPreferences prefs;
 static class Page{
   String label;JSONArray rows;int pos;
   Page(String s,JSONArray a){label=s;rows=a;}
 }
 int d(int n){return Math.round(n*scale);}
 void put(ViewGroup p,View v,int x,int y,int w,int h){
    FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(d(w),d(h));lp.leftMargin=d(x);lp.topMargin=d(y);p.addView(v,lp);
 }
 TextView text(String t,int size,int color,boolean bold){
    TextView v=new TextView(this);v.setText(t);v.setTextSize(0,d(size));v.setTextColor(color);
    v.setTypeface(Typeface.create("sans-serif",bold?1:0));v.setGravity(Gravity.CENTER_VERTICAL);v.setEllipsize(TextUtils.TruncateAt.END);return v;
 }
 GradientDrawable box(int color,int stroke){
   GradientDrawable b=new GradientDrawable();b.setCornerRadius(d(9));b.setColor(color);b.setStroke(d(3),stroke);return b;
 }
 TextView button(String t,Runnable run){
    TextView v=text(t,16,WHITE,true);v.setGravity(Gravity.CENTER);v.setFocusable(true);
    v.setBackground(box(0xff192c40,0));v.setOnClickListener(z->run.run());
    v.setOnFocusChangeListener((z,f)->{v.setBackground(box(f?MINT:0xff192c40,0));v.setTextColor(f?BG:WHITE);});return v;
 }
 public void onCreate(Bundle b){
    super.onCreate(b);
    covers=new Covers(getCacheDir());
    scale=getResources().getDisplayMetrics().widthPixels/1280f;
    prefs=getSharedPreferences("prefs",0);language=prefs.getInt("language",0);
    try(BufferedReader r=new BufferedReader(new InputStreamReader(getAssets().open("key")))){key=r.readLine();}catch(Exception e){finish();return;}
    FrameLayout root=new FrameLayout(this);root.setBackgroundColor(BG);
    hero=new ImageView(this);hero.setScaleType(ImageView.ScaleType.CENTER_CROP);put(root,hero,432,0,848,548);
    View shade=new View(this);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{BG,0xbf07121e,0x0007121e}));put(root,shade,432,0,585,548);
    shade=new View(this);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{BG,0x0007121e}));put(root,shade,432,285,848,265);
    put(root,text("▶  US VIEW",27,MINT,true),52,26,205,50);
    put(root,button("首页",this::front),267,30,96,43);
    put(root,button("搜索",this::search),375,30,96,43);
    put(root,button("继续观看",()->load("continue","","继续观看",true)),483,30,126,43);
    put(root,button("分类",()->load("home","","分类",true)),621,30,96,43);
    cc=button("字幕   "+labels[language],()->{
       language=(language+1)%3;prefs.edit().putInt("language",language).apply();cc.setText("字幕   "+labels[language]);
    });put(root,cc,1020,30,207,43);
    put(root,tag=text("",16,MINT,true),54,128,585,26);
    put(root,title=text("",46,WHITE,true),51,160,680,112);title.setMaxLines(2);
    put(root,desc=text("",20,MUTED,false),54,282,535,113);desc.setMaxLines(4);
    put(root,section=text("",21,WHITE,true),54,424,1160,40);
    HorizontalScrollView scroll=new HorizontalScrollView(this);scroll.setHorizontalScrollBarEnabled(false);scroll.setFocusable(false);
    rail=new LinearLayout(this);rail.setPadding(d(46),0,d(46),0);scroll.addView(rail);put(root,scroll,0,475,1280,220);
    setContentView(root);front();
 }
 void front(){load("popular","","热门影片",true);}
 JSONObject named(JSONArray rows,String pattern)throws Exception{
   for(int i=0;i<rows.length();i++){
     JSONObject v=rows.getJSONObject(i);
     if(clean(v.optString("title")).toLowerCase(Locale.ROOT).matches(pattern))return v;
   }
   throw new IOException();
 }
 JSONArray curated(String op)throws Exception{
   JSONArray roots=call(new JSONObject().put("op","home")).getJSONArray("items");
   JSONArray landing=listing(named(roots,"home|首页").getString("id"));
   String pattern=op.equals("continue")?"continue watching.*|继续观看.*":"popular now.*|热门推荐.*|时下热门.*";
   return listing(named(landing,pattern).getString("id"));
 }
 // Only retain presentation fields. Kodi item handles are session-specific.
 void snapshot(JSONArray a){
   try{
     JSONArray rows=new JSONArray();
     for(int i=0;i<Math.min(50,a.length());i++){
       JSONObject copy=new JSONObject();
       for(String k:new String[]{"title","image","plot","folder"})copy.put(k,a.getJSONObject(i).opt(k));
       rows.put(copy);
     }
     prefs.edit().putString("front",rows.toString()).apply();
   }catch(Exception ignored){}
 }

 void search(){
    EditText input=new EditText(this);input.setSingleLine();input.setHint("输入英文片名");input.setText(prefs.getString("query",""));input.selectAll();
    AlertDialog dialog=new AlertDialog.Builder(this).setTitle("搜索 Prime Video").setView(input).setPositiveButton("搜索",(a,b)->{
       String q=input.getText().toString().trim();if(q.length()>0){prefs.edit().putString("query",q).apply();load("search",q,q,true);}
    }).setNegativeButton("取消",null).show();
    input.setOnEditorActionListener((v,i,e)->{dialog.getButton(-1).performClick();return true;});
 }
 JSONObject call(JSONObject data)throws Exception{
    HttpURLConnection h=(HttpURLConnection)new URL("http://127.0.0.1:38476/").openConnection(Proxy.NO_PROXY);
    try{
      h.setConnectTimeout(750);h.setReadTimeout(65000);h.setInstanceFollowRedirects(false);
      h.setRequestProperty("X-USView",key);h.setDoOutput(true);
      byte[] raw=data.toString().getBytes("UTF-8");h.setFixedLengthStreamingMode(raw.length);
      try(OutputStream o=h.getOutputStream()){o.write(raw);}
      try(BufferedReader r=new BufferedReader(new InputStreamReader(h.getInputStream()))){
         JSONObject j=new JSONObject(r.readLine());if(j.has("error"))throw new IOException();return j;
      }
    }finally{h.disconnect();}
 }
 void kodi(){startActivity(new Intent(Intent.ACTION_MAIN).setClassName("org.xbmc.kodi","org.xbmc.kodi.Splash").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED).addCategory(Intent.CATEGORY_LAUNCHER));}
 void ready()throws Exception{
   JSONObject ping=new JSONObject().put("op","ping");
   try{call(ping);return;}catch(ConnectException e){}
   runOnUiThread(this::kodi);
   for(int i=0;i<35;i++){Thread.sleep(600);try{call(ping);}catch(ConnectException e){continue;}
     call(new JSONObject().put("op","return"));return;}
   throw new IOException();
 }
 Runnable afterRefresh;
 boolean refreshing;
 void finishRefresh(){
   refreshing=false;Runnable action=afterRefresh;afterRefresh=null;
   if(action!=null)rail.post(action);
 }
 void load(String op,String arg,String label,boolean reset){
   if(busy){
     if(refreshing&&reset){
        afterRefresh=()->load(op,arg,label,true);
        section.setText("准备打开   /   "+label);
     }
     return;
   }
   busy=true;
   boolean popular=op.equals("popular");
   boolean cached=popular&&page==null&&prefs.contains("front");
   refreshing=cached;
   if(cached)try{
     JSONArray old=new JSONArray(prefs.getString("front","[]"));
     if(old.length()>0)show(new Page(label,old));
   }catch(JSONException ignored){}
   section.setText("正在载入   /   "+label);
   if(page==null){tag.setText("PRIME VIDEO    /    KODI");title.setText("US View");desc.setText("正在连接本机片库…");}
   api.execute(()->{
     try{
       ready();
       JSONObject data=new JSONObject().put("op",op).put(op.equals("search")?"q":"id",arg).put("lang",langs[language]);
       if(op.equals("play")){
         runOnUiThread(this::kodi);Thread.sleep(850);call(data);
         runOnUiThread(()->{busy=false;section.setText(page.label);});return;
       }
       JSONArray a=(popular||op.equals("continue"))?curated(op):op.equals("list")?listing(arg):call(data).optJSONArray("items");
       if(a==null||a.length()==0)throw new IOException();
       if(popular)snapshot(a);
       runOnUiThread(()->{
         if(isDestroyed())return;
         busy=false;Page next=new Page(label,a);
         if(cached&&page!=null)next.pos=Math.min(page.pos,a.length()-1);
         if(reset)stack.clear();else if(page!=null)stack.push(page);
         boolean same=cached&&page!=null&&page.rows.length()==a.length();
         if(same)for(int i=0;i<a.length();i++){
           JSONObject old=page.rows.optJSONObject(i),fresh=a.optJSONObject(i);
           if(!old.optString("title").equals(fresh.optString("title"))||
              !old.optString("image").equals(fresh.optString("image"))||
              !old.optString("plot").equals(fresh.optString("plot"))||
              old.optBoolean("folder")!=fresh.optBoolean("folder")){same=false;break;}
         }
         if(same){
           for(int i=0;i<a.length();i++)try{page.rows.getJSONObject(i).put("id",a.getJSONObject(i).getString("id"));}catch(JSONException ignored){}
           section.setText(label+"     "+(page.pos+1)+" / "+a.length());
         }else show(next);
         finishRefresh();
       });
     }catch(Exception e){android.util.Log.w("USView",e.getClass().getSimpleName());runOnUiThread(()->{busy=false;finishRefresh();section.setText(op.equals("continue")?"暂无可用的继续观看列表":"未取得内容，请重新搜索或选择首页");if(page==null)desc.setText("请检查 Kodi 的 Amazon VOD 登录和网络连接。");});}
   });
 }
 String clean(String s){return s.replaceAll("\\[/?(COLOR[^\\]]*|B|I)\\]","").trim();}
 // All catalogue requests share the single Kodi executor. Reuse previews on OK.
 final LinkedHashMap<String,JSONArray> previews=new LinkedHashMap<String,JSONArray>(16,.75f,true){
   protected boolean removeEldestEntry(Map.Entry<String,JSONArray> e){return size()>12;}
 };
 JSONArray listing(String id)throws Exception{
   JSONArray a=previews.get(id);
   if(a==null){
     a=call(new JSONObject().put("op","list").put("id",id)).optJSONArray("items");
     if(a!=null&&a.length()>0)previews.put(id,a);
   }
   return a;
 }
 final Bitmap[] tiles=new Bitmap[10];
 final ExecutorService warmer=Executors.newSingleThreadExecutor();
 void display(Bitmap b,ImageView art,View card,int g){
    runOnUiThread(()->{if(gen==g){art.setImageBitmap(b);if(card.isFocused())hero.setImageBitmap(b);}});
 }
 void image(String url,ImageView art,View card,int g){
    pics.execute(()->{if(g!=gen)return;try{
       Bitmap old=covers.disk(url);if(old!=null)display(old,art,card,g);
       Bitmap b=covers.fetch(url);if(b==null)throw new IOException();
       if(b!=old)display(b,art,card,g);
    }catch(Exception ignored){runOnUiThread(()->{if(g==gen)art.setTag(url);});}});
 }
 // One low-priority job at a time so navigating does not queue behind a whole rail.
 String coverKey(Page p,JSONObject item){return "art/"+p.label+"/"+item.optString("title");}
 void warm(Page p,int n,int g){
    if(g!=gen||n>=p.rows.length())return;
    if(busy||!hasWindowFocus()){rail.postDelayed(()->warm(p,n,g),1200);return;}
    JSONObject item=p.rows.optJSONObject(n);
    String url=item.optString("image");
    Runnable next=()->rail.postDelayed(()->warm(p,n+1,g),500);
    if(url.startsWith("https://")){
       if(Math.abs(n-p.pos)<=5){next.run();return;}
       warmer.execute(()->{try{if(g==gen)covers.fetch(url);}catch(Exception ignored){}finally{next.run();}});
       return;
    }
    if(!item.optBoolean("folder")||!item.has("id")||item.optString("title").contains("Continue to Page")){next.run();return;}
    api.execute(()->{
      try{
        if(g!=gen)return;
        JSONArray a=listing(item.getString("id"));
        if(a==null)return;
        for(int j=0;j<a.length();j++){
          JSONObject pick=a.getJSONObject(j);
          String pic=pick.optString("image");
          if(!pic.startsWith("https://"))continue;
          String info="精选   ·   "+clean(pick.optString("title"));
          runOnUiThread(()->{
             if(g!=gen)return;
             String key=coverKey(p,item);
             prefs.edit().putString(key,pic).putString(key+"/info",info).apply();
             LinearLayout card=(LinearLayout)rail.getChildAt(n);
             if(card.isFocused())desc.setText(info);
             ImageView art=(ImageView)card.getChildAt(0);
             art.setTag(null);image(pic,art,card,g);
          });
          break;
        }
      }catch(Exception ignored){}finally{next.run();}
    });
 }
 void show(Page p){
    page=p;int g=++gen;rail.removeAllViews();
    for(int i=0;i<p.rows.length();i++){
       JSONObject item=p.rows.optJSONObject(i);int index=i;String name=clean(item.optString("title"));
       boolean folder=item.optBoolean("folder");
       LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setFocusable(true);card.setPadding(d(6),d(6),d(6),d(4));
       card.setBackground(box(0xff132438,0));
       ImageView art=new ImageView(this);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
       TextView caption=text("  "+name,16,WHITE,true);caption.setMaxLines(1);
       int kind=Art.kind(name,index);
       if(tiles[kind]==null)tiles[kind]=Art.tile(kind);
       art.setImageBitmap(tiles[kind]);
       card.addView(art,d(270),d(152));card.addView(caption,d(270),d(41));
       String key=coverKey(p,item);
       String url=item.optString("image");
       if(!url.startsWith("https://"))url=prefs.getString(key,"");
       boolean empty=!url.startsWith("https://");
       if(!empty)art.setTag(url);
       card.setOnFocusChangeListener((v,f)->{
          card.setBackground(box(f?0xff16434b:0xff132438,f?MINT:0));
          if(f){
             // Load the visible strip plus a small buffer on either side.
             for(int n=Math.max(0,index-5);n<Math.min(rail.getChildCount(),index+6);n++){
                LinearLayout cell=(LinearLayout)rail.getChildAt(n);
                ImageView thumb=(ImageView)cell.getChildAt(0);
                Object next=thumb.getTag();
                if(next instanceof String){thumb.setTag(null);image((String)next,thumb,cell,g);}
             }
             p.pos=index;title.setText(name);String info=clean(item.optString("plot"));
             if(info.isEmpty()&&folder)info=stack.isEmpty()?"按确定键进入分类，浏览片库。":"按确定键查看节目列表。";
             desc.setText(prefs.getString(key+"/info",info));

             hero.setImageDrawable(art.getDrawable());
             tag.setText(folder?"PRIME VIDEO    /    浏览   ›":"▶   确认播放     ·     按上键切换字幕");
             if(!busy)section.setText(p.label+"     "+(index+1)+" / "+p.rows.length());}
       });
       card.setOnClickListener(v->{
          if(!item.has("id")){
             if(refreshing){
               section.setText("正在核对节目   /   "+name);
               afterRefresh=()->{
                  if(page==null)return;
                  for(int j=0;j<page.rows.length();j++){
                     JSONObject current=page.rows.optJSONObject(j);
                     if(current.has("id")&&current.optString("title").equals(item.optString("title"))&&current.optBoolean("folder")==folder){
                        load(folder?"list":"play",current.optString("id"),name,false);return;
                     }
                  }
                  section.setText("节目单已变化，请重新选择");
               };
             }else if(!busy)front();
             return;
          }
          load(folder?"list":"play",item.optString("id"),name,false);
       });
       LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(d(282),d(204));lp.rightMargin=d(15);rail.addView(card,lp);
    }
    rail.post(()->{if(g==gen){rail.getChildAt(p.pos).requestFocus();rail.postDelayed(()->warm(p,0,g),750);}});
 }
 public void onBackPressed(){if(refreshing){if(afterRefresh!=null){afterRefresh=null;section.setText("正在刷新首页");}else finish();return;}if(busy){Toast.makeText(this,"请稍候，正在载入",0).show();return;}if(!stack.isEmpty())show(stack.pop());else finish();}
 protected void onDestroy(){gen++;warmer.shutdownNow();api.shutdownNow();pics.shutdownNow();super.onDestroy();}
}
