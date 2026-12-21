package mc.unity.plugins;
import java.lang.ref.WeakReference;
import java.nio.file.Path;
public class DetachedCheck {
    public static void main(String[] args){
        int code=1;
        try {
            boolean legacy=args[1].equals("baseline");
            var file=PluginFile.read(Path.of(args[0]));Class<?> type;Thread timer;
            try(var loader=new PluginFile.Loader(file,new Host())){
                type=loader.loadClass("qa.resources.Detached");
                type.getMethod("start").invoke(null);
                var control=new WeakReference<>(new Object());
                for(int i=0;i<16;i++){System.gc();Thread.sleep(30);}
                if(control.get()!=null)throw new AssertionError("no observed GC");
                boolean timerRetained=((WeakReference<?>)type.getField("timerRef").get(null)).get()!=null;
                boolean poolRetained=((WeakReference<?>)type.getField("poolRef").get(null)).get()!=null;
                System.out.println("timerRetained="+timerRetained+" poolRetained="+poolRetained);
                timer=Thread.getAllStackTraces().keySet().stream().filter(t->t.getName().equals("forgotten-resource-timer") && t.isAlive()).findFirst().orElseThrow();
                if(timerRetained==legacy || poolRetained==legacy)throw new AssertionError("unexpected retention");
            }
            var thread=(Thread)type.getField("worker").get(null);thread.join(800);
            timer.join(1500);
            boolean timerAlive=timer.isAlive();
            System.out.println("closed timerAlive="+timerAlive+" poolWorkerAlive="+thread.isAlive());
            if(timerAlive!=legacy || thread.isAlive()!=legacy)throw new AssertionError("unexpected shutdown state");
            code=0;
        } catch(Throwable failure){failure.printStackTrace();}
        // This isolated comparison deliberately runs the leaking historical build as a negative control.
        System.exit(code);
    }
}
