package com.aerostone.client;

import com.aerostone.SurfaceWireBlock;
import com.aerostone.SurfaceWireBlock.Side;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.SimpleModelState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws a surface wire from {@code SurfaceWireBlock.sides}, so no arm lives in its block state. */
public record SurfaceWireModel(String wire, String pipe) implements IUnbakedGeometry<SurfaceWireModel> {
    public static final IGeometryLoader<SurfaceWireModel> LOADER = (json, ctx) ->
            new SurfaceWireModel(GsonHelper.getAsString(json, "wire"), GsonHelper.getAsString(json, "pipe"));

    private static final String[] WIRE_PARTS = {"dot", "arm", "cap", "reach", "inner"};
    private static final ModelProperty<Map<Direction, Map<Direction, Side>>> SIDES = new ModelProperty<>();

    private static ResourceLocation part(String prefix, String name) {
        return ResourceLocation.parse(prefix + name);
    }

    // the pipe arm model that fits the axis it runs along
    private static String pipeArm(Direction north) {
        return switch (north.getAxis()) {
            case X -> "arm_x";
            case Y -> "arm_y";
            case Z -> "arm";
        };
    }

    /** The turn that maps a part's up to {@code up} and its north to {@code north}. */
    private static Transformation turn(Direction up, Direction north) {
        Vector3f n = north.step();
        Vector3f u = up.step();
        Matrix3f m = new Matrix3f(new Vector3f(n).cross(u), u, n.negate(new Vector3f()));
        return new Transformation(new Matrix4f().set(m));
    }

    @Override
    public void resolveParents(Function<ResourceLocation, UnbakedModel> modelGetter, IGeometryBakingContext ctx) {
        for (String p : WIRE_PARTS) modelGetter.apply(part(wire, p)).resolveParents(modelGetter);
        for (String p : new String[] {"core", "arm", "arm_x", "arm_y"}) {
            modelGetter.apply(part(pipe, p)).resolveParents(modelGetter);
        }
    }

    @Override
    public BakedModel bake(IGeometryBakingContext ctx, ModelBaker baker,
            Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
        // quads[up][north] for each part, baked only for the pairs at right angles
        Map<String, List<BakedQuad>[][]> quads = new java.util.HashMap<>();
        for (String p : WIRE_PARTS) quads.put(p, bakeAll(baker, sprites, part(wire, p), false));
        quads.put("pipe", bakeAll(baker, sprites, null, true));
        List<BakedQuad> core = baker.bake(part(pipe, "core"), new SimpleModelState(Transformation.identity(), true), sprites)
                .getQuads(null, null, RandomSource.create());
        return new Baked(quads, core,
                baker.bake(part(wire, "dot"), new SimpleModelState(Transformation.identity(), false), sprites));
    }

    @SuppressWarnings("unchecked")
    private List<BakedQuad>[][] bakeAll(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites,
            ResourceLocation model, boolean pipeArm) {
        List<BakedQuad>[][] out = new List[6][6];
        for (Direction up : Direction.values()) {
            for (Direction north : Direction.values()) {
                if (up.getAxis() == north.getAxis()) continue;
                ResourceLocation id = pipeArm ? part(pipe, pipeArm(north)) : model;
                out[up.ordinal()][north.ordinal()] = baker.bake(id, new SimpleModelState(turn(up, north), pipeArm), sprites)
                        .getQuads(null, null, RandomSource.create());
            }
        }
        return out;
    }

    private static class Baked extends BakedModelWrapper<BakedModel> {
        private final Map<String, List<BakedQuad>[][]> quads;
        private final List<BakedQuad> core;

        Baked(Map<String, List<BakedQuad>[][]> quads, List<BakedQuad> core, BakedModel dot) {
            super(dot);
            this.quads = quads;
            this.core = core;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
            // runs off the main thread; sides only reads
            return ModelData.of(SIDES, ((SurfaceWireBlock) state.getBlock()).sides(state, level, pos));
        }

        private void addPipe(List<BakedQuad> out, Set<Direction> drawn, Direction d) {
            if (drawn.add(d)) out.addAll(get("pipe", d.getAxis() == Direction.Axis.Y ? Direction.NORTH : Direction.UP, d));
        }

        private List<BakedQuad> get(String part, Direction up, Direction north) {
            return quads.get(part)[up.ordinal()][north.ordinal()];
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData data,
                RenderType type) {
            if (side != null || state == null) return List.of();
            Map<Direction, Map<Direction, Side>> all = data.get(SIDES);
            List<BakedQuad> out = new ArrayList<>();
            // the arms and stubs of the cell's pipes, each drawn once however many faces want it
            Set<Direction> piped = EnumSet.noneOf(Direction.class);
            for (Direction wall : Direction.values()) {
                if (!state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(wall))) continue;
                Direction f = wall.getOpposite();
                Direction s = f.getAxis() == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
                out.addAll(get("dot", f, s));
                for (Map.Entry<Direction, Side> e : (all == null ? Map.<Direction, Side>of() : all.getOrDefault(f, Map.of())).entrySet()) {
                    Direction d = e.getKey();
                    switch (e.getValue()) {
                        case WIRE -> out.addAll(get("arm", f, d));
                        case OUTER -> {
                            out.addAll(get("arm", f, d));
                            if (f.ordinal() < d.ordinal()) out.addAll(get("cap", f, d));
                        }
                        // the two wires of an inside corner share the cell edge: one draws the full arm, the other the arm cut short
                        case INNER -> out.addAll(get(f.ordinal() < d.getOpposite().ordinal() ? "arm" : "inner", f, d));
                        case CONNECTOR -> {
                            out.addAll(get("arm", f, d));
                            out.addAll(get("reach", f, d));
                        }
                        case PIPE -> {
                            addPipe(out, piped, d);
                            addPipe(out, piped, wall);
                        }
                        default -> { }
                    }
                }
            }
            if (!piped.isEmpty()) out.addAll(core);
            return out;
        }
    }
}
