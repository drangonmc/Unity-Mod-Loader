package mc.unity.bootstrap;

import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

final class InteractionExtensions62 {
    static final String WORLD = "net/minecraft/world/level/", ITEM = "net/minecraft/world/item/",
                        ENTITY = "net/minecraft/world/entity/";
    static final String BLOCK = WORLD + "block/Block", STATE = WORLD + "block/state/BlockState",
                        STACK = ITEM + "ItemStack";
    static final String POS = "net/minecraft/core/BlockPos", DIR = "net/minecraft/core/Direction",
                        HOOK = "mc/unity/adapter/common/WorldExtensions";
    static final String G = "L" + WORLD + "BlockGetter;", R = "L" + WORLD + "LevelReader;",
                        P = "L" + POS + ";", D = "L" + DIR + ";", S = "L" + STATE + ";",
                        T = "L" + STACK + ";", L = "L" + WORLD + "Level;", E = "L" + ENTITY + "Entity;",
                        H = "Lnet/minecraft/core/Holder;", TEMPLATE = "L" + ITEM + "ItemStackTemplate;";
    static void patch(TransformPlan plan, String owner, String label, Consumer<ClassNode> action) {
        plan.addBytes(owner, 202, "Block and item extensions", label, (cf, bytes) -> {
            var reader = new ClassReader(bytes);
            var node = new ClassNode();
            reader.accept(node, ClassReader.EXPAND_FRAMES);
            action.accept(node);
            var writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            node.accept(writer);
            return writer.toByteArray();
        });
    }
    static MethodInsnNode hook(String name, String desc) {
        return new MethodInsnNode(INVOKESTATIC, HOOK, name, desc, false);
    }
    static VarInsnNode load(int slot) {
        return new VarInsnNode(ALOAD, slot);
    }
    static int local(MethodNode m, String name) {
        return m.localVariables.stream()
            .filter(v -> name.equals(v.name))
            .mapToInt(v -> v.index)
            .distinct()
            .reduce((a, b) -> { throw new IllegalStateException(m.name + " ambiguous " + name); })
            .orElseThrow(() -> new IllegalStateException(m.name + " missing " + name));
    }
    static AbstractInsnNode previous(AbstractInsnNode node) {
        do {
            node = node.getPrevious();
        } while (node != null && node.getOpcode() < 0);
        return node;
    }
    static AbstractInsnNode next(AbstractInsnNode node) {
        do {
            node = node.getNext();
        } while (node != null && node.getOpcode() < 0);
        return node;
    }
    static void expect(int count, int expected, String where) {
        if (count != expected)
            throw new IllegalStateException("Changed 26.2 " + where + " (" + count + "/" + expected + ")");
    }
    static MethodNode method(ClassNode n, String name, String desc) {
        var m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        n.methods.add(m);
        return m;
    }
    static byte[] finishShelfCalculation(byte[] bytes) throws IOException {
        var reader = new ClassReader(bytes);
        var node = new ClassNode();
        reader.accept(node, ClassReader.EXPAND_FRAMES);
        int hits = 0;
        for (var m : node.methods) {
            var types = Type.getArgumentTypes(m.desc);
            if (types.length != 2 || !types[0].equals(Type.INT_TYPE) || !m.desc.endsWith(")I"))
                continue;
            for (var ins : m.instructions.toArray()) {
                if (!(ins instanceof MethodInsnNode round) || !round.owner.equals("java/lang/Math") ||
                    !round.name.equals("round") || !round.desc.equals("(F)I") ||
                    previous(ins).getOpcode() != FNEG || next(ins).getOpcode() != INEG)
                    continue;
                m.instructions.insertBefore(ins,
                                            new VarInsnNode(ILOAD, (m.access & ACC_STATIC) == 0 ? 1 : 0));
                m.instructions.set(ins, hook("roundNegativePower", "(FI)I"));
                hits++;
            }
        }
        if (hits != 1)
            throw new IOException("Changed full Fabric shelf-power normalization (" + hits + ")");
        var writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
    static void add(TransformPlan p) {
        patch(p, ITEM + "Item", "stack-sensitive remainder", n -> {
            var m = method(n, "getCraftingRemainder", "(" + T + ")" + TEMPLATE);
            m.visitVarInsn(ALOAD, 0);
            m.visitMethodInsn(INVOKEVIRTUAL, n.name, "getCraftingRemainder", "()" + TEMPLATE, false);
            m.visitInsn(ARETURN);
        });
        patch(p, STACK, "stack recipe remainder", n -> {
            var m = method(n, "getCraftingRemainder", "()" + TEMPLATE);
            m.visitVarInsn(ALOAD, 0);
            m.visitMethodInsn(INVOKESTATIC, HOOK, "remainder", "(" + T + ")" + TEMPLATE, false);
            m.visitInsn(ARETURN);
        });
        patch(p, ITEM + "ItemInstance", "item-instance remainder",
              n -> n.interfaces.add("net/neoforged/neoforge/common/extensions/ItemInstanceExtension"));
        for (String owner : List.of("CraftingRecipe", "BannerDuplicateRecipe", "BookCloningRecipe",
                                    "BrewingStandBlockEntity", "AbstractFurnaceBlockEntity")) {
            String target = (owner.endsWith("Entity") ? WORLD + "block/entity/" : ITEM + "crafting/") + owner;
            patch(p, target, "remaining items", n -> {
                int hits = 0;
                for (var m : n.methods)
                    for (var ins : m.instructions.toArray())
                        if (ins instanceof MethodInsnNode call && call.owner.equals(ITEM + "Item") &&
                            call.name.equals("getCraftingRemainder") && call.desc.equals("()" + TEMPLATE)) {
                            var arg = new InsnList();
                            if (owner.equals("AbstractFurnaceBlockEntity")) {
                                // The vanilla branch and its redirect remain intact for a full Fabric stack.
                                var pass = new LabelNode();
                                var head = new InsnList();
                                head.add(load(0));
                                head.add(load(1));
                                head.add(hook("consumePlatformFuel",
                                              "(Lnet/minecraft/core/NonNullList;" + T + ")Z"));
                                head.add(new JumpInsnNode(IFEQ, pass));
                                head.add(new InsnNode(RETURN));
                                head.add(pass);
                                head.add(new FrameNode(F_NEW, 2,
                                                       new Object[] {"net/minecraft/core/NonNullList", STACK},
                                                       0, null));
                                m.instructions.insertBefore(m.instructions.getFirst(), head);
                                hits++;
                                continue;
                            } else if (owner.equals("CraftingRecipe")) {
                                var store =
                                    Arrays.stream(m.instructions.toArray())
                                        .filter(x
                                                -> x instanceof MethodInsnNode c && c.owner.equals(STACK) &&
                                                       c.name.equals("getItem"))
                                        .findFirst()
                                        .orElseThrow();
                                int slot = m.maxLocals++;
                                var save = new InsnList();
                                save.add(new InsnNode(DUP));
                                save.add(new VarInsnNode(ASTORE, slot));
                                m.instructions.insertBefore(store, save);
                                arg.add(load(slot));
                            } else {
                                var get = previous(call);
                                if (!(get instanceof MethodInsnNode g) || !g.owner.equals(STACK) ||
                                    !g.name.equals("getItem"))
                                    throw new IllegalStateException(owner + " stack");
                                var input = (VarInsnNode)previous(get);
                                arg.add(load(input.var));
                            }
                            arg.add(hook(
                                (owner.equals("CraftingRecipe") || owner.equals("BrewingStandBlockEntity"))
                                    ? "redirectedRemainder"
                                    : "recipeRemainder",
                                "(" + TEMPLATE + T + ")" + TEMPLATE));
                            m.instructions.insert(ins, arg);
                            hits++;
                        }
                expect(hits, 1, target);
            });
        }
        patch(p, BLOCK, "provided shelf power", n -> {
            var m = method(n, "getProvidedEnchantmentPower", "(" + S + G + P + ")F");
            m.visitVarInsn(ALOAD, 1);
            m.visitVarInsn(ALOAD, 2);
            m.visitVarInsn(ALOAD, 3);
            m.visitMethodInsn(INVOKESTATIC, HOOK, "provided", "(" + S + G + P + ")F", false);
            m.visitInsn(FRETURN);
        });
        patch(p, WORLD + "block/EnchantingTableBlock", "shelf access", n -> {
            int hits = 0;
            for (var m : n.methods)
                if (m.name.equals("isValidBookShelf"))
                    for (var ins : m.instructions.toArray())
                        if (ins instanceof FieldInsnNode f && f.name.equals("ENCHANTMENT_POWER_PROVIDER")) {
                            var save = new InsnList();
                            int slot = m.maxLocals++;
                            save.add(new InsnNode(DUP));
                            save.add(new VarInsnNode(ASTORE, slot));
                            m.instructions.insertBefore(ins, save);
                            var call = next(ins);
                            var extra = new InsnList();
                            extra.add(load(slot));
                            extra.add(load(0));
                            extra.add(load(1));
                            extra.add(load(2));
                            extra.add(hook("provider", "(Z" + S + L + P + P + ")Z"));
                            m.instructions.insert(call, extra);
                            hits++;
                        }
            expect(hits, 1, n.name);
        });
        patch(p, "net/minecraft/world/inventory/EnchantmentMenu", "fractional bookshelf power", n -> {
            int hits = 0;
            for (var m : n.methods)
                for (var ins : m.instructions.toArray())
                    if (ins instanceof MethodInsnNode call && call.name.equals("isValidBookShelf")) {
                        int count = local(m, "bookcases");
                        for (var i : m.instructions.toArray())
                            if (i instanceof IincInsnNode inc && inc.var == count) {
                                var a = new InsnList();
                                a.add(new VarInsnNode(ILOAD, count));
                                a.add(load(local(m, "level")));
                                a.add(load(local(m, "pos")));
                                a.add(load(local(m, "offset")));
                                a.add(hook("addPower", "(I" + L + P + P + ")I"));
                                a.add(new VarInsnNode(ISTORE, count));
                                m.instructions.insertBefore(i, a);
                                m.instructions.remove(i);
                                hits++;
                            } else if (i instanceof VarInsnNode v && v.getOpcode() == ILOAD &&
                                       v.var == count) {
                                m.instructions.insert(i, hook("bookcases", "(I)I"));
                                hits++;
                            }
                    }
            expect(hits, 2, n.name);
        });
        patch(p, ITEM + "enchantment/EnchantmentHelper", "primary enchantment eligibility", n -> {
            int hits = 0;
            for (var m : n.methods)
                for (var i : m.instructions.toArray())
                    if (i instanceof MethodInsnNode call && call.name.equals("isPrimaryItem") &&
                        call.desc.equals("(" + T + ")Z")) {
                        var extra = new InsnList();
                        extra.add(load(0));
                        extra.add(load(2));
                        extra.add(hook("primary", "(Z" + T + H + ")Z"));
                        m.instructions.insert(i, extra);
                        // Vanilla's OR with 'isBook' must not reverse a custom item's decision.
                        var book =
                            Arrays.stream(m.instructions.toArray())
                                .filter(
                                    x -> x instanceof VarInsnNode v && v.getOpcode() == ILOAD && v.var == 1)
                                .findFirst()
                                .orElseThrow();
                        m.instructions.insert(book, hook("bookFallback", "(Z)Z"));
                        hits++;
                    }
            expect(hits, 1, n.name);
        });
        patch(p, "net/minecraft/world/inventory/ArmorSlot", "equipment slot veto", n -> {
            int hits = 0;
            for (var m : n.methods)
                if (m.name.equals("mayPlace"))
                    for (var i : m.instructions.toArray())
                        if (i instanceof MethodInsnNode call && call.name.equals("isEquippableInSlot")) {
                            m.instructions.set(i, hook("equip", "(L" + ENTITY + "LivingEntity;" + T + "L" +
                                                                    ENTITY + "EquipmentSlot;)Z"));
                            hits++;
                        }
            expect(hits, 1, n.name);
        });
        patch(p, "net/minecraft/core/dispenser/EquipmentDispenseItemBehavior", "dispenser equipment veto",
              n -> {
                  int hits = 0;
                  for (var m : n.methods)
                      if (m.name.equals("dispenseEquipment"))
                          for (var ins : m.instructions.toArray())
                              if (ins instanceof MethodInsnNode c &&
                                  c.name.equals("getEquipmentSlotForItem")) {
                                  var store = next(ins);
                                  var forward = new LabelNode();
                                  var a = new InsnList();
                                  a.add(load(local(m, "target")));
                                  a.add(load(local(m, "dispensed")));
                                  a.add(load(((VarInsnNode)store).var));
                                  a.add(hook("equip", "(L" + ENTITY + "LivingEntity;" + T + "L" + ENTITY +
                                                          "EquipmentSlot;)Z"));
                                  a.add(new JumpInsnNode(IFNE, forward));
                                  a.add(new InsnNode(ICONST_0));
                                  a.add(new InsnNode(IRETURN));
                                  a.add(forward);
                                  a.add(new FrameNode(
                                      F_NEW, 6,
                                      new Object[] {"net/minecraft/core/dispenser/BlockSource", STACK, POS,
                                                    "java/util/List", ENTITY + "LivingEntity",
                                                    ENTITY + "EquipmentSlot"},
                                      0, null));
                                  m.instructions.insert(store, a);
                                  hits++;
                              }
                  expect(hits, 1, n.name);
              });
        for (String name : List.of("LivingEntity", "Leashable", "item/ItemEntity", "ExperienceOrb",
                                   "vehicle/boat/AbstractBoat")) {
            patch(p, ENTITY + name, "movement surface friction", n -> {
                int hits = 0;
                for (var m : n.methods)
                    for (var i : m.instructions.toArray())
                        if (i instanceof MethodInsnNode c && c.name.equals("getFriction") &&
                            c.owner.equals(BLOCK)) {
                            var get = previous(i);
                            if (!(get instanceof MethodInsnNode block) || !block.name.equals("getBlock"))
                                throw new IllegalStateException("Friction block state");
                            var a = new InsnList();
                            a.add(load(0));
                            a.add(new MethodInsnNode(INVOKEVIRTUAL, ENTITY + "Entity", "level", "()" + L,
                                                     false));
                            if (name.equals("LivingEntity"))
                                a.add(load(local(m, "posBelow")));
                            else if (name.endsWith("Boat"))
                                a.add(load(local(m, "blockPos")));
                            else {
                                a.add(load(0));
                                a.add(new MethodInsnNode(INVOKEVIRTUAL, ENTITY + "Entity",
                                                         "getBlockPosBelowThatAffectsMyMovement", "()" + P,
                                                         false));
                            }
                            a.add(load(0));
                            a.add(hook("friction", "(" + S + R + P + E + ")F"));
                            m.instructions.insertBefore(get, a);
                            m.instructions.remove(get);
                            m.instructions.remove(i);
                            hits++;
                        }
                expect(hits, 1, n.name);
            });
        }
        FireExtensions62.add(p);
    }
}
