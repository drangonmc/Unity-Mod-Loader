package qa.unity50.effects;
import net.minecraft.commands.Commands;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.Level;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
@Mod("unity50effects")
public final class EffectChecks {
    private static class Subject extends Pig {
        Subject(Level level){super(EntityTypes.PIG,level);}
        void advance(){tickEffects();}
    }
    public EffectChecks(){
        int[] calls=new int[3];var game=NeoForge.EVENT_BUS;
        game.addListener(MobEffectEvent.Applicable.class,e->{if(e.getEntity() instanceof Subject){
            calls[0]++;if(e.getEffectInstance().getEffect()==MobEffects.SLOWNESS)e.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);}});
        game.addListener(MobEffectEvent.Added.class,e->{if(e.getEntity() instanceof Subject)calls[1]++;});
        game.addListener(MobEffectEvent.Expired.class,e->{if(e.getEntity() instanceof Subject && calls[2]++==0)e.setCanceled(true);});
        game.addListener(RegisterCommandsEvent.class,e->e.getDispatcher().register(Commands.literal("unity50effects").requires(s->s.getEntity()==null).executes(ctx->{
            java.util.Arrays.fill(calls,0);var subject=new Subject(ctx.getSource().getLevel());
            if(subject.addEffect(new MobEffectInstance(MobEffects.SLOWNESS,1)) || subject.hasEffect(MobEffects.SLOWNESS))throw new AssertionError("Application veto");
            if(!subject.addEffect(new MobEffectInstance(MobEffects.SPEED,1)))throw new AssertionError("Effect application");
            subject.advance();if(!subject.hasEffect(MobEffects.SPEED))throw new AssertionError("Expiry veto");
            subject.advance();if(subject.hasEffect(MobEffects.SPEED) || !java.util.Arrays.equals(calls,new int[]{2,1,2}))throw new AssertionError("Expiry resume "+java.util.Arrays.toString(calls));
            System.out.println("U50 EFFECTS application denied; expiry cancelled then resumed");return 1;
        })));
    }
}
