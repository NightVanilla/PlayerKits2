package pk.ajneb97.model.inventory;

import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public class InventoryPlayer {
    private Player player;
    private String inventoryName;

    private String previousInventoryName;
    private String kitName;
    private ItemStack[] savedInventoryContents;

    // Arrangement (kit item index -> slot) displayed when an editable kit
    // preview was opened. Non-null only while editing the preview slots; used
    // to detect changes so the layout is only persisted when it actually changed.
    private List<Integer> previewBaselineSlots;

    // The exact Inventory instance shown as the editable kit preview. Used to
    // detect, by reference, when that preview (and not a previous menu that is
    // being closed during navigation) is the inventory actually being closed,
    // so the arrangement is saved at the right moment.
    private Inventory previewInventory;

    public InventoryPlayer(Player player, String inventoryName) {
        this.player = player;
        this.inventoryName = inventoryName;
    }

    public Player getPlayer() {
        return player;
    }

    public void setPlayer(Player player) {
        this.player = player;
    }

    public String getInventoryName() {
        return inventoryName;
    }

    public void setInventoryName(String inventoryName) {
        this.inventoryName = inventoryName;
    }

    public String getPreviousInventoryName() {
        return previousInventoryName;
    }

    public void setPreviousInventoryName(String previousInventoryName) {
        this.previousInventoryName = previousInventoryName;
    }

    public String getKitName() {
        return kitName;
    }

    public void setKitName(String kitName) {
        this.kitName = kitName;
    }

    public List<Integer> getPreviewBaselineSlots() {
        return previewBaselineSlots;
    }

    public void setPreviewBaselineSlots(List<Integer> previewBaselineSlots) {
        this.previewBaselineSlots = previewBaselineSlots;
    }

    public Inventory getPreviewInventory() {
        return previewInventory;
    }

    public void setPreviewInventory(Inventory previewInventory) {
        this.previewInventory = previewInventory;
    }

    public void restoreSavedInventoryContents() {
        if(savedInventoryContents != null){
            player.getInventory().setContents(savedInventoryContents);
            //player.updateInventory();
            savedInventoryContents = null;
        }
    }

    public void saveInventoryContents() {
        if(this.savedInventoryContents == null){
            this.savedInventoryContents = player.getInventory().getContents();
        }
    }
}
