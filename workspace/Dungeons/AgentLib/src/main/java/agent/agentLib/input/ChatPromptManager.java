package agent.agentLib.input;

import agent.agentLib.messages.Messages;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public class ChatPromptManager implements Listener {

    private final Plugin plugin;
    private final Map<UUID, PendingPrompt> pendingPrompts = new ConcurrentHashMap<>();

    private record PendingPrompt(Consumer<String> onInput, Runnable onCancel) {}

    public ChatPromptManager(Plugin plugin) {
        this.plugin = plugin;
    }

    public void prompt(Player player, String message, Consumer<String> onInput, Runnable onCancel) {
        player.closeInventory();
        pendingPrompts.put(player.getUniqueId(), new PendingPrompt(onInput, onCancel));
        Messages.send(player, message);
        Messages.send(player, "<dark_gray>(Type <red>cancel</red> to abort.)");
    }

    public void prompt(Player player, String message, Consumer<String> onInput) {
        prompt(player, message, onInput, null);
    }

    public void promptDouble(Player player, String message, Consumer<Double> onValue, Runnable onCancel) {
        prompt(player, message, input -> {
            try {
                double parsed = Double.parseDouble(input.trim());
                if (!Double.isFinite(parsed)) {
                    Messages.send(player, "<red>Please enter a finite number.");
                    if (onCancel != null) onCancel.run();
                    return;
                }
                onValue.accept(parsed);
            } catch (NumberFormatException ex) {
                Messages.send(player, "<red>Invalid number: <white>" + input);
                if (onCancel != null) onCancel.run();
            }
        }, onCancel);
    }

    public void promptInt(Player player, String message, Consumer<Integer> onValue, Runnable onCancel) {
        prompt(player, message, input -> {
            try {
                int parsed = Integer.parseInt(input.trim());
                onValue.accept(parsed);
            } catch (NumberFormatException ex) {
                Messages.send(player, "<red>Invalid integer: <white>" + input);
                if (onCancel != null) onCancel.run();
            }
        }, onCancel);
    }

    public boolean hasPrompt(Player player) {
        return pendingPrompts.containsKey(player.getUniqueId());
    }

    public void cancel(Player player) {
        pendingPrompts.remove(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        PendingPrompt prompt = pendingPrompts.remove(uuid);
        if (prompt == null) {
            return;
        }
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (text.equalsIgnoreCase("cancel")) {
                Messages.send(event.getPlayer(), "<gray>Cancelled.");
                if (prompt.onCancel() != null) {
                    prompt.onCancel().run();
                }
                return;
            }
            prompt.onInput().accept(text);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pendingPrompts.remove(event.getPlayer().getUniqueId());
    }
}
