package mc.unity.adapter.common;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.jar.*;
import java.util.regex.*;
import org.objectweb.asm.*;
import static org.objectweb.asm.Opcodes.*;
/** Resolve rules against the verified 26.2 class bytes after Unity's built-ins and before Mixin. */
public final class AccessTransforms {
    private enum Target { CLASS, FIELD, METHOD }
    private record Rule(String owner, Target target, String name, String desc, int visibility,
                        int changeFinal, boolean widen, String source) {}
    private static final int VIS = ACC_PUBLIC | ACC_PROTECTED | ACC_PRIVATE;
    private static final Pattern AT = Pattern.compile("(public|protected|private|default)([+-]f)?");
    private final Map<String, Map<String, String>> interfaces = new LinkedHashMap<>();
    private final Map<String,JarFile> declarations=new HashMap<>();
    private boolean dormantClientTarget(String owner,List<Rule> applies)throws IOException{
        if(!(owner.startsWith("net/minecraft/client/") || owner.startsWith("com/mojang/blaze3d/")) || applies.isEmpty() || interfaces.containsKey(owner))return false;
        var sources=new LinkedHashSet<JarFile>();
        for(var rule:applies){
            if(rule.widen)return false;
            int split=rule.source.lastIndexOf('!');
            var jar=split<0?null:declarations.get(rule.source.substring(0,split));
            if(jar==null)return false;sources.add(jar);
        }
        // An access transformer has no effect on a class that does not exist. Preserve hard
        // failures if the author also refers to it (including descriptors or reflective strings).
        for(var jar:sources)for(var it=jar.versionedStream().iterator();it.hasNext();){
            var entry=it.next();if(!entry.getName().endsWith(".class"))continue;
            try(var in=jar.getInputStream(entry)){
                for(var c:java.lang.classfile.ClassFile.of().parse(in.readAllBytes()).constantPool())
                    if(c instanceof java.lang.classfile.constantpool.Utf8Entry utf && (utf.stringValue().contains(owner)||utf.stringValue().contains(owner.replace('/','.'))))return false;
            }
        }
        return true;
    }
    // AT files frequently straddle game versions. A stale declaration can be ignored only
    // if the declaring archive does not actually link or look up the removed member.
    private record Reference(String name,String descriptor) {}
    private record Uses(Set<Reference> members,Set<String> literals) {}
    private final Map<JarFile,Uses> byArchive=new IdentityHashMap<>();
    private static Uses uses(JarFile jar)throws IOException {
        var members=new HashSet<Reference>();
        var literals=new HashSet<String>();
        var parser=java.lang.classfile.ClassFile.of();
        for(var it=jar.versionedStream().iterator();it.hasNext();){
            var entry=it.next();
            if(!entry.getName().endsWith(".class"))continue;
            try(var in=jar.getInputStream(entry)){
                for(var cp:parser.parse(in.readAllBytes()).constantPool()){
                    if(cp instanceof java.lang.classfile.constantpool.MemberRefEntry member){
                        String name=member.name().stringValue();
                        String desc=member.type().stringValue();
                        // References can name a subclass of the owner. Do not dismiss a match
                        // because the instruction uses a different symbolic owner.
                        members.add(new Reference(name,desc));
                        members.add(new Reference(name,""));
                    } else if(cp instanceof java.lang.classfile.constantpool.StringEntry literal)
                        literals.add(literal.stringValue());
                }
            }
        }
        return new Uses(members,literals);
    }
    private boolean unusedAccessMember(Rule rule)throws IOException{
        if(rule.widen || rule.name.equals("*") || rule.name.startsWith("<") ||
                Boolean.getBoolean("mc.unity.strictAccessTransformers"))return false;
        int split=rule.source.lastIndexOf('!');
        var jar=split<0?null:declarations.get(rule.source.substring(0,split));
        if(jar==null)return false;
        var uses=byArchive.get(jar);
        if(uses==null){uses=uses(jar);byArchive.put(jar,uses);}
        return !uses.members.contains(new Reference(rule.name,rule.desc)) && !uses.literals.contains(rule.name);
    }
    private final List<Rule> rules = new ArrayList<>();
    private static String read(JarFile jar, String name) throws IOException {
        if (name.startsWith("/") || name.contains("\\") || name.contains(".."))
            throw new IOException("Invalid transform resource " + name);
        var e = jar.getJarEntry(name);
        if (e == null)
            throw new IOException("Missing transform resource " + jar.getName() + "!" + name);
        try (var in = jar.getInputStream(e)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
    private void parse(JarFile jar, String path, boolean aw) throws IOException {
        parse(jar.getName(),path,aw,read(jar,path));
    }
    private void parse(String origin,String path,boolean aw,String text)throws IOException {
        boolean header = !aw;
        int line = 0;
        for (String raw : text.lines().toList()) {
            line++;
            var l = raw.replace("\ufeff", "").split("#", 2)[0].trim();
            if (l.isEmpty())
                continue;
            String source = origin + "!" + path + ":" + line;
            String[] t = l.split("\\s+");
            try {
                if (!header) {
                    if (t.length != 3 ||
                        !(t[0].equals("accessWidener") && Set.of("v1", "v2").contains(t[1]) ||
                          t[0].equals("classTweaker") && t[1].equals("v1")) ||
                        !Set.of("official", "named", "intermediary").contains(t[2]))
                        throw new IllegalArgumentException("Unsupported access header");
                    header = true;
                    continue;
                }
                if (aw) {
                    String op = t[0].replaceFirst("^transitive-", "");
                    if (op.equals("inject-interface")) {
                        if (t.length != 3)
                            throw new IllegalArgumentException("Invalid interface target");
                        String value = t[2], binaryName = value.split("<", 2)[0],
                               signature = "L" + value + ";";
                        if (!binaryName.matches("[a-zA-Z0-9_$/]+"))
                            throw new IllegalArgumentException("Invalid interface " + value);
                        var parsed = java.lang.classfile.Signature.parseFrom(signature);
                        if (!(parsed instanceof java.lang.classfile.Signature.ClassTypeSig) ||
                            !parsed.signatureString().equals(signature))
                            throw new IllegalArgumentException("Invalid interface signature " + value);
                        var previous = interfaces.computeIfAbsent(t[1], k -> new LinkedHashMap<>())
                                           .putIfAbsent(binaryName, signature);
                        if (previous != null && !previous.equals(signature))
                            throw new IllegalArgumentException("Conflicting generic interface " + binaryName);
                        continue;
                    }
                    var target = Target.valueOf(t[1].toUpperCase(Locale.ROOT));
                    if (t.length != (target == Target.CLASS ? 3 : 5))
                        throw new IllegalArgumentException("Invalid AW member");
                    if (!(op.equals("accessible") || op.equals("extendable") && target != Target.FIELD ||
                          op.equals("mutable") && target == Target.FIELD))
                        throw new IllegalArgumentException("Unsupported AW operation " + op);
                    String owner = t[2];
                    rules.add(new Rule(owner, target, target == Target.CLASS ? "" : t[3],
                                       target == Target.CLASS ? "" : t[4],
                                       op.equals("accessible") || target == Target.CLASS ? ACC_PUBLIC
                                       : op.equals("extendable")                         ? ACC_PROTECTED
                                                                                         : -1,
                                       op.equals("accessible") ? 0 : -1, true, source));
                    if (target != Target.CLASS && !op.equals("mutable"))
                        rules.add(new Rule(owner, Target.CLASS, "", "", ACC_PUBLIC,
                                           op.equals("extendable") ? -1 : 0, true, source));
                } else {
                    if (t.length < 2 || t.length > 3)
                        throw new IllegalArgumentException("Invalid AT member");
                    var m = AT.matcher(t[0]);
                    if (!m.matches())
                        throw new IllegalArgumentException("Invalid AT modifier");
                    String member = t.length == 3 ? t[2] : "";
                    int sig = member.indexOf('(');
                    rules.add(new Rule(t[1].replace('.', '/'),
                                       t.length == 2 ? Target.CLASS
                                       : sig < 0     ? Target.FIELD
                                                     : Target.METHOD,
                                       sig < 0 ? member : member.substring(0, sig),
                                       sig < 0 ? "" : member.substring(sig),
                                       switch (m.group(1)) {
                                           case "public" -> ACC_PUBLIC;
                                           case "protected" -> ACC_PROTECTED;
                                           case "private" -> ACC_PRIVATE;
                                           default -> 0;
                                       },
                                       m.group(2) == null        ? 0
                                       : m.group(2).equals("-f") ? -1
                                                                 : 1,
                                       false, source));
                }
            } catch (RuntimeException e) {
                throw new IOException(source + " " + l, e);
            }
        }
        if (!header)
            throw new IOException("Empty access widener " + path);
    }
    public static Map<String, byte[]> prepare(Collection<JarFile> jars, ClassLoader domain, boolean client)
        throws IOException {
        var plan = new AccessTransforms();
        for(var jar:jars)plan.declarations.put(jar.getName(),jar);
        if (jars.stream().anyMatch(j -> j.getJarEntry("fabric.mod.json") != null)) {
            String path="META-INF/unity/content-registration.aw";
            try(var input=AccessTransforms.class.getResourceAsStream("/"+path)){
                if(input==null)throw new FileNotFoundException(path);
                plan.parse("Unity",path,true,new String(input.readAllBytes(),StandardCharsets.UTF_8));
            }
        }
        for (var jar : jars) {
            var fab = NestedArchives.json(jar, "fabric.mod.json");
            if (fab != null && fab.has("accessWidener"))
                plan.parse(jar, fab.get("accessWidener").getAsString(), true);
            var choice = PlatformChoice.read(jar);
            if (choice.multiple() && choice.kind() == mc.unity.adapter.Entry.Kind.FABRIC)
                continue;
            var at = new LinkedHashSet<String>();
            // NeoForge ModFile uses the default file only as a fallback when no
            // explicit accessTransformers declarations are present.
            boolean forge=choice.kind()==mc.unity.adapter.Entry.Kind.FORGE;
            boolean neo=choice.kind()==mc.unity.adapter.Entry.Kind.NEOFORGE;
            if(neo)at.addAll(FmlDescriptor.transformFiles(jar,"accessTransformers","file"));
            if((forge || neo && at.isEmpty()) && jar.getJarEntry("META-INF/accesstransformer.cfg")!=null)
                at.add("META-INF/accesstransformer.cfg");
            if (forge && jar.getManifest() != null) {
                var list = jar.getManifest().getMainAttributes().getValue("FMLAT");
                if (list != null && !list.isBlank())
                    for (String name : list.trim().split("\\s+"))
                        at.add("META-INF/" + name);
            }
            for (String path : at)
                plan.parse(jar, path, false);
        }
        return plan.build(domain, client);
    }
    private static int rank(int v) {
        return v == ACC_PUBLIC ? 3 : v == ACC_PROTECTED ? 2 : v == 0 ? 1 : 0;
    }
    private static int change(int original, List<Rule> rules) {
        int requested = -1, fin = 0;
        for (var r : rules) {
            int v = r.visibility;
            if (v != -1 && rank(original & VIS) > rank(v))
                v = original & VIS;
            if (v != -1 && (requested < 0 || rank(v) > rank(requested)))
                requested = v;
            if (r.changeFinal != 0) {
                if (fin != 0 && fin != r.changeFinal)
                    throw new IllegalArgumentException("Conflicting final modifiers: " + r.source);
                fin = r.changeFinal;
            }
        }
        int flags = requested == -1 ? original : (original & ~VIS) | requested;
        return fin < 0 ? flags & ~ACC_FINAL : fin > 0 ? flags | ACC_FINAL : flags;
    }
    private Map<String, byte[]> build(ClassLoader domain, boolean client) throws IOException {
        var owners = new LinkedHashMap<String, List<Rule>>();
        var nested = new HashMap<String, List<Rule>>();
        for (var addition : interfaces.entrySet()) {
            owners.put(addition.getKey(), new ArrayList<>());
        }
        for (var r : rules) {
            owners.computeIfAbsent(r.owner, k -> new ArrayList<>()).add(r);
            if (r.target == Target.CLASS && r.owner.contains("$")) {
                nested.computeIfAbsent(r.owner, k -> new ArrayList<>()).add(r);
                String parent = r.owner;
                while (parent.contains("$")) {
                    parent = parent.substring(0, parent.lastIndexOf('$'));
                    owners.computeIfAbsent(parent, k -> new ArrayList<>());
                }
            }
        }
        var plan = new mc.unity.bootstrap.TransformPlan();
        var inputs = new LinkedHashMap<String, byte[]>();
        for (var e : owners.entrySet()) {
            String owner = e.getKey();
            var applies = e.getValue();
            if (!owner.matches("[A-Za-z_$][A-Za-z0-9_$]*(/[A-Za-z_$][A-Za-z0-9_$]*)*"))
                throw new IOException("Invalid JVM access owner " + owner);
            if (owner.startsWith("java/") || owner.startsWith("javax/") || owner.startsWith("jdk/") || owner.startsWith("sun/") || owner.startsWith("com/sun/") || owner.startsWith("mc/unity/") ||
                owner.startsWith("org/spongepowered/asm/") || owner.startsWith("org/objectweb/asm/") ||
                owner.startsWith("net/minecraftforge/") || owner.startsWith("net/neoforged/") ||
                owner.startsWith("net/fabricmc/loader/") || owner.startsWith("net/fabricmc/api/"))
                throw new IOException("Unsupported access target " + owner);
            try (var in = domain.getResourceAsStream(owner + ".class")) {
                if (in == null) {
                    if (!client && (owner.startsWith("net/minecraft/client/") ||
                                    owner.startsWith("com/mojang/blaze3d/")))
                        continue;
                    if(dormantClientTarget(owner,applies)){
                        System.getLogger("mc.unity").log(System.Logger.Level.WARNING,"Unused client access transform for absent "+owner+" at "+applies.getFirst().source);
                        continue;
                    }
                    throw new IOException("Missing access target " + owner + " " + applies);
                }
                for (var name : interfaces.getOrDefault(owner, Map.of()).keySet())
                    try (var faceBytes = domain.getResourceAsStream(name + ".class")) {
                        if (faceBytes == null ||
                            (new ClassReader(faceBytes).getAccess() & ACC_INTERFACE) == 0)
                            throw new IOException("Missing injected interface " + name);
                    }
                inputs.put(owner, in.readAllBytes());
                plan.addBytes(owner, mc.unity.bootstrap.TransformPlan.Stage.ACCESS, 0, "Mod access rules", "visibility and final", (cf, input) -> {
                    var reader = new ClassReader(input);
                    if (!reader.getClassName().equals(owner))
                        throw new IOException("Wrong source for " + owner);
                    var writer = new ClassWriter(reader, 0);
                    var found = new HashSet<Rule>();
                    var virtual = new HashSet<String>();
                    reader.accept(new ClassVisitor(ASM9) {
                        public MethodVisitor visitMethod(int a, String n, String d, String s, String[] ex) {
                            if ((a & ACC_PRIVATE) != 0 && !n.startsWith("<") && (a & ACC_STATIC) == 0 &&
                                (change(a, matching(applies, Target.METHOD, n, d)) & ACC_PRIVATE) == 0)
                                virtual.add(n + d);
                            return null;
                        }
                    }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    reader.accept(new ClassVisitor(ASM9, writer) {
                        boolean itf;
                        int apply(int flags, Target t, String n, String d) {
                            if(t==Target.METHOD && n.equals("<clinit>"))return flags;
                            var m = matching(applies, t, n, d);
                            found.addAll(m);
                            int changed=change(flags,m);
                            if(itf && t==Target.FIELD)
                                return (changed & ~VIS) | ACC_PUBLIC | ACC_STATIC | ACC_FINAL;
                            if(t==Target.METHOD && itf && (changed & (ACC_PUBLIC | ACC_PRIVATE))==0)
                                changed=(changed & ~VIS) | ACC_PUBLIC;
                            if(t!=Target.FIELD && ((flags & ACC_ABSTRACT)!=0 || itf || n.equals("<init>")))
                                changed &= ~ACC_FINAL;
                            if(t==Target.FIELD && (flags & ACC_VOLATILE)!=0)changed &= ~ACC_FINAL;
                            return changed;
                        }
                        public void visit(int v, int a, String n, String sig, String sup, String[] faces) {
                            itf = (a & ACC_INTERFACE) != 0;
                            int adjusted = apply(a, Target.CLASS, "", "");
                            if ((adjusted & (ACC_PRIVATE | ACC_PROTECTED)) != 0)
                                adjusted =
                                    (adjusted & ~VIS) | ((adjusted & ACC_PROTECTED) != 0 ? ACC_PUBLIC : 0);
                            var merged = new LinkedHashSet<>(Arrays.asList(faces));
                            var added = new ArrayList<String>();
                            var additions = interfaces.getOrDefault(n, Map.of());
                            for (var extra : additions.keySet())
                                if (merged.add(extra))
                                    added.add(additions.get(extra));
                            if (!added.isEmpty() &&
                                (sig != null || added.stream().anyMatch(s -> s.contains("<")))) {
                                var signature = new org.objectweb.asm.signature.SignatureWriter();
                                if (sig != null)
                                    new org.objectweb.asm.signature.SignatureReader(sig).accept(signature);
                                else {
                                    new org.objectweb.asm.signature.SignatureReader("L" + sup + ";")
                                        .acceptType(signature.visitSuperclass());
                                    for (var face : faces)
                                        new org.objectweb.asm.signature.SignatureReader("L" + face + ";")
                                            .acceptType(signature.visitInterface());
                                }
                                for (var extra : added)
                                    new org.objectweb.asm.signature.SignatureReader(extra).acceptType(
                                        signature.visitInterface());
                                sig = signature.toString();
                            }
                            super.visit(v, adjusted, n, sig, sup, merged.toArray(String[] ::new));
                        }
                        public void visitInnerClass(String n, String outer, String inner, int a) {
                            int visibility=change(a,nested.getOrDefault(n,List.of()));
                            if((a & (ACC_INTERFACE | ACC_ABSTRACT))!=0)visibility &= ~ACC_FINAL;
                            super.visitInnerClass(n,outer,inner,visibility);
                        }
                        public void visitPermittedSubclass(String name) {
                            if (applies.stream().noneMatch(
                                    r -> r.target == Target.CLASS && r.changeFinal < 0))
                                super.visitPermittedSubclass(name);
                        }
                        public FieldVisitor visitField(int a, String n, String d, String s, Object v) {
                            return super.visitField(apply(a, Target.FIELD, n, d), n, d, s, v);
                        }
                        public MethodVisitor visitMethod(int a, String n, String d, String s, String[] ex) {
                            int adjusted = apply(a, Target.METHOD, n, d);
                            if (!itf && !n.startsWith("<") &&
                                (a & (ACC_PRIVATE | ACC_STATIC)) == ACC_PRIVATE &&
                                (adjusted & VIS) == ACC_PUBLIC &&
                                matching(applies, Target.METHOD, n, d)
                                    .stream()
                                    .anyMatch(r -> r.widen && r.changeFinal == 0) &&
                                matching(applies, Target.METHOD, n, d)
                                    .stream()
                                    .noneMatch(r -> r.changeFinal < 0 || !r.widen && r.changeFinal == 0 && r.visibility == ACC_PUBLIC))
                                adjusted |= ACC_FINAL;
                            var output = super.visitMethod(adjusted, n, d, s, ex);
                            if (virtual.isEmpty())
                                return output;
                            return new MethodVisitor(ASM9, output) {
                                public void visitMethodInsn(int opcode, String o, String name, String desc,
                                                            boolean face) {
                                    super.visitMethodInsn(opcode == INVOKESPECIAL && o.equals(owner) &&
                                                                  virtual.contains(name + desc)
                                                              ? (itf ? INVOKEINTERFACE : INVOKEVIRTUAL)
                                                              : opcode,
                                                          o, name, desc, face);
                                }
                                public void visitInvokeDynamicInsn(String name, String desc, Handle bsm,
                                                                   Object... args) {
                                    for (int j = 0; j < args.length; j++)
                                        if (args[j] instanceof Handle h && h.getTag() == H_INVOKESPECIAL &&
                                            h.getOwner().equals(owner) &&
                                            virtual.contains(h.getName() + h.getDesc()))
                                            args[j] = new Handle(itf ? H_INVOKEINTERFACE : H_INVOKEVIRTUAL,
                                                                 owner, h.getName(), h.getDesc(), itf);
                                    super.visitInvokeDynamicInsn(name, desc, bsm, args);
                                }
                            };
                        }
                    }, 0);
                    for (var r : applies)
                        if (!found.contains(r) && !r.name.equals("*")) {
                            // Fabric applies wideners while visiting existing members. Some cross-version files
                            // intentionally name members absent in this game version.
                            if(unusedAccessMember(r)){
                                System.getLogger("mc.unity").log(System.Logger.Level.WARNING,"Unused access member "+r.owner+"."+r.name+r.desc+" at "+r.source);
                                continue;
                            }
                            if (!r.widen || Boolean.getBoolean("mc.unity.strictAccessWideners"))
                                throw new IOException("Missing access member: " + r);
                            System.getLogger("mc.unity").log(System.Logger.Level.DEBUG,"Unused Fabric access widener: " + r);
                        }
                    return writer.toByteArray();
                });
            }
        }
        try {
            return plan.buildFrom(inputs, java.lang.classfile.ClassFile.of(java.lang.classfile.ClassFile.ClassHierarchyResolverOption.of(java.lang.classfile.ClassHierarchyResolver.ofResourceParsing(domain).cached())),domain);
        } catch (Exception e) {
            if (e instanceof IOException io)
                throw io;
            throw new IOException("Access transforms", e);
        }
    }
    private static List<Rule> matching(List<Rule> rules, Target t, String n, String d) {
        return rules.stream()
            .filter(
                r
                -> r.target == t && (r.name.equals(n) || r.name.equals("*")) &&
                       (r.desc.isEmpty() || r.desc.equals(d) || r.name.equals("*") && r.desc.equals("()")))
            .toList();
    }
}
