package run.anx.bridge.neoforge;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import run.anx.bridge.Agent;
import run.anx.bridge.Platform;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/** NeoForge dedicated server. Counts are read on the server thread; everything else runs on the agent thread. Map a mode to [local]. */
@Mod(value = "anx_network_bridge", dist = Dist.DEDICATED_SERVER)
public final class NeoForgeBridge implements Platform {
    private static final Logger LOG = LoggerFactory.getLogger("ANX Network Bridge");

    private volatile MinecraftServer server;
    private volatile Agent agent;
    private String ownMotd;      // the server's MOTD without proof codes
    private String shownMotd;    // what this mod has set last

    public NeoForgeBridge() {
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, event -> {
            server = event.getServer();
            agent = new Agent(this);
            agent.start();
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, event -> {
            Agent a = agent;
            agent = null;
            if (a != null) a.stop();
        });
        // After the game's own commands: the requirement of "stop" is reused below.
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> register(event.getDispatcher()));
    }

    private void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        // Whoever may stop the server may manage the agent: the same rule on every Minecraft version, and permission mods keep working.
        CommandNode<CommandSourceStack> stop = dispatcher.getRoot().getChild("stop");
        Predicate<CommandSourceStack> allowed = stop == null ? source -> false : stop.getRequirement();
        dispatcher.register(Commands.literal("anx").requires(allowed)
                .executes(c -> run(c, "status"))
                .then(Commands.literal("status").executes(c -> run(c, "status")))
                .then(Commands.literal("reload").executes(c -> run(c, "reload")))
                .then(Commands.literal("pair").then(Commands.argument("code", word())
                        .executes(c -> run(c, "pair", StringArgumentType.getString(c, "code"))))));
    }

    /** Minecraft 26.4 accepts only its own argument types; older versions know nothing but the Brigadier one. */
    @SuppressWarnings("unchecked")
    private static ArgumentType<String> word() {
        try {
            return (ArgumentType<String>) Class.forName("net.minecraft.commands.arguments.StringArgument").getMethod("word").invoke(null);
        } catch (ReflectiveOperationException e) {
            return StringArgumentType.word();
        }
    }

    private int run(CommandContext<CommandSourceStack> context, String... args) {
        CommandSourceStack source = context.getSource();
        Agent a = agent;
        if (a == null) {
            source.sendSystemMessage(Component.literal("ANX Network Bridge starts together with the server. Try again in a moment."));
            return 0;
        }
        run.anx.bridge.Commands.run(a, args, message -> source.getServer().execute(() -> source.sendSystemMessage(Component.literal(message))));
        return 1;
    }

    /** Server thread only. The status answer is rebuilt by the server itself every few seconds from its MOTD. */
    private void showProofs(MinecraftServer s) {
        Agent a = agent;
        String current = s.getMotd() == null ? "" : s.getMotd();
        if (!current.equals(shownMotd)) ownMotd = current; // changed by the owner or another mod
        String wanted = ownMotd + (a == null ? "" : a.motdSuffix());
        if (!wanted.equals(current)) s.setMotd(wanted);
        shownMotd = wanted;
    }

    /** A new code is shown, and an old one removed, without waiting for the next measurement. */
    @Override public void motdChanged() {
        MinecraftServer s = server;
        if (s != null) s.execute(() -> showProofs(s));
    }

    @Override public boolean singleServer() { return true; }
    @Override public String id() { return "neoforge"; }
    @Override public String software() { return "NeoForge"; }
    @Override public String softwareVersion() { return version("minecraft") + " (NeoForge " + version("neoforge") + ")"; }
    @Override public Path dataDir() { return FMLPaths.CONFIGDIR.get().resolve("anx-network-bridge"); }
    @Override public void info(String message) { LOG.info(message); }
    @Override public void warn(String message) { LOG.warn(message); }

    @Override
    public void dispatchConsole(String command) {
        MinecraftServer s = server;
        if (s != null) s.execute(() -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), command));
    }

    @Override
    public CompletableFuture<Stats> stats() {
        CompletableFuture<Stats> result = new CompletableFuture<>();
        MinecraftServer s = server;
        s.execute(() -> {
            try {
                List<UUID> ids = new ArrayList<>();
                for (ServerPlayer p : s.getPlayerList().getPlayers()) ids.add(p.getUUID());
                showProofs(s);
                result.complete(new Stats(ids.size(), s.getMaxPlayers(), ids, Map.of("local", ids.size()), Map.of("local", true), List.of("NeoForge " + version("minecraft"))));
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result;
    }

    private static String version(String mod) {
        return ModList.get().getModContainerById(mod).map(m -> m.getModInfo().getVersion().toString()).orElse("?");
    }
}
