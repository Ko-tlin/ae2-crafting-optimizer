package com.syaru.ae2craftingoptimizer.mixin;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import com.extendedae_plus.util.storage.InfinityDataStorage;
import com.syaru.ae2craftingoptimizer.api.InfinityCellView;
import com.syaru.ae2craftingoptimizer.api.TrackedCell;
import com.syaru.ae2craftingoptimizer.runtime.InfinityRows;
import com.syaru.ae2craftingoptimizer.runtime.InfinityStores;
import com.syaru.ae2craftingoptimizer.runtime.TrackedCellState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.math.BigInteger;
import java.util.Map;
import java.util.UUID;

/**
 * M3: ExtendedAE Plus 1.5.5 infinity cells journal the keys their MODULATE insert and extract moved,
 * and keep the {@code InfinityDataStorage} their UUID resolves to. The cell's own lookup
 * ({@code getExistingCellStorage}: NBT UUID read, {@code hasUUID}, {@code getOrCreateCell}) runs again
 * only when the registry generation, the stack's tag object, or the cell's own UUID changed.
 */
@Pseudo
@Mixin(targets = "com.extendedae_plus.api.storage.InfinityBigIntegerCellInventory", remap = false)
public abstract class InfinityCellTrackingMixin implements TrackedCell, InfinityCellView {
    @Shadow
    @Final
    private ItemStack self;

    @Unique
    private final TrackedCellState aco$state = new TrackedCellState();
    @Unique
    private InfinityDataStorage aco$data;
    @Unique
    private CompoundTag aco$dataTag;
    @Unique
    private long aco$dataGeneration = InfinityStores.UNSEEN;

    @Shadow
    protected abstract InfinityDataStorage getExistingCellStorage();

    @Override
    public TrackedCellState aco$trackState() {
        return this.aco$state;
    }

    @Override
    public long aco$listedAmount(final AEKey key) {
        return InfinityRows.clamp(this.aco$row(key));
    }

    @Unique
    private BigInteger aco$row(final AEKey key) {
        final InfinityDataStorage data = this.aco$storage();
        return data == null ? null : data.amounts.get(key);
    }

    @Unique
    private InfinityDataStorage aco$storage() {
        final long generation = InfinityStores.generation();
        final CompoundTag tag = this.self.getTag();
        if (this.aco$dataGeneration != generation || this.aco$dataTag != tag) {
            this.aco$data = this.getExistingCellStorage();
            this.aco$dataGeneration = generation;
            this.aco$dataTag = tag;
        }
        return this.aco$data;
    }

    @Override
    public long aco$listInto(final long listed, final AEKey key) {
        return InfinityRows.listInto(listed, this.aco$row(key));
    }

    @Override
    public Object aco$storeIdentity() {
        final InfinityDataStorage data = this.aco$storage();
        return data == null ? this : data;
    }

    @Override
    public boolean aco$holds(final AEKey key) {
        final BigInteger amount = this.aco$row(key);
        return amount != null && amount.signum() > 0;
    }

    @Override
    public BigInteger aco$exactAmount(final AEKey key) {
        final BigInteger amount = this.aco$row(key);
        return amount == null || amount.signum() <= 0 ? BigInteger.ZERO : amount;
    }

    @Override
    public Map<AEKey, BigInteger> aco$uncachedRows() {
        return this.getExistingCellStorage().amounts;
    }

    @Inject(method = {"insert", "extract"}, at = @At("RETURN"), require = 2)
    private void aco$moved(final AEKey what, final long amount, final Actionable mode, final IActionSource source,
                           final CallbackInfoReturnable<Long> cir) {
        if (mode == Actionable.MODULATE && cir.getReturnValue() > 0) {
            this.aco$state.onMutation(what);
        }
    }

    /** The cell removes its own UUID: the cached storage is dropped before anything reads it. */
    @Inject(method = "clearCellData", at = @At("HEAD"), require = 1)
    private void aco$uuidCleared(final CallbackInfo ci) {
        this.aco$dataGeneration = InfinityStores.UNSEEN;
    }

    /** The cell writes a new UUID: the cached storage is dropped before anything reads it. */
    @Inject(method = "assignNewUUID", at = @At("HEAD"), require = 1)
    private void aco$uuidAssigned(final CallbackInfoReturnable<UUID> cir) {
        this.aco$dataGeneration = InfinityStores.UNSEEN;
    }
}
