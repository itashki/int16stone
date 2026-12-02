package com.int16stone.client;

import com.int16stone.Int16stone;
import com.int16stone.SignalNetwork;
import com.int16stone.WireEnd;
import com.int16stone.SignalGateBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * The wires a held tool is aimed at, picked each tick and drawn with a rim by {@link WireRenderer}: the one wire the
 * Portable Signal Reader reads, with its network's table in the top-left corner, and the wires a Wire Cutter's click would cut.
 * A reader aimed at a block with posts labels each post instead: what it is, its channel and what it carries now.
 */
public final class ReaderHud {
    private static final int COLS = 4;
    private static final int CELL_W = 52;
    private static final int ROW_H = 11;
    private static final int X0 = 6;
    private static final int Y0 = 6;
    // each wire as the renderer meets it: its lower-UUID end and the far end's id
    private static Set<WireEnd.Hit> aimed = Set.of();
    // the aimed wire's network, while the reader is held
    private static int[] reading;

    /** A post's label, and whether a click would take that post. */
    private record Post(WireEnd end, Component text, boolean aimed) {}

    // the posts of the block the reader is aimed at
    private static List<Post> posts = List.of();

    private static final boolean CURIOS = net.neoforged.fml.ModList.get().isLoaded("curios");

    private ReaderHud() {}

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        aimed = Set.of();
        reading = null;
        posts = List.of();
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        // the reader reads from either hand or a Curios slot; the cutter's click is certain only from the main hand
        boolean reader = mc.player.getMainHandItem().is(Int16stone.PORTABLE_READER.get())
                || mc.player.getOffhandItem().is(Int16stone.PORTABLE_READER.get())
                || CURIOS && com.int16stone.curios.CuriosIntegration.wearsReader(mc.player);
        boolean cutter = mc.player.getMainHandItem().is(Int16stone.WIRE_CUTTER.get());
        if (!reader && !cutter) return;
        WireEnd.Hit hit = WireEnd.pick(mc.player);
        if (reader && hit != null) reading = hit.end().wireSignals();
        // the cutter's click goes to the block under the crosshair first: on a connector or a plate it cuts every wire of
        // the end it means, whatever hangs in front
        WireEnd at = mc.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK
                ? WireEnd.aimed(mc.level, block.getBlockPos(), block.getLocation()) : null;
        if (reader && at != null) posts = posts(at);
        WireEnd end = cutter ? at : null;
        if (end != null) aimed = wires(mc.level, end);
        else if (hit != null) aimed = Set.of(hit);
    }

    private static Set<WireEnd.Hit> wires(Level level, WireEnd end) {
        Set<WireEnd.Hit> out = new HashSet<>();
        for (UUID other : end.links().keySet()) {
            WireEnd far = WireEnd.find(level, other);
            if (far != null) out.add(end.uuid().compareTo(other) < 0 ? new WireEnd.Hit(end, other) : new WireEnd.Hit(far, end.uuid()));
        }
        return out;
    }

    /** The labels of every post on the block of {@code at}, the post a click would take. */
    private static List<Post> posts(WireEnd at) {
        List<Post> out = new ArrayList<>();
        for (WireEnd end : at.host.ends()) {
            Component text = label(end);
            if (text != null) out.add(new Post(end, text, end == at));
        }
        return out;
    }

    /** What the post is and what it carries, or null for one that only passes signals on. */
    private static Component label(WireEnd end) {
        if (end.host instanceof SignalGateBlockEntity gate) {
            String key = end.port == gate.op.inputs() ? "out" : gate.op.port(end.port);
            return part(SignalGateScreen.portName(key), gate.channel(end.port), gate.reading(end.port));
        }
        if (end.host instanceof com.int16stone.SignalLampBlockEntity lamp) {
            return part(SignalLampScreen.pinName(end.port), lamp.channel(end.port), lamp.reading(end.port));
        }
        if (end.big() || end.isShadow()) return null;
        MutableComponent text = null;
        if (end.host.receiver(end)) text = part(SignalGateScreen.portName("in"), -1, SignalNetwork.max(end.networkSignals()));
        int[] out = new int[SignalNetwork.CHANNELS];
        Arrays.fill(out, SignalNetwork.NONE);
        end.host.sources(end, out);
        if (SignalNetwork.max(out) != SignalNetwork.NONE) {
            MutableComponent emits = part(SignalGateScreen.portName("out"), -1, SignalNetwork.max(out));
            text = text == null ? emits : text.append(" | ").append(emits);
        }
        return text;
    }

    /** "Name: value", with a square in the channel's colour when the post is set to one channel. */
    private static MutableComponent part(Component name, int channel, int value) {
        MutableComponent text = Component.empty().append(name);
        if (channel >= 0) text.append(" ").append(Component.literal("\u25A0").withColor(DyeColor.byId(channel).getTextColor()));
        return text.append(": ").append(value == SignalNetwork.NONE
                ? Component.literal("none").withStyle(ChatFormatting.GRAY) : Component.literal(String.valueOf(value)));
    }

    private static final float TEXT_SCALE = 0.0125f;

    /** The post labels: each floats above its post on a thin stalk, at its own height so neighbours do not cover each other. */
    static void renderPosts(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        List<Post> list = posts;
        if (list.isEmpty() || mc.options.hideGui) return;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Font font = mc.font;
        for (int i = 0; i < list.size(); i++) {
            Post post = list.get(i);
            Vec3 p = post.end().point(); // world space: a sub-level's blocks live far away in its plot
            float rise = 0.2f + 0.14f * i;
            pose.pushPose();
            pose.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
            var stalk = buffers.getBuffer(RenderType.lines());
            int rgb = post.aimed() ? 0xFFFFFFFF : 0xFFB0B0B0;
            stalk.addVertex(pose.last(), 0, 0, 0).setColor(rgb).setNormal(pose.last(), 0, 1, 0);
            stalk.addVertex(pose.last(), 0, rise, 0).setColor(rgb).setNormal(pose.last(), 0, 1, 0);
            pose.translate(0, rise + 9 * TEXT_SCALE, 0);
            pose.mulPose(event.getCamera().rotation());
            pose.scale(TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE);
            Matrix4f m = pose.last().pose();
            float x = -font.width(post.text()) / 2f;
            // the post a click would take stands out; the label shows through blocks like a name tag
            font.drawInBatch(post.text(), x, 0, 0x20FFFFFF, false, m, buffers, Font.DisplayMode.SEE_THROUGH,
                    post.aimed() ? 0xC0000000 : 0x60000000, LightTexture.FULL_BRIGHT);
            font.drawInBatch(post.text(), x, 0, rgb, false, m, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        buffers.endBatch();
    }

    /** Whether the wire from {@code from}, its lower-UUID end, to the end {@code other} is aimed at. */
    static boolean aims(WireEnd from, UUID other) {
        return !aimed.isEmpty() && aimed.contains(new WireEnd.Hit(from, other));
    }

    public static void onRender(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui) return;
        int[] signals = reading;
        if (signals == null) return;

        GuiGraphics g = event.getGuiGraphics();
        for (int k = 0; k < SignalNetwork.CHANNELS; k++) {
            int x = X0 + (k % COLS) * CELL_W;
            int y = Y0 + (k / COLS) * ROW_H;
            g.fill(x, y + 1, x + 7, y + 8, 0xFF000000 | DyeColor.byId(k).getTextColor());
            boolean none = signals[k] == SignalNetwork.NONE;
            String text = none ? "none" : String.valueOf(signals[k]);
            g.drawString(mc.font, text, x + 10, y, none ? 0xFF777777 : 0xFFFFFFFF, true);
        }
    }
}
