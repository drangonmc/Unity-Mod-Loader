package qa.unity43;
import java.util.*;
public final class HudTrace {
    private static boolean enabled; private static int depth;
    private static final List<String> frame=new ArrayList<>();
    private static List<String> last=List.of();
    public static int assigned,effectX,effectWidth,effectDraws,effectPre;
    public static boolean measureEffects,vetoEffects;
    public static void begin(){if(enabled && depth++==0)frame.clear();}
    public static void mark(String label){if(enabled)frame.add(label);}
    public static void end(){if(enabled && --depth==0)last=List.copyOf(frame);}
    public static void start(){frame.clear();last=List.of();depth=0;enabled=true;}
    public static List<String> finish(){enabled=false;return last;}
}
