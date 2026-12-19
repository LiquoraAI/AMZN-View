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
 static final int BG=0xff060a11,BLUE=0xff3ac5ff,TEXT=0xfff7faff,SUB=0xffbbc8d8;
 final String[] nav={"首页","电影","电视剧","我的片单","搜索","字幕"};
 final String[] langs={"en","zh","off"},labels={"English CC","简中优先","关闭"};
 final ExecutorService api=Executors.newSingleThreadExecutor(),pics=Executors.newFixedThreadPool(3),slow=Executors.newSingleThreadExecutor();
 final ArrayDeque<Screen> history=new ArrayDeque<>();
 final Handler ui=new Handler(Looper.getMainLooper());
 SharedPreferences prefs; Covers covers; String key;
 int language,tab,menu=-1; volatile int epoch;
 volatile boolean closed; boolean loading,visible,working;
 String status="";
 Stage stage; Screen screen;
 JSONArray roots;
 static final class Row{
   String label,id,cache;
   JSONArray data=new JSONArray();
   int pos; boolean done,failed;
   Row(String text,String handle){label=text;id=handle;}
   JSONObject selected(){return data.optJSONObject(pos);}
 }
 static final class Screen{
   ArrayList<Row> rows=new ArrayList<>();
   int index;String parent="",series="";
   Row current(){return index<rows.size()?rows.get(index):null;}
 }
 public void onCreate(Bundle b){
    super.onCreate(b);
    prefs=getSharedPreferences("prefs",0);language=prefs.getInt("subtitleV2",1);
    covers=new Covers(getCacheDir());
    try(BufferedReader r=new BufferedReader(new InputStreamReader(getAssets().open("key")))){key=r.readLine();}
    catch(Exception e){finish();return;}
    stage=new Stage();setContentView(stage);openTab(0);
 }
 public void onResume(){super.onResume();visible=true;if(stage!=null){update();checkReturn();}}
 public void onPause(){visible=false;super.onPause();}
 public void onDestroy(){closed=true;epoch++;ui.removeCallbacksAndMessages(null);api.shutdownNow();pics.shutdownNow();slow.shutdownNow();super.onDestroy();}
 void search(){
    EditText input=new EditText(this);input.setSingleLine();input.setHint("输入英文片名");input.setText(prefs.getString("query",""));input.selectAll();
    AlertDialog dialog=new AlertDialog.Builder(this).setTitle("搜索 Prime Video").setView(input).setPositiveButton("搜索",(a,b)->{
       String q=input.getText().toString().trim();if(q.length()>0){prefs.edit().putString("query",q).apply();query(q);}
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
 static String clean(String s){return s.replaceAll("\\[/?(COLOR[^\\]]*|B|I)\\]","").trim();}
 static String name(JSONObject x){return x==null?"":clean(x.optString("title"));}
 static String group(String s){
   switch(s.toLowerCase(Locale.ROOT)){
    case "popular now":return "热门推荐";
    case "continue watching":return "Amazon · 最近观看";
    case "featured originals and exclusives":return "原创与独家";
    case "recommended for you":return "为你推荐";
    case "most-popular movies":return "热门电影";
    case "popular tv series":return "热门电视剧";
    case "recently added tv series":return "最新上架的电视剧";
    case "recently added movies":return "最新上架的电影";
    case "watchlist":return "我的片单";
    case "library":return "我的片库";
    case "comedy tv":return "喜剧";
    case "drama tv":return "剧情剧集";
    case "action and adventure movies":return "动作与冒险";
    case "crime tv":return "犯罪剧集";
    case "romance tv":return "浪漫剧集";
    case "comedy movies":return "喜剧电影";
    case "movies in english":return "英语电影";
    default:return s;
   }
 }
 static int rank(String s){
    if(s.startsWith("继续观看"))return 0;
    if(s.startsWith("热门"))return 1;
    if(s.equals("为你推荐"))return 2;
    if(s.equals("原创与独家"))return 3;
    return s.startsWith("Explore:")?6:5;
 }
 JSONArray request(String op,String arg)throws Exception{
    JSONObject data=new JSONObject().put("op",op).put(op.equals("search")?"q":"id",arg);
    return call(data).getJSONArray("items");
 }
 JSONObject find(JSONArray rows,String pattern)throws Exception{
    for(int i=0;i<rows.length();i++){
      JSONObject v=rows.getJSONObject(i);
      if(name(v).toLowerCase(Locale.ROOT).matches(pattern))return v;
    }
    throw new IOException();
 }
 void snapshot(Row r){
   if(r.cache==null||r.data.length()==0)return;
   try{
     JSONArray rows=new JSONArray();
     for(int i=0;i<Math.min(50,r.data.length());i++){
       JSONObject copy=new JSONObject();
       for(String k:new String[]{"title","image","plot","folder","duration"})copy.put(k,r.data.getJSONObject(i).opt(k));
       rows.put(copy);
     }
     prefs.edit().putString(r.cache,rows.toString()).apply();
   }catch(Exception ignored){}
 }
 void restore(Row r){
   if(r.cache==null)return;
   try{r.data=new JSONArray(prefs.getString(r.cache,"[]"));}catch(Exception ignored){}
 }
 Row cached(int t,String label,String id){
   Row r=new Row(label,id);
   r.cache=(t==0&&label.equals("热门推荐"))?"front":"rows2/"+t+"/"+label;
   restore(r);return r;
 }
 String timeAt(int seconds){
    return String.format(Locale.ROOT,"%02d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60);
 }
 void recentRows(Screen target,JSONArray cards){
    Row old=target.current();
    target.rows.removeIf(x->x.label.equals("继续观看")&&x.id==null);
    if(cards.length()>0){
       Row r=new Row("继续观看",null);r.data=cards;r.done=true;
       target.rows.add(0,r);
    }
    target.index=Math.max(0,target.rows.indexOf(old));
 }
 void refreshRecent(){
   Screen front=history.isEmpty()?screen:history.peekLast();
   if(tab!=0||front==null)return;
   api.execute(()->{
     try{
       JSONArray cards=request("recent","");
       ui.post(()->{if(!closed){recentRows(front,cards);update();}});
     }catch(Exception ignored){}
   });
 }
 void openTab(int t){
   if(t==4){search();return;}
   if(t==5){language=(language+1)%3;prefs.edit().putInt("subtitleV2",language).apply();stage.invalidate();return;}
   pendingChoice="";history.clear();tab=t;menu=-1;screen=new Screen();
   int token=++epoch;loading=true;working=false;status="正在更新片库";
   String[] cachedLabels=prefs.getString("labels"+t,t==0?"热门推荐":"").split("\n");
   for(String text:cachedLabels)if(!text.isEmpty()){
      Row r=cached(t,text,null);if(r.data.length()>0)screen.rows.add(r);
   }
   update();
   api.execute(()->{
     if(token!=epoch)return;
     try{
       ready();
       JSONArray cards=t==0?request("recent",""):new JSONArray();
       if(cards.length()>0)ui.post(()->{
         if(!closed&&token==epoch){recentRows(screen,cards);screen.index=0;loading=false;update();}
       });
       JSONArray root=request("home","");
       JSONArray a=t==3?root:request("list",find(root,new String[]{"home|首页","movies|电影","tv shows|电视剧"}[t]).getString("id"));
       ArrayList<Row> all=new ArrayList<>();
       for(int i=0;i<a.length();i++){
         JSONObject item=a.getJSONObject(i);
         String s=name(item);
         if(t==3&&!s.matches("(?i)watchlist|library|genres|片单|片库|分类"))continue;
         if(s.isEmpty())continue;
         all.add(cached(t,group(s).replace("Genres","分类浏览"),item.getString("id")));
       }
       if(all.isEmpty())throw new IOException();
       all.sort(Comparator.comparingInt(r->rank(r.label)));
       ui.post(()->{
          if(closed||token!=epoch)return;
          Row prev=screen.current();screen.rows=all;screen.index=0;
          if(prev!=null&&prev.id==null&&(prev.pos>0||!pendingChoice.isEmpty()))for(int i=0;i<all.size();i++)if(prev.label.equals(all.get(i).label)){
            screen.index=i;all.get(i).pos=Math.min(prev.pos,Math.max(0,all.get(i).data.length()-1));
          }
          ArrayList<String> names=new ArrayList<>();for(Row r:all)names.add(r.label);
          prefs.edit().putString("labels"+t,TextUtils.join("\n",names)).apply();
          if(cards.length()>0){recentRows(screen,cards);if(prev==null||prev.label.equals("继续观看")){screen.index=0;screen.current().pos=prev==null?0:Math.min(prev.pos,cards.length()-1);}}
          loading=false;status="";update();
       });
     }catch(Exception ex){fail(token);}
   });
 }
 void fail(int token){ui.post(()->{
   if(closed||token!=epoch)return;
   loading=false;working=false;opening=false;status="加载失败，按确定重试或返回顶部刷新";stage.invalidate();
 });}
 void fill(){
    if(closed||!visible||loading||working||screen==null)return;
    for(int i=screen.index;i<Math.min(screen.rows.size(),screen.index+3);i++){
       Row r=screen.rows.get(i);
       if(r.done||r.id==null)continue;
       working=true;int token=epoch;
       api.execute(()->{
         JSONArray result=null;
         try{if(token==epoch)result=request("list",r.id);}catch(Exception ignored){}
         JSONArray data=result;
         ui.post(()->{
           if(closed||token!=epoch)return;
           working=false;r.done=true;r.failed=data==null;
           if(data!=null){
             String selected=name(r.selected());
             r.data=data;r.pos=0;
             for(int j=0;j<data.length();j++)if(name(data.optJSONObject(j)).equals(selected)){r.pos=j;break;}
             if(data.length()==0){
               prefs.edit().remove(r.cache).apply();
               int index=screen.rows.indexOf(r);
               if(screen.rows.size()>1){
                 screen.rows.remove(r);
                 if(index<screen.index||screen.index==screen.rows.size())screen.index--;
               }
             }else snapshot(r);
           }
           if(!pendingChoice.isEmpty()&&screen.current()==r){
             String wantedTitle=pendingChoice;pendingChoice="";status="";
             for(int j=0;j<r.data.length();j++){
               JSONObject v=r.data.optJSONObject(j);
               if(name(v).equals(wantedTitle)&&v.has("id")){
                 r.pos=j;enter(v.optBoolean("folder")?"list":"play",v.optString("id"),wantedTitle);return;
               }
             }
             status="栏目已更新，请重新选择";
           }
           update();
         });
       });
       break;
    }
 }
 boolean opening,checking;
 String launched="";
 int episode(JSONObject x){
   String title=name(x);
   if(!title.matches("[0-9]{1,4}[.] +.+")||x.optBoolean("folder"))return -1;
   return Integer.parseInt(title.substring(0,title.indexOf('.')));
 }
 JSONObject upcoming(){
   Row r=screen.current();
   if(r==null||!screen.parent.matches("(?i)Season [0-9]+.*"))return null;
   JSONObject n=r.data.optJSONObject(r.pos+1);
   int a=episode(r.selected());
   return a>0&&episode(n)==a+1?n:null;
 }
 void checkReturn(){
   if(opening||checking||launched.isEmpty()||closed||!visible)return;
   checking=true;
   String id=launched;
   int token=epoch;
   api.execute(()->{
     String value="";
     try{
       ready();
       value=call(new JSONObject().put("op","outcome").put("id",id)).optString("state");
     }catch(Exception ignored){}
     String state=value;
     ui.post(()->{
       checking=false;
       if(closed||token!=epoch||state.isEmpty())return;
       launched="";
       refreshRecent();
       Row r=screen.current();
       if(r==null||r.selected()==null||!id.equals(r.selected().optString("id")))return;
       JSONObject n=upcoming();
       if(n!=null&&(state.equals("next")||state.equals("ended")||state.equals("near"))){
         r.pos++;
         status="下一集已选中，按确定播放";
         if(state.equals("next")&&visible)enter("play",n.optString("id"),name(n));
       }else if(state.equals("failed")||state.equals("playing"))status="播放中断，按确定重试";
       update();
     });
   });
 }
 String pendingChoice="";
 void query(String q){enter("search",q,"搜索 · "+q);}
 void enter(String op,String id,String label){
    if(!op.equals("play")){launch(op,id,label,-1);return;}
    int token=++epoch;working=false;loading=true;status="正在读取进度";stage.invalidate();
    Row source=screen.current();
    boolean recent=source!=null&&source.label.equals("继续观看")&&source.id==null;
    api.execute(()->{
      try{
        ready();
        int pos=call(new JSONObject().put("op","point").put("id",id)).optInt("pos");
        JSONArray episodes=recent?request("siblings",id):new JSONArray();
        ui.post(()->{
          if(closed||token!=epoch)return;
          loading=false;status="";stage.invalidate();
          if(pos<5){launch(op,id,label,-1);return;}
          String[] choices=episodes.length()>0?
            new String[]{"继续观看   "+timeAt(pos),"从头播放","查看本季全部剧集"}:
            new String[]{"继续观看   "+timeAt(pos),"从头播放"};
          new AlertDialog.Builder(this).setTitle(label).setItems(choices,(dlg,which)->{
            if(token!=epoch||closed)return;
            for(int j=0;j<episodes.length();j++){
              JSONObject x=episodes.optJSONObject(j);
              if(!id.equals(x.optString("id")))continue;
              history.push(screen);screen=new Screen();screen.series=x.optString("series");screen.parent=x.optString("season");
              Row r=new Row(screen.series+"   /   "+screen.parent,null);
              r.data=episodes;r.done=true;r.pos=j;screen.rows.add(r);menu=-1;update();break;
            }
            if(which!=2)launch(op,id,label,which==0?pos:0);
          }).show();
        });
      }catch(Exception e){fail(token);}
    });
 }
 void launch(String op,String id,String label,int start){
    int token=++epoch;working=false;loading=true;status="正在打开  "+label;
    Screen parent=screen;
    boolean play=op.equals("play");opening=play;launched="";stage.invalidate();
    String next=play?name(upcoming()):"";
    api.execute(()->{
     try{
       if(token!=epoch)return;
       ready();
       if(token!=epoch)return;
       if(play){
         call(new JSONObject().put("op","prepare").put("id",id));
         if(token!=epoch||closed)return;
         runOnUiThread(this::kodi);
         // Android TV needs Kodi's foreground video surface before Player.Open.
         Thread.sleep(1150);
         call(new JSONObject().put("op","play").put("id",id).put("next",next).put("start",start<0?null:Integer.valueOf(start)).put("lang",langs[language]));
         ui.post(()->{if(token==epoch&&!closed){loading=false;opening=false;launched=id;status="";stage.invalidate();checkReturn();}});
         return;
       }
       JSONArray a=op.equals("list")&&label.matches("(?i)Season [0-9]+.*")?
         call(new JSONObject().put("op",op).put("id",id).put("series",parent.series).put("season",label)).getJSONArray("items"):request(op,id);
       ui.post(()->{
         if(token!=epoch||closed)return;
         loading=false;status="";
         if(a.length()==0){status="暂无可用节目";stage.invalidate();return;}
         history.push(parent);screen=new Screen();screen.parent=label;
         String caption=label;
         if(name(a.optJSONObject(0)).matches("(?i)Season [0-9]+.*")){
           screen.series=label;caption=label+"   /   选择季";
         }else if(label.matches("(?i)Season [0-9]+.*")&&!parent.series.isEmpty()){
           screen.series=parent.series;caption=parent.series+"   /   "+label;
         }
         Row row=new Row(caption,null);row.data=a;row.done=true;
         screen.rows.add(row);menu=-1;update();
       });
     }catch(Exception e){fail(token);}
    });
 }
 final Map<String,Bitmap> shown=new HashMap<>();
 final Set<String> fetching=new HashSet<>();
 final Set<String> wanted=new LinkedHashSet<>();
 final Bitmap[] tiles=new Bitmap[10];
 String image(Row r,int i){
   JSONObject x=r.data.optJSONObject(i);if(x==null)return "";
   String url=x.optString("image");
   if(!url.startsWith("https://"))url=prefs.getString("art/"+screen.series+"/"+name(x),"");
   return url;
 }
 int base(Row r){return Math.max(0,Math.min(r.pos-1,r.data.length()-5));}
 void update(){
   if(closed||screen==null)return;
   wanted.clear();
   for(int j=screen.index;j<Math.min(screen.index+2,screen.rows.size());j++){
     Row r=screen.rows.get(j);
     for(int i=base(r);i<Math.min(r.data.length(),base(r)+6);i++){
       String u=image(r,i);if(u.startsWith("https://"))wanted.add(u);
     }
   }
   shown.keySet().retainAll(wanted);
   for(String url:wanted){
     if(shown.containsKey(url)||!fetching.add(url))continue;
     pics.execute(()->{
       try{
         Bitmap old=covers.disk(url);
         if(old!=null)paint(url,old);
         Bitmap b=covers.fetch(url);if(b!=null&&b!=old)paint(url,b);
       }catch(Exception ignored){}finally{ui.post(()->fetching.remove(url));}
     });
   }
   stage.invalidate();fill();
   ui.removeCallbacks(warm);ui.postDelayed(warm,1000);
 }
 void paint(String url,Bitmap b){ui.post(()->{if(!closed&&wanted.contains(url)){shown.put(url,b);stage.invalidate();}});}
 final Set<String> warmed=new HashSet<>();
 final Runnable warm=new Runnable(){public void run(){
   if(closed||loading||!visible||screen.current()==null)return;
   Row r=screen.current();
   for(int i=0;i<r.data.length();i++){
     String url=image(r,i);JSONObject it=r.data.optJSONObject(i);
     if(url.startsWith("https://")&&!wanted.contains(url)&&warmed.add(url)){
       slow.execute(()->{try{covers.fetch(url);}catch(Exception ignored){}finally{if(!closed)ui.postDelayed(this,550);}});
       return;
     }
     if(!working&&url.isEmpty()&&name(it).matches("(?i)Season [0-9]+.*")&&warmed.add(it.optString("id"))){
       int token=epoch;String cache="art/"+screen.series+"/"+name(it);
       api.execute(()->{try{
         JSONArray a=request("list",it.getString("id"));
         for(int k=0;k<a.length();k++){
           String pic=a.getJSONObject(k).optString("image");if(!pic.startsWith("https://"))continue;
           prefs.edit().putString(cache,pic).apply();break;
         }
       }catch(Exception ignored){}finally{ui.post(()->{if(token==epoch)update();});}});
       return;
     }
   }
 }};
 public boolean dispatchKeyEvent(KeyEvent e){
   int k=e.getKeyCode();
   if(!(k>=19&&k<=23||k==4||k==66||k==82))return super.dispatchKeyEvent(e);
   if(e.getAction()!=0||e.getRepeatCount()>0&&(k==23||k==66||k==4||k==82))return true;
   if(opening)return true;
   if(k==4){onBackPressed();return true;}
   if(k==82){openTab(5);return true;}
   boolean ok=k==23||k==66;Row r=screen.current();
   if(!ok&&!pendingChoice.isEmpty()){pendingChoice="";status="";}
   if(menu<0&&ok&&r!=null&&!r.failed&&r.selected()!=null&&!r.selected().has("id")&&(loading||r.id!=null)){
     pendingChoice=name(r.selected());status="正在核对节目…";stage.invalidate();return true;
   }
   if(menu>=0){
     if(k==21||k==22)menu=Math.max(0,Math.min(nav.length-1,menu+(k==22?1:-1)));
     if(k==20&&r!=null)menu=-1;
     if(ok)openTab(menu);
   }else if(k==19||r==null){
     if(screen.index>0)screen.index--;else menu=tab;
   }else if(k==20){
     if(screen.index+1<screen.rows.size())screen.index++;
   }else if(k==21||k==22){
     r.pos=Math.max(0,Math.min(r.data.length()-1,r.pos+(k==22?1:-1)));
   }else if(ok&&!loading){
     if(r.failed){r.failed=false;r.done=false;status="";}
     else if(r.selected()!=null&&r.selected().has("id")){
       JSONObject x=r.selected();enter(x.optBoolean("folder")?"list":"play",x.optString("id"),name(x));return true;
     }else if(r.id==null)openTab(tab);
   }
   update();return true;
 }
 public void onBackPressed(){
   if(opening)return;
   pendingChoice="";
   if(!history.isEmpty()){
     ++epoch;screen=history.pop();menu=-1;working=loading=false;status="";
   }else if(menu<0)menu=tab;
   else if(tab!=0)openTab(0);
   else finish();
   update();
 }
 class Stage extends View{
   final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
   final TextPaint tp=new TextPaint(Paint.ANTI_ALIAS_FLAG);
   final Typeface bold=Typeface.create("sans-serif",Typeface.BOLD),regular=Typeface.create("sans-serif",Typeface.NORMAL);
   Canvas c;
   Stage(){super(Home.this);setFocusable(true);setFocusableInTouchMode(true);requestFocus();}
   void box(float x,float y,float w,float h,float radius,int color){
      p.setColor(color);c.drawRoundRect(x,y,x+w,y+h,radius,radius,p);
   }
   void text(String s,float x,float y,int size,int color,boolean heavy,float max){
      tp.setColor(color);tp.setTextSize(size);tp.setTypeface(heavy?bold:regular);
      c.drawText(TextUtils.ellipsize(s,tp,max,TextUtils.TruncateAt.END).toString(),x,y,tp);
   }
   void block(String s,int x,int y,int width,int size,int lines,int color,boolean heavy){
      tp.setTextSize(size);tp.setColor(color);tp.setTypeface(heavy?bold:regular);
      StaticLayout l=StaticLayout.Builder.obtain(s,0,s.length(),tp,width).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
      c.save();c.translate(x,y);l.draw(c);c.restore();
   }
   void fade(int x,int y,int w,int h,boolean vertical,int... colors){
     p.setShader(new LinearGradient(x,y,vertical?x:x+w,vertical?y+h:y,colors,null,Shader.TileMode.CLAMP));p.setAlpha(255);
     c.drawRect(x,y,x+w,y+h,p);p.setShader(null);
   }
   void photo(Bitmap b,int x,int y,int w,int h,int r){
     if(b==null){box(x,y,w,h,r,0xff122133);return;}
     float scale=Math.max(w/(float)b.getWidth(),h/(float)b.getHeight());
     float left=x+(w-b.getWidth()*scale)/2,top=y+(h-b.getHeight()*scale)/2;
     c.save();Path clip=new Path();clip.addRoundRect(x,y,x+w,y+h,r,r,Path.Direction.CW);c.clipPath(clip);
     p.setAlpha(255);c.drawBitmap(b,null,new RectF(left,top,left+scale*b.getWidth(),top+scale*b.getHeight()),p);c.restore();
   }
   String full(Row r,JSONObject x){
     String s=name(x);
     if(s.matches("(?i)Season [0-9]+.*")&&!screen.series.isEmpty())return screen.series+" · "+s;
     if(!screen.series.isEmpty()&&screen.parent.matches("(?i)Season [0-9]+.*")&&!s.startsWith(screen.series))
        return screen.series+" · S"+screen.parent.replaceAll("[^0-9]","")+" · "+s;
     return s;
   }
   void header(){
     fade(0,0,1280,110,true,0xee040911,0x00040911);
     text("AMZN",40,51,27,TEXT,true,87);text("View",128,51,27,BLUE,true,83);
     int[] x={230,329,428,545,677,1035},w={85,85,103,121,87,195};
     for(int i=0;i<nav.length;i++){
       boolean f=menu==i;
       if(f)box(x[i],19,w[i],46,24,TEXT);
       else if(i==tab)box(x[i],19,w[i],46,24,0xff263443);
       String s=i==5?"CC    "+labels[language]:nav[i];
       tp.setTypeface(bold);tp.setTextSize(18);
       text(s,x[i]+(w[i]-tp.measureText(s))/2,49,18,f?BG:i==tab?TEXT:SUB,true,w[i]);
     }
   }

   void drawRow(Row r,int y,boolean selected){
     text(r.label,50,y,22,TEXT,true,1070);
     if(selected&&r.data.length()>0)text((r.pos+1)+" / "+r.data.length(),1150,y,16,SUB,false,110);
     if(r.data.length()==0){
       for(int j=0;j<5;j++)box(50+j*240,y+16,224,126,9,0xff13202e);
       text(r.failed?"加载失败 · 确定重试":r.done?"暂无节目":"正在加载…",72,y+86,17,SUB,true,202);
     }
     for(int i=base(r);i<Math.min(base(r)+5,r.data.length());i++){
       JSONObject o=r.data.optJSONObject(i);boolean focus=selected&&menu<0&&r.pos==i;
       int x=50+(i-base(r))*240;
       if(focus)box(x-4,y+12,232,134,12,TEXT);
       Bitmap b=shown.get(image(r,i));
       if(b==null){
         int k=Art.kind(name(o),i);if(tiles[k]==null)tiles[k]=Art.tile(k);b=tiles[k];
       }
       photo(b,x,y+16,224,126,8);
       if(o.optInt("resume")>0){
         box(x+5,y+110,87,26,5,0xdc061122);
         text(timeAt(o.optInt("resume")),x+11,y+129,15,TEXT,true,80);
         if(o.optInt("duration")>0)box(x,y+138,224*Math.min(1f,o.optInt("resume")/(float)o.optInt("duration")),4,2,BLUE);
       }
       String s=name(o);
       if(s.matches("(?i)Season [0-9]+.*")&&!screen.series.isEmpty())s=s+" · "+screen.series;
       block(s,x+1,y+151,224,16,2,focus?TEXT:SUB,focus);
     }
   }
   protected void onDraw(Canvas canvas){
     c=canvas;c.save();c.scale(getWidth()/1280f,getHeight()/720f);c.drawColor(BG);
     Row r=screen.current();JSONObject o=r==null?null:r.selected();
     if(o!=null){
       photo(shown.get(image(r,r.pos)),480,0,800,450,0);
       fade(480,0,475,450,false,BG,0x9c060a11,0x00060a11);
       fade(480,230,800,221,true,0x00060a11,0x91060a11,BG);
       String heading=full(r,o);
       text(r.label,50,110,16,BLUE,true,600);
       int size=40;
       while(size>19){
         tp.setTypeface(bold);tp.setTextSize(size);
         StaticLayout test=StaticLayout.Builder.obtain(heading,0,heading.length(),tp,618).setIncludePad(false).build();
         if(test.getHeight()<98&&test.getLineCount()<=3)break;
         size-=2;
       }
       block(heading,48,123,618,size,3,TEXT,true);
       block(clean(o.optString("plot")).replaceAll("\\s+"," "),50,225,535,17,3,SUB,false);
       boolean folder=o.optBoolean("folder");
       box(50,302,140,40,21,menu<0?TEXT:0xff283546);
       text(folder?"查看详情   ›":o.optInt("resume")>0?"▶   继续观看":"▶   立即播放",73,329,17,menu<0?BG:TEXT,true,113);
       text(status.isEmpty()?"CC    "+labels[language]:status,211,328,16,SUB,false,580);
     }else{
       text(status.isEmpty()?"正在加载节目…":status,50,214,26,SUB,true,1000);
     }
     header();
     if(r!=null){
       drawRow(r,382,true);
       if(screen.index+1<screen.rows.size())drawRow(screen.rows.get(screen.index+1),600,false);
       else if(r.data.length()>5)text("←  →    浏览更多节目",50,643,16,SUB,false,500);
     }
     if(opening){
       box(0,0,1280,720,0,0xe0060a11);String s=o==null?"":full(r,o);
       block(s,100,257,1080,39,2,TEXT,true);
       text("正在准备播放…",100,411,22,BLUE,true,700);
       box(100,440,1080,4,3,0xff263443);
       box(100+(SystemClock.elapsedRealtime()%1900)*.45f,440,220,4,3,BLUE);
       postInvalidateDelayed(40);
     }
     c.restore();
   }
 }
}
