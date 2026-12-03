package nl.melonstudios.create.newage;

import com.melonstudios.melonlib.misc.Localizer;
import com.melonstudios.melonlib.misc.StackUtil;
import com.melonstudios.melonlib.recipe.IRecipeAccessor;
import com.melonstudios.melonlib.recipe.IRecipeTypeClient;
import com.melonstudios.melonlib.recipe.ISyncedRecipeType;
import com.melonstudios.melonlib.recipe.Ingredient;
import com.melonstudios.melonlib.recipe.RecipeException;
import com.melonstudios.melonlib.recipe.RecipeRegistry;
import com.melonstudios.melonlib.recipe.UniversalRecipe;
import io.netty.buffer.ByteBuf;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.recipe.sequence.SequenceRecipe;
import nl.melonstudios.create.recipe.sequence.SequenceStep;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Create: New Age's energising recipes (EnergisingRecipe: one input, results, energy_needed) as a melonlib synced
 * recipe type "create:energising", plus the "energising" sequenced-assembly step, and the small FE battery every
 * New Age machine uses. Based on Create: New Age by Antarctic Gardens (BSD-3-Clause).
 */
public final class Energising {
    private Energising() { }

    public static final String TYPE = "create:energising";

    public static final class Recipe {
        public final Ingredient input;
        public final ItemStack result;
        public final int energy;

        public Recipe(Ingredient input, ItemStack result, int energy) {
            this.input = input;
            this.result = result;
            this.energy = energy;
        }
    }

    /** sequenced assembly step: "energising" with the energy it needs */
    public static SequenceStep step(int energy) {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("Energy", energy);
        return new SequenceStep("energising", nbt);
    }

    static {
        SequenceRecipe.registerFormat("energising", s -> Localizer.translate("sequence.energising") + " (" + s.data.getInteger("Energy") + " FE)");
    }

    public static final class Server implements ISyncedRecipeType<Recipe> {
        public static final Server instance = new Server();
        public final Map<String, Recipe> recipes = new LinkedHashMap<>();

        private Server() { }

        @Nonnull
        @Override
        public Map<String, Recipe> getRecipeMap() { return this.recipes; }

        @Nonnull
        @Override
        public Recipe convert(@Nonnull UniversalRecipe u) throws RecipeException {
            try {
                return new Recipe(u.itemInputs.get(0).get(0), u.itemOutputs.get(0).get(0), u.extraData.getInteger("energy_needed"));
            } catch (Throwable t) {
                throw new RecipeException(t);
            }
        }

        public void add(String id, Ingredient input, ItemStack result, int energy) {
            this.addRecipe(id, new Recipe(input, result, energy));
        }

        @Override
        public void write(Recipe r, ByteBuf buf) throws IOException {
            r.input.serialize(buf);
            StackUtil.writeItemStack(r.result, buf, true, true);
            buf.writeInt(r.energy);
        }

        @Override
        public Recipe read(String id, ByteBuf buf) throws IOException {
            Ingredient in = Ingredient.read(buf);
            ItemStack out = StackUtil.readItemStack(buf, true, true);
            return new Recipe(in, out, buf.readInt());
        }
    }

    @SideOnly(Side.CLIENT)
    public static final class Client implements IRecipeTypeClient<Recipe, Server> {
        public static final Client instance = new Client();
        private final Map<String, Recipe> recipes = new HashMap<>();

        private Client() { }

        @Nonnull
        @Override
        public Map<String, Recipe> getRecipeMap() { return this.recipes; }
    }

    @Nullable
    public static Recipe find(ItemStack stack, boolean client) {
        if (stack.isEmpty()) return null;
        IRecipeAccessor<Recipe> acc = client ? RecipeRegistry.getRecipeAccessor(TYPE) : RecipeRegistry.getRecipeType(TYPE);
        if (acc == null) return null;
        for (String id : acc.getAllRecipeIDs()) {
            Recipe r = acc.getRecipe(id);
            if (r != null && r.input.matches(stack)) return r;
        }
        return null;
    }

    /** plain FE buffer (Forge's EnergyStorage with a settable capacity, a change hook and an internal side) */
    public static class Battery implements IEnergyStorage {
        public int energy, capacity, maxIn, maxOut;
        public Runnable onChange = () -> { };

        public Battery(int capacity, int maxIn, int maxOut) {
            this.capacity = capacity;
            this.maxIn = maxIn;
            this.maxOut = maxOut;
        }

        @Override
        public int receiveEnergy(int max, boolean simulate) {
            int got = Math.max(0, Math.min(Math.min(max, this.maxIn), this.capacity - this.energy));
            if (!simulate && got > 0) { this.energy += got; this.onChange.run(); }
            return got;
        }

        @Override
        public int extractEnergy(int max, boolean simulate) {
            int got = Math.max(0, Math.min(Math.min(max, this.maxOut), this.energy));
            if (!simulate && got > 0) { this.energy -= got; this.onChange.run(); }
            return got;
        }

        public int insertInternal(int amount) {
            int got = Math.max(0, Math.min(amount, this.capacity - this.energy));
            this.energy += got;
            return got;
        }

        public int extractInternal(int amount) {
            int got = Math.max(0, Math.min(amount, this.energy));
            this.energy -= got;
            return got;
        }

        public void setCapacity(int capacity) {
            this.capacity = Math.max(0, capacity);
            if (this.energy > this.capacity) this.energy = this.capacity;
        }

        @Override
        public int getEnergyStored() { return this.energy; }

        @Override
        public int getMaxEnergyStored() { return this.capacity; }

        @Override
        public boolean canExtract() { return this.maxOut > 0; }

        @Override
        public boolean canReceive() { return this.maxIn > 0; }
    }
}
