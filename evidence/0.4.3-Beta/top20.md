# 静态缺失符号 Top 20

按涉及的不同原始 JAR 数排序。每个平台 50 个，完整受影响文件名见 top20.json。

## forge

| 排名 | 0.4.2 符号 | JAR 数 | 0.4.3 符号 | JAR 数 |
| --- | --- | --- | --- | --- |
| 1 | `net/minecraftforge/event/network/CustomPayloadEvent$Context.isServerSide()Z` | 5 | `net/minecraftforge/registries/RegisterEvent` | 4 |
| 2 | `net/minecraftforge/network/ChannelBuilder.optional()Lnet/minecraftforge/network/ChannelBuilder;` | 5 | `net/minecraftforge/fml/ModLoadingContext.getContainer()Lnet/minecraftforge/fml/ModContainer;` | 3 |
| 3 | `net/minecraftforge/client/event/RegisterClientReloadListenersEvent` | 5 | `net/minecraftforge/client/event/ClientChatReceivedEvent` | 3 |
| 4 | `net/minecraftforge/event/TickEvent$PlayerTickEvent$Pre` | 5 | `net/minecraftforge/client/event/ScreenEvent$MouseButtonPressed` | 3 |
| 5 | `net/minecraftforge/event/network/CustomPayloadEvent$Context.isClientSide()Z` | 4 | `net/minecraftforge/client/event/ScreenEvent$MouseButtonPressed$Pre` | 3 |
| 6 | `net/minecraftforge/eventbus/api/bus/EventBus.create(Ljava/lang/Class;)Lnet/minecraftforge/eventbus/api/bus/EventBus;` | 4 | `net/minecraftforge/client/event/ScreenEvent$MouseButtonReleased` | 3 |
| 7 | `net/minecraftforge/client/event/ScreenEvent$Opening` | 4 | `net/minecraftforge/client/event/ScreenEvent$MouseButtonReleased$Pre` | 3 |
| 8 | `net/minecraftforge/event/entity/player/PlayerEvent$Clone` | 4 | `net/minecraftforge/common/ToolAction` | 3 |
| 9 | `net/minecraftforge/fluids/FluidType` | 4 | `net/minecraftforge/common/ToolActions` | 3 |
| 10 | `net/minecraftforge/fml/event/lifecycle/FMLDedicatedServerSetupEvent` | 4 | `net/minecraftforge/event/TagsUpdatedEvent` | 3 |
| 11 | `net/minecraftforge/registries/RegisterEvent` | 4 | `net/minecraftforge/event/entity/living/MobSpawnEvent` | 3 |
| 12 | `net/minecraftforge/server/permission/PermissionAPI` | 4 | `net/minecraftforge/event/entity/living/MobSpawnEvent$FinalizeSpawn` | 3 |
| 13 | `net/minecraftforge/server/permission/events/PermissionGatherEvent` | 4 | `net/fabricmc/fabric/api/event/player/PlayerBlockBreakEvents.AFTERLnet/fabricmc/fabric/api/event/Event;` | 2 |
| 14 | `net/minecraftforge/server/permission/events/PermissionGatherEvent$Nodes` | 4 | `net/minecraftforge/fml/ModContainer.addConfig(Lnet/minecraftforge/fml/config/ModConfig;)V` | 2 |
| 15 | `net/minecraftforge/server/permission/nodes/PermissionDynamicContext` | 4 | `net/minecraftforge/fml/ModLoadingStage.getDeferredWorkQueue()Lnet/minecraftforge/fml/DeferredWorkQueue;` | 2 |
| 16 | `net/minecraftforge/server/permission/nodes/PermissionDynamicContextKey` | 4 | `net/minecraftforge/fml/config/ModConfig.<init>(Lnet/minecraftforge/fml/config/ModConfig$Type;Lnet/minecraftforge/fml/config/IConfigSpec;Lnet/minecraftforge/fml/ModContainer;Ljava/lang/String;)V` | 2 |
| 17 | `net/minecraftforge/server/permission/nodes/PermissionNode` | 4 | `net/minecraftforge/registries/IForgeRegistry.getEntries()Ljava/util/Set;` | 2 |
| 18 | `net/minecraftforge/server/permission/nodes/PermissionNode$PermissionResolver` | 4 | `net/minecraftforge/registries/IForgeRegistry.getKeys()Ljava/util/Set;` | 2 |
| 19 | `net/minecraftforge/server/permission/nodes/PermissionType` | 4 | `net/neoforged/neoforge/common/ModConfigSpec$Builder.configure(Ljava/util/function/Function;)Lorg/apache/commons/lang3/tuple/Pair;` | 2 |
| 20 | `net/minecraftforge/server/permission/nodes/PermissionTypes` | 4 | `net/neoforged/neoforge/common/ModConfigSpec$Builder.defineListAllowEmpty(Ljava/util/List;Ljava/util/function/Supplier;Ljava/util/function/Predicate;)Lnet/neoforged/neoforge/common/ModConfigSpec$ConfigValue;` | 2 |

