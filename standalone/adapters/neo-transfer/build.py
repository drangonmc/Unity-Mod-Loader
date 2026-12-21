"""Extract the pinned upstream transfer API, with its license and corresponding Java sources."""
import hashlib,sys,zipfile,tempfile,subprocess
from pathlib import Path

ROOT=Path(__file__).resolve().parents[3]
PREFIX="net/neoforged/neoforge/"
# Only the transfer subsystem is part of this artifact. Unity bootstraps Minecraft and owns capabilities.
PACKAGES=("transfer/resource/","transfer/transaction/","transfer/energy/","transfer/item/","transfer/access/")
CLASSES=("client/event/ExtractLevelRenderStateEvent","client/event/RegisterConditionalItemModelPropertyEvent","client/event/RegisterParticleGroupsEvent","client/event/ComputeFovModifierEvent","client/event/RegisterRangeSelectItemModelPropertyEvent","event/ItemAttributeModifierEvent","registries/datamaps/builtin/Compostable","common/brewing/BrewingRecipe","common/brewing/IBrewingRecipe","common/brewing/BrewingRecipeRegistry","event/brewing/RegisterBrewingRecipesEvent","common/extensions/TooltipFlagExtension","client/ClientTooltipFlag","client/event/ClientChatEvent","client/event/RenderLevelStageEvent","fluids/crafting/display/FluidSlotDisplay","fluids/crafting/display/FluidTagSlotDisplay","fluids/crafting/display/ForFluidStacks","fluids/crafting/display/FluidStackSlotDisplay","fluids/crafting/display/FluidStackContentsFactory","client/extensions/common/RegisterClientExtensionsEvent","client/extensions/common/IClientItemExtensions","client/extensions/common/IClientBlockExtensions","client/extensions/common/IClientFluidTypeExtensions","client/extensions/common/IClientMobEffectExtensions",
        "common/util/Lazy","common/TranslatableEnum","common/loot/CanItemPerformAbility","client/IItemDecorator","client/event/RegisterItemDecorationsEvent","client/event/RenderNameTagEvent","event/tick/EntityTickEvent","common/world/BiomeModifier","common/world/ClimateSettingsBuilder","common/world/ModifiableBiomeInfo","common/world/BiomeGenerationSettingsBuilder","common/world/MobSpawnSettingsBuilder","common/world/BiomeSpecialEffectsBuilder","common/world/BiomeModifiers","server/permission/events/PermissionGatherEvent","server/permission/exceptions/UnregisteredPermissionException","server/permission/handler/DefaultPermissionHandler","server/permission/handler/IPermissionHandler","server/permission/handler/IPermissionHandlerFactory","server/permission/nodes/PermissionDynamicContext","server/permission/nodes/PermissionDynamicContextKey","server/permission/nodes/PermissionNode","server/permission/nodes/PermissionType","server/permission/nodes/PermissionTypes",
         "client/event/CustomizeGuiOverlayEvent","client/fluid/FluidTintSource","client/fluid/FluidTintSources","client/event/RegisterFluidModelsEvent","client/event/RegisterParticleProvidersEvent",
         "entity/PartEntity","event/entity/item/ItemEvent","event/entity/item/ItemTossEvent","event/entity/living/MobEffectEvent",
         "event/entity/player/ItemEntityPickupEvent","event/entity/player/PlayerContainerEvent","common/Tags","client/event/lifecycle/ClientLifecycleEvent","client/event/lifecycle/ClientStoppingEvent","capabilities/BlockCapabilityCache","capabilities/ICapabilityInvalidationListener",
         "common/conditions/TagEmptyCondition","common/ItemAbilities","common/ItemAbility","network/connection/ConnectionType","model/data/ModelData","model/data/ModelProperty","client/model/DynamicBlockStateModel","client/event/RegisterRenderPipelinesEvent","event/entity/player/ItemTooltipEvent","event/tick/PlayerTickEvent","event/OnDatapackSyncEvent","network/payload/RecipeContentPayload","client/event/RecipesReceivedEvent","client/event/RenderTooltipEvent","client/event/RegisterClientTooltipComponentFactoriesEvent","client/event/ClientChatReceivedEvent","client/event/RenderFrameEvent",
         "client/event/RegisterColorHandlersEvent","client/model/DelegateBlockStateModel","event/TagsUpdatedEvent","client/ClientCommandHandler","client/ClientCommandSourceStack","server/command/CommandHelper","client/event/RegisterGuiLayersEvent","client/gui/GuiLayerManager","client/event/RenderGuiLayerEvent","client/extensions/IKeyMappingExtension","client/event/InputEvent","client/event/RegisterClientCommandsEvent","client/event/RenderGuiEvent","client/gui/VanillaGuiLayers","client/gui/GuiLayer","client/settings/KeyModifier","client/settings/IKeyConflictContext","client/settings/KeyConflictContext","client/event/ScreenEvent","common/util/VanillaClassToKey","event/entity/player/PlayerXpEvent","client/extensions/IBlockEntityRendererExtension","client/resources/VanillaClientListeners","client/event/RegisterDebugEntriesEvent","transfer/TransferPreconditions","transfer/ResourceHandler","transfer/ResourceHandlerUtil",
         "transfer/StacksResourceHandler","transfer/CombinedResourceHandler","transfer/RangedResourceHandler",
         "transfer/fluid/FluidResource","transfer/fluid/FluidStacksResourceHandler",
         "fluids/FluidStack","fluids/FluidInstance","fluids/FluidStackTemplate","fluids/capability/IFluidHandler","registries/RegisterEvent",
         "event/entity/EntityEvent","event/entity/living/LivingEvent","event/entity/player/PlayerEvent",
         "event/entity/player/PlayerInteractEvent","client/model/quad/BakedColors","client/event/RegisterPictureInPictureRenderersEvent","client/gui/PictureInPictureRendererRegistration",
         "common/extensions/ContainerExtension","common/MutableDataComponentHolder","world/inventory/StackCopySlot","transfer/DelegatingResourceHandler","transfer/IndexModifier","transfer/ItemAccessResourceHandler","fluids/capability/FluidResourceHandlerAdapter",
         "common/extensions/IMenuTypeExtension","network/IContainerFactory","client/event/RegisterItemModelsEvent","client/event/RegisterSpecialModelRendererEvent",
         "client/event/ExtractBlockOutlineRenderStateEvent","client/event/SubmitCustomGeometryEvent","client/IRenderableSection","client/CustomBlockOutlineRenderer","event/entity/player/FluidTooltipEvent",
         "event/level/BlockEvent","event/level/block/BreakBlockEvent","common/util/BlockSnapshot","common/util/FakePlayer","common/util/FakePlayerFactory",
         "event/entity/player/AttackEntityEvent","event/tick/LevelTickEvent","event/level/LevelEvent","event/level/ChunkEvent","event/entity/EntityJoinLevelEvent",
         "common/damagesource/DamageContainer","common/damagesource/IReductionFunction",
         "event/entity/living/LivingShieldBlockEvent","event/entity/living/LivingIncomingDamageEvent","event/entity/living/LivingDamageEvent",
         "event/entity/living/LivingDeathEvent","event/entity/living/LivingDropsEvent")
