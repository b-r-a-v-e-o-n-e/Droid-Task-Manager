import java.nio.file.*;
import java.util.*;
import javax.tools.*;
import com.sun.source.util.JavacTask;
public class SourceSyntax {
 public static void main(String[] args) throws Exception {
  var c=ToolProvider.getSystemJavaCompiler(); var d=new DiagnosticCollector<JavaFileObject>();
  try(var fm=c.getStandardFileManager(d,null,null);var files=Files.walk(Path.of(args[0]))) {
   var paths=files.filter(p->p.toString().endsWith(".java")).toList();
   var task=(JavacTask)c.getTask(null,fm,d,List.of("--release","17","-proc:none"),null,fm.getJavaFileObjectsFromPaths(paths));
   for(var unit:task.parse()){};
   for(var diag:d.getDiagnostics())if(diag.getKind()==Diagnostic.Kind.ERROR)throw new AssertionError(diag.toString());
   System.out.println("PASS: Java syntax parsed for "+paths.size()+" app source files (not Android type checking)");
  }
 }
}
