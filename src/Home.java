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
    scale=getResources().getDisplayMetrics().widthPixels/1280f;
    prefs=getSharedPreferences("prefs",0);language=prefs.getInt("language",0);
    try(BufferedReader r=new BufferedReader(new InputStreamReader(getAssets().open("key")))){key=r.readLine();}catch(Exception e){finish();return;}
    FrameLayout root=new FrameLayout(this);root.setBackgroundColor(BG);
    hero=new ImageView(this);hero.setScaleType(ImageView.ScaleType.CENTER_CROP);put(root,hero,432,0,848,548);
    View shade=new View(this);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{BG,0xbf07121e,0x0007121e}));put(root,shade,432,0,585,548);
    shade=new View(this);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{BG,0x0007121e}));put(root,shade,432,285,848,265);
    put(root,text("▶  US VIEW",27,MINT,true),52,26,205,50);
    put(root,button("首页",()->load("home","","精选",true)),267,30,96,43);
    put(root,button("搜索",this::search),375,30,96,43);
    put(root,button("农场",this::farm),483,30,96,43);
    cc=button("字幕   "+labels[language],()->{
       language=(language+1)%3;prefs.edit().putInt("language",language).apply();cc.setText("字幕   "+labels[language]);
    });put(root,cc,1020,30,207,43);
    put(root,tag=text("",16,MINT,true),54,128,585,26);
    put(root,title=text("",46,WHITE,true),51,160,680,112);title.setMaxLines(2);
    put(root,desc=text("",20,MUTED,false),54,282,535,113);desc.setMaxLines(4);
    put(root,section=text("",21,WHITE,true),54,424,1160,40);
    HorizontalScrollView scroll=new HorizontalScrollView(this);scroll.setHorizontalScrollBarEnabled(false);scroll.setFocusable(false);
    rail=new LinearLayout(this);rail.setPadding(d(46),0,d(46),0);scroll.addView(rail);put(root,scroll,0,475,1280,220);
    setContentView(root);farm();
 }
 void farm(){load("search","Clarkson's Farm","Clarkson’s Farm",true);}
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
 void load(String op,String arg,String label,boolean reset){
   if(busy)return;
   busy=true;section.setText("正在载入   /   "+label);
   if(page==null){tag.setText("PRIME VIDEO    /    KODI");title.setText("US View");desc.setText("正在连接本机片库…");}
   api.execute(()->{
     try{
       ready();
       JSONObject data=new JSONObject().put("op",op).put(op.equals("search")?"q":"id",arg).put("lang",langs[language]);
       if(op.equals("play")){
         runOnUiThread(this::kodi);Thread.sleep(850);call(data);
         runOnUiThread(()->{busy=false;section.setText(page.label);});return;
       }
       JSONArray a=op.equals("list")?listing(arg):call(data).optJSONArray("items");
       if(a==null||a.length()==0)throw new IOException();
       runOnUiThread(()->{busy=false;if(reset)stack.clear();else if(page!=null)stack.push(page);show(new Page(label,a));});
     }catch(Exception e){android.util.Log.w("USView",e.getClass().getSimpleName());runOnUiThread(()->{busy=false;section.setText("未取得内容，请重新搜索或选择首页");if(page==null)desc.setText("请检查 Kodi 的 Amazon VOD 登录和网络连接。");});}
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
 final android.util.LruCache<String,Bitmap> images=new android.util.LruCache<String,Bitmap>(12288){
   protected int sizeOf(String url,Bitmap b){return b.getByteCount()/1024+1;}
 };
 void image(String url,ImageView art,View card,int g){
    pics.execute(()->{if(g!=gen)return;try{
       Bitmap b=images.get(url);
       if(b==null){
          URL u=new URL(url);String host=u.getHost();
          if(!"https".equals(u.getProtocol())||(!host.endsWith(".media-amazon.com")&&!host.endsWith(".ssl-images-amazon.com")))return;
          URLConnection c=u.openConnection();c.setReadTimeout(9000);c.setConnectTimeout(6000);
          BitmapFactory.Options opt=new BitmapFactory.Options();opt.inPreferredConfig=Bitmap.Config.RGB_565;
          try(InputStream in=c.getInputStream()){b=BitmapFactory.decodeStream(in,null,opt);}
          if(b==null)throw new IOException();
          if(b.getWidth()>850)b=Bitmap.createScaledBitmap(b,850,Math.max(1,b.getHeight()*850/b.getWidth()),true);
          images.put(url,b);
       }
       Bitmap result=b;
       runOnUiThread(()->{if(gen==g){art.setImageBitmap(result);if(card.isFocused())hero.setImageBitmap(result);}});
    }catch(Exception ignored){runOnUiThread(()->{if(g==gen)art.setTag(url);});}});
 }
 void preview(JSONObject item,ImageView art,View card,int g){
   card.postDelayed(()->{
     if(g!=gen||busy||!card.isFocused()||item.has("preview"))return;
     api.execute(()->{try{
       if(g!=gen)return;
       JSONArray a=listing(item.getString("id"));
       if(a==null||g!=gen)return;
       for(int j=0;j<a.length();j++){
         JSONObject pick=a.getJSONObject(j);
         String url=pick.optString("image");if(!url.startsWith("https://"))continue;
         String info="精选   ·   "+clean(pick.optString("title"));
         runOnUiThread(()->{if(g!=gen)return;try{
            item.put("preview",url).put("summary",info);
            if(card.isFocused())desc.setText(info);
            image(url,art,card,g);
         }catch(JSONException ignored){}});
         break;
       }
     }catch(Exception ignored){}});
   },850);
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
       String url=item.optString("preview",item.optString("image"));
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
             desc.setText(item.optString("summary",info));
             if(empty&&folder&&!stack.isEmpty())preview(item,art,card,g);
             hero.setImageDrawable(art.getDrawable());
             tag.setText(folder?"PRIME VIDEO    /    浏览   ›":"▶   确认播放     ·     按上键切换字幕");
             if(!busy)section.setText(p.label+"     "+(index+1)+" / "+p.rows.length());}
       });
       card.setOnClickListener(v->load(folder?"list":"play",item.optString("id"),name,false));
       LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(d(282),d(204));lp.rightMargin=d(15);rail.addView(card,lp);
    }
    rail.post(()->{if(g==gen)rail.getChildAt(p.pos).requestFocus();});
 }
 public void onBackPressed(){if(busy){Toast.makeText(this,"请稍候，正在载入",0).show();return;}if(!stack.isEmpty())show(stack.pop());else finish();}
 protected void onDestroy(){gen++;api.shutdownNow();pics.shutdownNow();super.onDestroy();}
}
