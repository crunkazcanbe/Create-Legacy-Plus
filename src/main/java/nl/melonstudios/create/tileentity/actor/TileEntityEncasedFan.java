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
import net.minecraft.tileentity.TileEntity;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Encased Fan (Create AllFanProcessingTypes / AirCurrent / AirFlowParticle, MIT, on 1.12): pushes (or pulls)
 * entities along its air column and processes items behind a catalyst - item entities, and items lying on
 * belts and depots in (or one block under) the stream, like Create:
 *  water = WASHING; fire / lit burner / smouldering blaze = SMOKING (food only - 1.12 has no smoker recipes);
 *  lava / heated or superheated blaze burner = BLASTING (smelting; burns items with no recipe, like Create);
 *  fire on soul sand / soul-lit burner = HAUNTING (1.12 has no soul fire).
 * Range lerps 3..20 blocks with |rpm|/256 (Create fanPushDistance), belt/depot items take 150 ticks per 16
 * (Create fanProcessingTime). Client: Create's air flow wisps tinted per process + its extra/processing particles.
 */
public class TileEntityEncasedFan extends TileEntityKinetic {
    public static final int MAX_RANGE = 20;
    public static final int PROCESS_TICKS = 80;   // 12-01: 150 let items blow past the end of a normal-length stream unprocessed
    private static final String KEY = "CreateFanTime";
    private static final String KIND = "CreateFanKind";

    public enum Kind { NONE, WASHING, BLASTING, HAUNTING, SMOKING, EXTRA_0, EXTRA_1, EXTRA_2, EXTRA_3 }   // append only: the ordinal is saved on items

    /**
     * Add-on fan processing types (Create's FanProcessingType registry): EXTRA_n = EXTRA.get(n), at most 4.
     * Checked before the built-in catalysts, in registration order.
     */
    public interface ExtraType {
        /** the air at p (block state s) passes this type's catalyst */
        boolean isCatalyst(net.minecraft.world.World w, BlockPos p, IBlockState s);
        /** what a stack turns into; check = only answer "can it be processed" (non-empty list) */
        List<ItemStack> results(ItemStack in, Random r, boolean check);
        default void affect(net.minecraft.entity.EntityLivingBase e) { }
        /** client: over items being processed */
        default void processingParticles(net.minecraft.world.World w, double x, double y, double z) { }
        /** client: the air flow wisp colour past the catalyst (two ends of a random mix) */
        default int[] flowColours() { return new int[]{0xEEEEEE, 0xEEEEEE}; }
        /** client: an extra particle now and then from a wisp past the catalyst */
        default void flowExtra(net.minecraft.world.World w, double x, double y, double z, double mx, double my, double mz, Random r) { }
    }
    public static final List<ExtraType> EXTRA = new ArrayList<>();

    @javax.annotation.Nullable
    public static ExtraType extra(Kind k) {
        int i = k.ordinal() - Kind.EXTRA_0.ordinal();
        return i >= 0 && i < EXTRA.size() ? EXTRA.get(i) : null;
    }

    private int range;
    private Kind kind = Kind.NONE;
    private int catalystAt = -1;
    public static final int BELT_PROCESS_TICKS = 150;
    /** belt / depot stacks in the stream -> {kind ordinal, ticks left}; ItemStack has identity equality, belts hand the same object on */
    private final java.util.Map<ItemStack, int[]> handled = new java.util.WeakHashMap<>();

