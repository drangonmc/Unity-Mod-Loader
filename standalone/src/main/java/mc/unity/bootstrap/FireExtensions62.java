package mc.unity.bootstrap;

import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
import static mc.unity.bootstrap.InteractionExtensions62.*;

final class FireExtensions62 {
    private static final String FIRE = WORLD + "block/FireBlock",
                                EXT = "mc/unity/core/Extensions$StateBehavior";
    static void add(TransformPlan plan) {
        patch(plan, FIRE, "directional burn and spread", n -> {
            n.interfaces.add("mc/unity/core/Extensions$FireOdds");
            for (String kind : List.of("Burn", "Ignite")) {
                String delegate = "get" + kind + "Odds";
                String desc = "(" + S + ")I";
                var original = n.methods.stream()
                                   .filter(m -> m.name.equals(delegate) && m.desc.equals(desc))
                                   .findFirst()
                                   .orElseThrow();
                original.access = (original.access & ~(ACC_PROTECTED | ACC_PRIVATE)) | ACC_PUBLIC;
                var alias = method(n, "unity" + kind + "Odds", desc);
                alias.visitVarInsn(ALOAD, 0);
                alias.visitVarInsn(ALOAD, 1);
                alias.visitMethodInsn(INVOKEVIRTUAL, FIRE, delegate, desc, false);
                alias.visitInsn(IRETURN);
            }
            var old = n.methods.stream().filter(m -> m.name.equals("checkBurnOut")).findFirst().orElseThrow();
            var directional =
                new MethodNode(old.access, old.name, old.desc.replace(")V", D + ")V"), null, null);
            old.accept(directional);
            int changed = 0;
            for (var i : directional.instructions.toArray()) {
                if (i instanceof VarInsnNode v && v.var >= 6)
                    v.var++;
                if (i instanceof IincInsnNode v && v.var >= 6)
                    v.var++;
                if (i instanceof FrameNode f) {
                    while (f.local.size() < 6)
                        f.local.add(TOP);
                    f.local.add(6, DIR);
                }
                if (i instanceof MethodInsnNode call && call.name.equals("getBurnOdds")) {
                    var a = new InsnList();
                    a.add(new InsnNode(SWAP));
                    a.add(new InsnNode(POP));
                    a.add(load(1));
                    a.add(load(2));
                    a.add(load(6));
                    directional.instructions.insertBefore(i, a);
                    directional.instructions.set(i,
                                                 new MethodInsnNode(INVOKEINTERFACE, EXT, "getFlammability",
                                                                    "(" + G + P + D + ")I", true));
                    changed++;
                }
            }
            int fireNotification = 0, oldPrime = 0;
            for (var i : directional.instructions.toArray())
                if (i instanceof MethodInsnNode call) {
                    if (call.name.equals("getBlockState") && next(i) instanceof VarInsnNode store &&
                        store.getOpcode() == ASTORE) {
                        var args = new InsnList();
                        args.add(load(store.var));
                        args.add(load(1));
                        args.add(load(2));
                        args.add(load(6));
                        args.add(new InsnNode(ACONST_NULL));
                        args.add(new MethodInsnNode(
                            INVOKEINTERFACE, "mc/unity/adapter/common/Mining$MiningState", "onCaughtFire",
                            "(" + L + P + D + "L" + ENTITY + "LivingEntity;)Z", true));
                        args.add(new InsnNode(POP));
                        directional.instructions.insert(store, args);
                        fireNotification++;
                    } else if (call.owner.equals(WORLD + "block/TntBlock") && call.name.equals("prime")) {
                        directional.instructions.insertBefore(i, new InsnNode(POP2));
                        directional.instructions.set(i, new InsnNode(ICONST_0));
                        oldPrime++;
                    }
                }
            expect(fireNotification, 1, "burn notification");
            expect(oldPrime, 1, "TNT notification");
            for (var v : directional.localVariables)
                if (v.index >= 6)
                    v.index++;
            expect(changed, 1, "checkBurnOut");
            int burns = 0, spread = 0;
            Set<String> faces = new HashSet<>();
            for (var m : n.methods)
                for (var i : m.instructions.toArray())
                    if (i instanceof MethodInsnNode c) {
                        if (c.name.equals("checkBurnOut") && c.desc.equals(old.desc)) {
                            var a = i.getPrevious();
                            while (a != null && !(a instanceof MethodInsnNode dir && dir.owner.equals(POS) &&
                                                  Set.of("east", "west", "north", "south", "above", "below")
                                                      .contains(dir.name)))
                                a = a.getPrevious();
                            if (a == null)
                                throw new IllegalStateException("Burn target has no adjacent face");
                            String face = switch (((MethodInsnNode)a).name) {
                                case "east" -> "WEST";
                                case "west" -> "EAST";
                                case "north" -> "SOUTH";
                                case "south" -> "NORTH";
                                case "above" -> "DOWN";
                                default -> "UP";
                            };
                            if (!faces.add(face))
                                throw new IllegalStateException("Duplicate burn face " + face);
                            m.instructions.insertBefore(i, new FieldInsnNode(GETSTATIC, DIR, face, D));
                            c.desc = directional.desc;
                        } else if (c.name.equals("canBurn") && c.owner.equals(FIRE)) {
                            var a = new InsnList();
                            a.add(new InsnNode(POP2));
                            a.add(load(local(m, "level")));
                            a.add(load(local(m, "pos")));
                            if (m.name.equals("isValidFireLocation") ||
                                m.name.equals("getStateForPlacement") && previous(i) instanceof
                                                                             MethodInsnNode) {
                                a.add(load(local(m, "direction")));
                                a.add(new MethodInsnNode(INVOKEVIRTUAL, POS, "relative", "(" + D + ")" + P,
                                                         false));
                                a.add(load(local(m, "direction")));
                                a.add(new MethodInsnNode(INVOKEVIRTUAL, DIR, "getOpposite", "()" + D, false));
                            } else {
                                a.add(new MethodInsnNode(INVOKEVIRTUAL, POS, "below", "()" + P, false));
                                a.add(new FieldInsnNode(GETSTATIC, DIR, "UP", D));
                            }
                            m.instructions.insertBefore(i, a);
                            m.instructions.set(i, hook("burns", "(" + G + P + D + ")Z"));
                            burns++;
                        } else if (m.name.equals("getIgniteOdds") && c.name.equals("getIgniteOdds") &&
                                   c.desc.equals("(" + S + ")I")) {
                            var a = new InsnList();
                            a.add(new InsnNode(POP2));
                            a.add(load(1));
                            a.add(load(2));
                            a.add(load(local(m, "direction")));
                            a.add(
                                new MethodInsnNode(INVOKEVIRTUAL, POS, "relative", "(" + D + ")" + P, false));
                            a.add(load(local(m, "direction")));
                            a.add(new MethodInsnNode(INVOKEVIRTUAL, DIR, "getOpposite", "()" + D, false));
                            m.instructions.insertBefore(i, a);
                            m.instructions.set(i, hook("spread", "(" + G + P + D + ")I"));
                            spread++;
                        }
                    }
            n.methods.add(directional);
            expect(faces.size(), 6, FIRE);
            expect(burns, 4, FIRE);
            expect(spread, 1, FIRE);
        });
        patch(plan, WORLD + "block/TntBlock", "caught-fire behavior", n -> {
            // Within TntBlock we can invoke the original igniter-aware priming implementation.
            var living = "L" + ENTITY + "LivingEntity;";
            var m = method(n, "onCaughtFire", "(" + S + L + P + D + living + ")Z");
            m.visitVarInsn(ALOAD, 2);
            m.visitVarInsn(ALOAD, 3);
            m.visitVarInsn(ALOAD, 5);
            m.visitMethodInsn(INVOKESTATIC, n.name, "prime", "(" + L + P + living + ")Z", false);
            m.visitInsn(IRETURN);
        });
        patch(
            plan, "net/minecraft/core/dispenser/FlintAndSteelDispenseItemBehavior",
            "ignite the face opposite the dispenser", n -> {
                int hits = 0;
                for (var m : n.methods)
                    if (m.name.equals("execute"))
                        for (var i : m.instructions.toArray()) {
                            if (i instanceof TypeInsnNode t && t.getOpcode() == INSTANCEOF &&
                                t.desc.equals(WORLD + "block/TntBlock")) {
                                var get = previous(i);
                                if (!(get instanceof MethodInsnNode block) || !block.name.equals("getBlock"))
                                    throw new IllegalStateException("TNT dispenser branch");
                                m.instructions.remove(get);
                                var a = new InsnList();
                                a.add(load(local(m, "level")));
                                a.add(load(local(m, "targetPos")));
                                a.add(load(local(m, "facing")));
                                m.instructions.insertBefore(i, a);
                                m.instructions.set(i, hook("dispenserFlammable", "(" + S + L + P + D + ")Z"));
                                hits++;
                            } else if (i instanceof MethodInsnNode c &&
                                       c.owner.equals(WORLD + "block/TntBlock") && c.name.equals("prime")) {
                                m.instructions.insertBefore(i, load(local(m, "facing")));
                                m.instructions.set(i, hook("igniteDispenser", "(" + L + P + D + ")Z"));
                                hits++;
                            } else if (i instanceof MethodInsnNode c && c.name.equals("removeBlock")) {
                                m.instructions.insertBefore(i, load(local(m, "target")));
                                m.instructions.set(i, hook("removePrimed", "(" + L + P + "Z" + S + ")Z"));
                                hits++;
                            }
                        }
                expect(hits, 3, n.name);
            });
        patch(plan, WORLD + "material/LavaFluid", "directional lava ignition", n -> {
            int count = 0;
            for (var m : n.methods)
                for (var i : m.instructions.toArray())
                    if (i instanceof MethodInsnNode call && call.name.equals("isFlammable") &&
                        call.desc.equals("(" + R + P + ")Z")) {
                        var a = new InsnList();
                        a.add(new InsnNode(DUP2_X1));
                        a.add(new InsnNode(POP2));
                        a.add(new InsnNode(POP));
                        if (m.name.equals("randomTick"))
                            a.add(new FieldInsnNode(GETSTATIC, DIR, "UP", D));
                        else {
                            a.add(load(local(m, "direction")));
                            a.add(new MethodInsnNode(INVOKEVIRTUAL, DIR, "getOpposite", "()" + D, false));
                        }
                        m.instructions.insertBefore(i, a);
                        m.instructions.set(i, hook("lava", "(" + R + P + D + ")Z"));
                        count++;
                    }
            expect(count, 2, n.name);
        });
    }
}
