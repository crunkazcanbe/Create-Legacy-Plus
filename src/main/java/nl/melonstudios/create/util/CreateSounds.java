package nl.melonstudios.create.util;

import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

/**
 * Create's AllSoundEvents that are made of vanilla sounds ("playExisting"), with the closest 1.12 sound where
 * the modern one does not exist (netherrack / gilded blackstone -> stone, netherite -> metal, stonecutter -> stone).
 * Server calls broadcast to everyone near; client calls play locally.
 */
public final class CreateSounds {
    private CreateSounds() {}

    private static void play(World w, BlockPos p, SoundEvent e, float vol, float pitch) {
        if (w.isRemote) w.playSound(p.getX() + .5, p.getY() + .5, p.getZ() + .5, e, SoundCategory.BLOCKS, vol, pitch, false);
        else w.playSound(null, p, e, SoundCategory.BLOCKS, vol, pitch);
    }

    /** MIXING = gilded blackstone break + netherrack break, .125 / .5, played at .75 */
    public static void mixing(World w, BlockPos p) {
        play(w, p, SoundEvents.BLOCK_STONE_BREAK, .125F * .75F, .5F);
        play(w, p, SoundEvents.BLOCK_GRAVEL_BREAK, .125F * .75F, .5F);
    }

    /** SAW_ACTIVATE_WOOD = boat paddle land .75 / 1.5; SAW_ACTIVATE_STONE = stonecutter .125 / 1.25; played at volume 3 */
    public static void saw(World w, BlockPos p, ItemStack input) {
        if (isWood(input)) play(w, p, SoundEvents.ENTITY_BOAT_PADDLE_LAND, .75F * 3, 1.5F);
        else play(w, p, SoundEvents.BLOCK_STONE_HIT, .125F * 3, 1.25F);
    }

    private static boolean isWood(ItemStack s) {
        if (s.isEmpty()) return false;
        for (int id : OreDictionary.getOreIDs(s)) {
            String n = OreDictionary.getOreName(id);
            if (n.startsWith("log") || n.startsWith("plank") || n.startsWith("slabWood") || n.startsWith("stairWood") || n.startsWith("treeLeaves")) return true;
        }
        return false;
    }

    /** CRAFTER_CLICK = netherite block hit .25 + wooden trapdoor open .125 */
    public static void crafterClick(World w, BlockPos p, float pitch) {
        play(w, p, SoundEvents.BLOCK_METAL_HIT, .25F, pitch);
        play(w, p, SoundEvents.BLOCK_WOODEN_TRAPDOOR_OPEN, .125F, pitch);
    }

    /** CRAFTER_CRAFT = item break .125 / .75 */
    public static void crafterCraft(World w, BlockPos p) { play(w, p, SoundEvents.ENTITY_ITEM_BREAK, .125F, .75F); }

    /** BLAZE_MUNCH = generic eat .5 / 1 */
    public static void blazeMunch(World w, BlockPos p) { play(w, p, SoundEvents.ENTITY_GENERIC_EAT, .5F, 1F); }

    /** DEPOT_PLOP = item frame add .25 / 1.25 */
    public static void depotPlop(World w, BlockPos p) { play(w, p, SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, .25F, 1.25F); }

    /**
     * Create SoundScapes.crushing (client ambience while crushing wheels turn): CRUSHING_1 (netherrack hit) pitch 1.545,
     * CRUSHING_2 (gravel place) pitch .425, CRUSHING_3 (netherite break) pitch 2; spread over ticks so 1.12's few
     * sound channels are not flooded.
     */
    public static void crushingAmbience(World w, BlockPos gap, float rpm) {
        long t = w.getTotalWorldTime();
        float v = Math.min(1F, .25F + rpm / 256F) * .35F;
        if (t % 4 == 0) play(w, gap, SoundEvents.BLOCK_STONE_HIT, .75F * v, 1.545F);
        if (t % 6 == 1) play(w, gap, SoundEvents.BLOCK_GRAVEL_PLACE, .75F * v, .425F);
        if (t % 8 == 3) play(w, gap, SoundEvents.BLOCK_METAL_BREAK, 1.75F * v * .5F, 2F);
    }
}
