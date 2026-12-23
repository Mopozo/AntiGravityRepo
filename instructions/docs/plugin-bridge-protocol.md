# Fabric Mod ↔ Paper/Spigot Plugin Bridge Protocol

A Fabric client mod can sync `ItemStack` edits across **three modes** automatically:

1. **Fabric Client + Fabric Server** (Native binary channel `<modid>:apply_item`)
   - Full lossless `ItemStack` sync in Creative or Survival (gated by `config/<modid>-server.json` / server permissions).
2. **Fabric Client + Companion Paper/Spigot/Purpur Plugin** (Plugin messaging channel `<modid>:plugin_bridge`)
   - Uses raw UTF-8 JSON bytes (no VarInt framing), so Bukkit/Paper `PluginMessageListener` can read and reply directly.
   - Allows Survival players with a Bukkit/LuckPerms permission (e.g. `<modid>.use`) to apply/grab edited items.
3. **Fabric Client Only (Vanilla/Unmodded Server)**
   - Syncs edits via `ServerboundSetCreativeModeSlotPacket` when in Creative mode, or falls back to `/give` commands and local presets in Survival.

---

## Plugin Messaging Channel Details

- **Channel Name**: `<modid>:plugin_bridge`
- **Encoding**: Raw UTF-8 JSON string (`byte[]`), **not** length-prefixed with a VarInt (`PluginBridgeCodec.rawUtf8`).

### Client -> Server Messages

1. **Handshake / Ping** (sent when joining or opening editor):
```json
{"action":"ping"}
```

2. **Apply or Grab Item (`apply_item` / `give_item`)**:
```json
{
  "action": "give_item",
  "slot": -2,
  "selected_hotbar": 0,
  "count": 1,
  "item_snbt": "{id:\"minecraft:diamond_sword\",count:1,components:{...}}",
  "give_command": "/give @s minecraft:diamond_sword[...] 1"
}
```
- `action`: `"apply_item"` (updates edited item in place) or `"give_item"` (gives saved item).
- `slot`: Player `Inventory` index (`0..8` hotbar, `9..35` main inventory, `36..39` armor, `40` offhand; `-1` = currently held hotbar slot; `-2` = first empty inventory slot, falling back to held slot).
- `item_snbt`: Full Minecraft `ItemStack` SNBT (`id`, `count`, `components`).

### Server -> Client Responses

```json
{
  "ok": true,
  "bridge": "paper",
  "can_edit": true,
  "message": "Applied item via Paper plugin!"
}
```

---

## Example Paper / Spigot Plugin Listener (Java)

Register both incoming & outgoing channels in `onEnable()`:

```java
public final class BridgePlugin extends JavaPlugin implements PluginMessageListener {
    private static final String CHANNEL = "<modid>:plugin_bridge";
    private static final String PERMISSION = "<modid>.use";

    @Override
    public void onEnable() {
        getServer().getMessenger().registerIncomingPluginChannel(this, CHANNEL, this);
        getServer().getMessenger().registerOutgoingPluginChannel(this, CHANNEL);
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!CHANNEL.equals(channel)) return;

        JsonObject req = JsonParser.parseString(new String(message, StandardCharsets.UTF_8)).getAsJsonObject();
        String action = req.has("action") ? req.get("action").getAsString() : "";

        JsonObject res = new JsonObject();
        res.addProperty("bridge", "paper");

        if (!player.hasPermission(PERMISSION)) {
            res.addProperty("ok", false);
            res.addProperty("can_edit", false);
            res.addProperty("message", "Missing permission: " + PERMISSION);
            player.sendPluginMessage(this, CHANNEL, res.toString().getBytes(StandardCharsets.UTF_8));
            return;
        }

        if ("ping".equals(action)) {
            res.addProperty("ok", true);
            res.addProperty("can_edit", true);
            res.addProperty("message", "Paper bridge connected");
        } else if ("apply_item".equals(action) || "give_item".equals(action)) {
            int slot = req.has("slot") ? req.get("slot").getAsInt() : ("give_item".equals(action) ? -2 : -1);
            String giveCmd = req.get("give_command").getAsString();
            String itemArg = giveCmd.replaceFirst("^/give\\s+@s\\s+", "");

            int count = req.has("count") ? req.get("count").getAsInt() : 1;
            int trailingSpace = itemArg.lastIndexOf(' ');
            if (trailingSpace > 0 && itemArg.substring(trailingSpace + 1).matches("\\d+")) {
                count = Integer.parseInt(itemArg.substring(trailingSpace + 1));
                itemArg = itemArg.substring(0, trailingSpace);
            }

            ItemStack item = Bukkit.getItemFactory().createItemStack(itemArg);
            item.setAmount(Math.max(1, count));

            int targetSlot;
            if (slot == -2) {
                int empty = player.getInventory().firstEmpty();
                targetSlot = empty >= 0 ? empty : player.getInventory().getHeldItemSlot();
            } else {
                targetSlot = slot < 0 ? player.getInventory().getHeldItemSlot() : slot;
            }
            player.getInventory().setItem(targetSlot, item);
            res.addProperty("ok", true);
            res.addProperty("message", "give_item".equals(action) ? "Grabbed item via Paper plugin!" : "Applied item on Paper server!");
        }

        player.sendPluginMessage(this, CHANNEL, res.toString().getBytes(StandardCharsets.UTF_8));
    }
}
```
