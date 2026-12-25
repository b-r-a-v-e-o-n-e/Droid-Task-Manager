package org.widelogic.droidtask;
public class RootShellTest {
 public static void main(String[] args){
  var ok=RootShell.run("success",3);if(!ok.ok()||!ok.text().trim().equals("0"))throw new AssertionError("root output");
  var bad=RootShell.run("failure",3);if(bad.code()!=7||!bad.text().contains("denied"))throw new AssertionError("exit status/stderr");
  var slow=RootShell.run("slow",1);if(slow.code()!=-1||!slow.text().contains("timed out"))throw new AssertionError("timeout");
  System.out.println("PASS: 3 subprocess assertions (mock su, not real root)");
 }
}
