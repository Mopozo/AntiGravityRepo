# Paper Plugin Template (Maven + AgentLib + Brigadier)

**Stack (default for all new Paper plugins)**: Maven, Java 25, Paper API `26.3.build.277-stable` (`provided`, `api-version: '26.3'`), `agent:AgentLib:1.0-SNAPSHOT` (`provided`, `depend: [AgentLib]`, source at `workspace/AgentLib`), Paper native Brigadier (`LifecycleEvents.COMMANDS`, `io.papermc.paper.command.brigadier.Commands`, `CommandFallbacks`).

## Starter `pom.xml`
```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <groupId>mopo</groupId>
    <artifactId><PluginName></artifactId>
    <version>1.0-SNAPSHOT</version>
    <packaging>jar</packaging>

    <properties>
        <java.version>25</java.version>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    </properties>

    <build>
        <defaultGoal>clean package</defaultGoal>
        <plugins>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-compiler-plugin</artifactId>
                <version>3.13.0</version>
                <configuration>
                    <source>25</source>
                    <target>25</target>
                </configuration>
            </plugin>
        </plugins>
        <resources>
            <resource>
                <directory>src/main/resources</directory>
                <filtering>true</filtering>
            </resource>
        </resources>
    </build>

    <repositories>
        <repository>
            <id>papermc-repo</id>
            <url>https://repo.papermc.io/repository/maven-public/</url>
        </repository>
    </repositories>

    <dependencies>
        <dependency>
            <groupId>io.papermc.paper</groupId>
            <artifactId>paper-api</artifactId>
            <version>26.3.build.277-stable</version>
            <scope>provided</scope>
        </dependency>
        <dependency>
            <groupId>agent</groupId>
            <artifactId>AgentLib</artifactId>
            <version>1.0-SNAPSHOT</version>
            <scope>provided</scope>
        </dependency>
    </dependencies>
</project>
```
> Only add the `jitpack.io` repo + `com.github.MilkBowl:VaultAPI:1.7` (`provided`, `softdepend: [Vault]`) when using `EconomyBridge` with Vault. Only add `maven-shade-plugin:3.6.0` if shading non-provided third-party libraries.

## Starter `src/main/resources/plugin.yml`
```yaml
name: <PluginName>
version: '${project.version}'
main: <package>.<MainClass>
api-version: '26.3'
depend: [AgentLib]
```

## Starter Main Class (`JavaPlugin` + Paper Brigadier + `CommandFallbacks`)
```java
package <package>;

import agent.agentLib.commands.CommandFallbacks;
import agent.agentLib.messages.Messages;
import com.mojang.brigadier.Command;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.plugin.java.JavaPlugin;

public final class <MainClass> extends JavaPlugin {
    @Override
    public void onEnable() {
        saveDefaultConfig();
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
            event.registrar().register(
                Commands.literal("<cmd>")
                    .requires(src -> src.getSender().hasPermission("<plugin>.use"))
                    .executes(ctx -> {
                        Messages.send(ctx.getSource().getSender(), "<green><PluginName> active.");
                        return Command.SINGLE_SUCCESS;
                    })
                    .then(CommandFallbacks.invalidSubcommand(
                        sender -> Messages.send(sender, "<red>Usage: <yellow>/<cmd>")
                    ))
                    .build()
            )
        );
    }
}
```

## `AgentLib` Quick Utility Index
Reuse and extend directly (source at `workspace/AgentLib/src/main/java/agent/agentLib/`):
- `colors.ColorUtil`
- `commands.CommandFallbacks` (`usage`, `help`, `invalidSubcommand`, `requirePlayer`)
- `economy.EconomyBridge` (Vault + `FallbackEconomy`)
- `gui.{AgentGui, PaginatedGui, GuiListener}` (deferred GUI switching, `buildBackground` before pagination controls, snapshot-free `getHolder(false)`)
- `input.ChatPromptManager`
- `inventories.{Buffer, BufferHolder, BufferManager}` (dirty-tracked; `preloadFromDiskAsync`, `unloadAndSaveAsync`, `saveAllDirtyAsync` / `saveAllDirtySync`)
- `items.{CreateItem, Items}` (native Paper PDC helpers + `Items.cachedKey`; `CreateItem.getItemName*` reads `DataComponentTypes.CUSTOM_NAME` directly)
- `messages.Messages` (`ThreadLocal` `DecimalFormat`, precompiled regex, fast-path color skip)
- `particles.ParticleAnimations` (single shared ticker, viewer-capped; `shootUpMultiColor(..., priorityViewer, ...)`)
- `permissions.PermissionUtil` (short-TTL cache, `invalidate(uuid)`, `extractDoubleStats`, `getMaxIntMatchingAny`)
- `RNG.{RNGCodec, RNGManager, RNGPool}` (O(log N) tie-grouped rarest-first power-roll snapshots, `setLuckPower`)
- `tabComplete.TabComplete` (includes Brigadier `suggest(...)`)
- `yml.AgentYaml` (`executeIoAsync`, per-path locked atomic writes via `writeAtomic`, `shutdownIoExecutor`)

## High-Scale Defaults (500+ Players)
- Preload player YAML and `BufferManager` buffers in `AsyncPlayerPreLoginEvent`, promote on `PlayerJoinEvent`, and evict/save dirty entries asynchronously on `PlayerQuitEvent` (`saveAllDirtySync()` only in `onDisable()`).
- Cache config primitives (refresh on reload), `NamespacedKey`s, and derived stats; use `Inventory.getHolder(false)` in listeners.
- See [paper-plugins.md](../../../rules/paper-plugins.md) for the full performance checklist.
