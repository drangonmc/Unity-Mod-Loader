package mc.unity.bootstrap;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

/** Read-only inventory and a bounded excerpt of Unity diagnostics. Does not load candidate JAR classes. */
public final class Diagnostics {
    private Diagnostics(){}
    private static final Pattern SYMBOL=Pattern.compile("(Unsupported platform (?:type|member): [A-Za-z0-9_$/;().<>\\[\\]-]+|Missing (?:optional )?(?:API|dependency) [A-Za-z0-9_.:/-]+)");
    public static void failure(Path dir,Throwable cause){
        var messages=new LinkedHashSet<String>();
        for(Throwable ex=cause;ex!=null;ex=ex.getCause()){
            var matcher=SYMBOL.matcher(Objects.toString(ex.getMessage(),""));
            while(matcher.find() && messages.size()<30)messages.add(matcher.group());
        }
        if(messages.isEmpty()){
            for(Throwable ex=cause;ex!=null && messages.size()<8;ex=ex.getCause())
                messages.add(ex.getClass().getSimpleName()+": "+Objects.toString(ex.getMessage(),""));
        }
        try{Path out=dir.resolve("unity-data/last-load-errors.txt");Files.createDirectories(out.getParent());Files.write(out,messages,StandardCharsets.UTF_8);}
        catch(IOException ignored){}
    }
    public static Path write(Path game,Collection<String> liveMods,Collection<String> livePlugins)throws IOException{
        var lines=new ArrayList<String>();
        lines.add("Unity "+Main.VERSION+" build "+Main.buildId()+" | Minecraft 26.2 | Java "+Runtime.version());
        if(liveMods!=null)lines.add("Loaded mods: "+String.join(", ",liveMods));
        if(livePlugins!=null)lines.add("Enabled plugins: "+String.join(", ",livePlugins));
        inspect(lines,game.resolve("mods"),false);
        var primary=Path.of(System.getProperty("mc.unity.pluginsDir",game.resolve("plugins").toString())).toAbsolutePath().normalize();
        inspect(lines,primary,true);
        var old=game.resolve("plugins").toAbsolutePath().normalize();
        if(!old.equals(primary))inspect(lines,old,true);
        var notices=new LinkedHashSet<String>();var log=game.resolve("logs/latest.log");
        if(Files.isRegularFile(log))try(var reader=Files.newBufferedReader(log,StandardCharsets.UTF_8)){
            for(String s;(s=reader.readLine())!=null && notices.size()<30;){
                if(s.contains("[CHAT]") || s.contains("<") && !s.contains("Unsupported platform"))continue;
                var m=SYMBOL.matcher(s);if(m.find())notices.add(m.group());
            }
        }
        var last=game.resolve("unity-data/last-load-errors.txt");
        if(Files.isRegularFile(last))try(var reader=Files.newBufferedReader(last,StandardCharsets.UTF_8)){
            lines.add("Last recorded startup failure:");
            for(int i=0;i<30;i++){String value=reader.readLine();if(value==null)break;
                if(SYMBOL.matcher(value).matches() || value.matches("Startup exception: [A-Za-z0-9_.$]+"))lines.add(value);}
        }
        lines.add("Compatibility messages from latest.log: "+notices.size());lines.addAll(notices);
        var out=game.toAbsolutePath().normalize().resolve("unity-diagnostics.txt");
        Files.createDirectories(out.getParent());var tmp=Files.createTempFile(out.getParent(),"unity-diagnostic-",".tmp");
        try{
            Files.write(tmp,lines,StandardCharsets.UTF_8);
            try{Files.move(tmp,out,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException ex){Files.move(tmp,out,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(tmp);}
        return out;
    }
    private static void inspect(List<String> lines,Path dir,boolean plugins)throws IOException{
        if(!Files.isDirectory(dir))return;
        try(var paths=Files.list(dir)){
            for(var path:paths.filter(Files::isRegularFile).filter(p->p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")).sorted().toList()){
                var kinds=new ArrayList<String>();
                try(var jar=new JarFile(path.toFile(),false)){
                    if(plugins){if(jar.getEntry("paper-plugin.yml")!=null)kinds.add("paper");if(jar.getEntry("plugin.yml")!=null)kinds.add("bukkit");}
                    else {if(jar.getEntry("fabric.mod.json")!=null)kinds.add("fabric");if(jar.getEntry("META-INF/mods.toml")!=null)kinds.add("forge");if(jar.getEntry("META-INF/neoforge.mods.toml")!=null)kinds.add("neoforge");}
                }catch(IOException unreadable){kinds.add("unreadable");}
                lines.add("Installed ["+(kinds.isEmpty()?"unknown":String.join("+",kinds))+"] "+path.getFileName().toString().replaceAll("[\\p{Cntrl}]","?"));
            }
        }
    }
}
