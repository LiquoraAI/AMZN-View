package tv.local.usview;

import android.graphics.*;
import java.util.Locale;

final class Art {
 static int kind(String name,int i){
  String n=name.toLowerCase(Locale.ROOT);
  if(n.equals("watchlist"))return 0;
  if(n.equals("home"))return 1;
  if(n.equals("movies"))return 2;
  if(n.equals("tv shows"))return 3;
  if(n.equals("library"))return 4;
  if(n.equals("genres"))return 5;
  if(n.contains("continue"))return 6;
  if(n.contains("popular"))return 7;
  if(n.contains("award")||n.contains("original"))return 8;
  if(n.contains("recommend"))return 9;
  return new int[]{8,2,3,5,6,9,7,0}[i%8];
 }
 static final int[][] colors={{0xff412374,0xffc081ff},{0xff004654,0xff0fe0bc},{0xff76223d,0xffff8545},
 {0xff132567,0xff419cff},{0xff713915,0xffffbf45},{0xff3f1967,0xfffa5eae},{0xff095657,0xff47e4cd},
 {0xff8b1739,0xffff6470},{0xff402469,0xffb489fc},{0xff105481,0xff4bc4ff}};
 static void line(Canvas c,Paint p,float... a){
  Path path=new Path();path.moveTo(a[0],a[1]);for(int i=2;i<a.length;i+=2)path.lineTo(a[i],a[i+1]);c.drawPath(path,p);
 }
 static Bitmap tile(int k){
  Bitmap b=Bitmap.createBitmap(540,304,Bitmap.Config.RGB_565);Canvas c=new Canvas(b);
  Paint p=new Paint(3);int[] a=colors[k];
  p.setShader(new LinearGradient(0,304,505,0,a[0],a[1],Shader.TileMode.CLAMP));c.drawPaint(p);p.setShader(null);
  c.save();c.rotate(-29,270,152);
  for(int i=-3;i<=3;i++){p.setColor(0x13ffffff);c.drawRoundRect(190+i*121,-160,265+i*121,460,38,38,p);}
  c.restore();p.setColor(0x30000a26);c.drawCircle(270,152,105,p);
  c.translate(270,152);p.setStyle(Paint.Style.STROKE);p.setColor(Color.WHITE);p.setStrokeWidth(9);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
  switch(k){
   case 0: line(c,p,-37,47,-37,-48,37,-48,37,47,0,22,-37,47);break;
   case 1: line(c,p,-56,-4,0,-51,56,-4);line(c,p,-43,-14,-43,45,-13,45,-13,10,13,10,13,45,43,45,43,-14);break;
   case 2: c.drawRoundRect(-53,-20,53,44,8,8,p);line(c,p,-53,-19,-57,-43,46,-60,51,-37,-53,-19);for(int i=-35;i<=35;i+=34)line(c,p,i,-45-i*.16f,i+14,-26-i*.16f);break;
   case 3: c.drawRoundRect(-57,-43,57,29,12,12,p);line(c,p,-23,46,23,46);line(c,p,-10,-25,17,-7,-10,10,-10,-25);break;
   case 4: for(int i=-46;i<=8;i+=27)line(c,p,i,-41,i,41);line(c,p,29,-35,49,41);break;
   case 5: for(int x=-43;x<=11;x+=54)for(int y=-43;y<=11;y+=54)c.drawRoundRect(x,y,x+32,y+32,6,6,p);break;
   case 6: c.drawCircle(0,0,50,p);line(c,p,-12,-22,22,0,-12,22,-12,-22);break;
   case 7: line(c,p,-57,32,-14,-11,6,10,52,-36);line(c,p,15,-36,52,-36,52,1);break;
   case 8:Path s=new Path();for(int i=0;i<=10;i++){double t=i*Math.PI/5;int r=i%2==0?55:26;if(i==0)s.moveTo(0,-55);else s.lineTo((float)Math.sin(t)*r,(float)-Math.cos(t)*r);}s.close();c.drawPath(s,p);break;
   default:Path heart=new Path();heart.moveTo(0,45);heart.cubicTo(-111,-26,-26,-73,0,-28);heart.cubicTo(26,-73,111,-26,0,45);c.drawPath(heart,p);
  }
  return b;
 }
}
