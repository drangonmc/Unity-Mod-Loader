package qa.unity52.preview;
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.*;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@Mod("unity52preview")
public class Preview {
    public abstract static class Base extends Level {
        protected Base(ServerLevel w){super((WritableLevelData)w.getLevelData(),w.dimension(),w.registryAccess(),w.dimensionTypeRegistration(),false,false,0L,64);}
        public Collection<EnderDragonPart> dragonParts(){return List.of();}
        @SuppressWarnings("unchecked")
        protected LevelEntityGetter<Entity> getEntities(){
            return (LevelEntityGetter<Entity>)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{LevelEntityGetter.class},(p,m,a)->{
                if(m.getName().equals("get") && m.getReturnType()==void.class)return null;
                throw new UnsupportedOperationException(m.toString());
            });
        }
    }
    // This fixture deliberately extends vanilla Level directly. Unused abstract methods fail
    // explicitly, so the test can detect a new dependency in the query paths it exercises.
    static Base create(ServerLevel world)throws Throwable{
        var name=ClassDesc.of("qa.unity52.preview.TestView");var methods=new LinkedHashMap<String,Method>();
        for(Class<?> type=Base.class;type!=null;type=type.getSuperclass())for(var m:type.getDeclaredMethods()){
            if(Modifier.isProtected(m.getModifiers())||Modifier.isPublic(m.getModifiers()))methods.putIfAbsent(m.getName()+m.toGenericString().substring(m.toGenericString().indexOf('(')),m);
        }
        var all=new ArrayList<>(Arrays.asList(Base.class.getMethods()));
        methods.values().stream().filter(m->Modifier.isProtected(m.getModifiers())).forEach(all::add);
        var seen=new HashSet<String>();
        var ctor=MethodTypeDesc.ofDescriptor("(Lnet/minecraft/server/level/ServerLevel;)V");
        var bytes=ClassFile.of().build(name,b->{
            var base=Base.class.describeConstable().orElseThrow();b.withSuperclass(base);
            b.withMethodBody("<init>",ctor,ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1).invokespecial(base,"<init>",ctor).return_());
            for(var m:all)if(Modifier.isAbstract(m.getModifiers())){
                var d=MethodType.methodType(m.getReturnType(),m.getParameterTypes()).describeConstable().orElseThrow();
                if(m.getName().equals("getEntities") && m.getParameterCount()==0 || !seen.add(m.getName()+d.descriptorString()))continue;
                b.withMethodBody(m.getName(),d,ClassFile.ACC_PUBLIC,c->c.new_(ClassDesc.of("java.lang.UnsupportedOperationException")).dup().invokespecial(
                    ClassDesc.of("java.lang.UnsupportedOperationException"),"<init>",MethodTypeDesc.of(ConstantDescs.CD_void)).athrow());
            }
        });
        var lookup=MethodHandles.lookup().defineHiddenClass(bytes,true,MethodHandles.Lookup.ClassOption.NESTMATE);
        return (Base)lookup.findConstructor(lookup.lookupClass(),MethodType.methodType(void.class,ServerLevel.class)).invoke(world);
    }
    public Preview(){NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class,e->e.getDispatcher().register(Commands.literal("unity52preview").requires(s->s.getEntity()==null).executes(c->{
        try{
            var world=create(c.getSource().getLevel());var bounds=new AABB(0,0,0,5,5,5);
            EntityTypeTest<Entity,Entity> typed=EntityTypeTest.forClass(Entity.class);
            var impl=Class.forName("mc.unity.adapter.common.OptionalLinkage");var resource=impl.getDeclaredField("clientResources");resource.setAccessible(true);
            if(world instanceof mc.unity.adapter.neoforge.Multipart.Index || !world.getEntities((Entity)null,bounds,t->true).isEmpty() ||
                !world.getEntities(typed,bounds,t->true).isEmpty() || world.hasEntities(typed,bounds,t->true) ||
                mc.unity.adapter.neoforge.Multipart.byId(null,world,1)!=null || resource.get(null)!=null)throw new AssertionError("Preview or lifecycle");
            System.out.println("U52 PREVIEW vanilla-only level queries empty; ABI resource closure released");return 1;
        }catch(Throwable failure){throw new IllegalStateException(failure);}
    })));}
}
