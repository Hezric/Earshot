import java.nio.file.*;
import java.util.regex.Pattern;
class Cases {
 public static void main(String[] args)throws Exception{
  var rows=Files.readAllLines(Path.of("test/rules.tsv"));
  var rules=rows.stream().map(r->Pattern.compile(r.split("\t",2)[1],Pattern.CASE_INSENSITIVE)).toArray(Pattern[]::new);
  var cases=Files.readAllLines(Path.of("test/cases.tsv"));
  for(String line:cases){
   String[] pair=line.split("\t",2);
   String actual="generic";
   for(int i=0;i<rules.length;i++)if(rules[i].matcher(pair[1]).find()){actual=rows.get(i).split("\t",2)[0];break;}
   if(!actual.equals(pair[0]))throw new AssertionError(line+" "+actual);
  }
  System.out.println("Java: "+cases.size()+" passed");
 }
}
