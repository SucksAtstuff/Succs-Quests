package net.succ.succsquests.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.succ.succsquests.data.ProgressData;
import net.succ.succsquests.logic.QuestManager;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.QuestLogic;
import net.succ.succsquests.quest.Task;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A task screen: shows one task's progress for the team that placed it, and takes what the task
 * needs from hoppers, pipes and cables (items for item tasks, fluid for fluid tasks, FE for energy
 * tasks). What comes in during a tick is added to the task at the end of it.
 */
public class TaskScreenBlockEntity extends QuestBlockEntity {
    /** What the screen shows (sent to clients). */
    public enum Status { NO_TASK, WORKING, LOCKED, COMPLETE }

    @Nullable
    private UUID team;
    private String teamName = "";
    private long progress;
    private Status status = Status.NO_TASK;

    /** Taken in this tick, added to the task in {@link #serverTick}. */
    private long pending;
    /** Energy taken this tick, for the task's max input. */
    private long energyThisTick;

    private final Items items = new Items();
    private final Fluids fluids = new Fluids();
    private final Energy energy = new Energy();

    public TaskScreenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.TASK_SCREEN_BE.get(), pos, state);
    }

    @Nullable
    public UUID team() { return team; }
    public String teamName() { return teamName; }
    public long progress() { return progress; }
    public Status status() { return status; }

    public void setTeam(UUID team, String name) {
        this.team = team;
        this.teamName = name;
        changed();
    }

    @Override
    public void setTarget(String target) {
        pending = 0;
        super.setTarget(target);
        refresh(true);
    }

    public IItemHandler items() { return items; }
    public IFluidHandler fluids() { return fluids; }
    public IEnergyStorage energy() { return energy; }

    // ---------------------------------------------------------------- task state (server)

    @Nullable
    private MinecraftServer server() {
        Level l = level;
        return l == null || l.isClientSide ? null : l.getServer();
    }

    @Nullable
    public Task task() {
        return target.isEmpty() ? null : QuestManager.book().task(target).orElse(null);
    }

    /** How much more the task can take right now (0 if it's locked, done, or there's no task). */
    private long room() {
        MinecraftServer server = server();
        Task task = task();
        if (server == null || task == null || team == null) return 0;
        return Math.max(0, QuestManager.room(server, team, task) - pending);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TaskScreenBlockEntity be) {
        be.energyThisTick = 0;
        MinecraftServer server = level.getServer();
        Task task = be.task();
        if (be.pending > 0 && task != null && be.team != null && server != null) {
            QuestManager.addProgress(server, be.team, task, be.pending);
        }
        be.pending = 0;
        be.refresh(level.getGameTime() % 10 == 0);
    }

    /** Updates what the screen shows; sends it to players if it changed. */
    private void refresh(boolean check) {
        MinecraftServer server = server();
        if (!check || server == null) return;
        Task task = task();
        Status newStatus;
        long newProgress = 0;
        if (task == null || team == null) {
            newStatus = Status.NO_TASK;
        } else {
            var p = ProgressData.get(server).team(team);
            Quest quest = QuestManager.book().questOfTask(task.id()).orElse(null);
            newProgress = p.task(task.id());
            if (quest == null) newStatus = Status.NO_TASK;
            else if (p.isComplete(quest.id()) || newProgress >= task.target()) newStatus = Status.COMPLETE;
            else if (!QuestLogic.canProgress(QuestManager.book(), p, quest)) newStatus = Status.LOCKED;
            else newStatus = Status.WORKING;
        }
        if (newStatus != status || newProgress != progress) {
            status = newStatus;
            progress = newProgress;
            changed();
        }
    }

    /** Puts items in by hand (right-click). Returns how many were taken. */
    public int insertByHand(ItemStack stack) {
        ItemStack left = items.insertItem(0, stack, false);
        return stack.getCount() - left.getCount();
    }

    // ---------------------------------------------------------------- saving / syncing

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (team != null) tag.putUUID("team", team);
        tag.putString("team_name", teamName);
        tag.putLong("progress", progress);
        tag.putString("status", status.name());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        team = tag.hasUUID("team") ? tag.getUUID("team") : null;
        teamName = tag.getString("team_name");
        progress = tag.getLong("progress");
        try {
            status = Status.valueOf(tag.getString("status"));
        } catch (IllegalArgumentException e) {
            status = Status.NO_TASK;
        }
    }

    // ---------------------------------------------------------------- capabilities

    private class Items implements IItemHandler {
        @Override public int getSlots() { return 1; }
        @Override public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int slot) { return 64; }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return task() instanceof Task.ItemTask t && !t.onlyFromCrafting() && t.matches(stack);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !isItemValid(slot, stack)) return stack;
            int take = (int) Math.min(stack.getCount(), room());
            if (take <= 0) return stack;
            if (!simulate) {
                pending += take;
                setChanged();
            }
            return stack.copyWithCount(stack.getCount() - take);
        }
    }

    private class Fluids implements IFluidHandler {
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int maxDrain, FluidAction action) { return FluidStack.EMPTY; }

        @Override
        public int getTankCapacity(int tank) {
            return task() instanceof Task.FluidTask ? (int) Math.min(Integer.MAX_VALUE, room()) : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return task() instanceof Task.FluidTask t && !stack.isEmpty() && BuiltInRegistries.FLUID.getKey(stack.getFluid()).equals(t.fluid());
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (!isFluidValid(0, resource)) return 0;
            int take = (int) Math.min(resource.getAmount(), room());
            if (take > 0 && action.execute()) {
                pending += take;
                setChanged();
            }
            return Math.max(0, take);
        }
    }

    private class Energy implements IEnergyStorage {
        @Override public int extractEnergy(int maxExtract, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return 0; }
        @Override public boolean canExtract() { return false; }

        @Override
        public int getMaxEnergyStored() {
            return task() instanceof Task.EnergyTask ? (int) Math.min(Integer.MAX_VALUE, room()) : 0;
        }

        @Override
        public boolean canReceive() {
            return task() instanceof Task.EnergyTask;
        }

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            if (!(task() instanceof Task.EnergyTask t) || maxReceive <= 0) return 0;
            long limit = t.maxInput() > 0 ? Math.max(0, t.maxInput() - energyThisTick) : Long.MAX_VALUE;
            int take = (int) Math.min(maxReceive, Math.min(room(), limit));
            if (take > 0 && !simulate) {
                pending += take;
                energyThisTick += take;
                setChanged();
            }
            return Math.max(0, take);
        }
    }
}