## neoforge

| 排名 | 0.4.2 符号 | JAR 数 | 0.4.3 符号 | JAR 数 |
| --- | --- | --- | --- | --- |
| 1 | `net/neoforged/neoforge/client/event/InputEvent` | 7 | `net/neoforged/neoforge/event/OnDatapackSyncEvent` | 6 |
| 2 | `net/neoforged/neoforge/client/event/RegisterClientCommandsEvent` | 7 | `net/neoforged/neoforge/client/event/ClientChatReceivedEvent` | 5 |
| 3 | `net/neoforged/neoforge/client/event/InputEvent$Key` | 6 | `net/neoforged/neoforge/client/event/RegisterClientTooltipComponentFactoriesEvent` | 5 |
| 4 | `net/neoforged/neoforge/client/event/RenderGuiEvent` | 6 | `net/neoforged/neoforge/client/event/RenderTooltipEvent` | 5 |
| 5 | `net/neoforged/neoforge/client/gui/VanillaGuiLayers` | 6 | `net/neoforged/neoforge/event/tick/PlayerTickEvent` | 5 |
| 6 | `net/neoforged/neoforge/event/OnDatapackSyncEvent` | 6 | `net/neoforged/neoforge/event/tick/PlayerTickEvent$Pre` | 5 |
| 7 | `net/neoforged/neoforge/client/event/ClientChatReceivedEvent` | 5 | `net/neoforged/neoforge/client/event/RenderFrameEvent` | 4 |
| 8 | `net/neoforged/neoforge/client/event/RegisterClientTooltipComponentFactoriesEvent` | 5 | `net/neoforged/neoforge/common/ItemAbilities` | 4 |
| 9 | `net/neoforged/neoforge/client/event/RegisterGuiLayersEvent` | 5 | `net/neoforged/neoforge/common/ItemAbility` | 4 |
| 10 | `net/neoforged/neoforge/client/event/RenderGuiEvent$Post` | 5 | `net/neoforged/neoforge/common/Tags` | 4 |
| 11 | `net/neoforged/neoforge/client/event/RenderTooltipEvent` | 5 | `net/neoforged/fml/ModList.getModFileById(Ljava/lang/String;)Lnet/neoforged/neoforgespi/language/IModFileInfo;` | 3 |
| 12 | `net/neoforged/neoforge/client/gui/GuiLayer` | 5 | `net/neoforged/neoforge/client/ClientHooks` | 3 |
| 13 | `net/neoforged/neoforge/event/tick/PlayerTickEvent` | 5 | `net/neoforged/neoforge/client/event/CustomizeGuiOverlayEvent` | 3 |
| 14 | `net/neoforged/neoforge/event/tick/PlayerTickEvent$Pre` | 5 | `net/neoforged/neoforge/client/event/ModelEvent` | 3 |
| 15 | `net/neoforged/neoforge/registries/NewRegistryEvent` | 5 | `net/neoforged/neoforge/client/event/RegisterColorHandlersEvent` | 3 |
| 16 | `net/neoforged/neoforge/registries/RegistryBuilder` | 5 | `net/neoforged/neoforge/client/event/RegisterColorHandlersEvent$BlockTintSources` | 3 |
| 17 | `net/neoforged/neoforge/client/event/RenderFrameEvent` | 4 | `net/neoforged/neoforge/client/event/RegisterParticleProvidersEvent` | 3 |
| 18 | `net/neoforged/neoforge/client/event/RenderGuiLayerEvent` | 4 | `net/neoforged/neoforge/client/event/RenderFrameEvent$Pre` | 3 |
| 19 | `net/neoforged/neoforge/client/event/RenderGuiLayerEvent$Post` | 4 | `net/neoforged/neoforge/client/event/RenderTooltipEvent$GatherComponents` | 3 |
| 20 | `net/neoforged/neoforge/common/ItemAbilities` | 4 | `net/neoforged/neoforge/client/event/RenderTooltipEvent$Pre` | 3 |

