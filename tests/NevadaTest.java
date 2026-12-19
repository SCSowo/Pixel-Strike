import io.github.scsowo.pixelstrike.demo.*;
public class NevadaTest {
 public static void main(String[] args) {
  for(String id:"select intro ready action planted bomb_ten round_ten death mvp mvp2 win loss final".split(" ")) {
   var notes=NevadaScore.notes(id);
   assert !notes.isEmpty();
   int last=-1;
   for(var n:notes){
    assert n.millis()>=last && n.pitch()>=.5 && n.pitch()<=2 && n.gain()<=.17f;
    last=n.millis();
    System.out.println(id+" "+last+" "+n.voice()+" "+n.pitch()+" "+n.gain());
   }
   assert last<10000;
   if(id.startsWith("mvp")) {
    var voices=new java.util.HashSet<NevadaScore.Voice>();
    var hits=new java.util.HashSet<String>();
    for(var n:notes){
     assert n.millis()%116==0;
     assert hits.add(n.millis()+"/"+n.voice()+"/"+n.key());
     voices.add(n.voice());
    }
    assert voices.size()==(id.equals("mvp2")?7:6);
    assert voices.contains(NevadaScore.Voice.HAT)==id.equals("mvp2");
    assert last>=7000 && last<7300;
   }
  }
  assert NevadaScore.notes("").isEmpty();
  assert !NevadaScore.notes("mvp").equals(NevadaScore.notes("mvp2"));
 }
}


