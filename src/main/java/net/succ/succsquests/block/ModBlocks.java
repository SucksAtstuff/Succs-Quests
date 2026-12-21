package net.succ.succsquests.block;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.succ.succsquests.SuccsQuests;

import java.util.function.Supplier;

/**
 * The quest blocks: quest and stage barriers (solid until you've done a quest / have a stage),
 * the detector (redstone completes a quest for players nearby) and the task screen (shows a
 * task's progress and takes items, fluids and energy for it).
 */
public final class ModBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SuccsQuests.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SuccsQuests.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SuccsQuests.MODID);

    private static BlockBehaviour.Properties barrier(MapColor color) {
        // Unbreakable in survival, like bedrock: only creative players can remove them
        return BlockBehaviour.Properties.of().mapColor(color).strength(-1.0F, 3600000.0F).noLootTable().noOcclusion().dynamicShape()
                .sound(SoundType.GLASS).isValidSpawn((s, l, p, e) -> false).isRedstoneConductor((s, l, p) -> false)
                .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false).lightLevel(s -> 3);
    }

    public static final DeferredBlock<BarrierBlock> QUEST_BARRIER = BLOCKS.register("quest_barrier",
            () -> new BarrierBlock(barrier(MapColor.GOLD), false));
    public static final DeferredBlock<BarrierBlock> STAGE_BARRIER = BLOCKS.register("stage_barrier",
            () -> new BarrierBlock(barrier(MapColor.COLOR_LIGHT_BLUE), true));
    public static final DeferredBlock<DetectorBlock> DETECTOR = BLOCKS.register("detector",
            () -> new DetectorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.0F, 6.0F).requiresCorrectToolForDrops()));
    public static final DeferredBlock<TaskScreenBlock> TASK_SCREEN = BLOCKS.register("task_screen",
            () -> new TaskScreenBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F, 6.0F).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops().lightLevel(s -> 6)));

    static {
        for (DeferredBlock<? extends Block> b : java.util.List.of(QUEST_BARRIER, STAGE_BARRIER, DETECTOR, TASK_SCREEN)) {
            ITEMS.register(b.getId().getPath(), () -> new BlockItem(b.get(), new Item.Properties()));
        }
    }

    public static final Supplier<BlockEntityType<BarrierBlockEntity>> BARRIER_BE = BLOCK_ENTITIES.register("barrier",
            () -> BlockEntityType.Builder.of(BarrierBlockEntity::new, QUEST_BARRIER.get(), STAGE_BARRIER.get()).build(null));
    public static final Supplier<BlockEntityType<DetectorBlockEntity>> DETECTOR_BE = BLOCK_ENTITIES.register("detector",
            () -> BlockEntityType.Builder.of(DetectorBlockEntity::new, DETECTOR.get()).build(null));
    public static final Supplier<BlockEntityType<TaskScreenBlockEntity>> TASK_SCREEN_BE = BLOCK_ENTITIES.register("task_screen",
            () -> BlockEntityType.Builder.of(TaskScreenBlockEntity::new, TASK_SCREEN.get()).build(null));

    private ModBlocks() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
                e.accept(TASK_SCREEN.get());
                e.accept(DETECTOR.get());
                e.accept(QUEST_BARRIER.get());
                e.accept(STAGE_BARRIER.get());
            }
        });
        modBus.addListener(RegisterCapabilitiesEvent.class, e -> {
            e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, TASK_SCREEN_BE.get(), (be, side) -> be.items());
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, TASK_SCREEN_BE.get(), (be, side) -> be.fluids());
            e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, TASK_SCREEN_BE.get(), (be, side) -> be.energy());
        });
    }
}