## fabric

| 排名 | 0.4.2 符号 | JAR 数 | 0.4.3 符号 | JAR 数 |
| --- | --- | --- | --- | --- |
| 1 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElement` | 8 | `net/fabricmc/fabric/api/transfer/v1/fluid/FluidVariant` | 5 |
| 2 | `net/fabricmc/fabric/api/client/rendering/v1/hud/HudElementRegistry` | 8 | `net/fabricmc/fabric/api/client/renderer/v1/mesh/Mesh` | 4 |
| 3 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents` | 8 | `net/fabricmc/fabric/api/client/rendering/v1/BlockColorRegistry` | 4 |
| 4 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$AfterInit` | 7 | `net/fabricmc/fabric/api/client/rendering/v1/ClientTooltipComponentCallback` | 4 |
| 5 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$BeforeExtract` | 5 | `net/fabricmc/fabric/api/command/v2/ArgumentTypeRegistry` | 4 |
| 6 | `net/fabricmc/fabric/api/client/screen/v1/ScreenKeyboardEvents` | 5 | `net/fabricmc/fabric/api/lookup/v1/block/BlockApiLookup` | 4 |
| 7 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents` | 5 | `net/fabricmc/fabric/api/loot/v3/LootTableEvents` | 4 |
| 8 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents$AllowMouseClick` | 5 | `net/fabricmc/fabric/api/recipe/v1/sync/RecipeSynchronization` | 4 |
| 9 | `net/fabricmc/fabric/api/client/screen/v1/ScreenMouseEvents$AllowMouseRelease` | 5 | `net/fabricmc/fabric/api/transfer/v1/item/ItemStorage` | 4 |
| 10 | `net/fabricmc/fabric/api/entity/event/v1/ServerPlayerEvents` | 5 | `net/fabricmc/fabric/api/transfer/v1/item/ItemVariant` | 4 |
| 11 | `net/fabricmc/fabric/api/transfer/v1/fluid/FluidVariant` | 5 | `net/fabricmc/fabric/api/transfer/v1/storage/Storage` | 4 |
| 12 | `net/fabricmc/loader/api/ModContainer.getOrigin()Lnet/fabricmc/loader/api/metadata/ModOrigin;` | 4 | `net/fabricmc/fabric/api/transfer/v1/storage/StorageView` | 4 |
| 13 | `net/fabricmc/loader/api/metadata/ModMetadata.getAuthors()Ljava/util/Collection;` | 4 | `net/fabricmc/fabric/api/biome/v1/BiomeModification` | 3 |
| 14 | `net/fabricmc/loader/api/metadata/ModMetadata.getLicense()Ljava/util/Collection;` | 4 | `net/fabricmc/fabric/api/biome/v1/BiomeModificationContext` | 3 |
| 15 | `net/fabricmc/fabric/api/client/renderer/v1/mesh/Mesh` | 4 | `net/fabricmc/fabric/api/biome/v1/BiomeModificationContext$GenerationSettingsContext` | 3 |
| 16 | `net/fabricmc/fabric/api/client/rendering/v1/BlockColorRegistry` | 4 | `net/fabricmc/fabric/api/biome/v1/BiomeModificationContext$MobSpawnSettingsContext` | 3 |
| 17 | `net/fabricmc/fabric/api/client/rendering/v1/ClientTooltipComponentCallback` | 4 | `net/fabricmc/fabric/api/biome/v1/BiomeModifications` | 3 |
| 18 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$AfterExtract` | 4 | `net/fabricmc/fabric/api/biome/v1/BiomeSelectionContext` | 3 |
| 19 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$BeforeInit` | 4 | `net/fabricmc/fabric/api/biome/v1/ModificationPhase` | 3 |
| 20 | `net/fabricmc/fabric/api/client/screen/v1/ScreenEvents$Remove` | 4 | `net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientEntityEvents` | 3 |
