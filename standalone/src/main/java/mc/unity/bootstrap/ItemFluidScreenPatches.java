package mc.unity.bootstrap;
import java.lang.classfile.*;
import java.lang.constant.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;
final class ItemFluidScreenPatches {
    static void add(TransformPlan plan,boolean client){
        String stack="net/minecraft/world/item/ItemStack",item="net/minecraft/world/item/Item",attr="net/minecraft/world/item/component/ItemAttributeModifiers";
        var modifiers=ClassDesc.ofInternalName(attr);var st=ClassDesc.ofInternalName(stack);var itemType=ClassDesc.ofInternalName(item);
        plan.add(stack,TransformPlan.Stage.EXTENSIONS, 34,"NeoForge item attributes","stack modifiers",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->
            b.withMethodBody("getAttributeModifiers",MethodTypeDesc.of(modifiers),ClassFile.ACC_PUBLIC,c->c.aload(0).invokestatic(ClassDesc.of("mc.unity.adapter.neoforge.CreatorIds"),"attributes",MethodTypeDesc.of(modifiers,st)).areturn()))));
        plan.add(item,TransformPlan.Stage.EXTENSIONS, 34,"NeoForge item attributes","default modifiers",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->
            b.withMethodBody("getDefaultAttributeModifiers",MethodTypeDesc.of(modifiers,st),ClassFile.ACC_PUBLIC,c->c.getstatic(modifiers,"EMPTY",modifiers).areturn()))));
        String hover="(Lnet/neoforged/neoforge/fluids/FluidStack;Lnet/minecraft/world/item/Item$TooltipContext;Lnet/minecraft/world/item/component/TooltipDisplay;Ljava/util/function/Consumer;Lnet/minecraft/world/item/TooltipFlag;)V";
        plan.add("net/minecraft/world/level/material/Fluid",TransformPlan.Stage.EXTENSIONS, 34,"NeoForge fluids","hover callback",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->
            b.withMethodBody("appendHoverText",MethodTypeDesc.ofDescriptor(hover),ClassFile.ACC_PUBLIC,c->c.return_()))));
        if(!client)return;
        String screen="net/minecraft/client/gui/screens/inventory/AbstractContainerScreen";var owner=ClassDesc.ofInternalName(screen);
        plan.add(screen,TransformPlan.Stage.EXTENSIONS, 34,"NeoForge container screen","layout getters",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->{
            for(var pair:Map.of("getLeftPos","leftPos","getTopPos","topPos","getImageWidth","imageWidth","getImageHeight","imageHeight","getHoveredSlot","hoveredSlot").entrySet()){
                var field=m.fields().stream().filter(f->f.fieldName().equalsString(pair.getValue())).findFirst().orElseThrow();var t=field.fieldTypeSymbol();
                b.withMethodBody(pair.getKey(),MethodTypeDesc.of(t),ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(owner,pair.getValue(),t).return_(TypeKind.from(t)));
            }
        })));
        var gui=ClassDesc.of("net.minecraft.client.gui.GuiGraphicsExtractor");var bridge=ClassDesc.of("mc.unity.client.TooltipScreens");
        String font="Lnet/minecraft/client/gui/Font;Ljava/util/List;II",pos="Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;",id="Lnet/minecraft/resources/Identifier;", held="L"+stack+";";
        plan.add("net/minecraft/client/gui/GuiGraphicsExtractor",TransformPlan.Stage.EXTENSIONS, 34,"NeoForge tooltips","item-aware overloads",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->{
            var it=new ArrayList<ClassDesc>();m.interfaces().forEach(i->it.add(i.asSymbol()));it.add(bridge.nested("Scheduler"));b.withInterfaceSymbols(it);
            var schedule=MethodTypeDesc.ofDescriptor("("+font+pos+id+"Z)V");b.withMethodBody("unitySchedule",schedule,ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1).aload(2).iload(3).iload(4).aload(5).aload(6).iload(7).invokevirtual(gui,"setTooltipForNextFrameInternal",schedule).return_());
            var first=MethodTypeDesc.ofDescriptor("("+font+held+id+")V");
            b.withMethodBody("setComponentTooltipFromElementsForNextFrame",first,ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1).aload(2).iload(3).iload(4).aload(5).aload(6).invokestatic(bridge,"elements",first.insertParameterTypes(0,gui)).return_());
            var second=MethodTypeDesc.ofDescriptor("("+font+pos+id+held+")V");b.withMethodBody("tooltip",second,ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1).aload(2).iload(3).iload(4).aload(5).aload(6).aload(7).invokestatic(bridge,"tooltip",second.insertParameterTypes(0,gui)).return_());
        })));
        var model=ClassDesc.of("net.minecraft.client.renderer.block.dispatch.BlockStateModel");var state=ClassDesc.of("net.minecraft.world.level.block.state.BlockState");var world=ClassDesc.of("net.minecraft.client.renderer.block.BlockAndTintGetter");var bp=ClassDesc.of("net.minecraft.core.BlockPos");
        var models=ClassDesc.of("net.minecraft.client.renderer.block.BlockStateModelSet");var material=ClassDesc.of("net.minecraft.client.resources.model.sprite.Material$Baked");
        plan.add("net/minecraft/client/renderer/block/BlockStateModelSet",TransformPlan.Stage.EXTENSIONS, 34,"NeoForge block models","contextual particle material",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->b.withMethodBody("getParticleMaterial",MethodTypeDesc.of(material,state,world,bp),ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1).invokevirtual(models,"get",MethodTypeDesc.of(model,state)).aload(2).aload(3).aload(1).invokeinterface(model,"particleMaterial",MethodTypeDesc.of(material,world,bp,state)).areturn()))));
    }
}
