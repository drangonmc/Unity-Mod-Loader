import java.lang.classfile.*;
import java.lang.classfile.attribute.*;
import java.nio.file.*;
import java.util.jar.JarFile;

/** Present the same public screen factory to javac as Unity's runtime access transform. */
class ClientSdk {
    public static void main(String[] args) throws Exception {
        String outer = "net/minecraft/client/gui/screens/MenuScreens";
        String factory = outer + "$ScreenConstructor";
        String particles="net/minecraft/client/particle/ParticleResources";String sprites=particles+"$SpriteParticleRegistration";
        var cf = ClassFile.of();
        try (var jar = new JarFile(args[0])) {
            for (var name : java.util.List.of(outer,factory,particles,sprites)) {
                var target = Path.of(args[1], name + ".class");
                Files.createDirectories(target.getParent());
                var model = cf.parse(jar.getInputStream(jar.getJarEntry(name + ".class")).readAllBytes());
                Files.write(target, cf.transformClass(model, (b,e) -> {
                    if (e instanceof InnerClassesAttribute inners)
                        b.with(InnerClassesAttribute.of(inners.classes().stream().map(i ->
                            (i.innerClass().asInternalName().equals(factory) || i.innerClass().asInternalName().equals(sprites))
                             ? InnerClassInfo.of(i.innerClass(),i.outerClass(),i.innerName(),(i.flagsMask() & ~(ClassFile.ACC_PRIVATE | ClassFile.ACC_PROTECTED)) | ClassFile.ACC_PUBLIC) : i).toList()));
                    else if (e instanceof AccessFlags flags && (name.equals(factory)||name.equals(sprites))) b.withFlags((flags.flagsMask() & ~(ClassFile.ACC_PRIVATE|ClassFile.ACC_PROTECTED)) | ClassFile.ACC_PUBLIC);
                    else if(name.equals(particles) && e instanceof MethodModel m && m.methodName().equalsString("register")) b.transformMethod(m,(mb,item)->{if(item instanceof AccessFlags flags)mb.withFlags((flags.flagsMask() & ~(ClassFile.ACC_PRIVATE|ClassFile.ACC_PROTECTED))|ClassFile.ACC_PUBLIC);else mb.with(item);});
                    else b.with(e);
                }));
            }
        }
    }
}
