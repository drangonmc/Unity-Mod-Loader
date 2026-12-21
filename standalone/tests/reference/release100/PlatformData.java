package qa.release100;

import java.util.*;
import com.mojang.serialization.Codec;
import com.electronwill.nightconfig.toml.TomlParser;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.*;
import net.neoforged.api.distmarker.Dist;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.neoforged.neoforge.attachment.*;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforgespi.language.*;
import net.neoforged.neoforgespi.locating.ForgeFeature;

public final class PlatformData {
    static int checks;
    static void require(boolean value){if(!value)throw new AssertionError("check "+checks);checks++;}
    private static void metadata(){
        var doc=new TomlParser().parse("""
            modLoader="javafml"
            loaderVersion="[1,)"
            logoBlur=false
            showAsResourcePack=true
            services=["one","two"]
            [properties]
            fileKey="file"
            [modproperties.observer]
            custom="property"
            [features.observer]
            javaVersion="[25,)"
            [[dependencies.observer]]
            modId="a"
            type="optional"
            versionRange="[2,4)"
            ordering="AFTER"
            side="CLIENT"
            [[dependencies.observer]]
            modId="b"
            type="discouraged"
            reason="older"
            [[dependencies.observer]]
            modId="c"
            type="incompatible"
            [[dependencies.observer]]
            modId="d"
            mandatory=false
            [[dependencies.observer]]
            modId="e"
            """);
        var mod=new net.neoforged.fml.ModContainer("observer",null).getModInfo();
        net.minecraftforge.fml.ModList.document("observer",doc);
        var info=new IModFileInfo(){
            public List<IModInfo> getMods(){return List.of(mod);}
            public String getLicense(){return "test";}
            public String versionString(){return "1";}
            public net.neoforged.neoforgespi.locating.IModFile getFile(){throw new AssertionError();}
        };
        var deps=mod.getDependencies();var first=deps.getFirst();
        require(deps.stream().map(d->d.getType().name()).toList().equals(List.of("OPTIONAL","DISCOURAGED","INCOMPATIBLE","OPTIONAL","REQUIRED")));
        require(first.getOwner()==mod && first.getOrdering()==IModInfo.Ordering.AFTER && first.getSide()==IModInfo.DependencySide.CLIENT);
        require(!first.getSide().isContained(Dist.DEDICATED_SERVER) && first.getSide().isContained(Dist.CLIENT));
        require(first.getVersionRange().containsVersion(new org.apache.maven.artifact.versioning.DefaultArtifactVersion("3.5")));
        require(!first.getVersionRange().containsVersion(new org.apache.maven.artifact.versioning.DefaultArtifactVersion("4")));
        require(deps.get(1).getReason().orElseThrow().equals("older") && deps.get(4).getVersionRange()==IModInfo.UNBOUNDED);
        require(!mod.getLogoBlur() && mod.getModProperties().get("custom").equals("property"));
        require(ForgeFeature.testFeature(Dist.DEDICATED_SERVER,mod.getForgeFeatures().getFirst()));
        require(info.requiredLanguageLoaders().getFirst().languageName().equals("javafml"));
        require(info.showAsResourcePack() && !info.showAsDataPack() && info.usesServices().equals(List.of("one","two")));
        require(info.getFileProperties().get("fileKey").equals("file"));
        require(info.getConfig().getConfigList("dependencies","observer").get(1).getConfigElement("reason").orElseThrow().equals("older"));
        net.minecraftforge.fml.ModList.clear();
        require(mod.getDependencies().isEmpty());
    }
    private static final class Owner extends AttachmentHolder {
        int syncs;
        @Override public void syncData(AttachmentType<?> key){syncs++;}
    }
    private static void attachment(){
        var owner=new Owner();
        var a=new AttachmentHolder.AsField(owner);
        var b=new AttachmentHolder.AsField(owner);
        var lookup=HolderLookup.Provider.create(java.util.stream.Stream.empty());
        var value=AttachmentType.<Integer>builder(holder->{require(holder==owner);return 4;})
            .serialize(Codec.INT.fieldOf("n"),n->n>0).build();
        var custom=AttachmentType.<String>builder(()->"none").serialize(new IAttachmentSerializer<String>(){
            public boolean write(String s,ValueOutput tag){tag.putString("v",s);return !s.equals("skip");}
            public String read(IAttachmentHolder h,ValueInput input){require(h==owner);return input.getStringOr("v","absent");}
        }).build();
        var registry=NeoForgeRegistries.ATTACHMENT_TYPES;
        Registry.register(registry,Identifier.parse("check:n"),value);
        Registry.register(registry,Identifier.parse("check:custom"),custom);
        ((MappedRegistry<?>)registry).bindAllTagsToEmpty();
        registry.freeze();
        require(!a.hasAttachments() && a.getData(value)==4 && a.hasData(value));
        require(a.setData(value,26)==4 && a.setData(custom,"hello")==null && owner.syncs==3);
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,lookup);
        a.serializeAttachments(out);
        b.deserializeInternal(lookup,TagValueInput.create(ProblemReporter.DISCARDING,lookup,out.buildResult()));
        require(b.getData(value)==26 && b.getData(custom).equals("hello") && owner.syncs==3);
        b.setData(value,0);b.setData(custom,"skip");
        var skipped=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,lookup);
        b.serializeAttachments(skipped);
        require(skipped.buildResult().isEmpty());
        require(b.removeData(value)==0 && !b.hasData(value) && a.getData(value)==26);
        try{AttachmentType.builder(()->0).copyOnDeath();throw new AssertionError("copy without serializer");}
        catch(IllegalStateException expected){require(true);}
    }
    private static final class Provider extends CapabilityProvider<Provider> {
        int calls,invalidations;
        private final Capability<String> key=CapabilityManager.get(new CapabilityToken<String>(){});
        Provider(){super(true);gatherCapabilities();}
        protected boolean shouldFireAttachCapabilitiesEvent(){return true;}
        protected AttachCapabilitiesEvent fireAttachCapabilitiesEvent(Provider p){
            require(p==this);
            calls++;
            var event=new AttachCapabilitiesEvent(this){};
            event.addCapability(Identifier.parse("check:isolated"),new ICapabilityProvider(){
                public <T> LazyOptional<T> getCapability(Capability<T> type,Direction side){
                    return type==key && side==Direction.NORTH?LazyOptional.of(()->"probe").cast():LazyOptional.empty();
                }
            });
            event.addListener(()->invalidations++);
            return event;
        }
    }
    private static void capability(){
        Provider p=new Provider();
        require(p.calls==0);
        require(!p.getCapability(p.key,Direction.DOWN).isPresent());
        require(p.getCapability(p.key,Direction.NORTH).orElseThrow(AssertionError::new).equals("probe") && p.calls==1);
        p.invalidateCaps();
        require(!p.getCapability(p.key,Direction.NORTH).isPresent() && p.invalidations==1);
        p.reviveCaps();
        require(p.getCapability(p.key,Direction.NORTH).isPresent() && p.calls==1);
    }
    public static void main(String[] args){
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        metadata();attachment();capability();
        System.out.println("PASS metadata and attachment checks="+checks+" dependencies=5 fieldRoundTrip=26 skipped=2 lazy=1 invalidated=1 revived=true");
    }
}
