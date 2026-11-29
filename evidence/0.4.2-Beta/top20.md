# 静态缺失符号 Top 20

按涉及的不同原始 JAR 数排序。每个平台 50 个，完整受影响文件名见 top20.json。

## forge

| 排名 | 0.4.1 符号 | JAR 数 | 0.4.2 符号 | JAR 数 |
| --- | --- | --- | --- | --- |
| 1 | `net/minecraftforge/client/event/AddGuiOverlayLayersEvent` | 6 | `net/minecraftforge/event/network/CustomPayloadEvent$Context.isServerSide()Z` | 5 |
| 2 | `net/minecraftforge/client/gui/overlay/ForgeLayer` | 6 | `net/minecraftforge/network/ChannelBuilder.optional()Lnet/minecraftforge/network/ChannelBuilder;` | 5 |
| 3 | `net/minecraftforge/client/gui/overlay/ForgeLayeredDraw` | 6 | `net/minecraftforge/client/event/RegisterClientReloadListenersEvent` | 5 |
| 4 | `net/minecraftforge/event/TickEvent$PlayerTickEvent` | 6 | `net/minecraftforge/event/TickEvent$PlayerTickEvent$Pre` | 5 |
| 5 | `net/minecraftforge/event/network/CustomPayloadEvent$Context.isServerSide()Z` | 5 | `net/minecraftforge/event/network/CustomPayloadEvent$Context.isClientSide()Z` | 4 |
| 6 | `net/minecraftforge/fml/javafmlmod/FMLJavaModLoadingContext.getContainer()Lnet/minecraftforge/fml/javafmlmod/FMLModContainer;` | 5 | `net/minecraftforge/eventbus/api/bus/EventBus.create(Ljava/lang/Class;)Lnet/minecraftforge/eventbus/api/bus/EventBus;` | 4 |
| 7 | `net/minecraftforge/network/ChannelBuilder.optional()Lnet/minecraftforge/network/ChannelBuilder;` | 5 | `net/minecraftforge/client/event/ScreenEvent$Opening` | 4 |
| 8 | `net/minecraftforge/client/event/RegisterClientReloadListenersEvent` | 5 | `net/minecraftforge/event/entity/player/PlayerEvent$Clone` | 4 |
| 9 | `net/minecraftforge/event/TickEvent$PlayerTickEvent$Pre` | 5 | `net/minecraftforge/fluids/FluidType` | 4 |
| 10 | `net/minecraftforge/fml/javafmlmod/FMLModContainer` | 5 | `net/minecraftforge/fml/event/lifecycle/FMLDedicatedServerSetupEvent` | 4 |
| 11 | `net/minecraftforge/event/network/CustomPayloadEvent$Context.isClientSide()Z` | 4 | `net/minecraftforge/registries/RegisterEvent` | 4 |
| 12 | `net/minecraftforge/eventbus/api/bus/EventBus.create(Ljava/lang/Class;)Lnet/minecraftforge/eventbus/api/bus/EventBus;` | 4 | `net/minecraftforge/server/permission/PermissionAPI` | 4 |
| 13 | `net/minecraftforge/client/event/ScreenEvent$Opening` | 4 | `net/minecraftforge/server/permission/events/PermissionGatherEvent` | 4 |
| 14 | `net/minecraftforge/event/entity/player/PlayerEvent$Clone` | 4 | `net/minecraftforge/server/permission/events/PermissionGatherEvent$Nodes` | 4 |
| 15 | `net/minecraftforge/fluids/FluidType` | 4 | `net/minecraftforge/server/permission/nodes/PermissionDynamicContext` | 4 |
| 16 | `net/minecraftforge/fml/event/lifecycle/FMLDedicatedServerSetupEvent` | 4 | `net/minecraftforge/server/permission/nodes/PermissionDynamicContextKey` | 4 |
| 17 | `net/minecraftforge/registries/RegisterEvent` | 4 | `net/minecraftforge/server/permission/nodes/PermissionNode` | 4 |
| 18 | `net/minecraftforge/server/permission/PermissionAPI` | 4 | `net/minecraftforge/server/permission/nodes/PermissionNode$PermissionResolver` | 4 |
| 19 | `net/minecraftforge/server/permission/events/PermissionGatherEvent` | 4 | `net/minecraftforge/server/permission/nodes/PermissionType` | 4 |
| 20 | `net/minecraftforge/server/permission/events/PermissionGatherEvent$Nodes` | 4 | `net/minecraftforge/server/permission/nodes/PermissionTypes` | 4 |

