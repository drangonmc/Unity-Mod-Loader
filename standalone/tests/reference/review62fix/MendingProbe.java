package qa.review62;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.*;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod("repairprobe")
public final class MendingProbe {
    static final Identifier ID = Identifier.parse("repairprobe:wrench");
    public static final class Wrench extends Item {
        public Wrench() { super(new Properties().setId(ResourceKey.create(Registries.ITEM, ID)).durability(80)); }
        private static int writes;
        public int getMaxDamage(ItemStack stack) {return 96;}
        public boolean isDamaged(ItemStack stack) {return stack.getDamageValue() >= 20;}
        public int getDamage(ItemStack stack) {return stack.getOrDefault(net.minecraft.core.component.DataComponents.DAMAGE,0);}
        public void setDamage(ItemStack stack,int damage) {
            writes++;
            stack.set(net.minecraft.core.component.DataComponents.DAMAGE,Math.clamp(damage,0,stack.getMaxDamage()));
        }
        public float getXpRepairRatio(ItemStack stack) { return 2F; }
    }
    public MendingProbe(IEventBus bus) {
        var items = DeferredRegister.create(Registries.ITEM, "repairprobe");
        items.register("wrench", Wrench::new);
        items.register(bus);
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
            var server = e.getServer();
            var level = server.overworld();
            var p = new ServerPlayer(server, level, new GameProfile(new UUID(0, 500), "RepairWitness"), ClientInformation.createDefault());
            var orb = new ExperienceOrb(level, 0, 100, 0, 4);
            var stack = new ItemStack(BuiltInRegistries.ITEM.getValue(ID));
            stack.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING), 1);
            p.setItemInHand(InteractionHand.MAIN_HAND, stack);
            stack.setDamageValue(10);
            if (stack.getMaxDamage()!=96 || stack.isDamaged() || stack.getDamageValue()!=10 ||
                    !((IItemExtension)stack.getItem()).isDamageable(stack)) throw new AssertionError("stack access");
            stack.setDamageValue(40);
            if (!stack.isDamaged() || Wrench.writes<2) throw new AssertionError("item access");
            try {
                var method = ExperienceOrb.class.getDeclaredMethod("repairPlayerItems", ServerPlayer.class, int.class);
                method.setAccessible(true);
                int rest = (int)method.invoke(orb, p, 4);
                if (((IItemStackExtension)(Object)stack).getXpRepairRatio() != 2F || stack.getDamageValue() != 24 || rest != 0)
                    throw new AssertionError("Mending observed damage=" + stack.getDamageValue() + " xpLeft=" + rest);
                System.out.println("REPAIR62 ratio=2 before=40 after=24 used=4");
            } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
        });
    }
}
