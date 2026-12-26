package io.github.scsowo.pixelstrike.demo;
import java.util.*;
public class WatchRulesTest {
 public static void main(String[] args) {
  var me=new UUID(0,1); var a=new UUID(0,2); var b=new UUID(0,3); var enemy=new UUID(0,4);
  var teams=new LinkedHashMap<UUID,Boolean>();
  teams.put(me,true); teams.put(enemy,false); teams.put(a,true); teams.put(b,true);
  var alive=Set.of(me,enemy,a,b);
  assert WatchRules.choose(me,null,0,teams,alive).equals(a);
  assert WatchRules.choose(me,a,-1,teams,alive).equals(b);
  assert WatchRules.choose(me,b,1,teams,alive).equals(a);
  assert WatchRules.choose(me,b,0,teams,alive).equals(b);
  assert WatchRules.choose(me,a,0,teams,Set.of(b,enemy)).equals(b);
  assert WatchRules.choose(me,b,0,teams,Set.of(enemy))==null;
  assert WatchRules.choose(me,null,1,Map.of(),alive)==null;
  teams.replaceAll((id,v)->!v);
  assert WatchRules.choose(me,enemy,0,teams,alive).equals(a);
  assert WatchRules.refresh(2,3,false,false,1);
  assert WatchRules.refresh(2,2,true,false,1);
  assert !WatchRules.refresh(2,2,true,true,3);
  assert WatchRules.refresh(2,2,false,false,10);
  assert WatchRules.remainingMs(64,24,2.5f,false)==1875;
  assert WatchRules.remainingMs(100,40,2,true)==3000;
  assert WatchRules.remainingMs(200,40,30,false)==7800;
  assert WatchRules.remainingMs(100,99,2,false)==1;
  assert WatchRules.zoomFov(90,4,0)==90 && WatchRules.zoomFov(90,1,1)==90;
  assert Math.abs(WatchRules.zoomFov(90,4,1)-28.0725)<.001;
  assert WatchRules.zoomFov(90,4,.5f)>WatchRules.zoomFov(90,4,1);
  var starts=new HashMap<UUID,Long>();
  assert WatchRules.replayFrame(starts,me,10,0)==-1;
  assert WatchRules.replayFrame(starts,me,90,60)==0;
  assert WatchRules.replayFrame(starts,me,100,60)==10;
  assert WatchRules.replayFrame(starts,a,100,60)==0;
  assert WatchRules.replayFrame(starts,me,190,60)==59;
  assert WatchRules.replayFrame(starts,me,191,0)==-1;
  assert WatchRules.replayFrame(starts,me,230,12)==0;
  assert WatchRules.replayFrame(starts,me,260,12)==11;
  System.out.println("Watch rules passed");
 }
}
