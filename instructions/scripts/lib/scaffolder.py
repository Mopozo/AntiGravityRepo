"""Local project scaffolder for Fabric 26.3 mods, Paper+AgentLib plugins, and Bridge pairs."""
from __future__ import annotations

import re
import shutil
import subprocess
from pathlib import Path

from .paths import WORKSPACE_DIR, find_idea, rel, resolve_workspace_project

MOPO_FABRIC_LIB_DIR = WORKSPACE_DIR / "MopoFabricLib"


def _to_mod_id(name: str) -> str:
    cleaned = re.sub(r"[^a-z0-9]+", "", name.lower())
    if not cleaned or not cleaned[0].isalpha():
        cleaned = f"mod{cleaned}"
    return cleaned


def _to_pascal_case(name: str) -> str:
    parts = re.split(r"[^A-Za-z0-9]+", name)
    pascal = "".join(p[:1].upper() + p[1:] for p in parts if p)
    if not pascal or not pascal[0].isalpha():
        pascal = f"Project{pascal}"
    return pascal


def _read_starter_props() -> dict[str, str]:
    defaults = {
        "minecraft_version": "26.3",
        "loader_version": "0.20.1",
        "loom_version": "1.20-SNAPSHOT",
        "fabric_api_version": "0.169.4+26.3",
    }
    props_path = MOPO_FABRIC_LIB_DIR / "templates" / "starter-mod" / "gradle.properties"
    if not props_path.is_file():
        return defaults
    for line in props_path.read_text(encoding="utf-8", errors="replace").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        k, v = k.strip(), v.strip()
        if k in defaults and v:
            defaults[k] = v
    return defaults


