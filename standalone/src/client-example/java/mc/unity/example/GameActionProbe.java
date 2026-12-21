package mc.unity.example;
import com.google.gson.*;
import mc.unity.core.TabPages;
import mc.unity.adapter.neoforge.NeoBus;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
/** Loopback-only, normal LocalPlayer/MultiPlayerGameMode calls. State queries observe the live client level. */
final class GameActionProbe {
    private java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> completions;
    private double walkStart;
    private BlockPos mining;
    private Direction face;
    boolean run(Minecraft mc, String action, JsonObject req, JsonObject out, boolean first, int elapsed) {
        var me = mc.player;
        int slot = req.has("slot") ? req.get("slot").getAsInt() : 0;
        if(action.equals("qaCraft62")){
            if(!(me.containerMenu instanceof net.minecraft.world.inventory.CraftingMenu menu))throw new IllegalStateException("No crafting grid");
            if(first){
                var source=menu.slots.stream().filter(v->v.container==me.getInventory() && v.hasItem() &&
                    BuiltInRegistries.ITEM.getKey(v.getItem().getItem()).toString().equals("surfacefabric:token")).findFirst().orElseThrow();
                if(!menu.getCarried().isEmpty() || !menu.getSlot(1).getItem().isEmpty())throw new IllegalStateException("Occupied grid");
                mc.gameMode.handleContainerInput(menu.containerId,source.index,0,net.minecraft.world.inventory.ContainerInput.PICKUP,me);
                mc.gameMode.handleContainerInput(menu.containerId,1,0,net.minecraft.world.inventory.ContainerInput.PICKUP,me);
            }
            if(menu.getSlot(0).getItem().is(Items.EMERALD) && menu.getCarried().isEmpty())
                mc.gameMode.handleContainerInput(menu.containerId,0,0,net.minecraft.world.inventory.ContainerInput.QUICK_MOVE,me);
            if(!menu.getSlot(1).getItem().is(Items.DIAMOND))return false;
            out.addProperty("remainder",BuiltInRegistries.ITEM.getKey(menu.getSlot(1).getItem().getItem()).toString());return true;
        }
        if(action.equals("qaSurface61")){
            var pos=new BlockPos(req.get("x").getAsInt(),req.get("y").getAsInt(),req.get("z").getAsInt());
            if(!mc.level.hasChunkAt(pos))return false;
            var state=mc.level.getBlockState(pos);
            var forge=(net.minecraftforge.common.extensions.IForgeBlockState)(Object)state;
            var neo=(net.neoforged.neoforge.common.extensions.IBlockStateExtension)(Object)state;
            var side=Direction.NORTH;
            out.addProperty("forgeAppearance",forge.getAppearance(net.minecraft.client.renderer.block.BlockAndTintGetter.EMPTY,pos,side,state,pos)==state);
            out.addProperty("neoAppearance",neo.getAppearance(mc.level,pos,side,state,pos)==state);
            out.addProperty("light",neo.getLightEmission(mc.level,pos));
            out.addProperty("worldLight",mc.level.getLightEmission(pos));
            out.addProperty("rotated",neo.rotate(mc.level,pos,net.minecraft.world.level.block.Rotation.CLOCKWISE_90).toString());
            var item=new ItemStack(state.getBlock());
            out.addProperty("forgeCreator",((net.minecraftforge.common.extensions.IForgeItem)item.getItem()).getCreatorModId(item));
            out.addProperty("neoCreator",((net.neoforged.neoforge.common.extensions.IItemExtension)item.getItem()).getCreatorModId(mc.level.registryAccess(),item));
            return true;
        }
        if(action.equals("qaMining61")){
            BlockPos pos=new BlockPos(req.get("x").getAsInt(),req.get("y").getAsInt(),req.get("z").getAsInt());
            if(!mc.level.hasChunkAt(pos))return false;
            me.getInventory().setSelectedSlot(slot);
            var state=mc.level.getBlockState(pos);
            out.addProperty("block",BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            out.addProperty("tool",BuiltInRegistries.ITEM.getKey(me.getMainHandItem().getItem()).toString());
            me.lookAt(EntityAnchorArgument.Anchor.EYES,net.minecraft.world.phys.Vec3.atCenterOf(pos));
            out.addProperty("ground",me.onGround());
            out.addProperty("sneaking",me.isShiftKeyDown());
            out.addProperty("w",BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(pos.west()).getBlock()).toString());
            out.addProperty("listeners",NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.PlayerEvent.BreakSpeed.class));
            out.addProperty("progress",state.getDestroyProgress(me,mc.level,pos));
            var west=mc.level.getBlockState(pos.west());
            float raw=me.getMainHandItem().getDestroySpeed(state);
            out.addProperty("westMineable",west.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE));
            out.addProperty("centerMineable",state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE));
            out.addProperty("eventSpeed",net.neoforged.neoforge.event.EventHooks.getBreakSpeed(me,state,raw,pos));
            out.addProperty("rawSpeed",raw);
            out.addProperty("westProgress",west.getDestroyProgress(me,mc.level,pos.west()));
            out.addProperty("yaw",me.getYRot());
            out.addProperty("pitch",me.getXRot());
            out.addProperty("correctTool",me.hasCorrectToolForDrops(state));
            out.addProperty("damage",me.getMainHandItem().getDamageValue());
            return true;
        }
        if(action.equals("qaInventory51")){
            mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));return true;
        }
        if(action.endsWith("51")){
            try{
                var observer=Class.forName("qa.unity51.JeiUi",true,mc.getClass().getClassLoader());
                return (boolean)observer.getMethod("action",Minecraft.class,String.class,JsonObject.class,JsonObject.class,boolean.class,int.class)
                    .invoke(null,mc,action,req,out,first,elapsed);
            }catch(ReflectiveOperationException failure){throw new IllegalStateException(action,failure.getCause()==null?failure:failure.getCause());}
        }
        if (action.endsWith("45"))return ClientActions45.run(mc,action,req,out,first,elapsed);
        if (action.endsWith("44"))return ClientActions44.run(mc,action,req,out,first,elapsed);
        if (action.endsWith("43")) return ClientActions43.run(mc,action,req,out,first,elapsed);
        if (action.endsWith("42")) return ClientActions42.run(mc,action,req,out,first,elapsed);
        switch (action) {
            case "qaRegistryData" -> {
                try {
                    var probe = Class.forName("qa.registry.NestedDataProbe", false, me.getClass().getClassLoader());
                    out.addProperty("value", (int)probe.getMethod("read").invoke(null));
                } catch (ReflectiveOperationException ex) {throw new IllegalStateException(ex);}
            }
            case "qaChannels" -> {
                var peer=(mc.unity.core.PlayNetwork.Peer)(Object)mc.getConnection();
                for(String id:new String[]{"blockrunner:handshake","puzzleslib:handshake","qa_missing:handshake"})
                    out.addProperty(id,peer.hasChannel(new net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<>(net.minecraft.resources.Identifier.parse(id))));
            }
            case "qaWorldExtensions" -> {
                try {out.add("client",WorldInspection.client(mc));} catch(Exception e){throw new IllegalStateException(e);}
            }
            case "qaWalk" -> {
                if (first) {
                    walkStart = me.getZ();
                    me.setYRot(0);
                    me.setXRot(0);
                    me.setSprinting(false);
                }
                mc.options.keyUp.setDown(elapsed < 38);
                if (elapsed < 50) return false;
                out.addProperty("distance", me.getZ()-walkStart);
                out.addProperty("startZ", walkStart);
                out.addProperty("endZ", me.getZ());
            }
            case "qaScreen61" -> {
                out.addProperty("screen",mc.gui.screen()==null?"":mc.gui.screen().getClass().getName());
            }
            case "qaClose61" -> {mc.gui.setScreen(null);}
            case "qaOpenBinding61" -> {
                String name=req.get("name").getAsString();
                var mapping=java.util.Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals(name)).findFirst().orElseThrow();
                var key=com.mojang.blaze3d.platform.InputConstants.getKey(mapping.saveString());
                if(!key.getName().equals("key.keyboard.f8"))throw new AssertionError("unexpected active world map binding "+key);
                try {
                    var type=java.lang.invoke.MethodType.methodType(void.class,long.class,int.class,net.minecraft.client.input.KeyEvent.class);
                    var handler=java.lang.invoke.MethodHandles.privateLookupIn(net.minecraft.client.KeyboardHandler.class,java.lang.invoke.MethodHandles.lookup()).findVirtual(net.minecraft.client.KeyboardHandler.class,"keyPress",type);
                    var event=new net.minecraft.client.input.KeyEvent(key.getValue(),0,0);
                    handler.invoke(mc.keyboardHandler,mc.getWindow().handle(),1,event);
                    handler.invoke(mc.keyboardHandler,mc.getWindow().handle(),0,event);
                    out.addProperty("key",key.getValue());
                }catch(Throwable failure){throw new IllegalStateException(failure);}
            }
            case "qaKeyPress" -> {
                String name=req.get("name").getAsString();
                var matches=java.util.Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals(name)).toList();
                if(matches.size()!=1)throw new IllegalStateException("Expected one key binding "+name+": "+matches.size());
                var key=matches.getFirst().getDefaultKey();
                net.minecraft.client.KeyMapping.set(key,true);
                net.minecraft.client.KeyMapping.set(key,false);
            }
            case "qaFlight" -> {
                if(!me.getAbilities().mayfly)throw new IllegalStateException("Flight not available");
                me.getAbilities().flying=true;me.onUpdateAbilities();
            }
            case "qaSelect" -> {
                me.getInventory().setSelectedSlot(slot);
            }
            case "qaNearby" -> {
                var center=new Vec3(req.get("x").getAsDouble(),req.get("y").getAsDouble(),req.get("z").getAsDouble());
                if (!mc.level.hasChunkAt(BlockPos.containing(center))) return false;
                var items=new JsonObject();var living=new JsonArray();
                var box=new AABB(center,center).inflate(2.6);
                for (var entity:mc.level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,box)) {
                    if (entity.distanceToSqr(center)>2.6*2.6) continue;
                    if (entity instanceof net.minecraft.world.entity.item.ItemEntity item) {
                        var stack=item.getItem();
                        String id=BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                        items.addProperty(id,(items.has(id)?items.get(id).getAsInt():0)+stack.getCount());
                    } else if (entity instanceof net.minecraft.world.entity.LivingEntity mob && !mob.isDeadOrDying()) {
                        var row=new JsonObject();
                        row.addProperty("kind",BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString());
                        row.addProperty("health",mob.getHealth());living.add(row);
                    }
                }
                out.add("items",items);out.add("living",living);
            }
            case "qaTransferState" -> {
                var pos=new BlockPos(req.get("x").getAsInt(),req.get("y").getAsInt(),req.get("z").getAsInt());
                var state=mc.level.getBlockState(pos);
                out.addProperty("state",net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(state));
                var be=mc.level.getBlockEntity(pos);
                if(be!=null)out.addProperty("nbt",be.saveWithFullMetadata(mc.level.registryAccess()).toString());
            }
            case "qaMachineAttachments","qaAttachmentView" -> {
                try {out.addProperty("values",(String)Class.forName(action.equals("qaMachineAttachments")?"qa.unity33.Routes":"qa.unity32.SyncProbe",true,mc.unity.core.Attachments.class.getClassLoader()).getMethod("inspect",net.minecraft.world.entity.player.Player.class).invoke(null,me));}
                catch(ReflectiveOperationException ex){throw new IllegalStateException("Attachment witness",ex);}
            }
            case "qaKey63" -> {
                String key=req.get("name").getAsString();
                var binding=java.util.Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals(key)).findFirst().orElseThrow();
                binding.setDown(req.get("down").getAsBoolean());
                out.addProperty("held",binding.isDown());
            }
            case "qaServerCompletions63" -> {
                var connection=mc.getConnection();String input=req.get("command").getAsString();
                if(first)completions=connection.getSuggestionsProvider().customSuggestion(connection.getCommands()
                    .parse(input,connection.getSuggestionsProvider()).getContext().build(input));
                if(!completions.isDone())return false;
                var choices=new JsonArray();
                completions.join().getList().forEach(v->choices.add(v.getText()));
                out.add("choices",choices);out.addProperty("tree",connection.getCommands().getRoot().getChild("u63tree")!=null);
            }
            case "qaCompletions" -> {
                var connection=mc.getConnection();var commands=connection.getCommands();
                if(first)completions=commands.getCompletionSuggestions(commands.parse(req.get("command").getAsString(),connection.getSuggestionsProvider()));
                if(!completions.isDone())return false;
                var choices=new JsonArray();completions.join().getList().forEach(v->choices.add(v.getText()));out.add("choices",choices);
            }
            case "qaSees" -> {
                String name=req.get("name").getAsString();
                out.addProperty("tracked",mc.level.players().stream().anyMatch(other->other.getGameProfile().name().equals(name)));
            }
            case "qaPrism41" -> {
                var color=net.minecraft.network.chat.TextColor.parseColor("#8012ab34").getOrThrow();
                try{
                    var prism=Class.forName("com.anthonyhilyard.prism.util.IColor",true,net.minecraft.client.Minecraft.class.getClassLoader());
                    out.addProperty("extended",prism.isInstance(color));out.addProperty("value",Integer.toUnsignedString(color.getValue(),16));
                }catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}
            }
            case "qaDurability41" -> {
                var item=me.getInventory().getItem(slot);
                var lines=item.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc.level),me,net.minecraft.world.item.TooltipFlag.Default.NORMAL);
                out.addProperty("tooltip",lines.stream().map(net.minecraft.network.chat.Component::getString).toList().toString());
            }
            case "qaBHMenu41" -> {
                if(first){
                    var mod=net.minecraftforge.fml.ModList.getModContainerById("bhmenu").orElseThrow();
                    var factory=net.minecraftforge.client.ConfigScreenHandler.getScreenFactoryFor(mod.getModInfo()).orElseThrow();
                    mc.gui.setScreen(factory.apply(mc,mc.gui.screen()));return false;
                }
                if(elapsed<4)return false;
                var screen=java.util.Objects.requireNonNull(mc.gui.screen());
                out.addProperty("screen",screen.getClass().getName());out.addProperty("controls",screen.children().size());
                mc.gui.setScreen(null);
            }
            case "qaPaddle41" -> {
                if(!(me.getVehicle() instanceof net.minecraft.world.entity.vehicle.boat.AbstractBoat))throw new IllegalStateException("Expected to be riding a boat");
                me.getInventory().setSelectedSlot(slot);
                mc.options.keyUp.setDown(true);
                try{
                    if(elapsed<18)return false;
                    var renderer=mc.getEntityRenderDispatcher().getItemInHandRenderer();
                    var height=renderer.getClass().getDeclaredField("mainHandHeight");height.setAccessible(true);
                    out.addProperty("height",height.getFloat(renderer));out.addProperty("rowing",me.isHandsBusy());
                    out.addProperty("item",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(me.getMainHandItem().getItem()).toString());
                    out.addProperty("x",me.getX());out.addProperty("z",me.getZ());
                }catch(ReflectiveOperationException failure){throw new IllegalStateException(failure);}
                finally{if(elapsed>=18)mc.options.keyUp.setDown(false);}
            }
            case "qaKeyPulse" -> {
                try{
                    var type=java.lang.invoke.MethodType.methodType(void.class,long.class,int.class,net.minecraft.client.input.KeyEvent.class);
                    var method=java.lang.invoke.MethodHandles.privateLookupIn(net.minecraft.client.KeyboardHandler.class,java.lang.invoke.MethodHandles.lookup()).findVirtual(net.minecraft.client.KeyboardHandler.class,"keyPress",type);
                    var key=new net.minecraft.client.input.KeyEvent(301,0,0);
                    for(int keyAction:new int[]{1,2,0})method.invoke(mc.keyboardHandler,mc.getWindow().handle(),keyAction,key);
                    out.addProperty("key",301);
                }catch(Throwable e){throw new IllegalStateException("Calling the game key handler",e);}
            }
            case "qaMenuClosed" -> out.addProperty("closed",me.containerMenu==me.inventoryMenu && mc.gui.screen()==null);
            case "qaChat" -> mc.getConnection().sendChat(req.get("text").getAsString());
            case "qaCommand" -> {
                mc.getConnection().sendCommand(req.get("cmd").getAsString());
            }
            case "qaRespawn" -> {
                if (!me.isDeadOrDying())
                    throw new IllegalStateException("Player has not died");
                me.respawn();
            }
            case "qaSneak" -> {
                mc.options.keyShift.setDown(req.get("down").getAsBoolean());
            }
            case "qaNewContent" -> {
                var id = net.minecraft.resources.Identifier.parse(req.get("id").getAsString());
                var item = BuiltInRegistries.ITEM.getOptional(id).orElseThrow();
                CreativeModeTabs.tryRebuildTabContents(
                    mc.level.enabledFeatures(), true, mc.level.registryAccess());
                var tabs = new JsonArray();
                for (var tab : CreativeModeTabs.allTabs())
                    if (tab.getDisplayItems().stream().anyMatch(stack -> stack.is(item)))
                        tabs.add(BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab).toString());
                out.add("tabs", tabs);
                var resource = net.minecraft.resources.Identifier.parse(req.get("texture").getAsString());
                var texture = mc.getResourceManager().getResource(resource).orElseThrow();
                out.addProperty("pack", texture.sourcePackId());
                try (var input = texture.open()) {
                    out.addProperty("textureSHA256",
                        java.util.HexFormat.of().formatHex(
                            java.security.MessageDigest.getInstance("SHA-256").digest(input.readAllBytes())));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
            case "qaTabScreen" -> {
                var screen = new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(
                    me, mc.level.enabledFeatures(), true);
                mc.gui.setScreen(screen);
                try {
                    var tab =
                        BuiltInRegistries.CREATIVE_MODE_TAB
                            .getOptional(net.minecraft.resources.Identifier.parse(req.get("tab").getAsString()))
                            .orElseThrow();
                    var field = screen.getClass().getDeclaredField("selectedTab");
                    field.setAccessible(true);
                    for (int i = 0; i < 8 && !TabPages.visible().contains(tab); i++)
                        screen.keyPressed(new net.minecraft.client.input.KeyEvent(267, 0, 0));
                    if (!TabPages.visible().contains(tab))
                        throw new IllegalStateException("Tab not available on any page");
                    var x = screen.getClass().getDeclaredMethod("getTabX", CreativeModeTab.class);
                    var y = screen.getClass().getDeclaredMethod("getTabY", CreativeModeTab.class);
                    x.setAccessible(true);
                    y.setAccessible(true);
                    var base = net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class;
                    var left = base.getDeclaredField("leftPos");
                    var top = base.getDeclaredField("topPos");
                    left.setAccessible(true);
                    top.setAccessible(true);
                    var mouse = new net.minecraft.client.input.MouseButtonEvent(
                        left.getInt(screen) + (int) x.invoke(screen, tab) + 12,
                        top.getInt(screen) + (int) y.invoke(screen, tab) + 14,
                        new net.minecraft.client.input.MouseButtonInfo(0, 0));
                    screen.mouseClicked(mouse, false);
                    screen.mouseReleased(mouse);
                    if (field.get(null) != tab)
                        throw new IllegalStateException("Mouse did not select requested tab");
                    out.addProperty("selected", BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab).toString());
                    out.addProperty("items", tab.getDisplayItems().size());
                    if (req.has("checkPinned")) {
                        var pinned = new JsonArray();
                        for (var type : java.util.List.of(CreativeModeTab.Type.SEARCH, CreativeModeTab.Type.INVENTORY)) {
                            var target = TabPages.visible().stream().filter(t -> t.getType() == type).findFirst().orElseThrow();
                            var click = new net.minecraft.client.input.MouseButtonEvent(
                                left.getInt(screen) + (int)x.invoke(screen,target) + 12,
                                top.getInt(screen) + (int)y.invoke(screen,target) + 14,
                                new net.minecraft.client.input.MouseButtonInfo(0,0));
                            screen.mouseClicked(click,false); screen.mouseReleased(click);
                            if (field.get(null) != target || !TabPages.visible().contains(tab))
                                throw new IllegalStateException("Pinned tab failed on mod page: "+type);
                            pinned.add(type.name());
                        }
                        out.add("pinned",pinned);
                    }
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
            case "qaCloseTab" -> {
                if (mc.gui.screen() != null)
                    mc.gui.screen().onClose();
            }
            case "qaNeoPayload" -> {
                try {
                    var sample = Class.forName("qa.neocontent.NeoParent", true, me.getClass().getClassLoader());
                    int nonce = req.get("nonce").getAsInt();
                    if (first)
                        sample.getMethod("ask", int.class).invoke(null, nonce);
                    int reply = (int) sample.getMethod("last").invoke(null);
                    if (reply != nonce)
                        return false;
                    out.addProperty("reply", reply);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
            case "qaCreative" -> {
                CreativeModeTabs.tryRebuildTabContents(
                    mc.level.enabledFeatures(), true, mc.level.registryAccess());
                out.addProperty("tabs", CreativeModeTabs.allTabs().size());
            }
            case "qaPlayer" -> {
                Player p = req.has("name")
                    ? mc.level.players()
                          .stream()
                          .filter(x -> x.getGameProfile().name().equals(req.get("name").getAsString()))
                          .findFirst()
                          .orElse(null)
                    : me;
                if (p == null)
                    return false;
                out.addProperty("health", p.getHealth());
                out.addProperty(
                    "hand", BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString());
                out.addProperty("held", p.getMainHandItem().getCount());
                out.addProperty("damage", p.getMainHandItem().getDamageValue());
                out.addProperty("chest",BuiltInRegistries.ITEM.getKey(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).getItem()).toString());
                out.addProperty("dead", p.isDeadOrDying());
                out.addProperty("x", p.getX());
                out.addProperty("y", p.getY());
                out.addProperty("z", p.getZ());
                if (p == me) {
                    out.addProperty("mayfly",me.getAbilities().mayfly);
                    out.addProperty("flying",me.getAbilities().flying);
                    out.addProperty("xpLevel",me.experienceLevel);
                    out.addProperty("xpProgress",me.experienceProgress);
                    out.addProperty("xpPoints",Math.round(me.experienceProgress*me.getXpNeededForNextLevel()));
                    out.addProperty("selected",me.getInventory().getSelectedSlot());
                    var bag = new JsonObject();
                    for (int i = 0; i < me.getInventory().getContainerSize(); i++) {
                        var stack = me.getInventory().getItem(i);
                        if (!stack.isEmpty())
                            bag.addProperty(Integer.toString(i),
                                BuiltInRegistries.ITEM.getKey(stack.getItem()) + "*" + stack.getCount() + "@"
                                    + stack.getDamageValue());
                    }
                    out.add("bag", bag);
                }
            }
            case "qaProtectedUse", "qaProtectedBow" -> {
                if(first) {
                    me.getInventory().setSelectedSlot(slot);
                    Vec3 target;
                    if(req.has("name")) {
                        var other=mc.level.players().stream().filter(p->p.getGameProfile().name().equals(req.get("name").getAsString())).findFirst().orElseThrow();
                        target=other.position().add(0,1.25,0);
                    } else {
                        target=new Vec3(req.get("x").getAsDouble(),req.get("y").getAsDouble(),req.get("z").getAsDouble());
                    }
                    me.lookAt(EntityAnchorArgument.Anchor.EYES,target);
                    if(action.equals("qaProtectedBow")) mc.options.keyUse.setDown(true);
                    var used=mc.gameMode.useItem(me,InteractionHand.MAIN_HAND);
                    out.addProperty("used",used.consumesAction());
                }
                if(action.equals("qaProtectedBow")) {
                    if(elapsed<25)return false;
                    mc.options.keyUse.setDown(false);
                    mc.gameMode.releaseUsingItem(me);
                }
            }
            case "qaEat" -> {
                if(first){me.getInventory().setSelectedSlot(slot);mc.options.keyUse.setDown(true);mc.gameMode.useItem(me,InteractionHand.MAIN_HAND);}
                if(elapsed<45)return false;mc.options.keyUse.setDown(false);mc.gameMode.releaseUsingItem(me);
            }
            case "qaUseOnce" -> {
                me.getInventory().setSelectedSlot(slot);
                var result = mc.gameMode.useItem(me, InteractionHand.MAIN_HAND);
                out.addProperty("predicted", result.consumesAction());
            }
            case "qaStandUse", "qaStandAttack" -> {
                var stands = mc.level.getEntitiesOfClass(
                    net.minecraft.world.entity.decoration.ArmorStand.class, me.getBoundingBox().inflate(4));
                if (stands.size() != 1 || !me.isWithinEntityInteractionRange(stands.getFirst(), 0)
                    || !me.hasLineOfSight(stands.getFirst()))
                    throw new IllegalStateException("Armor stand is not reachable");
                var stand = stands.getFirst();
                var center = stand.getBoundingBox().getCenter();
                me.getInventory().setSelectedSlot(slot);
                me.lookAt(EntityAnchorArgument.Anchor.EYES, center);
                if (action.equals("qaStandUse"))
                    mc.gameMode.interact(
                        me, stand, new EntityHitResult(stand, center), InteractionHand.MAIN_HAND);
                else
                    mc.gameMode.attack(me, stand);
                me.swing(InteractionHand.MAIN_HAND);
                out.addProperty("entity", stand.getUUID().toString());
            }
            case "qaHoldShield" -> {
                mc.options.keyUse.setDown(true);
                me.getInventory().setSelectedSlot(slot);
                var interaction = mc.gameMode.useItem(me, InteractionHand.MAIN_HAND);
                var blocking = me.getItemBlockingWith();
                out.addProperty("immediate",
                    blocking == null ? "none" : BuiltInRegistries.ITEM.getKey(blocking.getItem()).toString());
                out.addProperty("ticks", me.getTicksUsingItem());
                out.addProperty("used", interaction.consumesAction());
            }
            case "qaRelease" -> {
                mc.options.keyUse.setDown(false);
                mc.gameMode.releaseUsingItem(me);
            }
            case "qaAttack" -> {
                var target = mc.level.players()
                                 .stream()
                                 .filter(x -> x.getGameProfile().name().equals(req.get("name").getAsString()))
                                 .findFirst()
                                 .orElseThrow();
                if (!me.isWithinEntityInteractionRange(target, 0) || !me.hasLineOfSight(target))
                    throw new IllegalStateException("Target out of reach");
                me.getInventory().setSelectedSlot(slot);
                me.lookAt(EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
                mc.gameMode.attack(me, target);
                me.swing(InteractionHand.MAIN_HAND);
            }
            case "qaBlock", "qaRight", "qaMine" -> {
                var target =
                    new BlockPos(req.get("x").getAsInt(), req.get("y").getAsInt(), req.get("z").getAsInt());
                if (!mc.level.hasChunkAt(target))
                    return false;
                if (action.equals("qaRight") || action.equals("qaMine")) {
                    if (first) {
                        me.getInventory().setSelectedSlot(slot);
                        boolean top = req.has("top") && req.get("top").getAsBoolean();
                        var shape = mc.level.getBlockState(target).getShape(mc.level, target);
                        var aim = top
                            ? Vec3.atCenterOf(target).add(0, .49, 0)
                            : shape.bounds().getCenter().add(target.getX(), target.getY(), target.getZ());
                        me.lookAt(EntityAnchorArgument.Anchor.EYES, aim);
                        var hit = mc.level.clip(new ClipContext(
                            me.getEyePosition(), aim, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, me));
                        if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(target)
                            || !me.isWithinBlockInteractionRange(target, 0)
                            || top && hit.getDirection() != Direction.UP)
                            throw new IllegalStateException(
                                "Unreachable " + target + " from " + me.getEyePosition() + " hit " + hit);
                        if (action.equals("qaRight")) {
                            var result = mc.gameMode.useItemOn(me, InteractionHand.MAIN_HAND, hit);
                            out.addProperty("predicted", result.consumesAction());
                        } else {
                            mining = target;
                            face = hit.getDirection();
                            mc.gameMode.startDestroyBlock(target, face);
                        }
                        me.swing(InteractionHand.MAIN_HAND);
                    }
                    if (action.equals("qaMine")) {
                        if (!first && !mc.level.getBlockState(target).isAir())
                            mc.gameMode.continueDestroyBlock(mining, face);
                        if (!mc.level.getBlockState(target).isAir() && elapsed < (req.has("maxTicks") ? Math.clamp(req.get("maxTicks").getAsInt(),1,600) : 45))
                            return false;
                        mc.gameMode.stopDestroyBlock();
                        mining = null;
                    }
                }
                var state = mc.level.getBlockState(target);
                out.addProperty("id", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
                out.addProperty("state", state.toString());
                out.addProperty("held", me.getMainHandItem().getCount());
                out.addProperty("damage", me.getMainHandItem().getDamageValue());
            }
            default -> throw new IllegalArgumentException(action);
        }
        return true;
    }
}
