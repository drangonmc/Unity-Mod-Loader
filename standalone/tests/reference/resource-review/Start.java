package witness.target;
public class Start {
    public static void launch(String id){
        if(Start.class.getResource("mark.txt")==null)throw new AssertionError("module resource");
        System.out.println("LANG CONSTRUCT "+id+" "+Start.class.getModule().getName());
    }
}
