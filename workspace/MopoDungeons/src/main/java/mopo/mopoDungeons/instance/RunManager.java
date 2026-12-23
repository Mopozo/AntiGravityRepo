package mopo.mopoDungeons.instance;

import agent.agentLib.messages.Messages;
import mopo.mopoDungeons.generation.DungeonGenerator;
import mopo.mopoDungeons.generation.DungeonLayout;
import mopo.mopoDungeons.model.DungeonDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import mopo.mopoDungeons.party.Party;
import mopo.mopoDungeons.party.PartyManager;
import mopo.mopoDungeons.storage.ConfigManager;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BlockVector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class RunManager {
    private final JavaPlugin plugin;
    private final InstanceWorldManager worldManager;
    private final DungeonGenerator generator;
    private final PartyManager partyManager;
    private final ConfigManager config;

    private final Map<UUID, DungeonRun> runsById = new ConcurrentHashMap<>();
    private final Map<UUID, DungeonRun> runByPlayer = new ConcurrentHashMap<>();
    private BukkitTask tickerTask;

    public RunManager(
            JavaPlugin plugin,
            InstanceWorldManager worldManager,
            DungeonGenerator generator,
            PartyManager partyManager,
            ConfigManager config
    ) {
        this.plugin = plugin;
        this.worldManager = worldManager;
        this.generator = generator;
        this.partyManager = partyManager;
        this.config = config;
    }

    public void startTicker() {
        stopTicker();
        tickerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickRuns, 20L, 20L);
    }

    public void stopTicker() {
        if (tickerTask != null) {
            tickerTask.cancel();
            tickerTask = null;
        }
    }

    public Collection<DungeonRun> getActiveRuns() {
        return Collections.unmodifiableCollection(runsById.values());
    }

    public DungeonRun getRun(Player player) {
        return player == null ? null : runByPlayer.get(player.getUniqueId());
    }

    public DungeonRun getRunById(UUID runId) {
        return runId == null ? null : runsById.get(runId);
    }

    public boolean startRun(Player leader, DungeonDefinition dungeon, FloorDefinition floor) {
        if (leader == null || dungeon == null || floor == null) return false;
        if (!dungeon.isEnabled() && !leader.hasPermission("mopodungeons.admin")) {
            Messages.send(leader, "<red>That dungeon is currently disabled.");
            return false;
        }
        if (floor.getRoomPool().isEmpty()) {
            Messages.send(leader, "<red>Floor <white>" + floor.getId() + " <red>has no rooms configured!");
            return false;
        }

        List<Player> members = new ArrayList<>();
        Party party = partyManager.getParty(leader.getUniqueId());
        if (party != null) {
            if (!party.isLeader(leader.getUniqueId())) {
                Messages.send(leader, "<red>Only your party leader can start a dungeon run.");
                return false;
            }
            for (UUID memberId : party.getMembers()) {
                Player p = Bukkit.getPlayer(memberId);
                if (p != null && p.isOnline()) members.add(p);
            }
        } else {
            members.add(leader);
        }

        if (members.size() > floor.getMaxPartySize()) {
            Messages.send(leader, "<red>Your party has " + members.size() + " players, but this floor allows max " + floor.getMaxPartySize() + ".");
            return false;
        }
        for (Player member : members) {
            if (runByPlayer.containsKey(member.getUniqueId())) {
                Messages.send(leader, "<red>" + member.getName() + " is already inside a dungeon run.");
                return false;
            }
        }

        World instanceWorld = worldManager.getOrCreateWorld();
        if (instanceWorld == null) {
            Messages.send(leader, "<red>Failed to load the dungeon instance world.");
            return false;
        }

        BlockVector plotCenter = worldManager.allocatePlotCenter();
        DungeonLayout layout = generator.generateLayout(floor, plotCenter, worldManager.getMaxHalfExtent(), new Random());
        if (layout.getRooms().isEmpty()) {
            Messages.send(leader, "<red>Failed to generate any rooms for this floor. Check console for missing structures.");
            return false;
        }

        BossBar bar = BossBar.bossBar(
                Messages.simpleComponent("<gold>Generating " + floor.getDisplayName() + "..."),
                1.0f,
                BossBar.Color.YELLOW,
                BossBar.Overlay.PROGRESS
        );
        DungeonRun run = new DungeonRun(dungeon, floor, bar);
        run.setLayout(layout);
        for (Player p : members) {
            run.addPlayer(p.getUniqueId(), p.getLocation());
            runByPlayer.put(p.getUniqueId(), run);
            p.showBossBar(bar);
            Messages.send(p, "<gold>Generating <white>" + floor.getDisplayName() + " <gray>(" + layout.getRooms().size() + " rooms)...");
        }
        runsById.put(run.getRunId(), run);

        generator.placeLayoutBatched(instanceWorld, layout, run, () -> {
            run.setReady(true);
            Location spawn = run.getSpawnLocation();
            for (UUID memberId : new ArrayList<>(run.getPlayers())) {
                Player p = Bukkit.getPlayer(memberId);
                if (p == null || !p.isOnline()) continue;
                if (spawn != null) p.teleport(spawn);
                p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.45f, 1.25f);
                p.showTitle(Title.title(
                        Messages.simpleComponent(dungeon.getDisplayName()),
                        Messages.simpleComponent(floor.getDisplayName() + " <gray>• " + layout.getRooms().size() + " Rooms"),
                        Title.Times.times(Duration.ofMillis(250), Duration.ofMillis(2200), Duration.ofMillis(500))
                ));
                Messages.send(p, "<green>Entered <white>" + floor.getDisplayName()
                        + "<gray>! Rooms: <aqua>" + layout.getRooms().size()
                        + " <gray>| Mobs: <red>" + run.getTotalMobs()
                        + " <gray>| Loot: <gold>" + run.getTotalChests());
            }
            updateBossBar(run);
        });
        return true;
    }

    public void completeRun(DungeonRun run) {
        if (run == null || run.isCompleted() || run.isEnding()) return;
        run.setCompleted(true);
        run.setEndCountdownSeconds(Math.max(3, config.getCompletionDelaySeconds()));

        String elapsed = Messages.timeToStringShort(run.getElapsedSeconds());
        for (UUID memberId : new ArrayList<>(run.getPlayers())) {
            Player p = Bukkit.getPlayer(memberId);
            if (p == null || !p.isOnline()) continue;
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.0f);
            p.showTitle(Title.title(
                    Messages.simpleComponent("<gold><bold>DUNGEON CLEARED!"),
                    Messages.simpleComponent("<gray>Time: <white>" + elapsed + " <gray>| Mobs: <red>" + run.getKilledMobs() + "/" + run.getTotalMobs()),
                    Title.Times.times(Duration.ofMillis(250), Duration.ofMillis(3000), Duration.ofMillis(700))
            ));
            Messages.send(p, "<gold><bold>CLEARED! <gray>Time: <white>" + elapsed
                    + " <gray>| Mobs: <red>" + run.getKilledMobs() + "/" + run.getTotalMobs()
                    + " <gray>| Chests: <gold>" + run.getOpenedChestCount() + "/" + run.getTotalChests()
                    + " <gray>| Returning in <yellow>" + run.getEndCountdownSeconds() + "s<gray>.");
            for (String cmd : run.getFloor().getCompletionCommands()) {
                if (cmd == null || cmd.isBlank()) continue;
                String parsed = cmd
                        .replace("%player%", p.getName())
                        .replace("%dungeon%", run.getDungeon().getId())
                        .replace("%floor%", run.getFloor().getId());
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), parsed);
            }
        }
        updateBossBar(run);
    }

    public void leaveRun(Player player) {
        if (player == null) return;
        DungeonRun run = runByPlayer.remove(player.getUniqueId());
        if (run == null) return;
        player.hideBossBar(run.getBossBar());
        Location ret = run.removePlayer(player.getUniqueId());
        if (ret != null && ret.getWorld() != null) {
            player.teleport(ret);
        }
        Messages.send(player, "<yellow>You left the dungeon run.");
        if (run.getPlayers().isEmpty()) {
            endRun(run, false);
        }
    }

    public void endRun(DungeonRun run, boolean notify) {
        if (run == null || run.isEnding()) return;
        run.setEnding(true);
        run.setCancelled(true);
        runsById.remove(run.getRunId());

        for (UUID memberId : new ArrayList<>(run.getPlayers())) {
            runByPlayer.remove(memberId);
            Location ret = run.removePlayer(memberId);
            Player p = Bukkit.getPlayer(memberId);
            if (p != null && p.isOnline()) {
                p.hideBossBar(run.getBossBar());
                if (ret != null && ret.getWorld() != null) {
                    p.teleport(ret);
                }
                if (notify) {
                    Messages.send(p, "<yellow>Dungeon run ended. Returning to your previous location.");
                }
            }
        }
        worldManager.cleanupPlotAsync(run.getLayout(), null);
    }

    public void stopAllRunsSync() {
        stopTicker();
        for (DungeonRun run : new ArrayList<>(runsById.values())) {
            run.setEnding(true);
            run.setCancelled(true);
            for (UUID memberId : new ArrayList<>(run.getPlayers())) {
                runByPlayer.remove(memberId);
                Location ret = run.removePlayer(memberId);
                Player p = Bukkit.getPlayer(memberId);
                if (p != null && p.isOnline()) {
                    p.hideBossBar(run.getBossBar());
                    if (ret != null && ret.getWorld() != null) p.teleport(ret);
                }
            }
            worldManager.cleanupPlotSync(run.getLayout());
        }
        runsById.clear();
        runByPlayer.clear();
    }

    private void tickRuns() {
        for (DungeonRun run : new ArrayList<>(runsById.values())) {
            if (run.isEnding()) continue;
            if (!run.isReady()) continue;

            if (run.isCompleted()) {
                int left = run.getEndCountdownSeconds() - 1;
                run.setEndCountdownSeconds(left);
                if (left <= 0) {
                    endRun(run, false);
                    continue;
                }
            } else if (run.getRemainingSeconds() <= 0) {
                for (UUID memberId : run.getPlayers()) {
                    Player p = Bukkit.getPlayer(memberId);
                    if (p != null && p.isOnline()) {
                        Messages.send(p, "<red><bold>TIME UP! <gray>The dungeon collapsed.");
                    }
                }
                endRun(run, false);
                continue;
            }
            updateBossBar(run);
        }
    }

    public void updateBossBar(DungeonRun run) {
        if (run == null || run.isEnding()) return;
        BossBar bar = run.getBossBar();
        if (run.isCompleted()) {
            bar.color(BossBar.Color.GREEN);
            bar.progress(1.0f);
            bar.name(Messages.simpleComponent("<green><bold>CLEARED! <gray>Exiting in <yellow>" + run.getEndCountdownSeconds() + "s"));
            return;
        }
        long remaining = run.getRemainingSeconds();
        float progress = Math.max(0.0f, Math.min(1.0f, (float) remaining / Math.max(1, run.getFloor().getTimeLimitSeconds())));
        bar.progress(progress);
        bar.color(run.isBossSpawned() && !run.isBossDefeated() ? BossBar.Color.RED : BossBar.Color.YELLOW);

        String bossText = run.isBossSpawned()
                ? (run.isBossDefeated() ? "<green>Defeated" : "<red>Alive")
                : "<gray>None";
        Component text = Messages.simpleComponent(
                run.getFloor().getDisplayName()
                        + " <dark_gray>| <gray>Mobs: <red>" + run.getKilledMobs() + "/" + run.getTotalMobs()
                        + " <dark_gray>| <gray>Boss: " + bossText
                        + " <dark_gray>| <gray>Chests: <gold>" + run.getOpenedChestCount() + "/" + run.getTotalChests()
                        + " <dark_gray>| <white>" + Messages.timeToStringShort(remaining)
        );
        run.setBossBarName(text);
    }
}
