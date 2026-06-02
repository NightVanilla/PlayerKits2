package pk.ajneb97.managers;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import pk.ajneb97.PlayerKits2;
import pk.ajneb97.configs.MainConfigManager;
import pk.ajneb97.model.Kit;
import pk.ajneb97.model.KitAction;
import pk.ajneb97.model.internal.GiveKitInstructions;
import pk.ajneb97.model.internal.KitPosition;
import pk.ajneb97.model.internal.KitVariable;
import pk.ajneb97.model.internal.PlayerKitsMessageResult;
import pk.ajneb97.model.inventory.InventoryPlayer;
import pk.ajneb97.model.inventory.ItemKitInventory;
import pk.ajneb97.model.inventory.KitInventory;
import pk.ajneb97.model.item.KitItem;
import pk.ajneb97.utils.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class InventoryManager {

    // The kit preview doubles as a slot editor: the player rearranges the kit
    // items inside the slots that map to their own inventory (0-35) and the
    // layout is saved automatically when the preview is closed.
    public static final String TAG_SLOT_EDIT_IDX = "playerkits_slot_edit_idx";
    public static final String TAG_SLOT_EDIT_KIT = "playerkits_slot_edit_kit";
    private static final int PREVIEW_MAX_EDIT_SLOT = 35; // player inventory slots 0-35

    // Fixed slots used to display the auto-equipped armor and off-hand items in
    // the editable preview, mirroring a real inventory. These pieces are locked:
    // they are always equipped on claim, so the player never arranges them.
    private static final int PREVIEW_INFO_SLOT = 53;
    private static final int PREVIEW_HELMET_SLOT = 38;
    private static final int PREVIEW_CHESTPLATE_SLOT = 39;
    private static final int PREVIEW_LEGGINGS_SLOT = 40;
    private static final int PREVIEW_BOOTS_SLOT = 41;
    private static final int PREVIEW_OFFHAND_SLOT = 43;

    // Equipment pieces shown in their own locked slots in the editable preview.
    private enum PreviewEquipment { HELMET, CHESTPLATE, LEGGINGS, BOOTS, OFFHAND }

    private PlayerKits2 plugin;
    private ArrayList<KitInventory> inventories;
    private final List<InventoryPlayer> players;
    private InventoryRequirementsManager inventoryRequirementsManager;
    public InventoryManager(PlayerKits2 plugin){
        this.plugin = plugin;
        this.players = new CopyOnWriteArrayList<>();
        this.inventoryRequirementsManager = new InventoryRequirementsManager(plugin,this);
    }

    public List<InventoryPlayer> getPlayers() {
        return players;
    }

    public ArrayList<KitInventory> getInventories() {
        return inventories;
    }

    public InventoryRequirementsManager getInventoryRequirementsManager() {
        return inventoryRequirementsManager;
    }

    public void setInventories(ArrayList<KitInventory> inventories) {
        this.inventories = inventories;
    }

    public KitInventory getInventory(String name){
        for(KitInventory kitInventory : inventories){
            if(kitInventory.getName().equals(name)){
                return kitInventory;
            }
        }
        return null;
    }

    public InventoryPlayer getInventoryPlayer(Player player){
        for(InventoryPlayer inventoryPlayer : players){
            if(inventoryPlayer.getPlayer().equals(player)){
                return inventoryPlayer;
            }
        }
        return null;
    }

    public void removeInventoryPlayer(Player player){
        players.removeIf(p -> p.getPlayer().equals(player));
    }

    public void openInventory(InventoryPlayer inventoryPlayer){
        KitInventory kitInventory = getInventory(inventoryPlayer.getInventoryName());
        MainConfigManager mainConfigManager = plugin.getConfigsManager().getMainConfigManager();

        String title = kitInventory.getTitle();
        if(inventoryPlayer.getInventoryName().equals("buy_requirements_inventory") || inventoryPlayer.getInventoryName().equals("preview_inventory")){
            title = title.replace("%kit%",inventoryPlayer.getKitName());
        }
        Inventory inv;
        if(mainConfigManager.isUseMiniMessage()){
            inv = MiniMessageUtils.createInventory(kitInventory.getSlots(),title);
        }else{
            inv = Bukkit.createInventory(null,kitInventory.getSlots(), MessagesManager.getLegacyColoredMessage(title));
        }

        List<ItemKitInventory> items = kitInventory.getItems();
        KitItemManager kitItemManager = plugin.getKitItemManager();
        KitsManager kitsManager = plugin.getKitsManager();
        PlayerDataManager playerDataManager = plugin.getPlayerDataManager();

        //Add items for all inventories
        for(ItemKitInventory itemInventory : items){
            for(int slot : itemInventory.getSlots()){
                String type = itemInventory.getType();
                if(type != null && type.startsWith("kit: ")){
                    setKit(type.replace("kit: ",""),inventoryPlayer.getPlayer(),inv,slot,kitsManager
                            ,playerDataManager,kitItemManager,null);
                    continue;
                }

                ItemStack item = kitItemManager.createItemFromKitItem(itemInventory.getItem(),inventoryPlayer.getPlayer(),null);

                if(inventoryPlayer.getInventoryName().equals("buy_requirements_inventory")){
                    inventoryRequirementsManager.configureRequirementsItem(item,inventoryPlayer.getKitName(),inventoryPlayer.getPlayer());
                    if(type != null){
                        item = ItemUtils.setTagStringItem(plugin,item, "playerkits_buy", type);
                    }
                }

                String openInventory = itemInventory.getOpenInventory();
                if(openInventory != null) {
                    item = ItemUtils.setTagStringItem(plugin,item, "playerkits_open_inventory", openInventory);
                }
                item = setItemActions(itemInventory,item);

                inv.setItem(slot,item);
            }
        }

        //Special items for some inventories
        if(inventoryPlayer.getInventoryName().equals("preview_inventory")){
            setKitPreviewItems(inv,inventoryPlayer,kitInventory);
            // Remember the exact preview instance so the close listener only saves
            // the arrangement when this preview (and not the previous menu being
            // closed during navigation) is the one actually being closed.
            inventoryPlayer.setPreviewInventory(inv);
        }


        inventoryPlayer.getPlayer().openInventory(inv);
        players.add(inventoryPlayer);
    }

    private ItemStack setItemActions(ItemKitInventory itemInventory, ItemStack item) {
        List<String> clickActions = itemInventory.getClickActions();
        if(clickActions != null && !clickActions.isEmpty()) {
            String actionsList = "";
            for(int i=0;i<clickActions.size();i++) {
                if(i==clickActions.size()-1) {
                    actionsList=actionsList+clickActions.get(i);
                }else {
                    actionsList=actionsList+clickActions.get(i)+"|";
                }
            }
            item = ItemUtils.setTagStringItem(plugin, item, "playerkits_item_actions", actionsList);
        }
        return item;
    }

    public void setKitPreviewItems(Inventory inv,InventoryPlayer inventoryPlayer,KitInventory kitInventory){
        KitItemManager kitItemManager = plugin.getKitItemManager();
        KitsManager kitsManager = plugin.getKitsManager();

        Kit kit = kitsManager.getKitByName(inventoryPlayer.getKitName());
        if(kit == null){
            return;
        }

        Player player = inventoryPlayer.getPlayer();
        ArrayList<KitItem> items = kit.getItems();

        // Only show the dedicated armor/off-hand area when the preview is large
        // enough to hold it below the arrangeable inventory (the shipped default
        // is 54 slots). On smaller inventories equipment is arranged like a
        // normal item so it is never hidden.
        boolean equipmentArea = kitInventory.getSlots() >= 54;

        // Classify each kit item as auto-equipped equipment (armor or off-hand)
        // or a regular inventory item, mirroring how the kit is actually claimed.
        PreviewEquipment[] equipFor = new PreviewEquipment[items.size()];
        boolean hasEquipment = false;
        if(equipmentArea){
            classifyPreviewEquipment(kit, items, equipFor);
            for(PreviewEquipment e : equipFor){
                if(e != null){
                    hasEquipment = true;
                    break;
                }
            }
        }

        // The player's saved arrangement (kit item index -> inventory slot), if
        // it is still valid for the current kit definition.
        List<Integer> customSlots = plugin.getPlayerDataManager().getKitCustomSlots(player, kit.getName());
        if(customSlots != null && customSlots.size() != items.size()){
            customSlots = null; // stale data, the kit changed
        }

        int maxSlot = Math.min(PREVIEW_MAX_EDIT_SLOT, kitInventory.getSlots() - 1);
        boolean[] used = new boolean[maxSlot + 1];
        int[] slotFor = new int[items.size()];
        ItemStack[] toPlace = new ItemStack[items.size()];

        for(int i=0;i<items.size();i++){
            ItemStack item = kitItemManager.createItemFromKitItem(items.get(i), player, kit);
            // Regular items are tagged so they can be freely rearranged; equipment
            // is left untagged so it stays locked in its dedicated slot.
            if(equipFor[i] == null){
                item = ItemUtils.setTagStringItem(plugin, item, TAG_SLOT_EDIT_IDX, String.valueOf(i));
                item = ItemUtils.setTagStringItem(plugin, item, TAG_SLOT_EDIT_KIT, kit.getName());
            }
            toPlace[i] = item;
            slotFor[i] = -1;
        }

        // Pass 1: honour the player's saved slots (regular items only).
        if(customSlots != null){
            for(int i=0;i<items.size();i++){
                if(equipFor[i] != null){
                    continue;
                }
                int saved = customSlots.get(i);
                if(saved >= 0 && saved <= maxSlot && !used[saved] && inv.getItem(saved) == null){
                    slotFor[i] = saved;
                    used[saved] = true;
                }
            }
        }

        // Pass 2: fall back to the configured preview slot, then the first free slot.
        for(int i=0;i<items.size();i++){
            if(equipFor[i] != null || slotFor[i] != -1){
                continue;
            }
            int previewSlot = items.get(i).getPreviewSlot();
            if(previewSlot >= 0 && previewSlot <= maxSlot && !used[previewSlot] && inv.getItem(previewSlot) == null){
                slotFor[i] = previewSlot;
                used[previewSlot] = true;
                continue;
            }
            for(int s=0;s<=maxSlot;s++){
                if(!used[s] && inv.getItem(s) == null){
                    slotFor[i] = s;
                    used[s] = true;
                    break;
                }
            }
        }

        // Place the regular items and remember this layout so we only persist real
        // changes. Equipment keeps a -1 baseline because it is never arranged.
        List<Integer> baseline = new ArrayList<>();
        for(int i=0;i<items.size();i++){
            if(equipFor[i] == null){
                if(slotFor[i] != -1){
                    inv.setItem(slotFor[i], toPlace[i]);
                }
                baseline.add(slotFor[i]);
            }else{
                baseline.add(-1);
            }
        }
        inventoryPlayer.setPreviewBaselineSlots(baseline);

        // Dedicated, locked armor/off-hand display, framed so it reads as a
        // separate "this is what gets equipped" area.
        if(hasEquipment){
            for(int i=0;i<items.size();i++){
                if(equipFor[i] == null){
                    continue;
                }
                int slot = previewEquipmentSlot(equipFor[i]);
                if(slot >= 0 && slot < kitInventory.getSlots() && inv.getItem(slot) == null){
                    inv.setItem(slot, toPlace[i]);
                }
            }
            for(int slot=36; slot<=44 && slot<kitInventory.getSlots(); slot++){
                if(inv.getItem(slot) == null){
                    setPreviewSeparator(inv, slot);
                }
            }
        }

        // Locked hint so players know the preview can be rearranged (only added
        // when the slot is free, to respect custom preview layouts).
        if(kitInventory.getSlots() > PREVIEW_INFO_SLOT && inv.getItem(PREVIEW_INFO_SLOT) == null){
            ItemStack info = new ItemStack(Material.COMPASS);
            ItemMeta meta = info.getItemMeta();
            if(meta != null){
                meta.setDisplayName(MessagesManager.getLegacyColoredMessage("&6&lArrange Your Kit"));
                List<String> lore = new ArrayList<>();
                lore.add(MessagesManager.getLegacyColoredMessage("&7Drag the items to choose which slots"));
                lore.add(MessagesManager.getLegacyColoredMessage("&7this kit fills when you claim it."));
                if(hasEquipment){
                    lore.add(MessagesManager.getLegacyColoredMessage("&7Armor and the off-hand item are"));
                    lore.add(MessagesManager.getLegacyColoredMessage("&7equipped automatically on claim."));
                }
                lore.add(MessagesManager.getLegacyColoredMessage("&7Your layout saves automatically when"));
                lore.add(MessagesManager.getLegacyColoredMessage("&7you go back or close this menu."));
                meta.setLore(lore);
                info.setItemMeta(meta);
            }
            inv.setItem(PREVIEW_INFO_SLOT, info);
        }
    }

    /**
     * Marks which kit items are auto-equipped (armor or off-hand) so the editable
     * preview can show them in their own locked slots instead of the arrangeable
     * area. Mirrors the classification used when the kit is claimed: armor only
     * counts when the kit has auto-armor enabled, and only the first item of each
     * equipment type is taken.
     */
    private void classifyPreviewEquipment(Kit kit, ArrayList<KitItem> items, PreviewEquipment[] equipFor){
        boolean autoArmor = kit.isAutoArmor();
        boolean helmet=false, chestplate=false, leggings=false, boots=false, offhand=false;
        for(int i=0;i<items.size();i++){
            KitItem item = items.get(i);

            if(autoArmor){
                String id = item.getId();
                if(item.getOriginalItem() != null){
                    id = item.getOriginalItem().getType().name();
                }
                if(id != null){
                    if(!helmet && (id.contains("_HELMET") || id.contains("PLAYER_HEAD") || id.contains("SKULL_ITEM"))){
                        equipFor[i] = PreviewEquipment.HELMET; helmet = true; continue;
                    }else if(!chestplate && (id.contains("_CHESTPLATE") || id.contains("ELYTRA"))){
                        equipFor[i] = PreviewEquipment.CHESTPLATE; chestplate = true; continue;
                    }else if(!leggings && id.contains("_LEGGINGS")){
                        equipFor[i] = PreviewEquipment.LEGGINGS; leggings = true; continue;
                    }else if(!boots && id.contains("_BOOTS")){
                        equipFor[i] = PreviewEquipment.BOOTS; boots = true; continue;
                    }
                }
            }

            if(item.isOffhand() && !offhand){
                equipFor[i] = PreviewEquipment.OFFHAND; offhand = true;
            }
        }
    }

    private int previewEquipmentSlot(PreviewEquipment type){
        switch(type){
            case HELMET: return PREVIEW_HELMET_SLOT;
            case CHESTPLATE: return PREVIEW_CHESTPLATE_SLOT;
            case LEGGINGS: return PREVIEW_LEGGINGS_SLOT;
            case BOOTS: return PREVIEW_BOOTS_SLOT;
            case OFFHAND: return PREVIEW_OFFHAND_SLOT;
            default: return -1;
        }
    }

    private void setPreviewSeparator(Inventory inv, int slot){
        if(OtherUtils.isLegacy()){
            new InventoryItem(inv, slot, Material.valueOf("STAINED_GLASS_PANE")).dataValue((short) 15).name(" ").ready();
        }else{
            new InventoryItem(inv, slot, Material.BLACK_STAINED_GLASS_PANE).name(" ").ready();
        }
    }

    public boolean isPreviewInventory(InventoryPlayer inventoryPlayer){
        return inventoryPlayer != null && "preview_inventory".equals(inventoryPlayer.getInventoryName());
    }

    /**
     * Handles a click inside an editable kit preview. Kit items may be freely
     * rearranged within the slots that map to the player's inventory (0-35);
     * everything else is locked and button items (such as "Go Back") still run.
     */
    public void handlePreviewEditClick(InventoryPlayer inventoryPlayer, InventoryClickEvent event){
        Player player = inventoryPlayer.getPlayer();
        Inventory top = InventoryUtils.getTopInventory(player);
        Inventory clicked = event.getClickedInventory();

        if(clicked == null){
            event.setCancelled(true);
            return;
        }

        // Block every interaction with the player's own inventory so kit item
        // copies can neither be pulled out of nor pushed into the editor.
        if(!clicked.equals(top)){
            event.setCancelled(true);
            return;
        }

        int slot = event.getSlot();
        ItemStack current = event.getCurrentItem();
        boolean isKitItem = ItemUtils.getTagStringItem(plugin, current, TAG_SLOT_EDIT_IDX) != null;

        // Control region or a locked (non-kit) item: cancel the movement but
        // still process button actions like the navigation item.
        if(slot < 0 || slot > PREVIEW_MAX_EDIT_SLOT || (current != null && !isKitItem)){
            event.setCancelled(true);
            if(current != null){
                clickInventory(inventoryPlayer, current, event.getClick());
            }
            return;
        }

        // Editable slot (kit item or empty). Reject click types that would move
        // an item out of the editor; allow plain pick up / place / swap.
        ClickType click = event.getClick();
        if(click.isShiftClick() || click == ClickType.NUMBER_KEY || click == ClickType.DROP
                || click == ClickType.CONTROL_DROP || click == ClickType.SWAP_OFFHAND
                || click == ClickType.DOUBLE_CLICK){
            event.setCancelled(true);
        }
    }

    public void handlePreviewEditDrag(InventoryDragEvent event){
        Inventory top = InventoryUtils.getTopInventory(event);
        int topSize = top.getSize();
        for(int rawSlot : event.getRawSlots()){
            // Outside the editable region (control rows or the player inventory).
            if(rawSlot >= topSize || rawSlot > PREVIEW_MAX_EDIT_SLOT){
                event.setCancelled(true);
                return;
            }
            // Dragging onto a locked/decoration item.
            ItemStack existing = top.getItem(rawSlot);
            if(existing != null && ItemUtils.getTagStringItem(plugin, existing, TAG_SLOT_EDIT_IDX) == null){
                event.setCancelled(true);
                return;
            }
        }
    }

    private List<Integer> computePreviewArrangement(Inventory inv, int itemCount){
        List<Integer> arrangement = new ArrayList<>();
        for(int i=0;i<itemCount;i++){
            arrangement.add(-1);
        }
        ItemStack[] contents = inv.getContents();
        for(int slot=0; slot<=PREVIEW_MAX_EDIT_SLOT && slot<contents.length; slot++){
            ItemStack item = contents[slot];
            if(item == null || item.getType().equals(Material.AIR)){
                continue;
            }
            String idxStr = ItemUtils.getTagStringItem(plugin, item, TAG_SLOT_EDIT_IDX);
            if(idxStr == null){
                continue;
            }
            try{
                int idx = Integer.parseInt(idxStr);
                if(idx >= 0 && idx < itemCount){
                    arrangement.set(idx, slot);
                }
            }catch(NumberFormatException ignored){}
        }
        return arrangement;
    }

    /**
     * Persists the current slot layout of an editable preview (memory + database
     * / flat file). Only writes when the layout actually changed since opening.
     */
    public void saveEditablePreviewSlots(InventoryPlayer inventoryPlayer, Inventory inv){
        Player player = inventoryPlayer.getPlayer();
        String kitName = inventoryPlayer.getKitName();
        if(kitName == null || inv == null){
            return;
        }
        Kit kit = plugin.getKitsManager().getKitByName(kitName);
        if(kit == null){
            return;
        }

        List<Integer> current = computePreviewArrangement(inv, kit.getItems().size());
        List<Integer> baseline = inventoryPlayer.getPreviewBaselineSlots();
        if(baseline != null && baseline.equals(current)){
            return; // nothing changed, avoid a needless write
        }

        plugin.getPlayerDataManager().setKitCustomSlots(player, kitName, current);

        String msg = plugin.getConfigsManager().getMessagesConfigManager().getConfig().getString("kitSlotsaved");
        if(msg != null && !msg.isEmpty()){
            player.sendMessage(MessagesManager.getLegacyColoredMessage(PlayerKits2.prefix + msg.replace("%kit%", kitName)));
        }
    }

    /**
     * Removes any kit item copies that could otherwise be duplicated out of the
     * editor (left on the cursor or moved into the player's inventory on close).
     */
    public void cleanupEditablePreview(Player player){
        ItemStack cursor = player.getItemOnCursor();
        if(cursor != null && ItemUtils.getTagStringItem(plugin, cursor, TAG_SLOT_EDIT_IDX) != null){
            player.setItemOnCursor(null);
        }
        FoliaScheduler.runForEntityLater(plugin, player, () -> {
            ItemStack again = player.getItemOnCursor();
            if(again != null && ItemUtils.getTagStringItem(plugin, again, TAG_SLOT_EDIT_IDX) != null){
                player.setItemOnCursor(null);
            }
            ItemStack[] contents = player.getInventory().getContents();
            for(int i=0;i<contents.length;i++){
                ItemStack item = contents[i];
                if(item != null && ItemUtils.getTagStringItem(plugin, item, TAG_SLOT_EDIT_IDX) != null){
                    player.getInventory().setItem(i, null);
                }
            }
        }, 1L);
    }

    public void clickInventory(InventoryPlayer inventoryPlayer, ItemStack item, ClickType clickType){
        String kitName = ItemUtils.getTagStringItem(plugin,item,"playerkits_kit");
        if(kitName != null){
            clickOnKitItem(inventoryPlayer,kitName,clickType);
            return;
        }

        String itemActions = ItemUtils.getTagStringItem(plugin,item,"playerkits_item_actions");
        if(itemActions != null){
            clickOnActionItem(inventoryPlayer,itemActions);
        }

        String openInventory = ItemUtils.getTagStringItem(plugin,item,"playerkits_open_inventory");
        if(openInventory != null){
            clickOnOpenInventoryItem(inventoryPlayer,openInventory);
            return;
        }

        //Requirements inventory
        if(inventoryPlayer.getInventoryName().equals("buy_requirements_inventory")){
            String buyTag = ItemUtils.getTagStringItem(plugin,item,"playerkits_buy");
            if(buyTag == null){
                return;
            }
            if(buyTag.equals("yes") || buyTag.equals("buy_yes")){
                inventoryRequirementsManager.requirementsInventoryBuy(inventoryPlayer);
            }else{
                inventoryRequirementsManager.requirementsInventoryCancel(inventoryPlayer);
            }
        }
    }

    public void clickOnKitItem(InventoryPlayer inventoryPlayer,String kitName,ClickType clickType){
        MainConfigManager mainConfigManager = plugin.getConfigsManager().getMainConfigManager();
        Player player = inventoryPlayer.getPlayer();
        FileConfiguration messagesConfig = plugin.getConfigsManager().getMessagesConfigManager().getConfig();
        MessagesManager msgManager = plugin.getMessagesManager();

        if(clickType.equals(ClickType.RIGHT)){
            //Preview
            if(!mainConfigManager.isKitPreview()){
                return;
            }

            Kit kit = plugin.getKitsManager().getKitByName(kitName);
            if(kit.isPermissionRequired()){
                if(mainConfigManager.isKitPreviewRequiresKitPermission() && !kit.playerHasPermission(player)){
                    msgManager.sendMessage(player,messagesConfig.getString("cantPreviewError"),true);
                    return;
                }
            }
            inventoryPlayer.setPreviousInventoryName(inventoryPlayer.getInventoryName());
            inventoryPlayer.setInventoryName("preview_inventory");
            inventoryPlayer.setKitName(kitName);
            openInventory(inventoryPlayer);
            return;
        }


        PlayerKitsMessageResult result = plugin.getKitsManager().giveKit(player,kitName,
                new GiveKitInstructions());
        if(result.isError()){
            msgManager.sendMessage(player,result.getMessage(),true);
            return;
        }else{
            if(result.isProceedToBuy()){
                //Open requirements inventory
                inventoryPlayer.setPreviousInventoryName(inventoryPlayer.getInventoryName());
                inventoryPlayer.setInventoryName("buy_requirements_inventory");
                inventoryPlayer.setKitName(kitName);
                openInventory(inventoryPlayer);
                return;
            }
            msgManager.sendMessage(player,messagesConfig.getString("kitReceived").replace("%kit%",kitName),true);
        }

        if(mainConfigManager.isCloseInventoryOnClaim()){
            player.closeInventory();
            return;
        }

        openInventory(inventoryPlayer);
    }

    public void clickOnOpenInventoryItem(InventoryPlayer inventoryPlayer,String openInventory){
        if(openInventory.equals("previous")){
            inventoryPlayer.setInventoryName(inventoryPlayer.getPreviousInventoryName());
        }else{
            inventoryPlayer.setPreviousInventoryName(inventoryPlayer.getInventoryName());
            inventoryPlayer.setInventoryName(openInventory);
        }
        openInventory(inventoryPlayer);
    }

    public void clickOnActionItem(InventoryPlayer inventoryPlayer,String itemActions) {
        String[] sep = itemActions.split("\\|");

        KitsManager kitsManager = plugin.getKitsManager();
        Player player = inventoryPlayer.getPlayer();
        for(String action : sep){
            kitsManager.executeAction(player,action);
        }
    }

    public void setKit(String kitName, Player player, Inventory inv, int slot, KitsManager kitsManager, PlayerDataManager playerDataManager
        ,KitItemManager kitItemManager,ItemStack currentItem){
        Kit kit = kitsManager.getKitByName(kitName);
        if(kit == null){
            return;
        }

        // Check status before
        String currentStatus = "default";
        if(currentItem != null){
            currentStatus = ItemUtils.getTagStringItem(plugin,currentItem,"playerkits_kit_status");
            if(currentStatus == null){
                currentStatus = "default";
            }
        }
        String newStatus = "default";

        ArrayList<KitVariable> variablesToReplace = new ArrayList<>();
        variablesToReplace.add(new KitVariable("%kit_name%",kit.getName()));

        KitItem kitItem = null;
        if(!kit.playerHasPermission(player)){
            kitItem = kit.getDisplayItemNoPermission();
            newStatus = "no_permission";
        }else{
            //One time
            if(kit.isOneTime() && !PlayerUtils.isPlayerKitsAdmin(player) && playerDataManager.isKitOneTime(player,kit.getName())){
                kitItem = kit.getDisplayItemOneTime();
                newStatus = "one_time";
            }

            //One time requirements
            if(kit.getRequirements() != null && kit.getRequirements().isOneTimeRequirements()
                && playerDataManager.isKitBought(player,kit.getName())){
                kitItem = kit.getDisplayItemOneTimeRequirements();
                newStatus = "one_time_requirements";
            }

            //Cooldown
            long playerCooldown = playerDataManager.getKitCooldown(player,kit.getName());
            if(kit.getCooldown() != 0 && !PlayerUtils.isPlayerKitsAdmin(player)){
                String timeStringMillisDif = playerDataManager.getKitCooldownString(playerCooldown);
                if(!timeStringMillisDif.isEmpty()) {
                    kitItem = kit.getDisplayItemCooldown();
                    variablesToReplace.add(new KitVariable("%time%",timeStringMillisDif));
                    newStatus = "cooldown";
                }
            }
        }
        if(kitItem == null){
            kitItem = kit.getDisplayItemDefault();
            newStatus = "default";
        }

        kitItem = kitItem.clone();

        boolean useMiniMessage = plugin.getConfigsManager().getMainConfigManager().isUseMiniMessage();
        if(newStatus.equals(currentStatus) && currentItem != null){
            // Name and Lore update
            kitItemManager.replaceVariables(kitItem,variablesToReplace,player);

            ItemMeta meta = currentItem.getItemMeta();

            String name = kitItem.getName();
            if(name != null){
                if(useMiniMessage){
                    MiniMessageUtils.setItemName(meta,name);
                }else{
                    meta.setDisplayName(MessagesManager.getLegacyColoredMessage(name));
                }
            }

            List<String> lore = kitItem.getLore();
            if(lore != null) {
                List<String> loreCopy = new ArrayList<>(lore);
                if(useMiniMessage){
                    MiniMessageUtils.setItemLore(meta,lore,player,plugin);
                }else{
                    for(int i=0;i<loreCopy.size();i++) {
                        String line = OtherUtils.replaceGlobalVariables(loreCopy.get(i),player,plugin);
                        loreCopy.set(i, MessagesManager.getLegacyColoredMessage(line));
                    }
                    meta.setLore(loreCopy);
                }
            }

            currentItem.setItemMeta(meta);
        }else{
            // Full update
            kitItemManager.replaceVariables(kitItem,variablesToReplace,player);
            ItemStack item = kitItemManager.createItemFromKitItem(kitItem,player,kit);
            item = ItemUtils.setTagStringItem(plugin,item, "playerkits_kit", kitName);
            item = ItemUtils.setTagStringItem(plugin,item, "playerkits_kit_status", newStatus);
            inv.setItem(slot,item);
        }
    }



    public KitPosition getKitPositionByKitName(String kitName){
        for(KitInventory kitInventory : inventories){
            for(ItemKitInventory itemKitInventory : kitInventory.getItems()){
                if(itemKitInventory.getType() != null && itemKitInventory.getType().equals("kit: "+kitName)){
                    return new KitPosition(itemKitInventory.getSlots().get(0), kitInventory.getName());
                }
            }
        }
        return null;
    }

    public void removeKitFromInventory(String kitName){
        for(KitInventory inventory : inventories){
            List<ItemKitInventory> items = inventory.getItems();
            for(int i=0;i<items.size();i++){
                ItemKitInventory item = items.get(i);
                if(item.getType() != null && item.getType().equals("kit: "+kitName)){
                    items.remove(i);
                    i--;
                }
            }
        }
    }
}