## neoforge

| 排名 | 0.4.1 符号 | JAR 数 | 0.4.2 符号 | JAR 数 |
| --- | --- | --- | --- | --- |
| 1 | `net/neoforged/neoforge/client/event/ScreenEvent` | 11 | `net/neoforged/neoforge/client/event/InputEvent` | 7 |
| 2 | `net/neoforged/neoforge/client/event/ScreenEvent$Opening` | 8 | `net/neoforged/neoforge/client/event/RegisterClientCommandsEvent` | 7 |
| 3 | `net/neoforged/neoforge/client/event/ScreenEvent$Render` | 8 | `net/neoforged/neoforge/client/event/InputEvent$Key` | 6 |
| 4 | `net/neoforged/neoforge/client/event/InputEvent` | 7 | `net/neoforged/neoforge/client/event/RenderGuiEvent` | 6 |
| 5 | `net/neoforged/neoforge/client/event/RegisterClientCommandsEvent` | 7 | `net/neoforged/neoforge/client/gui/VanillaGuiLayers` | 6 |
| 6 | `net/neoforged/neoforge/client/event/ScreenEvent$Render$Post` | 7 | `net/neoforged/neoforge/event/OnDatapackSyncEvent` | 6 |
| 7 | `net/neoforged/neoforge/client/event/InputEvent$Key` | 6 | `net/neoforged/neoforge/client/event/ClientChatReceivedEvent` | 5 |
| 8 | `net/neoforged/neoforge/client/event/RenderGuiEvent` | 6 | `net/neoforged/neoforge/client/event/RegisterClientTooltipComponentFactoriesEvent` | 5 |
| 9 | `net/neoforged/neoforge/client/event/ScreenEvent$Render$Background` | 6 | `net/neoforged/neoforge/client/event/RegisterGuiLayersEvent` | 5 |
| 10 | `net/neoforged/neoforge/client/event/ScreenEvent$Render$Pre` | 6 | `net/neoforged/neoforge/client/event/RenderGuiEvent$Post` | 5 |
| 11 | `net/neoforged/neoforge/client/gui/VanillaGuiLayers` | 6 | `net/neoforged/neoforge/client/event/RenderTooltipEvent` | 5 |
| 12 | `net/neoforged/neoforge/event/OnDatapackSyncEvent` | 6 | `net/neoforged/neoforge/client/gui/GuiLayer` | 5 |
| 13 | `net/neoforged/neoforge/client/event/ClientChatReceivedEvent` | 5 | `net/neoforged/neoforge/event/tick/PlayerTickEvent` | 5 |
| 14 | `net/neoforged/neoforge/client/event/RegisterClientTooltipComponentFactoriesEvent` | 5 | `net/neoforged/neoforge/event/tick/PlayerTickEvent$Pre` | 5 |
| 15 | `net/neoforged/neoforge/client/event/RegisterGuiLayersEvent` | 5 | `net/neoforged/neoforge/registries/NewRegistryEvent` | 5 |
| 16 | `net/neoforged/neoforge/client/event/RenderGuiEvent$Post` | 5 | `net/neoforged/neoforge/registries/RegistryBuilder` | 5 |
| 17 | `net/neoforged/neoforge/client/event/RenderTooltipEvent` | 5 | `net/neoforged/neoforge/client/event/RenderFrameEvent` | 4 |
| 18 | `net/neoforged/neoforge/client/event/ScreenEvent$Init` | 5 | `net/neoforged/neoforge/client/event/RenderGuiLayerEvent` | 4 |
| 19 | `net/neoforged/neoforge/client/event/ScreenEvent$Init$Pre` | 5 | `net/neoforged/neoforge/client/event/RenderGuiLayerEvent$Post` | 4 |
| 20 | `net/neoforged/neoforge/client/event/ScreenEvent$KeyPressed$Pre` | 5 | `net/neoforged/neoforge/common/ItemAbilities` | 4 |