def _write(path: Path, content: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8", newline="\n")


def _scaffold_fabric(
    target_dir: Path,
    name: str,
    mod_id: str,
    package: str,
    main_class: str,
    description: str,
    bridge: bool = False,
) -> int:
    props = _read_starter_props()
    count = 0

    # Copy Gradle wrapper from MopoFabricLib when present
    for rel_item in (
        "gradlew",
        "gradlew.bat",
        "gradle/wrapper/gradle-wrapper.jar",
        "gradle/wrapper/gradle-wrapper.properties",
    ):
        src = MOPO_FABRIC_LIB_DIR / rel_item
        if src.is_file():
            dst = target_dir / rel_item
            dst.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(src, dst)
            count += 1

    _write(
        target_dir / "settings.gradle",
        f"""pluginManagement {{
\trepositories {{
\t\tmaven {{
\t\t\tname = 'Fabric'
\t\t\turl = 'https://maven.fabricmc.net/'
\t\t}}
\t\tmavenCentral()
\t\tgradlePluginPortal()
\t}}
}}

rootProject.name = '{mod_id}'
""",
    )
    count += 1

    _write(
        target_dir / "gradle.properties",
        f"""org.gradle.jvmargs=-Xmx1G
org.gradle.parallel=true
org.gradle.configuration-cache=true
minecraft_version={props['minecraft_version']}
loader_version={props['loader_version']}
loom_version={props['loom_version']}
fabric_api_version={props['fabric_api_version']}
mod_id={mod_id}
mod_version=1.0.0
maven_group={package}
archives_base_name={mod_id}
version=1.0.0
group={package}
""",
    )
    count += 1

    _write(
        target_dir / "build.gradle",
        """plugins {
\tid 'net.fabricmc.fabric-loom' version "${loom_version}"
}

repositories {
\tmavenLocal()
}

loom {
\tsplitEnvironmentSourceSets()
}

dependencies {
\tminecraft "com.mojang:minecraft:${project.minecraft_version}"
\timplementation "net.fabricmc:fabric-loader:${project.loader_version}"
\timplementation "net.fabricmc.fabric-api:fabric-api:${project.fabric_api_version}"
\timplementation "com.mopo.fabriclib:mopofabriclib:1.0.0"
\tinclude "com.mopo.fabriclib:mopofabriclib:1.0.0"
}

processResources {
\tinputs.property "version", project.version
\tfilesMatching("fabric.mod.json") {
\t\texpand "version": project.version
\t}
}

tasks.withType(JavaCompile).configureEach {
\tit.options.release = 25
}

java {
\tsourceCompatibility = JavaVersion.VERSION_25
\ttargetCompatibility = JavaVersion.VERSION_25
}
""",
    )
    count += 1

    _write(
        target_dir / ".gitignore",
        """.gradle/
build/
out/
classes/
.idea/
*.iml
*.ipr
*.iws
.vscode/
run/
*.DS_Store
hs_err_*.log
replay_*.log
*.hprof
*.jfr
""",
    )
    count += 1

    _write(
        target_dir / "src" / "main" / "resources" / "fabric.mod.json",
        f"""{{
\t"schemaVersion": 1,
\t"id": "{mod_id}",
\t"version": "${{version}}",
\t"name": "{name}",
\t"description": "{description}",
\t"authors": [
\t\t"Mopo"
\t],
\t"license": "All-Rights-Reserved",
\t"environment": "*",
\t"entrypoints": {{
\t\t"main": [
\t\t\t"{package}.{main_class}"
\t\t],
\t\t"client": [
\t\t\t"{package}.client.{main_class}Client"
\t\t]
\t}},
\t"depends": {{
\t\t"fabricloader": ">={props['loader_version']}",
\t\t"minecraft": "~{props['minecraft_version']}",
\t\t"java": ">=25",
\t\t"fabric-api": "*"
\t}}
}}
""",
    )
    count += 1

    pkg_rel = Path(*package.split("."))
    _write(
        target_dir / "src" / "main" / "java" / pkg_rel / f"{main_class}.java",
        f"""package {package};

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class {main_class} implements ModInitializer {{
\tpublic static final String MOD_ID = "{mod_id}";
\tpublic static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

\t@Override
\tpublic void onInitialize() {{
\t\tLOGGER.info("{name} initialized.");
\t}}
}}
""",
    )
    count += 1

    _write(
        target_dir / "src" / "client" / "java" / pkg_rel / "client" / f"{main_class}Client.java",
        f"""package {package}.client;

import {package}.{main_class};
import net.fabricmc.api.ClientModInitializer;

public final class {main_class}Client implements ClientModInitializer {{
\t@Override
\tpublic void onInitializeClient() {{
\t\t{main_class}.LOGGER.info("{name} client initialized.");
\t}}
}}
""",
    )
    count += 1

    _write(
        target_dir / "src" / "client" / "java" / pkg_rel / "client" / "gui" / f"{main_class}StudioScreen.java",
        f"""package {package}.client.gui;

import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.TabbedStudioScreen;
import com.mopo.fabriclib.client.gui.ThemeCustomizerTab;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

public class {main_class}StudioScreen extends TabbedStudioScreen {{
\tprivate final StudioTab mainTab = new StudioTab() {{
\t\tprivate int color = 0x5B8CFF;

\t\t@Override
\t\tprotected void build(Font font, WidgetAdder adder) {{
\t\t\tadder.add(new StudioColorPicker(x, y, 160, 96, color, c -> color = c));
\t\t\tadder.add(new StudioButton(x, y + 102, 160, 20, "Action", StudioButton.Variant.PRIMARY,
\t\t\t\t\tb -> showStatus("Selected #" + String.format("%06X", color), false)));
\t\t}}
\t}};
\tprivate final ThemeCustomizerTab themeTab = new ThemeCustomizerTab(this::rebuildWidgets, this::showStatus);

\tpublic {main_class}StudioScreen(Screen parent) {{
\t\tsuper(parent, "{name} Studio", "main");
\t}}

\t@Override
\tprotected List<TabEntry> collectVisibleTabs() {{
\t\treturn List.of(
\t\t\t\tnew TabEntry("main", "Main", "Controls", mainTab),
\t\t\t\tnew TabEntry("theme", "Theme", "Studio Styles", themeTab)
\t\t);
\t}}
}}
""",
    )
    count += 1

    if bridge:
        _write(
            target_dir / "src" / "main" / "java" / pkg_rel / "network" / f"{main_class}BridgePayload.java",
            f"""package {package}.network;

import {package}.{main_class};
import com.mopo.fabriclib.network.PluginBridgeCodec;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record {main_class}BridgePayload(String json) implements CustomPacketPayload {{
\tpublic static final Type<{main_class}BridgePayload> TYPE =
\t\t\tnew Type<>(Identifier.fromNamespaceAndPath({main_class}.MOD_ID, "plugin_bridge"));

\tpublic static final StreamCodec<FriendlyByteBuf, {main_class}BridgePayload> CODEC =
\t\t\tPluginBridgeCodec.rawUtf8({main_class}BridgePayload::new, {main_class}BridgePayload::json);

\t@Override
\tpublic Type<? extends CustomPacketPayload> type() {{
\t\treturn TYPE;
\t}}
}}
""",
        )
        count += 1

    return count


def _scaffold_paper(
    target_dir: Path,
    name: str,
    mod_id: str,
    package: str,
    main_class: str,
    cmd: str,
    vault: bool = False,
    shade: bool = False,
    bridge_mod_id: str | None = None,
) -> int:
    count = 0
    extra_repos = ""
    extra_deps = ""
    if vault:
        extra_repos = """
        <repository>
            <id>jitpack.io</id>
            <url>https://jitpack.io</url>
        </repository>"""
        extra_deps = """
        <dependency>
            <groupId>com.github.MilkBowl</groupId>
            <artifactId>VaultAPI</artifactId>
            <version>1.7</version>
            <scope>provided</scope>
        </dependency>"""

    shade_plugin = ""
    if shade:
        shade_plugin = """
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-shade-plugin</artifactId>
                <version>3.6.0</version>
                <executions>
                    <execution>
                        <phase>package</phase>
                        <goals>
                            <goal>shade</goal>
                        </goals>
                    </execution>
                </executions>
            </plugin>"""

    _write(
        target_dir / "pom.xml",
        f"""<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <groupId>mopo</groupId>
    <artifactId>{name}</artifactId>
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
            </plugin>{shade_plugin}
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
        </repository>{extra_repos}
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
        </dependency>{extra_deps}
    </dependencies>
</project>
""",
    )
    count += 1

    _write(
        target_dir / ".gitignore",
        """target/
.idea/
*.iml
*.ipr
*.iws
.vscode/
*.DS_Store
hs_err_*.log
replay_*.log
""",
    )
    count += 1

    softdepend_line = "\nsoftdepend: [Vault]" if vault else ""
    _write(
        target_dir / "src" / "main" / "resources" / "plugin.yml",
        f"""name: {name}
version: '${{project.version}}'
main: {package}.{main_class}
api-version: '26.3'
depend: [AgentLib]{softdepend_line}
""",
    )
    count += 1

    _write(
        target_dir / "src" / "main" / "resources" / "config.yml",
        f"# {name} configuration\n",
    )
    count += 1

    pkg_rel = Path(*package.split("."))
    if bridge_mod_id:
        listener_class = f"{main_class}Listener" if main_class.endswith("Bridge") else f"{main_class}BridgeListener"
        bridge_import = f"\nimport {package}.bridge.{listener_class};"
        bridge_setup = f"""
        {listener_class} bridge = new {listener_class}(this);
        getServer().getMessenger().registerIncomingPluginChannel(this, {listener_class}.CHANNEL, bridge);
        getServer().getMessenger().registerOutgoingPluginChannel(this, {listener_class}.CHANNEL);"""
    else:
        listener_class = ""
        bridge_import = ""
        bridge_setup = ""

    _write(
        target_dir / "src" / "main" / "java" / pkg_rel / f"{main_class}.java",
        f"""package {package};

import agent.agentLib.commands.CommandFallbacks;
import agent.agentLib.messages.Messages;
import com.mojang.brigadier.Command;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.plugin.java.JavaPlugin;{bridge_import}

public final class {main_class} extends JavaPlugin {{
    @Override
    public void onEnable() {{
        saveDefaultConfig();{bridge_setup}
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
            event.registrar().register(
                Commands.literal("{cmd}")
                    .requires(src -> src.getSender().hasPermission("{mod_id}.use"))
                    .executes(ctx -> {{
                        Messages.send(ctx.getSource().getSender(), "<green>{name} active.");
                        return Command.SINGLE_SUCCESS;
                    }})
                    .then(CommandFallbacks.invalidSubcommand(
                        sender -> Messages.send(sender, "<red>Usage: <yellow>/{cmd}")
                    ))
                    .build()
            )
        );
    }}
}}
""",
    )
    count += 1

    if bridge_mod_id:
        _write(
            target_dir / "src" / "main" / "java" / pkg_rel / "bridge" / f"{listener_class}.java",
            f"""package {package}.bridge;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.nio.charset.StandardCharsets;

public final class {listener_class} implements PluginMessageListener {{
    public static final String CHANNEL = "{bridge_mod_id}:plugin_bridge";
    public static final String PERMISSION = "{bridge_mod_id}.use";

    private final JavaPlugin plugin;

    public {listener_class}(JavaPlugin plugin) {{
        this.plugin = plugin;
    }}

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {{
        if (!CHANNEL.equals(channel)) return;

        JsonObject req = JsonParser.parseString(new String(message, StandardCharsets.UTF_8)).getAsJsonObject();
        String action = req.has("action") ? req.get("action").getAsString() : "";

        JsonObject res = new JsonObject();
        res.addProperty("bridge", "paper");

        if (!player.hasPermission(PERMISSION)) {{
            res.addProperty("ok", false);
            res.addProperty("can_edit", false);
            res.addProperty("message", "Missing permission: " + PERMISSION);
            player.sendPluginMessage(plugin, CHANNEL, res.toString().getBytes(StandardCharsets.UTF_8));
            return;
        }}

        if ("ping".equals(action)) {{
            res.addProperty("ok", true);
            res.addProperty("can_edit", true);
            res.addProperty("message", "Paper bridge connected");
        }} else if ("apply_item".equals(action) || "give_item".equals(action)) {{
            int slot = req.has("slot") ? req.get("slot").getAsInt() : ("give_item".equals(action) ? -2 : -1);
            String giveCmd = req.get("give_command").getAsString();
            String itemArg = giveCmd.replaceFirst("^/give\\\\s+@s\\\\s+", "");

            int count = req.has("count") ? req.get("count").getAsInt() : 1;
            int trailingSpace = itemArg.lastIndexOf(' ');
            if (trailingSpace > 0 && itemArg.substring(trailingSpace + 1).matches("\\\\d+")) {{
                count = Integer.parseInt(itemArg.substring(trailingSpace + 1));
                itemArg = itemArg.substring(0, trailingSpace);
            }}

            ItemStack item = Bukkit.getItemFactory().createItemStack(itemArg);
            item.setAmount(Math.max(1, count));

            int targetSlot;
            if (slot == -2) {{
                int empty = player.getInventory().firstEmpty();
                targetSlot = empty >= 0 ? empty : player.getInventory().getHeldItemSlot();
            }} else {{
                targetSlot = slot < 0 ? player.getInventory().getHeldItemSlot() : slot;
            }}
            player.getInventory().setItem(targetSlot, item);
            res.addProperty("ok", true);
            res.addProperty("message", "give_item".equals(action) ? "Grabbed item via Paper plugin!" : "Applied item on Paper server!");
        }}

        player.sendPluginMessage(plugin, CHANNEL, res.toString().getBytes(StandardCharsets.UTF_8));
    }}
}}
""",
        )
        count += 1

    return count


def cmd_open_idea(target: str) -> int:
    proj = resolve_workspace_project(target)
    idea = find_idea()
    if idea is None:
        print("Error: IntelliJ IDEA executable not found.")
        return 1
    try:
        creationflags = getattr(subprocess, "DETACHED_PROCESS", 0) | getattr(subprocess, "CREATE_NEW_PROCESS_GROUP", 0)
        subprocess.Popen(
            [str(idea), str(proj)],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            creationflags=creationflags,
        )
        print(f"Launched IntelliJ IDEA: {proj} (via {idea})")
        return 0
    except OSError as exc:
        print(f"Failed to launch IntelliJ ({exc}). Retry with BypassSandbox: true.")
        return 1


def cmd_scaffold(
    proj_type: str,
    name: str,
    package: str | None = None,
    mod_id: str | None = None,
    cmd: str | None = None,
    description: str | None = None,
    vault: bool = False,
    shade: bool = False,
    dest: str | None = None,
    force: bool = False,
    open_idea: bool = False,
) -> int:
    target_dir = Path(dest).resolve() if dest else (WORKSPACE_DIR / name).resolve()
    if target_dir.exists() and any(target_dir.iterdir()) and not force:
        print(f"Error: target directory is not empty: {target_dir} (pass --force to overwrite).")
        return 1

    resolved_id = mod_id or _to_mod_id(name)
    main_class = _to_pascal_case(name)
    resolved_cmd = cmd or resolved_id
    desc = description or f"{name} project"

    total_files = 0
    if proj_type == "fabric":
        pkg = package or f"com.mopo.{resolved_id}"
        total_files = _scaffold_fabric(target_dir, name, resolved_id, pkg, main_class, desc, bridge=False)
        next_step = f"cd {target_dir} ; .\\gradlew.bat build --no-daemon --console=plain  (BypassSandbox: true)"
    elif proj_type == "paper":
        pkg = package or f"mopo.{resolved_id}"
        total_files = _scaffold_paper(
            target_dir, name, resolved_id, pkg, main_class, resolved_cmd, vault=vault, shade=shade
        )
        next_step = (
            f"cd {target_dir} ; $env:JAVA_HOME = 'C:\\Users\\ajwer\\.jdks\\corretto-25.0.5.1' ; "
            f"& 'C:\\Program Files\\JetBrains\\IntelliJ IDEA 2025.3.1.1\\plugins\\maven-plugin\\lib\\maven3\\bin\\mvn.cmd' clean package  (BypassSandbox: true)"
        )
    elif proj_type == "bridge":
        mod_pkg = package or f"com.mopo.{resolved_id}"
        plugin_pkg = f"mopo.{resolved_id}bridge"
        plugin_name = f"{name}Bridge"
        total_files += _scaffold_fabric(
            target_dir / "mod", name, resolved_id, mod_pkg, main_class, desc, bridge=True
        )
        total_files += _scaffold_paper(
            target_dir / "plugin",
            plugin_name,
            resolved_id,
            plugin_pkg,
            f"{main_class}Bridge",
            resolved_cmd,
            vault=vault,
            shade=shade,
            bridge_mod_id=resolved_id,
        )
        next_step = f"Build mod: {target_dir / 'mod'} (gradlew.bat) | Build plugin: {target_dir / 'plugin'} (mvn clean package)"
    else:
        print(f"Unknown project type: {proj_type}")
        return 1

    print(f"Scaffolded {proj_type} project '{name}' -> {rel(target_dir)} ({total_files} files)")
    print(f"Next: {next_step}")
    if open_idea:
        return cmd_open_idea(str(target_dir))
    return 0
