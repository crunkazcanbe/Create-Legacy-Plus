package nl.melonstudios.create.schematics;

import net.minecraft.block.*;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.fluids.IFluidBlock;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Create's SchematicannonBlockEntity + SchematicPrinter (MIT, simibubi/Create): reads the deployed schematic in slot 0,
 * walks its bounds (x, then z, then y; brittle blocks deferred to the end), pulls each block's item from adjacent
 * inventories and fires it (a {@link LaunchedItem}) at its spot. Gunpowder = fuel (400 shots each, 10 tick delay, as
 * Create's defaults). Slot 2 takes a book and prints the material checklist into slot 3.
 * Options: replace mode 0-3, skip missing, protect block entities, creative (no items / fuel; creative players only,
 * or a block named create:creative_crate next to it like Create).
 */
public class TileEntitySchematicannon extends TileEntity implements ITickable {
    public static final int NEIGHBOUR_CHECKING = 100, MAX_ANCHOR_DISTANCE = 256, SHOTS_PER_GUNPOWDER = 400, DELAY = 10;
    public enum State { STOPPED, PAUSED, RUNNING }
    private enum Stage { BLOCKS, DEFERRED }

    public final ItemStackHandler inventory = new ItemStackHandler(5) {
        @Override
        protected void onContentsChanged(int slot) { markDirty(); }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            switch (slot) {
                case 0: return stack.getItem() instanceof ItemSchematic;
                case 2: return stack.getItem() == Items.BOOK || stack.getItem() == Items.WRITTEN_BOOK || stack.getItem() == Items.WRITABLE_BOOK;
                case 4: return stack.getItem() == Items.GUNPOWDER;
                default: return false;
            }
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? super.insertItem(slot, stack, simulate) : stack;
        }
    };

    public boolean sendUpdate, dontUpdateChecklist;
    public int neighbourCheckCooldown;

    // printer
    private Map<BlockPos, Schematic.Entry> blocks;
    private BlockPos min, max, anchor, currentPos;
    private Stage stage = Stage.BLOCKS;
    private final LinkedList<BlockPos> deferred = new LinkedList<>();
    private boolean loaded;
    private ItemStack failedBlueprint = ItemStack.EMPTY;
    /** client: what the barrel aims at */
    @Nullable public BlockPos target;
    public BlockPos previousTarget;

    public ItemStack missingItem = ItemStack.EMPTY;
    public boolean positionNotLoaded, hasCreativeCrate;
    private int printerCooldown, skipsLeft;
    private boolean blockSkipped;

    public final Set<IItemHandler> attachedInventories = new LinkedHashSet<>();
    public final List<LaunchedItem> flyingBlocks = new LinkedList<>();
    /** checklist: item key -> required / gathered */
    private final Map<String, ItemStack> required = new LinkedHashMap<>();
    private final Map<String, Integer> gathered = new HashMap<>();

    // gui
    public int remainingFuel;
    public float bookPrintingProgress, schematicProgress;
    public String statusMsg = "idle";
    public State state = State.STOPPED;
    public int blocksPlaced, blocksToPlace;

    // settings
    public int replaceMode = 2;
    public boolean skipMissing, replaceBlockEntities, creative;

    // render
    public boolean firstRenderTick;
    public float defaultYaw;

    public boolean isCreative() { return creative || hasCreativeCrate; }

    public void findInventories() {
        hasCreativeCrate = false;
        attachedInventories.clear();
        for (EnumFacing f : EnumFacing.VALUES) {
            BlockPos p = pos.offset(f);
            if (!world.isBlockLoaded(p)) continue;
            Block b = world.getBlockState(p).getBlock();
            if (b.getRegistryName() != null && "creative_crate".equals(b.getRegistryName().getResourcePath())) hasCreativeCrate = true;
            TileEntity te = world.getTileEntity(p);
            if (te != null && te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f.getOpposite())) {
                IItemHandler h = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f.getOpposite());
                if (h != null) attachedInventories.add(h);
            }
        }
    }

    @Override
    public void update() {
        if (state != State.STOPPED && neighbourCheckCooldown-- <= 0) {
            neighbourCheckCooldown = NEIGHBOUR_CHECKING;
            findInventories();
        }
        if (world.getTotalWorldTime() % 30 == 0 && !world.isRemote) findInventories();   // Create's lazyTick

        firstRenderTick = true;
        previousTarget = target;
        Iterator<LaunchedItem> it = flyingBlocks.iterator();
        while (it.hasNext()) if (it.next().update(world)) it.remove();

        if (world.isRemote) return;

        tickPaperPrinter();
        refillFuelIfPossible();

        skipsLeft = 1000;
        blockSkipped = true;
        while (blockSkipped && skipsLeft-- > 0) tickPrinter();

        schematicProgress = blocksToPlace > 0 ? (float) blocksPlaced / blocksToPlace : 0;
        target = loaded ? currentPos : null;

        if (sendUpdate) {
            sendUpdate = false;
            IBlockState s = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, s, s, 6);
            markDirty();
        }
    }

    protected void tickPrinter() {
        ItemStack blueprint = inventory.getStackInSlot(0);
        blockSkipped = false;

        if (blueprint.isEmpty() && !statusMsg.equals("idle") && inventory.getStackInSlot(1).isEmpty()) {
            state = State.STOPPED;
            statusMsg = "idle";
            sendUpdate = true;
            return;
        }
        if (state == State.STOPPED) {
            if (loaded) resetPrinter();
            return;
        }
        if (state == State.PAUSED && !positionNotLoaded && missingItem.isEmpty() && remainingFuel > 0) return;
        if (!loaded) {
            initializePrinter(blueprint);
            return;
        }
        if (printerCooldown > 0) {
            printerCooldown--;
            return;
        }
        if (remainingFuel <= 0 && !isCreative()) {
            refillFuelIfPossible();
            if (remainingFuel <= 0) {
                state = State.PAUSED;
                statusMsg = "noGunpowder";
                sendUpdate = true;
                return;
            }
        }
        if (isCreative()) {
            remainingFuel = 0;
            if (!missingItem.isEmpty()) {
                missingItem = ItemStack.EMPTY;
                state = State.RUNNING;
            }
        }

        if (missingItem.isEmpty() && !positionNotLoaded) {
            if (!advance()) {
                finishedPrinting();
                return;
            }
            sendUpdate = true;
        }

        if (!world.isBlockLoaded(currentPos)) {
            positionNotLoaded = true;
            statusMsg = "targetNotLoaded";
            state = State.PAUSED;
            return;
        } else if (positionNotLoaded) {
            positionNotLoaded = false;
            state = State.RUNNING;
        }

        IBlockState placing = stateAt(currentPos);
        ItemStack requirement = requirement(world, currentPos, placing);
        if (requirement == null || !shouldPlaceBlock(currentPos)) {
            sendUpdate = !statusMsg.equals("searching");
            statusMsg = "searching";
            blockSkipped = true;
            return;
        }

        if (!requirement.isEmpty()) {
            if (!grabItems(requirement, true)) {
                if (skipMissing) {
                    statusMsg = "skipping";
                    blockSkipped = true;
                    if (!missingItem.isEmpty()) {
                        missingItem = ItemStack.EMPTY;
                        state = State.RUNNING;
                    }
                    return;
                }
                missingItem = requirement;
                state = State.PAUSED;
                statusMsg = "missingBlock";
                sendUpdate = true;
                return;
            }
            grabItems(requirement, false);
        }

        state = State.RUNNING;
        statusMsg = placing.getBlock() != Blocks.AIR ? "placing" : "clearing";
        launchBlock(currentPos, requirement, placing);
        printerCooldown = DELAY;
        remainingFuel -= 1;
        sendUpdate = true;
        missingItem = ItemStack.EMPTY;
    }

    protected void initializePrinter(ItemStack blueprint) {
        if (!ItemSchematic.hasAnchor(blueprint) || !ItemSchematic.hasFile(blueprint)) {
            state = State.STOPPED;
            statusMsg = "schematicInvalid";
            sendUpdate = true;
            return;
        }
        if (!ItemSchematic.deployed(blueprint)) {
            state = State.STOPPED;
            statusMsg = "schematicNotPlaced";
            sendUpdate = true;
            return;
        }
        Schematic schematic = ItemSchematic.load(blueprint, false);
        if (schematic.isEmpty()) {
            state = State.STOPPED;
            statusMsg = "schematicExpired";
            inventory.setStackInSlot(0, ItemStack.EMPTY);
            inventory.setStackInSlot(1, new ItemStack(ItemInit.EMPTY_SCHEMATIC));
            resetPrinter();
            return;
        }
        anchor = ItemSchematic.anchor(blueprint);
        if (anchor.distanceSq(pos) > MAX_ANCHOR_DISTANCE * MAX_ANCHOR_DISTANCE) {
            state = State.STOPPED;
            statusMsg = "targetOutsideRange";
            resetPrinter();
            return;
        }
        net.minecraft.util.Rotation rot = ItemSchematic.rotation(blueprint);
        net.minecraft.util.Mirror mirror = ItemSchematic.mirror(blueprint);
        blocks = schematic.place(anchor, rot, mirror);
        net.minecraft.world.gen.structure.template.PlacementSettings ps = Schematic.settings(rot, mirror);
        BlockPos a = net.minecraft.world.gen.structure.template.Template.transformedBlockPos(ps, BlockPos.ORIGIN).add(anchor);
        BlockPos b = net.minecraft.world.gen.structure.template.Template.transformedBlockPos(ps, schematic.size.add(-1, -1, -1)).add(anchor);
        min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        for (BlockPos p : blocks.keySet()) {
            min = new BlockPos(Math.min(min.getX(), p.getX()), Math.min(min.getY(), p.getY()), Math.min(min.getZ(), p.getZ()));
            max = new BlockPos(Math.max(max.getX(), p.getX()), Math.max(max.getY(), p.getY()), Math.max(max.getZ(), p.getZ()));
        }
        stage = Stage.BLOCKS;
        deferred.clear();
        currentPos = new BlockPos(min.getX() - 1, min.getY(), min.getZ());
        loaded = true;

        state = State.PAUSED;
        statusMsg = "ready";
        updateChecklist();
        sendUpdate = true;
        blocksToPlace += blocksPlaced;
    }

    private IBlockState stateAt(BlockPos p) {
        Schematic.Entry e = blocks.get(p);
        return e == null ? Blocks.AIR.getDefaultState() : e.state;
    }

    /** Create's SchematicPrinter.advanceCurrentPos / tryAdvanceCurrentPos */
    private boolean advance() {
        if (stage == Stage.BLOCKS) {
            while (true) {
                int x = currentPos.getX() + 1, y = currentPos.getY(), z = currentPos.getZ();
                if (x > max.getX()) { x = min.getX(); z++; }
                if (z > max.getZ()) { z = min.getZ(); y++; }
                if (y > max.getY()) { stage = Stage.DEFERRED; break; }
                currentPos = new BlockPos(x, y, z);
                if (!isBrittle(stateAt(currentPos))) return true;
                deferred.add(currentPos);
            }
        }
        if (deferred.isEmpty()) return false;
        currentPos = deferred.removeFirst();
        return true;
    }

    /** Create's BlockMovementChecks.isBrittle (the blocks that need something to stand on), 1.12 classes */
    public static boolean isBrittle(IBlockState s) {
        Block b = s.getBlock();
        return b instanceof BlockTorch || b instanceof BlockLadder || b instanceof BlockRailBase || b instanceof BlockRedstoneWire
                || b instanceof BlockButton || b instanceof BlockLever || b instanceof BlockCarpet || b instanceof BlockBush
                || b instanceof BlockDoor || b instanceof BlockBed || b instanceof BlockSign || b instanceof BlockBanner
                || b instanceof BlockTripWireHook || b instanceof BlockTripWire || b instanceof BlockRedstoneDiode
                || b instanceof BlockBasePressurePlate || b instanceof BlockSnow || b instanceof BlockFlowerPot
                || b instanceof BlockReed || b instanceof BlockCactus || b instanceof BlockVine || b instanceof BlockSkull
                || b instanceof BlockPistonExtension;
    }

    /** Create's ItemRequirement.of: null = cannot be printed, EMPTY = needs nothing (air) */
    @Nullable
    public static ItemStack requirement(World world, BlockPos pos, IBlockState s) {
        Block b = s.getBlock();
        if (s.getMaterial() == Material.AIR) return ItemStack.EMPTY;
        if (b instanceof BlockLiquid || b instanceof IFluidBlock || b == Blocks.STRUCTURE_VOID) return null;
        if (b == Blocks.FARMLAND) return new ItemStack(Blocks.DIRT);
        if (b == Blocks.GRASS_PATH) return new ItemStack(Blocks.GRASS);
        ItemStack st = ItemStack.EMPTY;
        try { st = b.getItem(world, pos, s); } catch (Exception ignored) { }
        if (st.isEmpty()) {
            Item i = Item.getItemFromBlock(b);
            if (i == net.minecraft.init.Items.AIR) return null;
            st = new ItemStack(i, 1, b.damageDropped(s));
        }
        st = st.copy();
        st.setCount(1);
        if (b instanceof BlockSlab && ((BlockSlab) b).isDouble()) st.setCount(2);
        if (b == Blocks.SNOW_LAYER) st.setCount(s.getValue(BlockSnow.LAYERS));
        return st;
    }

    /** Create's SchematicPrinter.shouldPlaceBlock */
    private boolean shouldPlaceBlock(BlockPos p) {
        IBlockState placing = stateAt(p);
        IBlockState toReplace = world.getBlockState(p);
        BlockPos otherPos = LaunchedItem.otherHalf(placing, p);
        IBlockState toReplaceOther = otherPos != null ? world.getBlockState(otherPos) : null;
        if (!world.isBlockLoaded(p) || !world.getWorldBorder().contains(p)) return false;
        if (toReplace == placing) return false;
        if (toReplace.getBlockHardness(world, p) == -1 || (toReplaceOther != null && toReplaceOther.getBlockHardness(world, otherPos) == -1)) return false;
        return shouldPlace(p, placing, toReplace, toReplaceOther, placing.isNormalCube());
    }

    /** Create's SchematicannonBlockEntity.shouldPlace */
    protected boolean shouldPlace(BlockPos p, IBlockState placing, IBlockState toReplace, @Nullable IBlockState toReplaceOther, boolean isNormalCube) {
        if (p.distanceSq(pos) < 4) return false;
        if (!replaceBlockEntities && (toReplace.getBlock().hasTileEntity(toReplace) || (toReplaceOther != null && toReplaceOther.getBlock().hasTileEntity(toReplaceOther))))
            return false;
        if (LaunchedItem.isSecondHalf(placing)) return false;
        boolean placingAir = placing.getMaterial() == Material.AIR;
        boolean solid = toReplace.isNormalCube() || (toReplaceOther != null && toReplaceOther.isNormalCube());
        if (replaceMode == 3) return true;
        if (replaceMode == 2 && !placingAir) return true;
        if (replaceMode == 1 && (isNormalCube || !solid) && !placingAir) return true;
        return replaceMode == 0 && !solid && !placingAir;
    }

    private static boolean matches(ItemStack want, ItemStack have) {
        return !have.isEmpty() && have.getItem() == want.getItem() && (!want.getHasSubtypes() || have.getMetadata() == want.getMetadata());
    }

    protected boolean grabItems(ItemStack required, boolean simulate) {
        if (isCreative()) return true;
        int need = required.getCount(), found = 0;
        for (IItemHandler h : attachedInventories) {
            for (int slot = 0; slot < h.getSlots() && found < need; slot++) {
                if (!matches(required, h.getStackInSlot(slot))) continue;
                found += h.extractItem(slot, need - found, simulate).getCount();
            }
            if (found >= need) return true;
        }
        return false;
    }

    public void finishedPrinting() {
        inventory.setStackInSlot(0, ItemStack.EMPTY);
        inventory.setStackInSlot(1, new ItemStack(ItemInit.EMPTY_SCHEMATIC, inventory.getStackInSlot(1).getCount() + 1));
        state = State.STOPPED;
        statusMsg = "finished";
        resetPrinter();
        world.playSound(null, pos, SoundEvents.BLOCK_NOTE_BELL, SoundCategory.BLOCKS, 1F, .7F);   // Create's SCHEMATICANNON_FINISH
        sendUpdate = true;
    }

    protected void resetPrinter() {
        loaded = false;
        blocks = null;
        anchor = currentPos = target = null;
        deferred.clear();
        stage = Stage.BLOCKS;
        missingItem = ItemStack.EMPTY;
        sendUpdate = true;
        schematicProgress = 0;
        blocksPlaced = 0;
        blocksToPlace = 0;
    }

    protected void launchBlock(BlockPos p, ItemStack icon, IBlockState placing) {
        if (placing.getMaterial() != Material.AIR) blocksPlaced++;
        Schematic.Entry e = blocks.get(p);
        NBTTagCompound data = null;
        // Create only copies "safe" block entity data (NBTProcessors): sign text, or everything when printing creatively
        if (e != null && e.nbt != null && (isCreative() || placing.getBlock() instanceof BlockSign)) {
            TileEntity tmp = TileEntity.create(world, e.nbt);
            if (tmp != null) {
                tmp.mirror(mirrorOf());
                tmp.rotate(rotationOf());
                data = tmp.writeToNBT(new NBTTagCompound());
                if (tmp instanceof TileEntitySign) data.removeTag("Command");
            }
        }
        LaunchedItem l = new LaunchedItem(pos, p, icon, placing, data);
        BlockPos other = LaunchedItem.otherHalf(placing, p);
        if (other != null && blocks.containsKey(other)) {
            l.otherPos = other;
            l.otherState = stateAt(other);
        }
        flyingBlocks.add(l);
        world.playSound(null, pos, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, .1F, 1.1F);   // Create's SCHEMATICANNON_LAUNCH_BLOCK
    }

    private net.minecraft.util.Mirror mirrorOf() { return ItemSchematic.mirror(inventory.getStackInSlot(0)); }
    private net.minecraft.util.Rotation rotationOf() { return ItemSchematic.rotation(inventory.getStackInSlot(0)); }

    protected void refillFuelIfPossible() {
        if (isCreative()) return;
        if (remainingFuel > SHOTS_PER_GUNPOWDER) {
            remainingFuel = SHOTS_PER_GUNPOWDER;
            sendUpdate = true;
            return;
        }
        if (remainingFuel > 0) return;
        if (!inventory.getStackInSlot(4).isEmpty()) inventory.extractItem(4, 1, false);
        else {
            boolean found = false;
            outer:
            for (IItemHandler h : attachedInventories)
                for (int slot = 0; slot < h.getSlots(); slot++)
                    if (h.getStackInSlot(slot).getItem() == Items.GUNPOWDER && !h.extractItem(slot, 1, false).isEmpty()) {
                        found = true;
                        break outer;
                    }
            if (!found) return;
        }
        remainingFuel += SHOTS_PER_GUNPOWDER;
        if (statusMsg.equals("noGunpowder")) {
            if (blocksPlaced > 0) state = State.RUNNING;
            statusMsg = "ready";
        }
        sendUpdate = true;
    }

    protected void tickPaperPrinter() {
        ItemStack blueprint = inventory.getStackInSlot(0);
        ItemStack paper = inventory.getStackInSlot(2);
        boolean outputFull = inventory.getStackInSlot(3).getCount() >= 1;
        if (!loaded) {
            // ponytail: a blueprint that failed to load is only retried once it changes (Create retries every tick)
            if (!blueprint.isEmpty() && !ItemStack.areItemStacksEqual(blueprint, failedBlueprint)) {
                initializePrinter(blueprint);
                if (!loaded) failedBlueprint = blueprint.copy();
            }
            return;
        }
        if (paper.isEmpty() || outputFull) {
            if (bookPrintingProgress != 0) sendUpdate = true;
            bookPrintingProgress = 0;
            dontUpdateChecklist = false;
            return;
        }
        if (bookPrintingProgress >= 1) {
            bookPrintingProgress = 0;
            if (!dontUpdateChecklist) updateChecklist();
            dontUpdateChecklist = true;
            inventory.extractItem(2, 1, false);
            inventory.setStackInSlot(3, createWrittenBook());
            sendUpdate = true;
            return;
        }
        bookPrintingProgress += 0.05F;
        sendUpdate = true;
    }

    private static String key(ItemStack s) { return s.getItem().getRegistryName() + "@" + s.getMetadata(); }

    /** Create's updateChecklist: everything still to place, and what the attached inventories hold */
    public void updateChecklist() {
        required.clear();
        gathered.clear();
        if (loaded) {
            blocksToPlace = blocksPlaced;
            for (int y = min.getY(); y <= max.getY(); y++)
                for (int z = min.getZ(); z <= max.getZ(); z++)
                    for (int x = min.getX(); x <= max.getX(); x++) {
                        BlockPos p = new BlockPos(x, y, z);
                        if (!world.isBlockLoaded(p) || !shouldPlaceBlock(p)) continue;
                        ItemStack r = requirement(world, p, stateAt(p));
                        if (r == null || r.isEmpty()) continue;
                        ItemStack have = required.get(key(r));
                        if (have == null) required.put(key(r), r.copy());
                        else have.grow(r.getCount());
                        blocksToPlace++;
                    }
        }
        findInventories();
        for (IItemHandler h : attachedInventories)
            for (int slot = 0; slot < h.getSlots(); slot++) {
                ItemStack s = h.getStackInSlot(slot);
                if (s.isEmpty() || h.extractItem(slot, 1, true).isEmpty()) continue;
                gathered.merge(key(s), s.getCount(), Integer::sum);
            }
        sendUpdate = true;
    }

    /** Create's MaterialChecklist.createWrittenBook */
    private ItemStack createWrittenBook() {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        NBTTagList pages = new NBTTagList();
        StringBuilder page = new StringBuilder();
        int lines = 0;
        List<ItemStack> list = new ArrayList<>(required.values());
        list.sort(Comparator.comparingInt(ItemStack::getCount).reversed());
        int done = 0;
        for (ItemStack s : list) if (gathered.getOrDefault(key(s), 0) >= s.getCount()) done++;
        page.append("§l§1Material List§r\n").append(done).append(" / ").append(list.size()).append(" gathered\n\n");
        lines = 3;
        for (ItemStack s : list) {
            int have = gathered.getOrDefault(key(s), 0);
            boolean ok = have >= s.getCount();
            String name = s.getDisplayName();
            if (name.length() > 18) name = name.substring(0, 17) + ".";
            page.append(ok ? "§2✔ " : "§4✘ ").append("§0").append(name).append('\n')
                    .append("§8   x").append(s.getCount()).append(ok ? "" : "  (" + have + ")").append("§0\n");
            lines += 2;
            if (lines >= 12) {
                pages.appendTag(pageTag(page.toString()));
                page.setLength(0);
                lines = 0;
            }
        }
        if (list.isEmpty()) page.append("§2Nothing left to gather!");
        if (page.length() > 0) pages.appendTag(pageTag(page.toString()));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("pages", pages);
        tag.setString("title", "Material Checklist");
        tag.setString("author", "Schematicannon");
        tag.setBoolean("resolved", true);
        book.setTagCompound(tag);
        return book;
    }

    private static NBTTagString pageTag(String text) {
        ITextComponent c = new TextComponentString(text);
        return new NBTTagString(ITextComponent.Serializer.componentToJson(c));
    }

    /** Create's ConfigureSchematicannonPacket.Option, sent through the container's enchant-button packet */
    public void configure(int option, boolean creativePlayer) {
        switch (option) {
            case 0: case 1: case 2: case 3: replaceMode = option; break;
            case 4: skipMissing = !skipMissing; break;
            case 5: replaceBlockEntities = !replaceBlockEntities; break;
            case 6: state = State.RUNNING; statusMsg = "running"; break;
            case 7: state = State.PAUSED; statusMsg = "paused"; break;
            case 8: state = State.STOPPED; statusMsg = "stopped"; break;
            case 9: if (creativePlayer) creative = !creative; break;
            default: return;
        }
        sendUpdate = true;
    }

    // ---- NBT / sync ----
    @Override
    public void readFromNBT(NBTTagCompound c) {
        super.readFromNBT(c);
        if (c.hasKey("Inventory")) inventory.deserializeNBT(c.getCompoundTag("Inventory"));
        read(c, false);
    }

    private void read(NBTTagCompound c, boolean client) {
        statusMsg = c.getString("Status");
        if (statusMsg.isEmpty()) statusMsg = "idle";
        schematicProgress = c.getFloat("Progress");
        bookPrintingProgress = c.getFloat("PaperProgress");
        remainingFuel = c.getInteger("RemainingFuel");
        try { state = State.valueOf(c.getString("State")); } catch (IllegalArgumentException e) { state = State.STOPPED; }
        blocksPlaced = c.getInteger("AmountPlaced");
        blocksToPlace = c.getInteger("AmountToPlace");
        missingItem = c.hasKey("MissingItem") ? new ItemStack(c.getCompoundTag("MissingItem")) : ItemStack.EMPTY;
        NBTTagCompound o = c.getCompoundTag("Options");
        replaceMode = o.hasKey("ReplaceMode") ? o.getInteger("ReplaceMode") : 2;
        skipMissing = o.getBoolean("SkipMissing");
        replaceBlockEntities = o.getBoolean("ReplaceTileEntities");
        creative = o.getBoolean("Creative");
        hasCreativeCrate = c.getBoolean("CreativeCrate");
        defaultYaw = c.getFloat("DefaultYaw");
        if (client) target = c.hasKey("Target") ? NBTUtil.getPosFromTag(c.getCompoundTag("Target")) : null;
        readFlyingBlocks(c.getTagList("FlyingBlocks", 10));
    }

    /** Create's readFlyingBlocks: the client keeps blocks already in flight so their arcs don't restart */
    private void readFlyingBlocks(NBTTagList tags) {
        if (world == null || !world.isRemote) {
            flyingBlocks.clear();
            for (int i = 0; i < tags.tagCount(); i++) flyingBlocks.add(LaunchedItem.read(tags.getCompoundTagAt(i)));
            return;
        }
        if (tags.tagCount() == 0) {
            flyingBlocks.clear();
            return;
        }
        boolean pastDead = false;
        for (int i = 0; i < tags.tagCount(); i++) {
            LaunchedItem l = LaunchedItem.read(tags.getCompoundTagAt(i));
            while (!pastDead && !flyingBlocks.isEmpty() && !flyingBlocks.get(0).target.equals(l.target)) flyingBlocks.remove(0);
            pastDead = true;
            if (i >= flyingBlocks.size()) flyingBlocks.add(l);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound c) {
        super.writeToNBT(c);
        c.setTag("Inventory", inventory.serializeNBT());
        write(c);
        return c;
    }

    private void write(NBTTagCompound c) {
        c.setFloat("Progress", schematicProgress);
        c.setFloat("PaperProgress", bookPrintingProgress);
        c.setInteger("RemainingFuel", remainingFuel);
        c.setString("Status", statusMsg);
        c.setString("State", state.name());
        c.setInteger("AmountPlaced", blocksPlaced);
        c.setInteger("AmountToPlace", blocksToPlace);
        if (!missingItem.isEmpty()) c.setTag("MissingItem", missingItem.writeToNBT(new NBTTagCompound()));
        NBTTagCompound o = new NBTTagCompound();
        o.setInteger("ReplaceMode", replaceMode);
        o.setBoolean("SkipMissing", skipMissing);
        o.setBoolean("ReplaceTileEntities", replaceBlockEntities);
        o.setBoolean("Creative", creative);
        c.setTag("Options", o);
        c.setBoolean("CreativeCrate", hasCreativeCrate);
        c.setFloat("DefaultYaw", defaultYaw);
        NBTTagList fly = new NBTTagList();
        for (LaunchedItem l : flyingBlocks) fly.appendTag(l.write());
        c.setTag("FlyingBlocks", fly);
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound c = super.writeToNBT(new NBTTagCompound());
        write(c);
        if (target != null) c.setTag("Target", NBTUtil.createPosTag(target));
        return c;
    }

    @Override
    public void handleUpdateTag(NBTTagCompound tag) {
        super.readFromNBT(tag);
        read(tag, true);
    }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { read(pkt.getNbtCompound(), true); }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }

    @Override
    @SideOnly(Side.CLIENT)
    public double getMaxRenderDistanceSquared() { return 128 * 128; }
}
