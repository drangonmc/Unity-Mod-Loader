package mc.unity.bootstrap;

import java.lang.classfile.*;
import java.lang.constant.*;
import static java.lang.classfile.ClassFile.*;

/** Generate a volatile fast path and a synchronized allocator with a second null check. */
final class LazyHolder {
    static void add(ClassBuilder target, ClassDesc owner, String name, ClassDesc view, ClassDesc concrete, boolean optional) {
        String create = name + "$initialize";
        var getter = optional ? MethodTypeDesc.of(view, ConstantDescs.CD_boolean) : MethodTypeDesc.of(view);
        var allocate = MethodTypeDesc.of(view);
        target.withField(name, view, ACC_PRIVATE | ACC_VOLATILE);
        target.withMethodBody(name, getter, ACC_PUBLIC, code -> {
            var done = code.newLabel();
            code.aload(0).getfield(owner, name, view).dup().ifnonnull(done);
            if (optional) code.iload(1).ifeq(done);
            code.pop().aload(0).invokespecial(owner, create, allocate).labelBinding(done).areturn();
        });
        target.withMethodBody(create, allocate, ACC_PRIVATE | ACC_SYNCHRONIZED, code -> {
            var done = code.newLabel();
            code.aload(0).getfield(owner, name, view).dup().ifnonnull(done).pop()
                .aload(0).new_(concrete).dup().invokespecial(concrete, "<init>", MethodTypeDesc.of(ConstantDescs.CD_void))
                .dup_x1().putfield(owner, name, view).labelBinding(done).areturn();
        });
    }
}
