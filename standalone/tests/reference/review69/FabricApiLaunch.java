package qa.fabric69;

import java.io.File;
import java.lang.reflect.*;
import java.net.URL;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import net.fabricmc.loader.impl.game.minecraft.MinecraftGameProvider;
import net.fabricmc.loader.impl.util.Arguments;

/** Calls upstream provider or Unity's real per-game class loader, using synthetic arguments only. */
public final class FabricApiLaunch {
    private static final List<String> tests=new ArrayList<>();
    private static void check(String name,boolean ok){
        if(!ok)throw new AssertionError(name);
        tests.add(name);
    }
    private static String[] arguments(){
        var args=new ArrayList<>(List.of("--version","26.2","--width","960"));
        for(String key:List.of("accessToken","CLIENTId","profileProperties","proxyPass","proxyUser","username","userProperties","uuid","xuid")){
            args.add("--"+key);
            args.add("synthetic-"+key);
        }
        args.add("nogui");
        return args.toArray(String[]::new);
    }

    private static void compare(String side, java.util.function.Function<Boolean,String[]> access){
        check(side+"-raw",Arrays.equals(arguments(),access.apply(false)));
        check(side+"-sanitized",Arrays.equals(new String[]{"--version","26.2","--width","960","nogui"},access.apply(true)));
        access.apply(false)[0]="mutated";
        check(side+"-defensive-copy",Arrays.equals(arguments(),access.apply(false)));
    }

    private static void official(String side)throws Exception{
        var provider=new MinecraftGameProvider();
        Arguments options=new Arguments();
        options.parse(arguments());
        Field field=MinecraftGameProvider.class.getDeclaredField("arguments");
        field.setAccessible(true);
        field.set(provider,options);
        compare(side,provider::getLaunchArguments);
    }

    private static void unity(String side,Path vanilla,boolean inline)throws Exception{
        String[] launch=inline?new String[]{"--width","960","--AccessToken=fixture","--uuid","fixture"}:arguments();
        var paths=System.getProperty("java.class.path").split(Pattern.quote(File.pathSeparator));
        var urls=new URL[paths.length];
        for(int i=0;i<paths.length;i++)urls[i]=Path.of(paths[i]).toUri().toURL();
        var type=Class.forName("mc.unity.bootstrap.GameLoader");
        var ctor=type.getDeclaredConstructor(URL[].class,Path.class,String[].class);
        ctor.setAccessible(true);
        try(var cl=(java.net.URLClassLoader)ctor.newInstance(urls,vanilla,launch)){
            launch[0]="mutated";
            Class<?> view=cl.loadClass("mc.unity.adapter.fabric.LoaderView");
            view.getMethod("bootstrap",Path.class,boolean.class,Collection.class).invoke(null,Path.of("."),side.equals("client"),List.of());
            Object instance=view.getField("INSTANCE").get(null);
            Method read=view.getMethod("getLaunchArguments",boolean.class);
            if(inline){
                check("inline-sanitized",Arrays.equals((String[])read.invoke(instance,true),new String[]{"--width","960"}));
                return;
            }
            compare(side,sanitize->{
                try{return (String[])read.invoke(instance,sanitize);}
                catch(ReflectiveOperationException ex){throw new RuntimeException(ex);}
            });
            for(String key:List.of("fabric-screen-api-v1","fabric-rendering-v1","fabric-model-loading-api-v1")){
                boolean client=side.equals("client");
                boolean present=((Optional<?>)view.getMethod("getModContainer",String.class).invoke(instance,key)).isPresent();
                check(side+"-module-"+key,present==client && view.getMethod("isModLoaded",String.class).invoke(instance,key).equals(client));
            }
            check(side+"-early-instance",view.getMethod("getGameInstance").invoke(instance)==null &&
                !((Boolean)type.getMethod("alreadyDefined",String.class).invoke(cl,"net.minecraft.client.Minecraft")));
            ((AutoCloseable)instance).close();
            check(side+"-cleanup",((String[])read.invoke(instance,false)).length==0);
        }
    }
    public static void main(String[] args)throws Exception{
        for(String side:List.of("server","client")){
            if(args[0].equals("official"))official(side);
            else unity(side,Path.of(args[1]),false);
        }
        if(!args[0].equals("official"))unity("client",Path.of(args[1]),true);
        System.out.println("FABRIC_PARITY "+String.join(",",tests));
    }
}
