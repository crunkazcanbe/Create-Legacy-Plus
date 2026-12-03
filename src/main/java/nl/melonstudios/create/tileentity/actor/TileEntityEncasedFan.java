package nl.melonstudios.create.tileentity.actor;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.block.actor.BlockEncasedFan;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Encased Fan: pushes (or pulls) entities along its air column, and processes items that sit in the air
 * behind a catalyst: water = washing, lava / fire / magma = smelting (1.12 has no smoker or blast furnace),
 * fire burning on soul sand = haunting (1.12 has no soul fire).
 */
public class TileEntityEncasedFan extends TileEntityKinetic {
    public static final int MAX_RANGE = 20;
    public static final int PROCESS_TICKS = 80;   // 12-01: 150 let items blow past the end of a normal-length stream unprocessed
    private static final String KEY = "CreateFanTime";
    private static final String KIND = "CreateFanKind";

    public enum Kind { NONE, WASHING, SMELTING, HAUNTING }   // append only: the ordinal is saved on items

    private int range;
    private Kind kind = Kind.NONE;
    private int catalystAt = -1;

    @Override
    public void tick() {
        super.tick();
        if (this.isVirtual() || this.world == null) return;
        float speed = this.getSpeed();
        if (speed == 0) return;
        if (this.world.getTotalWorldTime() % 10 == 0 || this.range == 0) this.scanAir();
        if (this.range <= 0) return;

        EnumFacing facing = this.getState().getValue(BlockEncasedFan.FACING);
        boolean blowing = speed > 0;
        AxisAlignedBB air = this.airBox(facing);
        double strength = MathHelper.clamp(Math.abs(speed) / 256.0, 0.05, 1.0) * 0.12;
        for (Entity e : this.world.getEntitiesWithinAABB(Entity.class, air)) {
            if (e instanceof EntityPlayer && ((EntityPlayer) e).isSpectator()) continue;
            if (e instanceof EntityPlayer && !this.world.isRemote) continue;      // players move on their own side
            double dist = Math.abs(component(e.posX - this.pos.getX() - 0.5, e.posY - this.pos.getY() - 0.5,
                    e.posZ - this.pos.getZ() - 0.5, facing));
            double falloff = 1.0 - Math.min(1.0, dist / (this.range + 1.0)) * 0.75;
            double push = strength * falloff * (blowing ? 1 : -1);
            e.motionX += facing.getFrontOffsetX() * push;
            e.motionY += facing.getFrontOffsetY() * push * (facing == EnumFacing.UP ? 1.4 : 1.0);
            e.motionZ += facing.getFrontOffsetZ() * push;
            if (facing.getAxis() != EnumFacing.Axis.Y) e.motionY = Math.max(e.motionY, -0.08); // gently carried
            e.fallDistance = 0;
            if (!this.world.isRemote) e.velocityChanged = true;
            if (e instanceof EntityItem && this.kind != Kind.NONE && dist > this.catalystAt - 0.5) this.process((EntityItem) e);
        }
        if (this.world.isRemote && this.kind != Kind.NONE && this.world.rand.nextInt(4) == 0) this.particles(facing);
    }

    /** how far the air goes, and which catalyst (if any) it passes */
    private void scanAir() {
        EnumFacing facing = this.getState().getValue(BlockEncasedFan.FACING);
        int max = Math.max(2, Math.min(MAX_RANGE, Math.round(Math.abs(this.getSpeed()) / 256.0F * MAX_RANGE)));
        this.range = 0; this.kind = Kind.NONE; this.catalystAt = -1;
        for (int i = 1; i <= max; i++) {
            BlockPos p = this.pos.offset(facing, i);
            IBlockState s = this.world.getBlockState(p);
            if (this.kind == Kind.NONE) {
                Kind k = this.catalyst(s, p);
                if (k != Kind.NONE) { this.kind = k; this.catalystAt = i; this.range = i; continue; }
            }
            if (s.isFullCube() && s.isOpaqueCube()) break;
            if (s.getBlock() instanceof nl.melonstudios.create.legacyplus.BlockNozzle) break;   // a Nozzle spreads the air instead
            this.range = i;
        }
    }

    private Kind catalyst(IBlockState s, BlockPos p) {
        if (s.getBlock() == Blocks.FIRE && this.world.getBlockState(p.down()).getBlock() == Blocks.SOUL_SAND) return Kind.HAUNTING;
        if (s.getBlock() instanceof nl.melonstudios.create.block.BlockBlazeBurner) {        // Create: lit burners are catalysts
            nl.melonstudios.create.block.BlockBlazeBurner.Variant v = s.getValue(nl.melonstudios.create.block.BlockBlazeBurner.VARIANT);
            if (v == nl.melonstudios.create.block.BlockBlazeBurner.Variant.SOUL_LIT) return Kind.HAUNTING;
            if (v != nl.melonstudios.create.block.BlockBlazeBurner.Variant.EMPTY && v != nl.melonstudios.create.block.BlockBlazeBurner.Variant.PASSIVE) return Kind.SMELTING;
        }
        Material m = s.getMaterial();
        if (m == Material.WATER) return Kind.WASHING;
        if (m == Material.LAVA || s.getBlock() == Blocks.FIRE || s.getBlock() == Blocks.MAGMA) return Kind.SMELTING;
        return Kind.NONE;
    }

