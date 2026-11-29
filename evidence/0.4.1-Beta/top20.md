# 0.4.1 固定样本缺失符号 Top 20

每列统计 50 个作者 JAR。每个 JAR 对同一符号最多计一次，频次相同按符号排序。完整受影响 JAR 名单见 top20.json。

## forge

| 排名 | 0.4.0 缺失符号 | JAR 数 | 0.4.1 缺失符号 | JAR 数 |
| --- | --- | --- | --- | --- |
| 1 | `net/minecraftforge/fml/IExtensionPoint$DisplayTest` | 17 | `net/minecraftforge/client/event/AddGuiOverlayLayersEvent` | 6 |
| 2 | `net/minecraftforge/forgespi/language/IModInfo` | 17 | `net/minecraftforge/client/gui/overlay/ForgeLayer` | 6 |
| 3 | `net/minecraftforge/fml/javafmlmod/FMLJavaModLoadingContext.registerExtensionPoint(Ljava/lang/Class;Ljava/util/function/Supplier;)V` | 16 | `net/minecraftforge/client/gui/overlay/ForgeLayeredDraw` | 6 |
| 4 | `net/minecraftforge/fml/IExtensionPoint` | 16 | `net/minecraftforge/event/TickEvent$PlayerTickEvent` | 6 |
| 5 | `net/minecraftforge/client/ConfigScreenHandler$ConfigScreenFactory` | 13 | `net/minecraftforge/event/network/CustomPayloadEvent$Context.isServerSide()Z` | 5 |
| 6 | `net/minecraftforge/fml/ModContainer.getModInfo()Lnet/minecraftforge/forgespi/language/IModInfo;` | 12 | `net/minecraftforge/fml/javafmlmod/FMLJavaModLoadingContext.getContainer()Lnet/minecraftforge/fml/javafmlmod/FMLModContainer;` | 5 |
| 7 | `net/minecraftforge/fml/ModList.getModContainerById(Ljava/lang/String;)Ljava/util/Optional;` | 12 | `net/minecraftforge/network/ChannelBuilder.optional()Lnet/minecraftforge/network/ChannelBuilder;` | 5 |
| 8 | `net/minecraftforge/client/ConfigScreenHandler` | 12 | `net/minecraftforge/client/event/RegisterClientReloadListenersEvent` | 5 |
| 9 | `net/minecraftforge/common/MinecraftForge` | 11 | `net/minecraftforge/event/TickEvent$PlayerTickEvent$Pre` | 5 |
| 10 | `net/minecraftforge/common/EventBusMigrationHelper` | 10 | `net/minecraftforge/fml/javafmlmod/FMLModContainer` | 5 |
| 11 | `net/minecraftforge/client/event/ClientPlayerNetworkEvent` | 9 | `net/minecraftforge/event/network/CustomPayloadEvent$Context.isClientSide()Z` | 4 |
| 12 | `net/minecraftforge/client/event/ClientPlayerNetworkEvent$LoggingIn` | 8 | `net/minecraftforge/eventbus/api/bus/EventBus.create(Ljava/lang/Class;)Lnet/minecraftforge/eventbus/api/bus/EventBus;` | 4 |
| 13 | `net/minecraftforge/forgespi/language/IModFileInfo` | 7 | `net/minecraftforge/client/event/ScreenEvent$Opening` | 4 |
| 14 | `net/minecraftforge/fml/ModList.getModFileById(Ljava/lang/String;)Lnet/minecraftforge/forgespi/language/IModFileInfo;` | 6 | `net/minecraftforge/event/entity/player/PlayerEvent$Clone` | 4 |
| 15 | `net/minecraftforge/client/event/AddGuiOverlayLayersEvent` | 6 | `net/minecraftforge/fluids/FluidType` | 4 |
| 16 | `net/minecraftforge/client/event/ClientPlayerNetworkEvent$LoggingOut` | 6 | `net/minecraftforge/fml/event/lifecycle/FMLDedicatedServerSetupEvent` | 4 |
| 17 | `net/minecraftforge/client/gui/overlay/ForgeLayer` | 6 | `net/minecraftforge/registries/RegisterEvent` | 4 |
| 18 | `net/minecraftforge/client/gui/overlay/ForgeLayeredDraw` | 6 | `net/minecraftforge/server/permission/PermissionAPI` | 4 |
| 19 | `net/minecraftforge/event/TickEvent$PlayerTickEvent` | 6 | `net/minecraftforge/server/permission/events/PermissionGatherEvent` | 4 |
| 20 | `net/minecraftforge/fml/loading/LoadingModList` | 6 | `net/minecraftforge/server/permission/events/PermissionGatherEvent$Nodes` | 4 |

