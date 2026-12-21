package qa.forge54;

import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.*;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

@Mod("forgefiles")
public final class ForgeFiles {
    public ForgeFiles(){
        var id=Identifier.parse("forgefiles:font_item");
        Registry.register(BuiltInRegistries.ITEM,id,new FontItem(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id))));
        RegisterCommandsEvent.BUS.addListener(event->event.getDispatcher().register(Commands.literal("u54files").requires(s->s.getEntity()==null).executes(ctx->{
            var type=new ExistingFileHelper.ResourceType(PackType.SERVER_DATA,".txt","probe");
            var id1=Identifier.parse("witness:sample");
            var generated=Identifier.parse("witness:pending");
            var helper=new ExistingFileHelper(List.of(Path.of("directory-pack"),Path.of("file-pack.zip")),Set.of("forgefiles"),null,null);
            try{
                if(!helper.exists(id1,type) || helper.exists(generated,type))throw new AssertionError("resource lookup");
                try(var reader=helper.getResource(id1,PackType.SERVER_DATA,".txt","probe").openAsReader()){
                    if(!reader.readLine().equals("zip"))throw new AssertionError("override order");
                }
                if(helper.getResourceStack(id1.withPath("probe/sample.txt"),PackType.SERVER_DATA).size()!=2)throw new AssertionError("resource stack");
                if(!helper.exists(Identifier.parse("forgefiles:probe/original.txt"),PackType.SERVER_DATA))throw new AssertionError("mod archive");
                helper.trackGenerated(generated,type);if(!helper.exists(generated,type))throw new AssertionError("generated resource");
            }catch(IOException error){throw new IllegalStateException(error);}
            finally{if((Object)helper instanceof AutoCloseable closeable)try{closeable.close();}catch(Exception failure){throw new IllegalStateException(failure);}}
            if(ModList.applyForEachModContainer(c->c.getModId()).noneMatch("forgefiles"::equals))throw new AssertionError("container view");
            System.out.println("U54 FORGE directory+zip+mod generated=true stack=2");return 1;
        })));
    }
    static final class FontItem extends Item {
        FontItem(Properties p){super(p);}
        public void initializeClient(Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> sink){sink.accept(new FontView());}
    }
    static final class FontView implements net.minecraftforge.client.extensions.common.IClientItemExtensions {
        boolean seen;
        public net.minecraft.client.gui.Font getFont(ItemStack stack,FontContext ctx){
            if(ctx==FontContext.SELECTED_ITEM_NAME && !seen){seen=true;System.out.println("U54 FORGE selected-item font");}
            return net.minecraft.client.Minecraft.getInstance().font;
        }
    }
}
