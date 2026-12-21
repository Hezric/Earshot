package com.hezric.headphonebadge;
class Shapes {
 public static void main(String[] args){
  for(String s:new String[]{"OPPO Enco Free4","AirPods Pro","WF-1000XM5","Galaxy Buds","QuietComfort Earbuds","Momentum True Wireless","Beats Studio Buds","LinkBuds"})assert Badge.earbuds(s,0):s;
  for(String s:new String[]{"AirPods Max","WH-1000XM5","Studio Pro","QC45","Momentum 4","Headphones"})assert !Badge.earbuds(s,0x404):s;
  assert Badge.earbuds("unknown",0x404);assert !Badge.earbuds("unknown",0x418);
  System.out.println("16 passed");
 }
}
