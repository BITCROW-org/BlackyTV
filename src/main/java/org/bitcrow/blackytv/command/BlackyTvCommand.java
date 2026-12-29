package org.bitcrow.blackytv.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import org.bitcrow.blackytv.capture.CaptureSource;
import org.bitcrow.blackytv.capture.ScreenCapture;
import org.bitcrow.blackytv.config.Settings;
import org.bitcrow.blackytv.stream.RelayAddress;
import org.bitcrow.blackytv.stream.StreamSender;
import org.bitcrow.blackytv.stream.TvDirectory;
import org.bitcrow.blackytv.tv.PlacedTv;
import org.bitcrow.blackytv.tv.Tv;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntConsumer;

public final class BlackyTvCommand {

    private static final String CHANNEL_PATTERN = "[a-z0-9_-]{1,32}";
    private static final int MIN_PASSWORD_LENGTH = 4;
    private static final String SIZE_PATTERN = "\\d+(\\.\\d+)?x\\d+(\\.\\d+)?";
    private static final String DEFAULT_SIZE = "16x9";
    private static final double PLACE_RANGE = 64;

    private BlackyTvCommand() {
    }

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        IntConsumer volume = v -> Settings.volume = v;
        IntConsumer streamVolume = v -> Settings.streamVolume = v;

