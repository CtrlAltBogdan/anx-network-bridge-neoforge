package run.anx.bridge.neoforge;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import run.anx.bridge.Agent;
import run.anx.bridge.Config;
import run.anx.bridge.Platform;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/** NeoForge dedicated server. Counts are read on the server thread; everything else runs on the agent thread. Map a mode to [local]. */
@Mod(value = "anx_network_bridge", dist = Dist.DEDICATED_SERVER)
public final class NeoForgeBridge implements Platform {
    private static final Logger LOG = LoggerFactory.getLogger("ANX Network Bridge");

    private volatile MinecraftServer server;
    private volatile Agent agent;
    private final Map<UUID, Skin> skins = new ConcurrentHashMap<>();
    private int rounds;
    private long tickFrom;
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
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, event -> tickFrom = System.nanoTime());
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> { Agent a = agent; if (a != null) a.ticks().tick(System.nanoTime() - tickFrom); });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> { Agent a = agent; if (a != null && event.getEntity() instanceof ServerPlayer p) a.joined(person(p)); });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> { Agent a = agent; UUID id = event.getEntity().getUUID(); skins.remove(id); if (a != null) a.left(id, false); });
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
                .then(Commands.literal("update").executes(c -> run(c, "update")))
                .then(Commands.literal("rotate").executes(c -> run(c, "rotate")))
                .then(Commands.literal("pair").then(Commands.argument("code", word())
                        .executes(c -> run(c, "pair", StringArgumentType.getString(c, "code"))))));
        dispatcher.register(Commands.literal("anxlink").then(Commands.argument("code", word()).executes(c -> link(c.getSource(), StringArgumentType.getString(c, "code")))));
    }

    /** For every player: the own statistics of this server in an account of anx.run. */
    private int link(CommandSourceStack source, String code) {
        Agent a = agent;
        if (a == null || !(source.getEntity() instanceof ServerPlayer p)) { source.sendSystemMessage(Component.literal("Only a player can use this command.")); return 0; }
        run.anx.bridge.Commands.link(a, p.getUUID(), p.getScoreboardName(), new String[]{code}, message -> source.getServer().execute(() -> source.sendSystemMessage(Component.literal(message))));
        return 1;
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
        if (!wanted.equals(current)) { s.setMotd(wanted); refreshStatus(s); }
        shownMotd = wanted;
    }

    private Person person(ServerPlayer p) {
        Skin skin = skins.computeIfAbsent(p.getUUID(), id -> { Skin s = skin(p); return s == null ? NO_SKIN : s; });
        // The game counts the time of the last action on the clock of Java.
        long idle = Math.max(0, System.nanoTime() / 1_000_000 - p.getLastActionTime());
        return new Person(p.getUUID(), p.getScoreboardName(), Config.LOCAL, 0, vanished(p), idle, skin == NO_SKIN ? null : skin.url(), skin.slim());
    }

    private static final Skin NO_SKIN = new Skin("", false);

    /** The profile has had two forms: getProperties() before Minecraft 1.21.9, properties() since then. */
    private static Skin skin(ServerPlayer p) {
        Object profile = p.getGameProfile();
        for (String name : new String[]{"properties", "getProperties"}) {
            try {
                Object all = profile.getClass().getMethod(name).invoke(profile);
                if (all instanceof com.google.common.collect.Multimap<?, ?> m) for (Object x : m.values()) if (x instanceof com.mojang.authlib.properties.Property y && y.name().equals("textures")) return Platform.skinOf(y.value());
                return null;
            } catch (ReflectiveOperationException ignored) { /* the other form */ }
        }
        return null;
    }

    private static final java.lang.reflect.Method VANISH = vanish();

    /** The mod Vanish by DrexHD, when it is installed. */
    private static java.lang.reflect.Method vanish() {
        try { for (java.lang.reflect.Method m : Class.forName("me.drex.vanish.api.VanishAPI").getMethods()) if (m.getName().equals("isVanished") && m.getParameterCount() == 1) return m; } catch (ClassNotFoundException | LinkageError ignored) { /* not here */ }
        return null;
    }

    private static boolean vanished(ServerPlayer p) { try { return VANISH != null && Boolean.TRUE.equals(VANISH.invoke(null, p)); } catch (ReflectiveOperationException | RuntimeException e) { return false; } }

    @Override public Set<String> abilities() { return VANISH == null ? Set.of("players", "skins", "afk", "link") : Set.of("players", "skins", "afk", "link", "vanish"); }
    @Override public boolean ticks() { return true; }
    @Override public String minecraft() { return version("minecraft"); }

    /** Reads something on the server thread. */
    private <T> CompletableFuture<T> ask(java.util.function.Function<MinecraftServer, T> read) {
        CompletableFuture<T> result = new CompletableFuture<>();
        MinecraftServer s = server;
        s.execute(() -> { try { result.complete(read.apply(s)); } catch (Throwable t) { result.completeExceptionally(t); } });
        return result;
    }

    @Override
    public CompletableFuture<Collection<Person>> people() {
        return ask(s -> {
            if (++rounds % 20 == 0) skins.clear();
            List<Person> all = new ArrayList<>();
            for (ServerPlayer p : s.getPlayerList().getPlayers()) all.add(person(p));
            return all;
        });
    }

    @Override
    public CompletableFuture<Game> game(boolean detailed) {
        return ask(s -> {
            int online = 0, ping = 0, worlds = 0, chunks = 0, entities = 0;
            for (ServerPlayer p : s.getPlayerList().getPlayers()) { online++; ping += p.connection.latency(); }
            List<World> list = new ArrayList<>();
            for (ServerLevel w : s.getAllLevels()) {
                int c = w.getChunkSource().getLoadedChunksCount(), e = 0;
                for (Object ignored : w.getAllEntities()) e++;
                worlds++; chunks += c; entities += e;
                // "ResourceKey[minecraft:dimension / minecraft:overworld]" in every version, while the method behind it was renamed.
                String name = w.dimension().toString(); name = name.substring(name.lastIndexOf(' ') + 1).replace("]", "");
                if (detailed) list.add(new World(name, name.contains("nether") ? "nether" : name.contains("end") ? "the_end" : "normal", w.players().size(), c, e, null));
            }
            return new Game(online, s.getMaxPlayers(), worlds, chunks, entities, null, online == 0 ? null : ping / online, s.getPlayerList().getViewDistance(), s.getPlayerList().getSimulationDistance(), null, null, list);
        });
    }

    @Override
    public List<Extension> extensions() {
        List<Extension> all = new ArrayList<>();
        for (var m : ModList.get().getMods()) if (!m.getModId().equals("minecraft") && !m.getModId().equals("neoforge")) all.add(new Extension(true, m.getDisplayName(), m.getVersion().toString(), true));
        return all;
    }

    /**
     * Since Minecraft 1.21.2 an empty server sleeps and does not rebuild its status any more, so a new description would not be seen until
     * somebody joins. The server is asked to build it now. The method and the field are found by their type: their names differ between versions.
     */
    private static void refreshStatus(MinecraftServer s) {
        try {
            for (java.lang.reflect.Method m : MinecraftServer.class.getDeclaredMethods()) {
                if (m.getParameterCount() != 0 || m.getReturnType() != ServerStatus.class || !java.lang.reflect.Modifier.isPrivate(m.getModifiers())) continue;
                m.setAccessible(true);
                Object fresh = m.invoke(s);
                for (java.lang.reflect.Field f : MinecraftServer.class.getDeclaredFields()) if (f.getType() == ServerStatus.class) { f.setAccessible(true); f.set(s, fresh); }
                return;
            }
        } catch (ReflectiveOperationException | RuntimeException e) { LOG.debug("The status is rebuilt by the server itself: {}", e.toString()); }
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
