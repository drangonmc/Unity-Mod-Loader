package mc.unity.adapter.common;

import java.io.*;
import java.lang.classfile.ClassModel;
import java.lang.classfile.ClassFile;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Defer only executable links skipped along a normal return path. Headers, handlers and unconditional uses stay strict. */
public final class OptionalLinkage {
    private record Key(String jar,String name) {}
    private static final Map<Key,Set<String>> plans=new ConcurrentHashMap<>();
    private static final Set<Key> transformed=ConcurrentHashMap.newKeySet();
    private static final Set<Key> earlyCandidates=ConcurrentHashMap.newKeySet();
    private static volatile boolean scanned;
    private static final String TYPE="Unsupported platform type: ", MEMBER="Unsupported platform member: ";
    private static final boolean STRICT = switch (System.getProperty("mc.unity.abi","conditional")) {
        case "strict" -> true; case "conditional" -> false;
        default -> throw new IllegalArgumentException("mc.unity.abi must be strict or conditional");
    };
    public static void check(String jar,ClassModel model,byte[] bytes,PlatformAbi abi) throws IOException {
        check(jar,model,bytes,abi,reason->false);
    }
    public static void check(String jar,ClassModel model,byte[] bytes,PlatformAbi abi,
                             java.util.function.Predicate<String> dormant) throws IOException {
        var missing=new LinkedHashSet<String>();
        abi.verify(model, reason->{if(!dormant.test(reason))missing.add(reason);return true;});
        if(missing.isEmpty())return;
        if(STRICT)throw new IOException(missing.iterator().next());
        abi.headers(model,dormant);
        var source=clientResources;
        if(source!=null && !Collections.disjoint(missing,inactive)){
            // Only defer calls to actual members in the selected client SDK.
            var clientErrors=new ArrayList<String>();
            new PlatformAbi(source).verify(model,reason->{
                if(reason.startsWith(MEMBER)){
                    int end=reason.indexOf('.',MEMBER.length());
                    if(end>0 && inactive.contains(TYPE+reason.substring(MEMBER.length(),end)))clientErrors.add(reason);
                }
                return true;
            });
            if(!clientErrors.isEmpty())throw new IOException(clientErrors.getFirst());
        }
        var node=new ClassNode();
        new ClassReader(bytes).accept(node,0);
        var found=new HashSet<String>();
        for(var method:node.methods) {
            for(var handler:method.tryCatchBlocks) if(missing.contains(TYPE+handler.type))throw new IOException(TYPE+handler.type);
            var code=method.instructions.toArray();
            var sites = new BitSet(code.length);
            var reasons = new LinkedHashSet<String>();
            for (int i=0;i<code.length;i++) {
                if (code[i] instanceof FrameNode frame) {
                    for (var values : Arrays.asList(frame.local,frame.stack)) if (values != null)
                        for (var value : values) if (value instanceof String name) {
                            var types = new HashSet<String>();
                            types.add(TYPE + name);
                            descriptor(types,name);
                            types.retainAll(missing);
                            if (!types.isEmpty()) throw new IOException("Unsupported verification frame in " +
                                node.name + "." + method.name + ": " + String.join(", ", types));
                        }
                }
                var uses = references(code[i],missing);
                if (!uses.isEmpty()) { sites.set(i); reasons.addAll(uses); }
            }
            if (sites.isEmpty()) continue;
            var positions = new IdentityHashMap<AbstractInsnNode,Integer>();
            for (int i=0;i<code.length;i++) positions.put(code[i],i);
            if ((method.name.startsWith("<") || !inactive.containsAll(reasons)) && !canReturnWithout(code,positions,sites))
                throw new IOException(node.name+"."+method.name+" has no normal return without "+String.join(", ",reasons));
            found.addAll(reasons);
        }
        if(!found.containsAll(missing)) {missing.removeAll(found);throw new IOException(missing.iterator().next());}
        plans.put(new Key(jar,node.name), Set.copyOf(found));
    }
    /** A normal path must return without using this symbol anywhere in this method. */
    private static boolean canReturnWithout(AbstractInsnNode[] code,Map<AbstractInsnNode,Integer> positions,BitSet sites) {
        var pending=new ArrayDeque<Integer>();pending.add(0);
        var visited=new BitSet(code.length);
        while(!pending.isEmpty()) {
            int pos=pending.removeFirst();
            if(pos>=code.length || visited.get(pos) || sites.get(pos))continue;
            visited.set(pos);
            var ins=code[pos];int op=ins.getOpcode();
            if(op>=Opcodes.IRETURN && op<=Opcodes.RETURN)return true;
            if(op==Opcodes.ATHROW || op==Opcodes.RET || op==Opcodes.JSR)continue;
            for(var target:targets(ins))pending.add(positions.get(target));
            if(op!=Opcodes.GOTO && op!=Opcodes.TABLESWITCH && op!=Opcodes.LOOKUPSWITCH) pending.add(pos+1);
        }
        return false;
    }
    private static List<LabelNode> targets(AbstractInsnNode ins) {
        if(ins instanceof JumpInsnNode j)return List.of(j.label);
        if(ins instanceof TableSwitchInsnNode s){var t=new ArrayList<>(s.labels);t.add(s.dflt);return t;}
        if(ins instanceof LookupSwitchInsnNode s){var t=new ArrayList<>(s.labels);t.add(s.dflt);return t;}
        return List.of();
    }
    private static Set<String> references(AbstractInsnNode ins,Set<String> missing) {
        var refs=new LinkedHashSet<String>();
        if(ins instanceof FieldInsnNode f) member(refs,f.owner,f.name,f.desc);
        if(ins instanceof MethodInsnNode m) member(refs,m.owner,m.name,m.desc);
        if(ins instanceof TypeInsnNode t){refs.add(TYPE+t.desc);descriptor(refs,t.desc);}
        if(ins instanceof MultiANewArrayInsnNode t)descriptor(refs,t.desc);
        if(ins instanceof LdcInsnNode l)constant(refs,l.cst);
        if(ins instanceof InvokeDynamicInsnNode d){descriptor(refs,d.desc);constant(refs,d.bsm);for(var v:d.bsmArgs)constant(refs,v);}
        refs.retainAll(missing);
        return refs;
    }
    private static void member(Set<String> refs,String owner,String name,String desc) {
        refs.add(TYPE+owner);refs.add(MEMBER+owner+"."+name+desc);descriptor(refs,desc);
    }
    private static void descriptor(Set<String> refs,String d) {
        for(int i=0;(i=d.indexOf('L',i))>=0;){int end=d.indexOf(';',++i);if(end<0)return;refs.add(TYPE+d.substring(i,end));i=end+1;}
    }
    private static void constant(Set<String> refs,Object v) {
        if(v instanceof org.objectweb.asm.Type t)descriptor(refs,t.getDescriptor());
        if(v instanceof Handle h)member(refs,h.getOwner(),h.getName(),h.getDesc());
        if(v instanceof ConstantDynamic d) {
            descriptor(refs,d.getDescriptor());constant(refs,d.getBootstrapMethod());
            for(int i=0;i<d.getBootstrapMethodArgumentCount();i++)constant(refs,d.getBootstrapMethodArgument(i));
        }
    }
    private static volatile Set<String> inactive=Set.of();
    private static volatile java.util.function.Function<String,InputStream> clientResources;
    public static BiFunction<String,byte[],byte[]> transformer(Set<String> entries,java.util.function.Function<String,InputStream> resources){
        var reasons=new HashSet<String>();
        for(String path:entries)reasons.add(TYPE+path.substring(0,path.length()-6));
        clientResources=resources;inactive=Set.copyOf(reasons);
        return transformer();
    }
    public static BiFunction<String,byte[],byte[]> transformer(){return OptionalLinkage::guard;}
    private static byte[] guard(String jar,byte[] bytes) {
        if(STRICT)return bytes;
        var reader=new ClassReader(bytes);
        var key=new Key(jar,reader.getClassName());
        if(!scanned && !plans.containsKey(key) && !earlyCandidates.contains(key)) {
            try {
                check(jar,ClassFile.of().parse(bytes),bytes,new PlatformAbi());
                // Publish the negative/positive result only after analysis. Concurrent first
                // loads may repeat the scan, but cannot observe an unfinished guard plan.
                earlyCandidates.add(key);
            }
            catch(IOException ignored){ /* Eager links are diagnosed by complete descriptor preflight. */ }
        }
        var missing=plans.get(key);
        if(missing==null)return bytes;
        var node=new ClassNode();
        reader.accept(node,ClassReader.EXPAND_FRAMES);
        for(var method:node.methods) {
            boolean dead=false,edited=false;
            for(var ins:method.instructions.toArray()) {
                if(ins instanceof FrameNode)dead=false;
                if(ins.getOpcode()<0)continue;
                if(dead){
                    method.instructions.remove(ins);
                    continue;
                }
                var uses=references(ins,missing);
                if(uses.isEmpty())continue;
                var guard=new InsnList();
                guard.add(new LdcInsnNode(jar+" "+node.name+"."+method.name+": "+String.join(", ",uses)));
                guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"mc/unity/adapter/common/OptionalLinkage",
                    "unavailable","(Ljava/lang/String;)Ljava/lang/LinkageError;",false));
                guard.add(new InsnNode(Opcodes.ATHROW));
                method.instructions.insertBefore(ins,guard);
                method.instructions.remove(ins);
                // All incoming edges in modern class files start at a stack-map frame.
                // Keep labels for live debug and exception ranges. Expanded frames stand
                // alone even if a compressed predecessor belonged to the removed tail.
                dead=(node.version & 0xffff)>=Opcodes.V1_7;
                edited=true;
            }
            if(edited){
                var offsets=new IdentityHashMap<LabelNode,Integer>();
                int pc=0;
                for(var ins:method.instructions) {
                    if(ins instanceof LabelNode label)offsets.put(label,pc);
                    if(ins.getOpcode()>=0)pc++;
                }
                final int size=pc;
                method.tryCatchBlocks.removeIf(block->offsets.get(block.start).equals(offsets.get(block.end)));
                if(method.localVariables!=null)
                    method.localVariables.removeIf(v->offsets.get(v.start).equals(offsets.get(v.end)));
                for(var ins:method.instructions.toArray())
                    if(ins instanceof LineNumberNode line && offsets.get(line.start)==size)method.instructions.remove(ins);
            }
        }
        var writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);node.accept(writer);var result=writer.toByteArray();transformed.add(key);return result;
    }
    public static boolean transformed(String jar,String name){return transformed.contains(new Key(jar,name));}
    public static void finishPreflight(){scanned=true;clientResources=null;earlyCandidates.clear();}
    public static void clear(){inactive=Set.of();clientResources=null;plans.clear();transformed.clear();earlyCandidates.clear();scanned=false;}
    public static LinkageError unavailable(String where){return new LinkageError("Unity 可选平台 API 未实现: "+where);}
}
