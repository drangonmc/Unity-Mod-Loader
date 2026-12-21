package mc.unity.bootstrap;

import com.mojang.serialization.Codec;
import java.lang.classfile.ClassFile;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.invoke.MethodHandles;
import java.util.ArrayList;
import java.util.concurrent.*;
import mc.unity.adapter.forge.AttachedCapabilities;
import mc.unity.core.Attachments;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.*;
import static java.lang.constant.ConstantDescs.*;

public final class TransferAttachments {
    private static final class Record implements Attachments.Serialized {
        CompoundTag vanilla;
        CompoundTag caps;
        public CompoundTag unity$raw(){return vanilla;}
        public void unity$raw(CompoundTag value){vanilla=value;}
        public CompoundTag unity$rawCaps(){return caps;}
        public void unity$rawCaps(CompoundTag value){caps=value;}
    }
    private static final class CapabilityOwner implements AttachedCapabilities.Owner {
        private volatile AttachedCapabilities state;
        public AttachedCapabilities unity$getCaps(){return state;}
        public void unity$setCaps(AttachedCapabilities next){state=next;}
    }
    private static Attachments.Owner owner() throws ReflectiveOperationException {
        var type=ClassDesc.of("mc.unity.bootstrap.TestHolder");
        var data=ClassDesc.of("mc.unity.core.Attachments");
        var bytes=ClassFile.of().build(type,b->{
            b.withFlags(ClassFile.ACC_PUBLIC | ClassFile.ACC_FINAL);
            b.withInterfaceSymbols(ClassDesc.of("mc.unity.core.Attachments$Owner"));
            b.withMethodBody("<init>",MethodTypeDesc.of(CD_void),ClassFile.ACC_PUBLIC,
                c->c.aload(0).invokespecial(CD_Object,"<init>",MethodTypeDesc.of(CD_void)).return_());
            LazyHolder.add(b,type,"unity$attachments",data,data,true);
        });
        return (Attachments.Owner) MethodHandles.lookup().defineHiddenClass(bytes,true).lookupClass().getConstructor().newInstance();
    }
    private static void require(boolean value){if(!value)throw new AssertionError();}

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var owner=owner();
        var destination=owner();
        require(owner.unity$attachments(false)==null);
        var key=new Attachments.Key<Integer>(){
            public Identifier id(){return Identifier.parse("checks:bound");}
            public Codec<Integer> codec(){return null;}
            public Codec<Integer> codec(Attachments.Owner seen){
                require(seen==owner || seen==destination);
                return Codec.INT;
            }
        };
        Attachments.register(key);
        var start=new CountDownLatch(1);
        var tasks=new ArrayList<Future<Attachments>>();
        try(var executor=Executors.newVirtualThreadPerTaskExecutor()){
            for(int i=0;i<32;i++){
                int number=i;
                tasks.add(executor.submit(()->{
                    start.await();
                    var data=owner.unity$attachments(true);
                    for(int j=0;j<200;j++){
                        if(number%4==0)Attachments.set(owner,key,number*200+j);
                        else if(number%4==1)Attachments.find(owner,key);
                        else if(number%4==2)Attachments.presentKeys(owner);
                        else Attachments.save(owner,TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING));
                    }
                    return data;
                }));
            }
            start.countDown();
            for(var task:tasks)require(task.get(20,TimeUnit.SECONDS)==owner.unity$attachments(false));
        }
        Attachments.set(owner,key,31415);
        var lookup=HolderLookup.Provider.create(java.util.stream.Stream.empty());
        var output=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,lookup);
        Attachments.save(owner,output);
        var raw=output.buildResult();
        var forge=new CompoundTag();
        forge.putString("missingmod:payload","retained");
        raw.put("ForgeCaps",forge);
        var record=new Record();
        Attachments.parsed(record,raw);
        raw.remove("ForgeCaps");
        var rebuilt=new CompoundTag();
        Attachments.written(rebuilt,record);
        require(rebuilt.getCompoundOrEmpty("ForgeCaps").equals(forge));
        Attachments.load(destination,TagValueInput.create(ProblemReporter.DISCARDING,lookup,rebuilt));
        require(Attachments.find(destination,key)==31415);
        var provider=new CapabilityOwner();
        AttachedCapabilities.read(provider,lookup,forge);
        forge.remove("missingmod:payload");
        require("retained".equals(AttachedCapabilities.write(provider,lookup).getStringOr("missingmod:payload","")));
        System.out.println("PASS attachment concurrent=6400 bound=31415 unknownCaps=retained");
    }
}