## neoforge

| 排名 | 0.4.0 缺失符号 | JAR 数 | 0.4.1 缺失符号 | JAR 数 |
| --- | --- | --- | --- | --- |
| 1 | `net/neoforged/fml/loading/FMLLoader` | 22 | `net/neoforged/neoforge/client/event/ScreenEvent` | 11 |
| 2 | `net/neoforged/fml/loading/LoadingModList` | 15 | `net/neoforged/neoforge/client/event/ScreenEvent$Opening` | 8 |
| 3 | `net/neoforged/neoforge/client/event/ClientTickEvent` | 15 | `net/neoforged/neoforge/client/event/ScreenEvent$Render` | 8 |
| 4 | `net/neoforged/fml/loading/moddiscovery/ModFileInfo` | 14 | `net/neoforged/neoforge/client/event/InputEvent` | 7 |
| 5 | `net/neoforged/neoforge/client/event/AddClientReloadListenersEvent` | 12 | `net/neoforged/neoforge/client/event/RegisterClientCommandsEvent` | 7 |
| 6 | `net/neoforged/neoforge/client/event/ScreenEvent` | 11 | `net/neoforged/neoforge/client/event/ScreenEvent$Render$Post` | 7 |
| 7 | `net/neoforged/neoforge/client/event/ClientPlayerNetworkEvent$LoggingIn` | 10 | `net/neoforged/neoforge/client/event/InputEvent$Key` | 6 |
| 8 | `net/neoforged/neoforge/client/event/ClientTickEvent$Post` | 10 | `net/neoforged/neoforge/client/event/RenderGuiEvent` | 6 |
| 9 | `net/neoforged/neoforge/client/event/ClientTickEvent$Pre` | 10 | `net/neoforged/neoforge/client/event/ScreenEvent$Render$Background` | 6 |
| 10 | `net/neoforged/neoforge/client/event/ClientPlayerNetworkEvent` | 9 | `net/neoforged/neoforge/client/event/ScreenEvent$Render$Pre` | 6 |
| 11 | `net/neoforged/neoforge/client/event/ScreenEvent$Opening` | 8 | `net/neoforged/neoforge/client/gui/VanillaGuiLayers` | 6 |
| 12 | `net/neoforged/neoforge/client/event/ScreenEvent$Render` | 8 | `net/neoforged/neoforge/event/OnDatapackSyncEvent` | 6 |
| 13 | `net/neoforged/neoforgespi/language/IModFileInfo` | 8 | `net/neoforged/neoforge/client/event/ClientChatReceivedEvent` | 5 |
| 14 | `net/neoforged/neoforge/client/event/ClientPlayerNetworkEvent$LoggingOut` | 7 | `net/neoforged/neoforge/client/event/RegisterClientTooltipComponentFactoriesEvent` | 5 |
| 15 | `net/neoforged/neoforge/client/event/InputEvent` | 7 | `net/neoforged/neoforge/client/event/RegisterGuiLayersEvent` | 5 |
| 16 | `net/neoforged/neoforge/client/event/RegisterClientCommandsEvent` | 7 | `net/neoforged/neoforge/client/event/RenderGuiEvent$Post` | 5 |
| 17 | `net/neoforged/neoforge/client/event/ScreenEvent$Render$Post` | 7 | `net/neoforged/neoforge/client/event/RenderTooltipEvent` | 5 |
| 18 | `net/neoforged/neoforge/client/event/InputEvent$Key` | 6 | `net/neoforged/neoforge/client/event/ScreenEvent$Init` | 5 |
| 19 | `net/neoforged/neoforge/client/event/RenderGuiEvent` | 6 | `net/neoforged/neoforge/client/event/ScreenEvent$Init$Pre` | 5 |
| 20 | `net/neoforged/neoforge/client/event/ScreenEvent$Render$Background` | 6 | `net/neoforged/neoforge/client/event/ScreenEvent$KeyPressed$Pre` | 5 |