    private AxisAlignedBB airBox(EnumFacing f) {
        BlockPos a = this.pos.offset(f), b = this.pos.offset(f, this.range);
        return new AxisAlignedBB(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()) + 1, Math.max(a.getY(), b.getY()) + 1, Math.max(a.getZ(), b.getZ()) + 1);
    }

    private static double component(double x, double y, double z, EnumFacing f) {
        return x * f.getFrontOffsetX() + y * f.getFrontOffsetY() + z * f.getFrontOffsetZ();
    }

    private void process(EntityItem item) {
        if (this.world.isRemote || item.isDead) return;
        ItemStack stack = item.getItem();
        if (stack.isEmpty()) return;
        NBTTagCompound data = item.getEntityData();
        if (data.getInteger(KIND) != this.kind.ordinal()) { data.setInteger(KIND, this.kind.ordinal()); data.setInteger(KEY, 0); }
        if (this.results(stack, this.world.rand, true).isEmpty()) return;
        int t = data.getInteger(KEY) + Math.max(1, (int) (Math.abs(this.getSpeed()) / 32));
        if (t < PROCESS_TICKS) { data.setInteger(KEY, t); return; }
        data.removeTag(KEY);
        List<ItemStack> out = this.results(stack, this.world.rand, false);
        item.setDead();
        for (ItemStack o : out) {
            while (!o.isEmpty()) {
                ItemStack part = o.splitStack(o.getMaxStackSize());
                EntityItem n = new EntityItem(this.world, item.posX, item.posY, item.posZ, part);
                n.motionX = item.motionX; n.motionY = item.motionY; n.motionZ = item.motionZ;
                n.getEntityData().setInteger(KIND, this.kind.ordinal());
                n.getEntityData().setInteger(KEY, -100000);       // already processed this pass
                this.world.spawnEntity(n);
            }
        }
    }

    /** what a stack turns into; check=true only answers "can it be processed" (non-empty list) */
    private List<ItemStack> results(ItemStack in, Random r, boolean check) {
        List<ItemStack> out = new ArrayList<>();
        int n = in.getCount();
        if (this.kind == Kind.SMELTING) {
            ItemStack s = FurnaceRecipes.instance().getSmeltingResult(in);
            if (s.isEmpty()) return out;
            ItemStack o = s.copy(); o.setCount(Math.min(s.getCount() * n, 64 * 64)); out.add(o);
            return out;
        }
        if (this.kind == Kind.HAUNTING) return haunting(in, r, check);
        // washing
        ItemStack bnb = nl.melonstudios.create.bitsnbobs.BnbInit.washing(in);   // Bits 'n' Bobs weathering
        if (!bnb.isEmpty()) { out.add(bnb); return out; }
        if (oreIs(in, "crushedIron")) { out.add(new ItemStack(Items.IRON_NUGGET, 9 * n)); return out; }
        if (oreIs(in, "crushedGold")) { out.add(new ItemStack(Items.GOLD_NUGGET, 9 * n)); return out; }
        if (oreIs(in, "crushedCopper")) { out.add(new ItemStack(ItemInit.INGREDIENT, 9 * n, 19)); return out; }
        if (oreIs(in, "crushedZinc")) { out.add(new ItemStack(ItemInit.INGREDIENT, 9 * n, 20)); return out; }
        for (String metal : nl.melonstudios.create.item.ItemIngredient.COMPAT_METALS) {       // compat crushed ores -> 9 nuggets
            if (!oreIs(in, "crushed" + metal)) continue;
            List<ItemStack> nug = OreDictionary.getOres("nugget" + metal, false);
            if (nug.isEmpty()) return out;
            ItemStack o = nug.get(0).copy(); o.setCount(9 * n); out.add(o);
            return out;
        }
        if (in.getItem() == Item(Blocks.WOOL) && in.getMetadata() != 0) { out.add(new ItemStack(Blocks.WOOL, n, 0)); return out; }
        if (in.getItem() == Item(Blocks.GRAVEL)) { if (!check) { out.add(roll(Items.FLINT, n, 0.25F, r)); out.add(roll(Items.IRON_NUGGET, n, 0.125F, r)); } else out.add(new ItemStack(Items.FLINT)); return clean(out); }
        if (in.getItem() == Item(Blocks.SAND) && in.getMetadata() == 0) { if (!check) out.add(roll(Items.CLAY_BALL, n, 0.25F, r)); else out.add(new ItemStack(Items.CLAY_BALL)); return clean(out); }
        if (in.getItem() == Item(Blocks.SAND) && in.getMetadata() == 1) { if (!check) out.add(roll(Items.GOLD_NUGGET, n, 0.125F, r)); else out.add(new ItemStack(Items.GOLD_NUGGET)); return clean(out); }
        if (in.getItem() == Item(Blocks.SOUL_SAND)) { if (!check) { out.add(roll(Items.QUARTZ, n, 0.1F, r)); out.add(roll(Items.GOLD_NUGGET, n, 0.02F, r)); } else out.add(new ItemStack(Items.QUARTZ)); return clean(out); }
        return out;
    }

    /** Create 6 haunting (fan through soul fire), with the 1.12 items: [input, output, chance, output2, chance2] */
    public static List<Object[]> hauntingTable() {
        List<Object[]> t = new ArrayList<>();
        t.add(new Object[]{new ItemStack(Blocks.SAND, 1, OreDictionary.WILDCARD_VALUE), new ItemStack(Blocks.SOUL_SAND), 1F});
        t.add(new Object[]{new ItemStack(Items.BRICK), new ItemStack(Items.NETHERBRICK), 1F});
        t.add(new Object[]{new ItemStack(Items.POTATO), new ItemStack(Items.POISONOUS_POTATO), 1F});
        t.add(new Object[]{new ItemStack(Items.DYE, 1, 4), new ItemStack(Items.PRISMARINE_SHARD), 0.75F, new ItemStack(Items.PRISMARINE_CRYSTALS), 0.125F});
        t.add(new Object[]{new ItemStack(Blocks.STONE, 1, 0), new ItemStack(Blocks.MONSTER_EGG, 1, 0), 1F});
        t.add(new Object[]{new ItemStack(Blocks.COBBLESTONE), new ItemStack(Blocks.MONSTER_EGG, 1, 1), 1F});
        for (int i = 0; i < 4; i++) t.add(new Object[]{new ItemStack(Blocks.STONEBRICK, 1, i), new ItemStack(Blocks.MONSTER_EGG, 1, 2 + i), 1F});
        t.add(new Object[]{new ItemStack(nl.melonstudios.create.init.BlockInit.PECULIAR_BELL), new ItemStack(nl.melonstudios.create.init.BlockInit.HAUNTED_BELL), 1F});
        return t;
    }

    private static List<ItemStack> haunting(ItemStack in, Random r, boolean check) {
        List<ItemStack> out = new ArrayList<>();
        for (Object[] row : hauntingTable()) {
            ItemStack k = (ItemStack) row[0];
            if (k.getItem() != in.getItem() || k.getMetadata() != OreDictionary.WILDCARD_VALUE && k.getMetadata() != in.getMetadata()) continue;
            for (int i = 1; i + 1 < row.length; i += 2) {
                ItemStack o = (ItemStack) row[i];
                float chance = (Float) row[i + 1];
                if (check) { out.add(o.copy()); break; }
                if (chance >= 1F) { ItemStack c = o.copy(); c.setCount(o.getCount() * in.getCount()); out.add(c); }
                else out.add(roll(o.getItem(), in.getCount(), chance, r));
            }
            return clean(out);
        }
        return out;
    }

    private static net.minecraft.item.Item Item(net.minecraft.block.Block b) { return net.minecraft.item.Item.getItemFromBlock(b); }

    private static ItemStack roll(net.minecraft.item.Item item, int tries, float chance, Random r) {
        int c = 0;
        for (int i = 0; i < tries; i++) if (r.nextFloat() < chance) c++;
        return new ItemStack(item, c);
    }

    private static List<ItemStack> clean(List<ItemStack> l) { l.removeIf(ItemStack::isEmpty); return l; }

    private static boolean oreIs(ItemStack s, String ore) {
        for (int id : OreDictionary.getOreIDs(s)) if (ore.equals(OreDictionary.getOreName(id))) return true;
        return false;
    }

    private void particles(EnumFacing f) {
        Random r = this.world.rand;
        double d = 1 + r.nextDouble() * this.range;
        double x = this.pos.getX() + 0.5 + f.getFrontOffsetX() * d + (r.nextDouble() - 0.5) * 0.8;
        double y = this.pos.getY() + 0.5 + f.getFrontOffsetY() * d + (r.nextDouble() - 0.5) * 0.8;
        double z = this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * d + (r.nextDouble() - 0.5) * 0.8;
        if (this.kind == Kind.HAUNTING) { nl.melonstudios.create.CreateLegacy.proxy.spawnSoul(this.world, x, y, z); return; }
        EnumParticleTypes t = this.kind == Kind.WASHING ? EnumParticleTypes.WATER_SPLASH : EnumParticleTypes.FLAME;
        this.world.spawnParticle(t, x, y, z, f.getFrontOffsetX() * 0.05, f.getFrontOffsetY() * 0.05, f.getFrontOffsetZ() * 0.05);
    }
}
