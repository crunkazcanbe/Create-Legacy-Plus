package nl.melonstudios.create.compat.jei;

import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IRecipeRegistry;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.oredict.OreDictionary;

import java.io.File;
import java.io.PrintWriter;
import java.util.*;

/**
 * Client command /createaudit: walks every JEI recipe and reports which Create / add-on items a survival
 * player can NOT make (no recipe at all, or every recipe needs something that itself has no way in).
 * Base = vanilla items + anything ore-dictionaried as an ore/stone (world generation). Fluids count as free.
 */
public class JEIRecipeAudit extends CommandBase {
    static IJeiRuntime runtime;
    static mezz.jei.api.ingredients.IIngredientRegistry ingredients;
    private static final String[] DOMAINS = {"create", "createaerodyne", "mekanismdieselgenerators"};

    @Override public String getName() { return "createaudit"; }
    @Override public String getUsage(ICommandSender s) { return "/createaudit"; }
    @Override public int getRequiredPermissionLevel() { return 0; }
    @Override public boolean checkPermission(MinecraftServer server, ICommandSender sender) { return true; }

    private static String key(ItemStack s) { return s.getItem().getRegistryName() + "@" + s.getMetadata(); }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) {
        if (runtime == null) { sender.sendMessage(new TextComponentString("JEI not ready")); return; }
        IRecipeRegistry rr = runtime.getRecipeRegistry();
        Map<String, List<List<List<ItemStack>>>> byOut = new HashMap<>();
        Map<String, Set<String>> cats = new HashMap<>();
        int total = 0;
        for (IRecipeCategory cat : rr.getRecipeCategories()) {
            for (Object w : rr.getRecipeWrappers(cat)) {
                IIngredients ing;
                try {
                    ing = (IIngredients) Class.forName("mezz.jei.ingredients.Ingredients").newInstance();
                    ((IRecipeWrapper) w).getIngredients(ing);
                } catch (Throwable t) { continue; }
                List<List<ItemStack>> ins = ing.getInputs(VanillaTypes.ITEM);
                for (List<ItemStack> outs : ing.getOutputs(VanillaTypes.ITEM)) for (ItemStack o : outs) {
                    if (o == null || o.isEmpty()) continue;
                    byOut.computeIfAbsent(key(o), k -> new ArrayList<>()).add(ins);
                    cats.computeIfAbsent(key(o), k -> new TreeSet<>()).add(cat.getUid());
                    total++;
                }
            }
        }
        Collection<ItemStack> all = ingredients.getAllIngredients(VanillaTypes.ITEM);
        Set<String> ok = new HashSet<>(), okName = new HashSet<>();
        for (ItemStack s : all) {
            String dom = s.getItem().getRegistryName().getResourceDomain();
            boolean natural = dom.equals("minecraft");
            for (int id : OreDictionary.getOreIDs(s)) {
                String n = OreDictionary.getOreName(id);
                if (n.startsWith("ore") || n.startsWith("stone") || n.startsWith("gemRose") || n.equals("cobblestone")) natural = true;
            }
            if (natural) { ok.add(key(s)); okName.add(s.getItem().getRegistryName().toString()); }
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Map.Entry<String, List<List<List<ItemStack>>>> e : byOut.entrySet()) {
                if (ok.contains(e.getKey())) continue;
                for (List<List<ItemStack>> ins : e.getValue()) {
                    if (satisfiable(ins, ok, okName)) {
                        ok.add(e.getKey()); okName.add(e.getKey().substring(0, e.getKey().lastIndexOf('@')));
                        changed = true; break;
                    }
                }
            }
        }
        List<String> noRecipe = new ArrayList<>(), unreachable = new ArrayList<>();
        int checked = 0;
        for (ItemStack s : all) {
            String dom = s.getItem().getRegistryName().getResourceDomain();
            if (!Arrays.asList(DOMAINS).contains(dom)) continue;
            checked++;
            String k = key(s);
            if (ok.contains(k)) continue;
            String line = k + "  " + s.getDisplayName();
            if (!byOut.containsKey(k)) noRecipe.add(line);
            else {
                StringBuilder miss = new StringBuilder();
                for (List<ItemStack> slot : byOut.get(k).get(0)) if (!slot.isEmpty() && !anyOk(slot, ok, okName)) miss.append(' ').append(slot.get(0).getDisplayName()).append(';');
                unreachable.add(line + "  via " + cats.get(k) + "  missing:" + miss);
            }
        }
        Collections.sort(noRecipe); Collections.sort(unreachable);
        File f = new File(Minecraft.getMinecraft().mcDataDir, "create_recipe_audit.txt");
        try (PrintWriter p = new PrintWriter(f, "UTF-8")) {
            p.println("JEI recipes scanned: " + total + ", items checked: " + checked);
            p.println("== NO RECIPE (" + noRecipe.size() + ") ==");
            for (String l : noRecipe) p.println(l);
            p.println("== HAS RECIPE BUT NOT REACHABLE FROM WORLD ITEMS (" + unreachable.size() + ") ==");
            for (String l : unreachable) p.println(l);
        } catch (Exception ex) { sender.sendMessage(new TextComponentString("write failed: " + ex)); return; }
        sender.sendMessage(new TextComponentString("audit: " + checked + " items, " + noRecipe.size() + " no recipe, " + unreachable.size() + " unreachable -> " + f.getName()));
    }

    private static boolean satisfiable(List<List<ItemStack>> ins, Set<String> ok, Set<String> okName) {
        for (List<ItemStack> slot : ins) if (slot != null && !slot.isEmpty() && !anyOk(slot, ok, okName)) return false;
        return true;
    }

    private static boolean anyOk(List<ItemStack> slot, Set<String> ok, Set<String> okName) {
        for (ItemStack s : slot) {
            if (s == null || s.isEmpty()) continue;
            if (ok.contains(key(s))) return true;
            if (s.getMetadata() == OreDictionary.WILDCARD_VALUE && okName.contains(s.getItem().getRegistryName().toString())) return true;
        }
        return false;
    }
}