    public int getRange() { return this.range; }
    public int getCatalystAt() { return this.catalystAt; }
    /** the process at a distance along the stream (Create AirCurrent segments start one block before the catalyst) */
    public Kind kindAt(double distance) { return this.kind != Kind.NONE && distance >= this.catalystAt - 1 ? this.kind : Kind.NONE; }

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
            Kind here = this.kindAt(dist - 0.5);
            if (e instanceof EntityItem && here != Kind.NONE) {
                this.process((EntityItem) e);
                if (this.world.isRemote) processingParticles(this.world, here, e.posX, e.posY, e.posZ);
            } else if (here != Kind.NONE && !this.world.isRemote && e instanceof net.minecraft.entity.EntityLivingBase) affect((net.minecraft.entity.EntityLivingBase) e, here);
        }
        if (this.world.isRemote) {
            this.flowParticles(facing, blowing);
            this.handlerParticles(facing);
        } else if (this.kind != Kind.NONE) this.processHandlers(facing);
    }

    /** Create FanProcessingType.affectEntity */
    private static void affect(net.minecraft.entity.EntityLivingBase e, Kind k) {
        ExtraType x = extra(k);
        if (x != null) { x.affect(e); return; }
        switch (k) {
            case WASHING: if (e.isBurning()) e.extinguish(); if (e instanceof net.minecraft.entity.monster.EntityEnderman || e instanceof net.minecraft.entity.monster.EntitySnowman || e instanceof net.minecraft.entity.monster.EntityBlaze) e.attackEntityFrom(net.minecraft.util.DamageSource.DROWN, 2); break;
            case SMOKING: if (!e.isImmuneToFire()) { e.setFire(2); e.attackEntityFrom(net.minecraft.util.DamageSource.IN_FIRE, 2); } break;
            case BLASTING: if (!e.isImmuneToFire()) { e.setFire(10); e.attackEntityFrom(net.minecraft.util.DamageSource.LAVA, 4); } break;
            case HAUNTING:
                e.addPotionEffect(new net.minecraft.potion.PotionEffect(net.minecraft.init.MobEffects.BLINDNESS, 30, 0, false, false));
                e.addPotionEffect(new net.minecraft.potion.PotionEffect(net.minecraft.init.MobEffects.SLOWNESS, 20, 1, false, false));
                break;
            default:
        }
    }

    /** Create AirCurrent.tickAffectedHandlers: items on belts / depots in the stream or one block under it */
    private void processHandlers(EnumFacing f) {
        java.util.Set<ItemStack> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (int i = 1; i <= this.range; i++) {
            Kind k = this.kindAt(i);
            if (k == Kind.NONE) continue;
            BlockPos p = this.pos.offset(f, i);
            for (BlockPos q : new BlockPos[]{p, p.down()}) {
                TileEntity te = this.world.getTileEntity(q);
                if (te instanceof TileEntityBeltBase) {
                    TileEntityBeltBase b = (TileEntityBeltBase) te;
                    boolean changed = false;
                    for (java.util.Iterator<TransportedItemStack> it = b.items.iterator(); it.hasNext(); ) {
                        TransportedItemStack t = it.next();
                        ItemStack n = this.processStack(t.stack, k, seen, q);
                        if (n == t.stack) continue;
                        t.stack = n;
                        changed = true;
                        if (n.isEmpty()) it.remove();
                    }
                    if (changed) b.sync();
                } else if (te instanceof nl.melonstudios.create.tileentity.TileEntityDepot) {
                    nl.melonstudios.create.tileentity.TileEntityDepot d = (nl.melonstudios.create.tileentity.TileEntityDepot) te;
                    ItemStack m = this.processStack(d.mainItem, k, seen, q);
                    if (m != d.mainItem) { d.setPresentedItem(m); d.sync(); }
                }
            }
        }
        this.handled.keySet().retainAll(seen);
    }

    /** one stack lying in the stream: counts down, then returns the result stack (extras spill on top) */
    private ItemStack processStack(ItemStack stack, Kind k, java.util.Set<ItemStack> seen, BlockPos at) {
        if (stack.isEmpty()) return stack;
        seen.add(stack);
        int[] t = this.handled.get(stack);
        if (t == null || t[0] != k.ordinal()) {
            Kind old = this.kind; this.kind = k;
            boolean can = !this.results(stack, this.world.rand, true).isEmpty() || (k == Kind.BLASTING && burns(stack));
            this.kind = old;
            this.handled.put(stack, new int[]{k.ordinal(), can ? BELT_PROCESS_TICKS * ((stack.getCount() - 1) / 16 + 1) + 1 : -1});
            return stack;
        }
        if (t[1] == -1 || t[1]-- > 0) return stack;
        Kind old = this.kind; this.kind = k;
        List<ItemStack> out = this.results(stack, this.world.rand, false);
        this.kind = old;
        this.handled.remove(stack);
        if (out.isEmpty()) return ItemStack.EMPTY;            // blasting burnt it
        ItemStack main = out.get(0);
        for (int i = 1; i < out.size(); i++)
            com.melonstudios.melonlib.misc.StackUtil.spawnItemNoVelocity(this.world, at.getX() + 0.5, at.getY() + 0.9, at.getZ() + 0.5, out.get(i));
        this.handled.put(main, new int[]{k.ordinal(), -1});    // processed: not again in this stream
        return main;
    }

    /** Create BlastingType.canProcess: no recipe still burns the item (1.12: anything but nether stars) */
    private static boolean burns(ItemStack s) { return s.getItem() != Items.NETHER_STAR; }

    /** how far the air goes, and which catalyst (if any) it passes */
    private void scanAir() {
        EnumFacing facing = this.getState().getValue(BlockEncasedFan.FACING);
        int max = Math.round(3 + (MAX_RANGE - 3) * Math.min(1F, Math.abs(this.getSpeed()) / 256.0F));   // Create: lerp(speed/argmax, 3, fanPushDistance)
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

    /** Create's fan_processing_catalysts tags: water; fire / lit burner / smouldering blaze; lava / kindled+ blaze; soul fire */
    private Kind catalyst(IBlockState s, BlockPos p) {
        for (int i = 0; i < EXTRA.size() && i < 4; i++) if (EXTRA.get(i).isCatalyst(this.world, p, s)) return Kind.values()[Kind.EXTRA_0.ordinal() + i];
        if (s.getBlock() == Blocks.FIRE) return this.world.getBlockState(p.down()).getBlock() == Blocks.SOUL_SAND ? Kind.HAUNTING : Kind.SMOKING;
        if (s.getBlock() instanceof nl.melonstudios.create.block.BlockBlazeBurner) {
            switch (s.getValue(nl.melonstudios.create.block.BlockBlazeBurner.VARIANT)) {
                case SOUL_LIT: return Kind.HAUNTING;
                case LIT: case PASSIVE: return Kind.SMOKING;        // lit burner (regular flame) / smouldering blaze
                case HEATED: case SUPERHEATED: return Kind.BLASTING;  // fading or hotter
                default: return Kind.NONE;
            }
        }
        Material m = s.getMaterial();
        if (m == Material.WATER) return Kind.WASHING;
        if (m == Material.LAVA) return Kind.BLASTING;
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
        if (this.results(stack, this.world.rand, true).isEmpty() && !(this.kind == Kind.BLASTING && burns(stack))) return;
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
        ExtraType x = extra(this.kind);
        if (x != null) return x.results(in, r, check);
        List<ItemStack> out = new ArrayList<>();
        int n = in.getCount();
        if (this.kind == Kind.SMOKING || this.kind == Kind.BLASTING) {
            ItemStack s = FurnaceRecipes.instance().getSmeltingResult(in);
            if (s.isEmpty()) return out;
            boolean food = in.getItem() instanceof net.minecraft.item.ItemFood && s.getItem() instanceof net.minecraft.item.ItemFood;
            if (this.kind == Kind.SMOKING ? !food : food) return out;   // smoker recipes = food; blasting skips what smoking makes (Create)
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

    /** Create AirCurrent.tick (client): one air flow wisp per tick at fanParticleDensity 0.5 */
    private void flowParticles(EnumFacing f, boolean pushing) {
        if (this.range <= 0 || this.world.rand.nextFloat() >= 0.5F) return;
        double off = pushing ? 0.5 : this.range + 0.5;
        nl.melonstudios.create.CreateLegacy.proxy.spawnAirFlow(this.world, this.pos,
                this.pos.getX() + 0.5 + f.getFrontOffsetX() * off, this.pos.getY() + 0.5 + f.getFrontOffsetY() * off, this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * off);
    }

    /** Create FanProcessingType.spawnProcessingParticles over belt / depot items in the stream */
    private void handlerParticles(EnumFacing f) {
        if (this.kind == Kind.NONE) return;
        for (int i = 1; i <= this.range; i++) {
            Kind k = this.kindAt(i);
            if (k == Kind.NONE) continue;
            BlockPos p = this.pos.offset(f, i);
            for (BlockPos q : new BlockPos[]{p, p.down()}) {
                TileEntity te = this.world.getTileEntity(q);
                boolean has = te instanceof TileEntityBeltBase && !((TileEntityBeltBase) te).items.isEmpty()
                        || te instanceof nl.melonstudios.create.tileentity.TileEntityDepot && !((nl.melonstudios.create.tileentity.TileEntityDepot) te).mainItem.isEmpty();
                if (has) processingParticles(this.world, k, q.getX() + 0.5, q.getY() + 0.8, q.getZ() + 0.5);
            }
        }
    }

    public static void processingParticles(net.minecraft.world.World w, Kind k, double x, double y, double z) {
        Random r = w.rand;
        if (r.nextInt(8) != 0) return;
        ExtraType et = extra(k);
        if (et != null) { et.processingParticles(w, x, y, z); return; }
        switch (k) {
            case BLASTING: w.spawnParticle(EnumParticleTypes.SMOKE_LARGE, x, y + .25, z, 0, 1 / 16.0, 0); break;
            case SMOKING:   // Create's POOF; 1.12's EXPLOSION_NORMAL is up to 0.7 block wide, so only every other roll
                if (r.nextBoolean()) w.spawnParticle(EnumParticleTypes.EXPLOSION_NORMAL, x, y + .25, z, 0, 1 / 16.0, 0);
                break;
            case HAUNTING:
                double a = r.nextDouble() * Math.PI * 2;
                nl.melonstudios.create.CreateLegacy.proxy.spawnSoulFlame(w, x + Math.cos(a) * .15, y + .45, z + Math.sin(a) * .15, 0, 0, 0);
                if (r.nextBoolean()) w.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, x, y + .25, z, 0, 0, 0);
                break;
            case WASHING:
                nl.melonstudios.create.CreateLegacy.proxy.spawnRedstoneFX(x + (r.nextFloat() - .5) * .5, y + .5, z + (r.nextFloat() - .5) * .5, 0, 1 / 8.0, 0, 1F, 0.001F, 0x55 / 255F, 1F);
                w.spawnParticle(EnumParticleTypes.SPIT, x + (r.nextFloat() - .5) * .5, y + .5, z + (r.nextFloat() - .5) * .5, 0, 1 / 8.0, 0);   // Create: SPIT, the big white puff (seen in real Create footage)
                break;
            default:
        }
    }
}