## fabric

| 排名 | 0.4.1 符号 | JAR 数 | 0.4.2 符号 | JAR 数 |
| --- | --- | --- | --- | --- |
| 1 | `net/fabricmc/fabric/api/client/command/v2/ClientCommandRegistrationCallback` | 8 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElement` | 8 |
| 2 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElement` | 8 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElementRegistry` | 8 |
| 3 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElementRegistry` | 8 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents` | 8 |
| 4 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents` | 8 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$AfterInit` | 7 |
| 5 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$AfterInit` | 7 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$BeforeExtract` | 5 |
| 6 | `net/fabricmc/fabric/api/client/command/v2/FabricClientCommandSource` | 5 | `net/fabricmc/fabric/api/client/screen/v1/ScreenKeyboardEvents` | 5 |
| 7 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$BeforeExtract` | 5 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents` | 5 |
| 8 | `net/fabricmc/fabric/api/client/screen/v1/ScreenKeyboardEvents` | 5 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents$AllowMouseClick` | 5 |
| 9 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents` | 5 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents$AllowMouseRelease` | 5 |
| 10 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents$AllowMouseClick` | 5 | `net/fabricmc/fabric/api/entity/event/v1/ServerPlayerEvents` | 5 |
| 11 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents$AllowMouseRelease` | 5 | `net/fabricmc/fabric/api/transfer/v1/fluid/FluidVariant` | 5 |
| 12 | `net/fabricmc/fabric/api/entity/event/v1/ServerPlayerEvents` | 5 | `net/fabricmc/loader/api/ModContainer.getOrigin()Lnet/fabricmc/loader/api/metadata/ModOrigin;` | 4 |
| 13 | `net/fabricmc/fabric/api/transfer/v1/fluid/FluidVariant` | 5 | `net/fabricmc/loader/api/metadata/ModMetadata.getAuthors()Ljava/util/Collection;` | 4 |
| 14 | `net/fabricmc/loader/api/ModContainer.getOrigin()Lnet/fabricmc/loader/api/metadata/ModOrigin;` | 4 | `net/fabricmc/loader/api/metadata/ModMetadata.getLicense()Ljava/util/Collection;` | 4 |
| 15 | `net/fabricmc/loader/api/metadata/ModMetadata.getAuthors()Ljava/util/Collection;` | 4 | `net/fabricmc/fabric/api/client/renderer/v1/mesh/Mesh` | 4 |
| 16 | `net/fabricmc/loader/api/metadata/ModMetadata.getLicense()Ljava/util/Collection;` | 4 | `net/fabricmc/fabric/api/client/rendering/v1/BlockColorRegistry` | 4 |
| 17 | `net/fabricmc/fabric/api/client/command/v2/ClientCommands` | 4 | `net/fabricmc/fabric/api/client/rendering/v1/ClientTooltipComponentCallback` | 4 |
| 18 | `net/fabricmc/fabric/api/client/renderer/v1/mesh/Mesh` | 4 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$AfterExtract` | 4 |
| 19 | `net/fabricmc/fabric/api/client/rendering/v1/BlockColorRegistry` | 4 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$BeforeInit` | 4 |
| 20 | `net/fabricmc/fabric/api/client/rendering/v1/ClientTooltipComponentCallback` | 4 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$Remove` | 4 |