## fabric

| 排名 | 0.4.0 缺失符号 | JAR 数 | 0.4.1 缺失符号 | JAR 数 |
| --- | --- | --- | --- | --- |
| 1 | `net/fabricmc/fabric/api/client/keymapping/v1/KeyMappingHelper` | 14 | `net/fabricmc/fabric/api/client/command/v2/ClientCommandRegistrationCallback` | 8 |
| 2 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayConnectionEvents` | 9 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElement` | 8 |
| 3 | `net/fabricmc/fabric/api/resource/v1/ResourceLoader` | 9 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElementRegistry` | 8 |
| 4 | `net/fabricmc/fabric/api/client/command/v2/ClientCommandRegistrationCallback` | 8 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents` | 8 |
| 5 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayConnectionEvents$Join` | 8 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$AfterInit` | 7 |
| 6 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElement` | 8 | `net/fabricmc/fabric/api/client/command/v2/FabricClientCommandSource` | 5 |
| 7 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElementRegistry` | 8 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$BeforeExtract` | 5 |
| 8 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents` | 8 | `net/fabricmc/fabric/api/client/screen/v1/ScreenKeyboardEvents` | 5 |
| 9 | `net/fabricmc/fabric/api/client/networking/v1/ClientPlayConnectionEvents$Disconnect` | 7 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents` | 5 |
| 10 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$AfterInit` | 7 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents$AllowMouseClick` | 5 |
| 11 | `net/fabricmc/loader/api/metadata/ModMetadata.getDescription()Ljava/lang/String;` | 6 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents$AllowMouseRelease` | 5 |
| 12 | `net/fabricmc/fabric/api/client/command/v2/FabricClientCommandSource` | 5 | `net/fabricmc/fabric/api/entity/event/v1/ServerPlayerEvents` | 5 |
| 13 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$BeforeExtract` | 5 | `net/fabricmc/fabric/api/transfer/v1/fluid/FluidVariant` | 5 |
| 14 | `net/fabricmc/fabric/api/client/screen/v1/ScreenKeyboardEvents` | 5 | `net/fabricmc/loader/api/ModContainer.getOrigin()Lnet/fabricmc/loader/api/metadata/ModOrigin;` | 4 |
| 15 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents` | 5 | `net/fabricmc/loader/api/metadata/ModMetadata.getAuthors()Ljava/util/Collection;` | 4 |
| 16 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents$AllowMouseClick` | 5 | `net/fabricmc/loader/api/metadata/ModMetadata.getLicense()Ljava/util/Collection;` | 4 |
| 17 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents$AllowMouseRelease` | 5 | `net/fabricmc/fabric/api/client/command/v2/ClientCommands` | 4 |
| 18 | `net/fabricmc/fabric/api/entity/event/v1/ServerPlayerEvents` | 5 | `net/fabricmc/fabric/api/client/renderer/v1/mesh/Mesh` | 4 |
| 19 | `net/fabricmc/fabric/api/transfer/v1/fluid/FluidVariant` | 5 | `net/fabricmc/fabric/api/client/rendering/v1/BlockColorRegistry` | 4 |
| 20 | `net/fabricmc/loader/api/ModContainer.getOrigin()Lnet/fabricmc/loader/api/metadata/ModOrigin;` | 4 | `net/fabricmc/fabric/api/client/rendering/v1/ClientTooltipComponentCallback` | 4 |