CLASSES += (
    "transfer/EmptyResourceHandler","transfer/VoidingResourceHandler","common/util/MutableHashedLinkedMap",
    "common/util/InsertableLinkedOpenCustomHashSet","common/util/strategy/BasicStrategy","common/util/strategy/IdentityStrategy",
    "common/util/NeoForgeExtraCodecs","resource/JarContentsPackResources",
    "common/util/RecipeMatcher", "common/util/ConcatenatedListView", "common/util/Size2i", "common/util/Lazy", "common/util/ItemStackMap", "common/util/TriPredicate", "energy/EnergyStorage", "energy/EmptyEnergyStorage", "energy/ComponentEnergyStorage", "energy/IEnergyStorage", "items/IItemHandler", "items/IItemHandlerModifiable", "items/ItemStackHandler",
    "event/entity/living/LivingConversionEvent", "event/GameShuttingDownEvent", "event/CommandEvent", "client/event/TextureAtlasStitchedEvent",
    "client/event/GatherEffectScreenTooltipsEvent",
    "client/event/MovementInputUpdateEvent",
    "client/event/RegisterBlockModelsEvent",
    "client/event/RegisterEntitySpectatorShadersEvent",
    "client/event/RegisterSelectItemModelPropertyEvent",
    "client/event/RenderBlockScreenEffectEvent",
    "client/event/RenderHandEvent",
    "client/event/RenderLivingEvent",
    "client/event/ToastAddEvent",
    "client/event/ViewportEvent",
    "client/event/lifecycle/ClientStartedEvent",
    "client/model/quad/BakedNormals",
    "client/renderstate/RegisterRenderStateModifiersEvent",
    "common/crafting/CompoundIngredient",
    "common/crafting/DataComponentIngredient",
    "common/crafting/DifferenceIngredient",
    "common/crafting/IntersectionIngredient",
    "common/data/DatapackBuiltinEntriesProvider",
    "common/data/JsonCodecProvider",
    "common/data/SoundDefinition",
    "common/data/SoundDefinitionsProvider",
    "event/AnvilUpdateEvent",
    "event/BlockEntityTypeAddBlocksEvent",
    "event/GrindstoneEvent",
    "event/LootTableLoadEvent",
    "event/ModifyDefaultComponentsEvent",
    "event/PlayLevelSoundEvent",
    "event/entity/EntityAttributeModificationEvent",
    "event/entity/EntityInvulnerabilityCheckEvent",
    "event/entity/EntityMountEvent",
    "event/entity/EntityTeleportEvent",
    "event/entity/ProjectileImpactEvent",
    "event/entity/living/AnimalTameEvent",
    "event/entity/living/BabyEntitySpawnEvent",
    "event/entity/living/EnderManAngerEvent",
    "event/entity/living/LivingChangeTargetEvent",
    "event/entity/living/LivingConversionEvent",
    "event/entity/living/LivingEntityUseItemEvent",
    "event/entity/living/LivingEquipmentChangeEvent",
    "event/entity/living/LivingExperienceDropEvent",
    "event/entity/living/LivingFallEvent",
    "event/entity/living/LivingGetProjectileEvent",
    "event/entity/living/LivingKnockBackEvent",
    "event/entity/living/MobDespawnEvent",
    "event/entity/player/ArrowLooseEvent",
    "event/entity/player/BonemealEvent",
    "event/entity/player/PlayerWakeUpEvent",
    "event/level/BlockDropsEvent",
    "event/level/ChunkWatchEvent",
    "event/level/ExplosionEvent",
    "event/level/GameRuleChangedEvent",
    "registries/callback/AddCallback",
    "registries/callback/BakeCallback",
    "registries/callback/RegistryCallback",
    "registries/datamaps/builtin/FurnaceFuel",
    "registries/datamaps/builtin/NeoForgeDataMaps",
    "registries/datamaps/builtin/Oxidizable",
    "registries/datamaps/builtin/Strippable",
    "registries/datamaps/builtin/Waxable",
    "common/crafting/ICustomIngredient",
    "common/crafting/IngredientType",
    "common/conditions/WithConditions",
)
CLASSES+=("event/entity/player/PlayerDestroyItemEvent","event/entity/EntityMobGriefingEvent",)
CLASSES+=("event/entity/living/MobSpawnEvent","common/conditions/ConditionalOps",)
PACKAGES+=("registries/datamaps/builtin/","registries/callback/")
def build(binary,source,out):
    expect=(Path(__file__).parent/"inputs.sha256").read_text().splitlines()
    for f,h in zip((binary,source),expect,strict=True):
        if hashlib.sha256(f.read_bytes()).hexdigest()!=h:raise ValueError(f"Wrong upstream SDK: {f.name}")
    with zipfile.ZipFile(binary) as upstream,zipfile.ZipFile(source) as src,zipfile.ZipFile(out,"w") as result:
        root=src.namelist()[0].split("/")[0]+"/"
        paths=set()
        def put(n,b):result.writestr(zipfile.ZipInfo(n,(2026,1,1,0,0,0)),b,compress_type=zipfile.ZIP_DEFLATED)
        for n in sorted(upstream.namelist()):
            if not n.startswith(PREFIX) or not n.endswith(".class"): continue
            base=n[len(PREFIX):-6].split("$")[0]
            # Unity compiles its corresponding Transaction source with the native inventory preparation phase.
            if base in ("transfer/transaction/Transaction","transfer/ResourceHandlerUtil"):continue
            if not (base.startswith(PACKAGES) or base in CLASSES):continue
            data=upstream.read(n)
            if n==PREFIX+"client/ClientCommandHandler.class":
                with tempfile.TemporaryDirectory() as tmp:
                    copy=Path(tmp)/"ClientCommandHandler.class";copy.write_bytes(data)
                    subprocess.run(["java",Path(__file__).with_name("CommandTreePatch.java"),copy],check=True)
                    data=copy.read_bytes()
            put(n,data)
            paths.add(PREFIX+base+".java")
        for n in sorted(paths):
            f,=(f for f in src.namelist() if f.endswith("/java/"+n))
            put("META-INF/unity-sources/"+n,src.read(f))
        put("META-INF/LICENSE-NeoForge.txt",src.read(root+"LICENSE.txt"))
        put("META-INF/README-LICENSE-NeoForge.md",src.read(root+"README-LICENSE.md"))
if __name__=="__main__":build(*(Path(f) for f in sys.argv[1:]))
