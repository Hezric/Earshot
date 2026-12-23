package com.hezric.headphonebadge;
class Shapes {
 public static void main(String[] args){
  for(String s:new String[]{"Luna Earbuds","AirPods Pro","WF-1000XM5","Galaxy Buds","QuietComfort Earbuds","Momentum True Wireless","Beats Studio Buds","LinkBuds"})assert Badge.earbuds(s,0):s;
  for(String s:new String[]{"AirPods Max","WH-1000XM5","Studio Pro","QC45","Momentum 4","Headphones"})assert !Badge.earbuds(s,0x404):s;
  assert Badge.earbuds("unknown",0x404);assert !Badge.earbuds("unknown",0x418);
  assert Refresh.connectionLabel(true,"Current","2026-12-23").equals("Current");
  assert Refresh.connectionLabel(true,"当前","").equals("当前");
  assert Refresh.connectionLabel(false,"Current","2024-02-29").equals("02-29");
  assert Refresh.connectionLabel(false,"Current","").isEmpty();
  assert Refresh.columns(360,1)==4;
  assert Refresh.columns(340,1)==4;
  assert Refresh.columns(360,1.3f)==2;
  assert Refresh.columns(300,1)==4;
  assert Refresh.columns(280,1)==2;
  assert Badge.choose(0,0,true,true)==Badge.OFF;
  for(int old=0;old<3;old++) for(boolean ready:new boolean[]{false,true})
   for(boolean notify:new boolean[]{false,true}){
    assert Badge.choose(old,Badge.OFF,notify,ready)==Badge.OFF;
    assert Badge.choose(old,Badge.LEFT,notify,ready)==(notify?Badge.LEFT:old);
    assert Badge.choose(old,Badge.RIGHT,notify,ready)==(ready?Badge.RIGHT:old);
   }
  for(int saved:new int[]{Badge.LEFT,Badge.RIGHT}){
   boolean notify=saved!=Badge.LEFT, shell=saved!=Badge.RIGHT;
   int effective=Badge.choose(Badge.OFF,saved,notify,shell);
   assert effective==Badge.OFF;
   assert Badge.choose(Badge.OFF,saved,true,true)==saved;
   int explicit=Badge.choose(effective,Badge.OFF,notify,shell);
   assert Badge.choose(Badge.OFF,explicit,true,true)==Badge.OFF;
  }
  assert Badge.hint(Badge.OFF,false)==R.string.icon_off;
  assert Badge.hint(Badge.LEFT,true)==R.string.left;
  assert Badge.hint(Badge.RIGHT,true)==R.string.right;
  assert Badge.hint(Badge.RIGHT,false)==R.string.right_pending;
  assert Refresh.tileTextSize("en")==12 && Refresh.tileTextSize("zh")==13;
  int[] heights={62,62,62,62,62,62,62,62};
  for(int n=1;n<=8;n++){
   int boundary=n*65-3;
   assert Refresh.fitRows(boundary,3,heights)==n;
   assert Refresh.fitRows(boundary-1,3,heights)==n-1;
  }
  assert Refresh.fitRows(180,3,new int[]{56,76,56})==2;
  assert Refresh.fitRows(-1,3,heights)==0;
  for(int form=0;form<8;form++){
   for(int i=0;i<360;i++){
    double t=Math.toRadians(i);
    double r=Contour.radius(form,t);
    assert r>=.69 && r<=1.03;
    assert Math.abs(r-Contour.radius(form,t+2*Math.PI))<1e-6;
    if(form==7) assert r==.9;
   }
  }
  assert Contour.radius(0,0)>Contour.radius(0,Math.PI/4);
  assert Contour.radius(3,0)>Contour.radius(3,Math.PI/2);
  assert Contour.radius(4,0)>Contour.radius(4,Math.PI/12);
  System.out.println("Classification, connection labels and device contours passed");
 }
}
