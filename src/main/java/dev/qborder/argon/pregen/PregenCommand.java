package dev.qborder.argon.pregen;

import com.mojang.brigadier.CommandDispatcher;
import java.io.IOException;
import java.util.Locale;
//? if >=26.4 {
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.IntegerArgument;
//?} else {
/*import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
*///?}
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;

public final class PregenCommand {
    private static final int MAX_RADIUS = 100_000;

    private static volatile ResourceKey<Level> selectedWorld;
    private static volatile int centerX;
    private static volatile int centerZ;
    private static volatile int radius;
    private static volatile ChunkBatchPlan.Shape shape = ChunkBatchPlan.Shape.SQUARE;

    private PregenCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("pregen")
            //? if >=26.4 {
            .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
            //?} else {
            /*.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            *///?}
            .then(Commands.literal("start")
                .executes(ctx -> startChosen(ctx.getSource()))
                .then(Commands.argument("world_k", intArg(1, 100))
                    .executes(ctx -> startSized(ctx.getSource(), getInt(ctx, "world_k")))
                )
            )
            .then(Commands.literal("radius")
                .executes(ctx -> showSettings(ctx.getSource()))
                .then(Commands.argument("blocks", intArg(1, MAX_RADIUS))
                    .executes(ctx -> setRadius(ctx.getSource(), getInt(ctx, "blocks")))
                )
            )
            .then(Commands.literal("shape")
                .executes(ctx -> showSettings(ctx.getSource()))
                .then(Commands.literal("square").executes(ctx -> setShape(ctx.getSource(), ChunkBatchPlan.Shape.SQUARE)))
                .then(Commands.literal("circle").executes(ctx -> setShape(ctx.getSource(), ChunkBatchPlan.Shape.CIRCLE)))
            )
            .then(Commands.literal("worldborder").executes(ctx -> fromWorldBorder(ctx.getSource())))
            .then(Commands.literal("spawn").executes(ctx -> fromSpawn(ctx.getSource())))
            .then(Commands.literal("world")
                .executes(ctx -> showSettings(ctx.getSource()))
                .then(Commands.argument("dimension", DimensionArgument.dimension())
                    .executes(ctx -> setWorld(ctx.getSource(), DimensionArgument.getDimension(ctx, "dimension")))
                )
            )
            .then(Commands.literal("center")
                .executes(ctx -> showSettings(ctx.getSource()))
                .then(Commands.argument("position", ColumnPosArgument.columnPos())
                    .executes(ctx -> setCenter(ctx.getSource(), ColumnPosArgument.getColumnPos(ctx, "position")))
                )
            )
            .then(Commands.literal("resume").executes(ctx -> resume(ctx.getSource())))
            .then(Commands.literal("reset").executes(ctx -> reset(ctx.getSource())))
            .then(Commands.literal("stop").executes(ctx -> stop(ctx.getSource())))
            .then(Commands.literal("status").executes(ctx -> status(ctx.getSource())))
            .then(Commands.literal("set")
                .executes(ctx -> showConfig(ctx.getSource()))
                .then(Commands.literal("batch_size")
                    .then(Commands.argument("blocks", intArg(PregenConfig.MIN_BATCH_SIZE, PregenConfig.MAX_BATCH_SIZE))
                        .executes(ctx -> {
                            PregenConfig.batchSizeBlocks = getInt(ctx, "blocks");
                            PregenConfig.save();
                            ctx.getSource().sendSuccess(() -> Component.literal("[Argon] batch_size=" + PregenConfig.batchSizeBlocks), true);
                            return 1;
                        })
                    )
                )
                .then(Commands.literal("threads")
                    .then(Commands.literal("max").executes(ctx -> {
                        PregenConfig.threads = 0;
                        PregenConfig.save();
                        ctx.getSource().sendSuccess(() -> Component.literal("[Argon] threads=max (" + PregenConfig.effectiveThreads() + ")"), true);
                        return 1;
                    }))
                    .then(Commands.argument("count", intArg(1, PregenConfig.MAX_THREADS))
                        .executes(ctx -> {
                            PregenConfig.threads = getInt(ctx, "count");
                            PregenConfig.save();
                            ctx.getSource().sendSuccess(() -> Component.literal("[Argon] threads=" + PregenConfig.threads), true);
                            return 1;
                        })
                    )
                )
                .then(Commands.literal("skip_existing")
                    .then(Commands.argument("keep", boolArg())
                        .executes(ctx -> {
                            PregenConfig.skipExistingChunks = getBool(ctx, "keep");
                            PregenConfig.save();
                            ctx.getSource().sendSuccess(() -> Component.literal("[Argon] skip_existing=" + PregenConfig.skipExistingChunks), true);
                            return 1;
                        })
                    )
                )
                .then(Commands.literal("depth")
                    .then(Commands.literal("full").executes(ctx -> setDepth(ctx.getSource(), "full")))
                    .then(Commands.literal("features").executes(ctx -> setDepth(ctx.getSource(), "features")))
                    .then(Commands.literal("terrain").executes(ctx -> setDepth(ctx.getSource(), "terrain")))
                )
            )
        );
    }

    private static int setDepth(CommandSourceStack source, String val) {
        PregenConfig.depth = val;
        PregenConfig.save();
        source.sendSuccess(() -> Component.literal("[Argon] depth=" + val), true);
        return 1;
    }

    private static int showConfig(CommandSourceStack source) {
        String threadsText = PregenConfig.threads <= 0
            ? "max (" + PregenConfig.effectiveThreads() + ")"
            : Integer.toString(PregenConfig.threads);
        source.sendSuccess(() -> Component.literal(String.format(
            Locale.ROOT,
            "[Argon] batch_size=%d threads=%s depth=%s skip_existing=%b parallel_steps=%b pipeline=%s",
            PregenConfig.batchSizeBlocks,
            threadsText,
            PregenConfig.depth,
            PregenConfig.skipExistingChunks,
            PregenConfig.parallelSteps,
            PregenConfig.terrainPipeline
        )), false);
        return 1;
    }

    private static int startChosen(CommandSourceStack source) {
        if (radius <= 0) {
            source.sendFailure(Component.literal("[Argon] set radius first with /pregen radius <blocks>, /pregen worldborder, or use /pregen start <world_k>"));
            return 0;
        }
        ServerLevel level = selectedLevel(source);
        return level == null ? 0 : report(source, PregenRuns.start(level, radius * 2, shape, centerX, centerZ));
    }

    private static int startSized(CommandSourceStack source, int worldK) {
        ServerLevel level = selectedLevel(source);
        return level == null ? 0 : report(source, PregenRuns.start(level, worldK * 1000, shape, centerX, centerZ));
    }

    private static int setRadius(CommandSourceStack source, int blocks) {
        radius = blocks;
        source.sendSuccess(() -> Component.literal("[Argon] next start: " + PregenRuns.areaText(blocks * 2, shape)), true);
        return 1;
    }

    private static int setShape(CommandSourceStack source, ChunkBatchPlan.Shape next) {
        shape = next;
        source.sendSuccess(() -> Component.literal("[Argon] shape set to " + (next == ChunkBatchPlan.Shape.CIRCLE ? "circle" : "square")), true);
        return 1;
    }

    private static int fromWorldBorder(CommandSourceStack source) {
        ServerLevel level = selectedLevel(source);
        if (level == null) {
            return 0;
        }
        WorldBorder border = level.getWorldBorder();
        int chosen = (int) Math.clamp(Math.floor(border.getSize() / 2.0D), 1.0D, MAX_RADIUS);
        centerX = (int) Math.floor(border.getCenterX());
        centerZ = (int) Math.floor(border.getCenterZ());
        radius = chosen;
        shape = ChunkBatchPlan.Shape.SQUARE;
        source.sendSuccess(() -> Component.literal("[Argon] worldborder center=[" + centerX + ", " + centerZ + "] " + PregenRuns.areaText(chosen * 2, shape)), true);
        return 1;
    }

    private static int fromSpawn(CommandSourceStack source) {
        ServerLevel level = selectedLevel(source);
        if (level == null) {
            return 0;
        }
        BlockPos spawn = level.getRespawnData().pos();
        centerX = spawn.getX();
        centerZ = spawn.getZ();
        source.sendSuccess(() -> Component.literal("[Argon] center=[" + centerX + ", " + centerZ + "]"), true);
        return 1;
    }

    private static int setWorld(CommandSourceStack source, ServerLevel level) {
        selectedWorld = level.dimension();
        source.sendSuccess(() -> Component.literal("[Argon] world=" + level.dimension().identifier()), true);
        return 1;
    }

    private static int setCenter(CommandSourceStack source, ColumnPos pos) {
        centerX = pos.x();
        centerZ = pos.z();
        source.sendSuccess(() -> Component.literal("[Argon] center=[" + centerX + ", " + centerZ + "]"), true);
        return 1;
    }

    private static ServerLevel selectedLevel(CommandSourceStack source) {
        ResourceKey<Level> key = selectedWorld;
        ServerLevel level = key != null ? source.getServer().getLevel(key) : source.getLevel();
        if (level == null) {
            source.sendFailure(Component.literal("[Argon] dimension " + key.identifier() + " is not loaded"));
        }
        return level;
    }

    private static int resume(CommandSourceStack source) {
        ServerLevel level = selectedLevel(source);
        return level == null ? 0 : report(source, PregenRuns.resume(level));
    }

    private static int reset(CommandSourceStack source) {
        ServerLevel level = selectedLevel(source);
        if (level == null) {
            return 0;
        }
        if (PregenRuns.isRunning()) {
            source.sendFailure(Component.literal("[Argon] stop the active run before resetting"));
            return 0;
        }
        try {
            boolean deleted = PregenSaveFile.delete(level);
            source.sendSuccess(() -> Component.literal(deleted
                ? "[Argon] cleared pregen record for " + level.dimension().identifier()
                : "[Argon] no pregen record found for " + level.dimension().identifier()), true);
            return 1;
        } catch (IOException e) {
            source.sendFailure(Component.literal("[Argon] failed deleting pregen record: " + e.getMessage()));
            return 0;
        }
    }

    private static int stop(CommandSourceStack source) {
        if (!PregenRuns.stop()) {
            source.sendFailure(Component.literal("[Argon] no active pregen run"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("[Argon] stopping after current chunk group"), true);
        return 1;
    }

    private static int showSettings(CommandSourceStack source) {
        String dim = selectedWorld != null ? selectedWorld.identifier().toString() : "current world";
        String area = radius > 0 ? PregenRuns.areaText(radius * 2, shape) : (shape == ChunkBatchPlan.Shape.CIRCLE ? "circle" : "square");
        source.sendSuccess(() -> Component.literal("[Argon] world=" + dim + " center=[" + centerX + ", " + centerZ + "] area=" + area), false);
        return 1;
    }

    private static int status(CommandSourceStack source) {
        BatchPregen task = PregenRuns.current();
        if (task == null) {
            source.sendSuccess(() -> Component.literal("[Argon] pregen idle"), false);
            return 1;
        }
        String msg = String.format(
            Locale.ROOT,
            "[Argon] %.1f%% | tiles %d/%d | chunks %d/%d (skipped %d) | %.1f chunks/s | elapsed %s | eta %s",
            task.progressPercent(),
            task.completedBatches(),
            task.totalBatches(),
            task.completedChunks(),
            task.totalChunks(),
            task.skippedChunks(),
            task.chunksPerSecond(),
            BatchPregen.formatDuration(task.elapsedMillis()),
            task.eta()
        );
        source.sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }

    private static int report(CommandSourceStack source, PregenRuns.Result result) {
        if (!result.started()) {
            source.sendFailure(Component.literal("[Argon] " + result.message()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("[Argon] " + result.message()), false);
        return 1;
    }

    private static com.mojang.brigadier.arguments.ArgumentType<Integer> intArg(int min, int max) {
        //? if >=26.4 {
        return IntegerArgument.integer(min, max);
        //?} else {
        /*return IntegerArgumentType.integer(min, max);
        *///?}
    }

    private static int getInt(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx, String name) {
        //? if >=26.4 {
        return IntegerArgument.getInteger(ctx, name);
        //?} else {
        /*return IntegerArgumentType.getInteger(ctx, name);
        *///?}
    }

    private static com.mojang.brigadier.arguments.ArgumentType<Boolean> boolArg() {
        //? if >=26.4 {
        return BooleanArgument.bool();
        //?} else {
        /*return BoolArgumentType.bool();
        *///?}
    }

    private static boolean getBool(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx, String name) {
        //? if >=26.4 {
        return BooleanArgument.getBool(ctx, name);
        //?} else {
        /*return BoolArgumentType.getBool(ctx, name);
        *///?}
    }
}
