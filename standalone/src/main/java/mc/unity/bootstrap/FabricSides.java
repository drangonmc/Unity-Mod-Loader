package mc.unity.bootstrap;
import java.lang.classfile.*;
import java.lang.classfile.constantpool.Utf8Entry;
import java.util.*;
/** Apply the member-level physical-side contract before the JVM verifier resolves method bodies. */
public final class FabricSides {
    private static final String ENV="Lnet/fabricmc/api/Environment;";
    private static final byte[] MARKER=ENV.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static boolean marked(byte[] data){
        int limit=data.length-MARKER.length;
        for(int i=0;i<=limit;i++)if(data[i]==MARKER[0] && java.util.Arrays.equals(data,i,i+MARKER.length,MARKER,0,MARKER.length))return true;
        return false;
    }
    private static boolean outside(AttributedElement node,boolean client){
        var annotations=new ArrayList<Annotation>();
        node.findAttribute(Attributes.runtimeInvisibleAnnotations()).ifPresent(a->annotations.addAll(a.annotations()));
        node.findAttribute(Attributes.runtimeVisibleAnnotations()).ifPresent(a->annotations.addAll(a.annotations()));
        for(var a:annotations)if(a.className().equalsString(ENV))
            for(var e:a.elements())if(e.name().equalsString("value") && e.value() instanceof AnnotationValue.OfEnum value)
                return !value.constantName().equalsString(client?"CLIENT":"SERVER");
        return false;
    }
    public static byte[] members(byte[] data,boolean client,ClassLoader domain){
        if(!marked(data))return data;
        var cf=ClassFile.of();var model=cf.parse(data);
        boolean annotated=false;
        for(var entry:model.constantPool())if(entry instanceof Utf8Entry u && u.equalsString(ENV)){annotated=true;break;}
        if(!annotated || model.methods().stream().noneMatch(m->outside(m,client))&&model.fields().stream().noneMatch(f->outside(f,client)))return data;
        return ClassFile.of(ClassFile.ConstantPoolSharingOption.NEW_POOL,ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.ofResourceParsing(domain).cached())).transformClass(model,(b,e)->{
            if(e instanceof MethodModel m&&outside(m,client) || e instanceof FieldModel f&&outside(f,client))return;
            b.with(e);
        });
    }
    private FabricSides(){}
}