        dispatcher.register(ClientCommands.literal("blackytv")
                .then(ClientCommands.literal("stream")
                        .then(ClientCommands.argument("channel", StringArgumentType.word())
                                .then(ClientCommands.argument("password", StringArgumentType.word())
                                        .executes(BlackyTvCommand::stream))))
                .then(ClientCommands.literal("stop").executes(BlackyTvCommand::stop))
                .then(ClientCommands.literal("relay")
                        .then(ClientCommands.argument("url", StringArgumentType.greedyString())
                                .executes(BlackyTvCommand::relay)))
                .then(ClientCommands.literal("place")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .executes(context -> place(context, DEFAULT_SIZE))
                                .then(ClientCommands.argument("size", StringArgumentType.word())
                                        .executes(context -> place(context, StringArgumentType.getString(context, "size"))))))
                .then(ClientCommands.literal("move")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .executes(BlackyTvCommand::moveToCrosshair)
                                .then(ClientCommands.argument("right", DoubleArgumentType.doubleArg())
                                        .then(ClientCommands.argument("up", DoubleArgumentType.doubleArg())
                                                .then(ClientCommands.argument("forward", DoubleArgumentType.doubleArg())
                                                        .executes(BlackyTvCommand::moveBy))))))
                .then(ClientCommands.literal("remove")
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .executes(BlackyTvCommand::remove)))
                .then(ClientCommands.literal("list").executes(BlackyTvCommand::list))
                .then(percent("volume", volume, "blackytv.command.volume"))
                .then(percent("lautstaerke", volume, "blackytv.command.volume"))
                .then(percent("streamvolume", streamVolume, "blackytv.command.stream_volume"))
                .then(percent("streamton", streamVolume, "blackytv.command.stream_volume")));
    }

    public static Component message(Component text) {
        return Component.empty()
                .append(Component.literal("BlackyTV").withStyle(ChatFormatting.BLUE, ChatFormatting.BOLD))
                .append(Component.literal(" | ").withStyle(ChatFormatting.GRAY))
                .append(text);
    }

    private static int stream(CommandContext<FabricClientCommandSource> context) {
        String channel = StringArgumentType.getString(context, "channel").toLowerCase();
        String password = StringArgumentType.getString(context, "password");
        if (!channel.matches(CHANNEL_PATTERN))
            return fail(context, Component.translatable("blackytv.command.invalid_channel"));
        if (password.length() < MIN_PASSWORD_LENGTH)
            return fail(context, Component.translatable("blackytv.command.short_password", MIN_PASSWORD_LENGTH));

        Settings.channel = channel;
        Settings.password = password;
        Settings.save();
        StreamSender.start();

        CaptureSource source = ScreenCapture.source();
        Component text = source == null
                ? Component.translatable("blackytv.command.no_source", highlight(channel)).withStyle(ChatFormatting.YELLOW)
                : Component.translatable("blackytv.command.streaming", highlight(source.name()), highlight(channel));
        context.getSource().sendFeedback(message(text));
        return 1;
    }

    private static int stop(CommandContext<FabricClientCommandSource> context) {
        StreamSender.stop();
        context.getSource().sendFeedback(message(Component.translatable("blackytv.command.stopped")));
        return 1;
    }

    private static int relay(CommandContext<FabricClientCommandSource> context) {
        Settings.relay = RelayAddress.resolve(StringArgumentType.getString(context, "url").trim());
        Settings.save();
        context.getSource().sendFeedback(message(Component.translatable("blackytv.command.relay", highlight(Settings.relay))));
        return 1;
    }

    private static int place(CommandContext<FabricClientCommandSource> context, String size) {
        String name = name(context);
        if (!StreamSender.isConfigured()) return fail(context, Component.translatable("blackytv.command.no_channel"));
        if (!name.matches(CHANNEL_PATTERN)) return fail(context, Component.translatable("blackytv.command.invalid_name"));
        if (!size.toLowerCase(Locale.ROOT).matches(SIZE_PATTERN))
            return fail(context, Component.translatable("blackytv.command.invalid_size"));
        Tv.Size parsed = Tv.parseSize(size);
        return putAtCrosshair(context, name, parsed.width(), parsed.height(), "blackytv.command.placed");
    }

    private static int moveToCrosshair(CommandContext<FabricClientCommandSource> context) {
        PlacedTv tv = own(context);
        if (tv == null) return 0;
        return putAtCrosshair(context, tv.name(), tv.width(), tv.height(), "blackytv.command.moved");
    }

    private static int putAtCrosshair(CommandContext<FabricClientCommandSource> context, String name, float width, float height, String key) {
        LocalPlayer player = context.getSource().getPlayer();
        if (!(player.pick(PLACE_RANGE, 1f, false) instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS)
            return fail(context, Component.translatable("blackytv.command.no_block"));
        PlacedTv tv = PlacedTv.onBlock(Settings.channel, name, hit, player.getYRot(), width, height);
        return report(context, TvDirectory.save(tv), key, name);
    }

    private static int moveBy(CommandContext<FabricClientCommandSource> context) {
        PlacedTv tv = own(context);
        if (tv == null) return 0;
        PlacedTv moved = tv.moved(DoubleArgumentType.getDouble(context, "right"),
                DoubleArgumentType.getDouble(context, "up"), DoubleArgumentType.getDouble(context, "forward"));
        return report(context, TvDirectory.save(moved), "blackytv.command.moved", tv.name());
    }

    private static int remove(CommandContext<FabricClientCommandSource> context) {
        PlacedTv tv = own(context);
        if (tv == null) return 0;
        return report(context, TvDirectory.delete(tv), "blackytv.command.removed", tv.name());
    }

    private static int list(CommandContext<FabricClientCommandSource> context) {
        if (TvDirectory.all().isEmpty()) return fail(context, Component.translatable("blackytv.command.no_tvs"));
        for (PlacedTv tv : TvDirectory.all())
            context.getSource().sendFeedback(message(Component.translatable("blackytv.command.list_entry",
                    highlight(tv.name()), highlight(tv.channel()), tv.width() + "x" + tv.height(),
                    (int) Math.floor(tv.top().x), (int) Math.floor(tv.top().y), (int) Math.floor(tv.top().z))));
        return TvDirectory.all().size();
    }

    private static String name(CommandContext<FabricClientCommandSource> context) {
        return StringArgumentType.getString(context, "name").toLowerCase(Locale.ROOT);
    }

    private static PlacedTv own(CommandContext<FabricClientCommandSource> context) {
        PlacedTv tv = TvDirectory.find(Settings.channel, name(context));
        if (tv == null) fail(context, Component.translatable("blackytv.command.unknown_tv", name(context), Settings.channel));
        return tv;
    }

    private static int report(CommandContext<FabricClientCommandSource> context, CompletableFuture<Integer> result, String key, String name) {
        result.thenAcceptAsync(code -> {
            switch (code) {
                case 204 -> context.getSource().sendFeedback(message(Component.translatable(key, highlight(name))));
                case 403 -> fail(context, Component.translatable("blackytv.status.wrong_password"));
                case 404 -> fail(context, Component.translatable("blackytv.command.relay_outdated"));
                case 409 -> fail(context, Component.translatable("blackytv.command.too_many_tvs"));
                case TvDirectory.UNREACHABLE -> fail(context, Component.translatable("blackytv.status.unreachable", Settings.relay));
                default -> fail(context, Component.translatable("blackytv.status.relay_error", code));
            }
        }, Minecraft.getInstance());
        return 1;
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> percent(String name, IntConsumer setter, String key) {
        return ClientCommands.literal(name)
                .then(ClientCommands.argument("percent", IntegerArgumentType.integer(0, 200)).executes(context -> {
                    int value = IntegerArgumentType.getInteger(context, "percent");
                    setter.accept(value);
                    Settings.save();
                    context.getSource().sendFeedback(message(Component.translatable(key, highlight(value + "%"))));
                    return 1;
                }));
    }

    private static MutableComponent highlight(String text) {
        return Component.literal(text).withStyle(ChatFormatting.YELLOW);
    }

    private static int fail(CommandContext<FabricClientCommandSource> context, MutableComponent text) {
        context.getSource().sendFeedback(message(text.withStyle(ChatFormatting.RED)));
        return 0;
    }
}
