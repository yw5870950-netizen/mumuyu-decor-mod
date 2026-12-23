package com.mumuyu.decor.block;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import com.mumuyu.decor.geo.GeoEffects;
import com.mumuyu.decor.geo.GeoModelRegistry;
import com.mumuyu.decor.entity.SeatEntity;
import com.mumuyu.decor.pack.BlockDefinition;
import com.mumuyu.decor.pack.DecorPack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** 动态装饰方块：外观/物理/交互全部来自 BlockDefinition；模型由 DecorBlockEntityRenderer 绘制。 */
public class DecorBlock extends Block implements EntityBlock {
    private static final Logger LOG = LogManager.getLogger("mumuyu_decor");
    private static final ThreadLocal<Props> PENDING = new ThreadLocal<>();

    public final DecorPack pack;
    public final BlockDefinition def;
    public final DirectionProperty FACING;
    public final EnumProperty<Direction.Axis> AXIS;
    public final BooleanProperty WATERLOGGED;
    public final IntegerProperty PART;
    public final IntegerProperty ROTATION;   // 0..7，每 45°
    public final List<BooleanProperty> BOOLS;
    /** 命名前缀识别出的碰撞盒（footprint 空间，未旋转）；null 表示没有 */
    public final double[][] boneBoxes;
    /** 整个可见模型的 AABB（footprint 空间，未旋转）；用于选择框贴合模型 */
    public final double[] modelBounds;
    /** 预缓存：每个朝向档的骨骼碰撞形状（体素化后盒子很多，必须缓存） */
    private final VoxelShape[] boneShapes;
    /** 命名前缀识别出的座位点（footprint 空间，未旋转）；null 表示没有 */
    public final double[][] seats;

    static final class Props {
        DirectionProperty facing;
        EnumProperty<Direction.Axis> axis;
        BooleanProperty waterlogged;
        IntegerProperty part;
        IntegerProperty rotation;
        final List<BooleanProperty> bools = new ArrayList<>();
        boolean occlusion;
    }

    public static DecorBlock create(DecorPack pack, BlockDefinition def) {
        Props p = buildProps(def);
        PENDING.set(p);
        try { return new DecorBlock(pack, def, p); }
        finally { PENDING.remove(); }
    }

    private static Props buildProps(BlockDefinition d) {
        Props p = new Props();
        p.occlusion = d.occlusion;
        if (d.facingHorizontal) p.facing = BlockStateProperties.HORIZONTAL_FACING;
        else if (d.facingAll) p.facing = BlockStateProperties.FACING;
        if (d.axis) p.axis = BlockStateProperties.AXIS;
        if (d.waterlogged) p.waterlogged = BlockStateProperties.WATERLOGGED;
        if (d.isMultiBlock()) p.part = IntegerProperty.create("part", 0, d.partCount() - 1);
        if (d.rotationStep > 0) p.rotation = IntegerProperty.create("rotation", 0, d.rotationStep == 90 ? 3 : 7);
        for (String name : d.boolStates) p.bools.add(BooleanProperty.create(name));
        return p;
    }

    private DecorBlock(DecorPack pack, BlockDefinition def, Props p) {
        super(properties(def, p));
        this.pack = pack;
        this.def = def;
        this.FACING = p.facing;
        this.AXIS = p.axis;
        this.WATERLOGGED = p.waterlogged;
        this.PART = p.part;
        this.ROTATION = p.rotation;
        this.BOOLS = p.bools;
        GeoEffects.ModelData md = GeoModelRegistry.data(pack.manifest.namespace, def.id);
        this.boneBoxes = (md != null && md.hasCollision) ? md.collision.toArray(new double[0][]) : null;
        this.seats = (md != null && md.hasSit) ? md.seats.toArray(new double[0][]) : null;
        this.modelBounds = (md != null) ? md.bounds : null;
        this.boneShapes = buildBoneShapes(this.boneBoxes, def.size, def.rotationStep);
        LOG.info("[mumuyu_decor] 方块 {} collision={} 骨骼盒={} 座位={} 模型bounds={}", def.id, def.collision,
                boneBoxes == null ? 0 : boneBoxes.length, seats == null ? 0 : seats.length, modelBounds != null);
        this.registerDefaultState(defaultState());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        Props p = PENDING.get();
        List<Property<?>> all = new ArrayList<>();
        if (p.facing != null) all.add(p.facing);
        if (p.axis != null) all.add(p.axis);
        if (p.waterlogged != null) all.add(p.waterlogged);
        if (p.part != null) all.add(p.part);
        if (p.rotation != null) all.add(p.rotation);
        all.addAll(p.bools);
        builder.add(all.toArray(new Property[0]));
    }

    private BlockState defaultState() {
        BlockState s = this.stateDefinition.any();
        if (FACING != null) s = s.setValue(FACING, Direction.NORTH);
        if (AXIS != null) s = s.setValue(AXIS, Direction.Axis.Y);
        if (WATERLOGGED != null) s = s.setValue(WATERLOGGED, false);
        if (PART != null) s = s.setValue(PART, 0);
        if (ROTATION != null) s = s.setValue(ROTATION, 0);
        for (BooleanProperty b : BOOLS) s = s.setValue(b, false);
        return s;
    }

    private static Block.Properties properties(BlockDefinition def, Props p) {
        Block.Properties props = Block.Properties.of()
                .mapColor(mapColor(def))
                .strength(def.hardness < 0 ? -1 : def.hardness, def.resistance)
                .sound(sound(def.sound));
        props = props.lightLevel(state -> p.part != null ? (state.getValue(p.part) == 0 ? def.light : 0) : def.light);
        if (!def.occlusion) props = props.noOcclusion();
        if (def.requiresTool) props = props.requiresCorrectToolForDrops();
        props = props.pushReaction(pushReaction(def.pushReaction));
        return props;
    }

    // ---------- 放置 ----------
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState base = defaultState();
        Direction facing = Direction.NORTH;
        if (FACING != null) {
            facing = def.facingAll ? ctx.getNearestLookingDirection().getOpposite() : ctx.getHorizontalDirection().getOpposite();
            base = base.setValue(FACING, facing);
        }
        if (AXIS != null) base = base.setValue(AXIS, ctx.getClickedFace().getAxis());
        if (WATERLOGGED != null) {
            base = base.setValue(WATERLOGGED, ctx.getLevel().getFluidState(ctx.getClickedPos()).getType() == Fluids.WATER);
        }
        if (PART != null) base = base.setValue(PART, 0);
        if (ROTATION != null && def.rotationStep > 0) {
            float yaw = ctx.getRotation();
            int r = Math.floorMod(-Math.round(yaw / (float) def.rotationStep), def.rotationStep == 90 ? 4 : 8);
            base = base.setValue(ROTATION, r);
        }
        if (def.isMultiBlock()) {
            for (BlockPos off : MultiblockHelper.offsets(this, facing)) {
                BlockPos p = ctx.getClickedPos().offset(off);
                if (!ctx.getLevel().getBlockState(p).canBeReplaced(ctx)) return null;
            }
        }
        return base;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (def.isMultiBlock() && !level.isClientSide) MultiblockHelper.placeRemaining(this, level, pos, state);
    }

    // ---------- 方块实体 ----------
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        // 多格方块只在 0 号格挂方块实体
        if (PART != null && state.hasProperty(PART) && state.getValue(PART) != 0) return null;
        return new DecorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return null;   // 静态装饰，不需要 tick
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        // 每个方块自己决定：方块模型渲染 or 方块实体渲染
        boolean bm = def != null ? def.useBlockModel : com.mumuyu.decor.DecorConfig.isBlockModel();
        return bm ? RenderShape.MODEL : RenderShape.INVISIBLE;
    }

    // ---------- 拆除 ----------
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (def.isMultiBlock() && !isMoving && !MultiblockHelper.isCascading()) {
            if (!newState.is(this)) MultiblockHelper.removeGroup(this, level, pos, state);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        if (def.isMultiBlock() && PART != null && state.getValue(PART) != 0) return List.of();
        if ("none".equals(def.drops)) return List.of();
        return super.getDrops(state, builder);
    }

    // ---------- 碰撞 / 选择 ----------
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (def == null) return Shapes.block();
        // 默认情况下：点选/破坏用的判定箱与碰撞箱完全一致（更符合直觉）
        if ("auto".equals(def.selection)) return getCollisionShape(state, level, pos, ctx);
        if ("none".equals(def.selection)) return Shapes.empty();
        if ("bones".equals(def.selection)) return boneShape(state);
        VoxelShape manual = manualBoxes(state);
        return manual != null ? manual : Shapes.block();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (def == null) return Shapes.block();
        String mode = def.collision;
        if ("none".equals(mode)) return Shapes.empty();
        boolean useBones = boneBoxes != null && ("bones".equals(mode) || "auto".equals(mode));
        if (useBones) return boneShape(state);
        if ("auto".equals(mode)) return Shapes.block();
        VoxelShape manual = manualBoxes(state);
        return manual != null ? manual : Shapes.block();
    }

    /** 手写 boxes 碰撞（按格裁剪）；无 boxes 时返回 null。 */
    private VoxelShape manualBoxes(BlockState state) {
        if (def.boxes.isEmpty()) return null;
        int part = (PART != null && state.hasProperty(PART)) ? state.getValue(PART) : 0;
        int[] cell = MultiblockHelper.cellOf(def, part);
        VoxelShape result = Shapes.empty();
        for (double[] b : def.boxes) {
            double x0 = Math.max(b[0], cell[0]), x1 = Math.min(b[3], cell[0] + 1.0);
            double y0 = Math.max(b[1], cell[1]), y1 = Math.min(b[4], cell[1] + 1.0);
            double z0 = Math.max(b[2], cell[2]), z1 = Math.min(b[5], cell[2] + 1.0);
            if (x1 <= x0 || y1 <= y0 || z1 <= z0) continue;
            result = Shapes.or(result, Shapes.box(x0 - cell[0], y0 - cell[1], z0 - cell[2], x1 - cell[0], y1 - cell[1], z1 - cell[2]));
        }
        return result.isEmpty() ? null : result;
    }

    /** 选择框：整个模型的 AABB（按朝向旋转），锚点格才有。 */
    private VoxelShape modelShape(BlockState state) {
        int part = (PART != null && state.hasProperty(PART)) ? state.getValue(PART) : 0;
        if (part != 0) return Shapes.empty();
        int steps = (ROTATION != null && state.hasProperty(ROTATION)) ? state.getValue(ROTATION) : 0;
        double cx = def.size[0] / 2.0, cz = def.size[2] / 2.0;
        double[] r = rotateBoxY(modelBounds, cx, cz, def.rotationStep * steps);
        return Shapes.box(r[0], r[1], r[2], r[3], r[4], r[5]);
    }

    /** 命名识别碰撞：每个朝向档预先构建并缓存（体素化后可能有上百个盒子，不能每次现算）。 */
    private static VoxelShape[] buildBoneShapes(double[][] boxes, int[] size, int stepDeg) {
        if (boxes == null || boxes.length == 0) return null;
        int count = stepDeg == 90 ? 4 : stepDeg == 45 ? 8 : 1;
        double cx = size[0] / 2.0, cz = size[2] / 2.0;
        VoxelShape[] out = new VoxelShape[count];
        for (int s = 0; s < count; s++) {
            double angle = stepDeg * s;
            VoxelShape shape = Shapes.empty();
            for (double[] b : boxes) {
                double[] r = rotateBoxY(b, cx, cz, angle);
                // 吸附到 1/16 网格：避免旋转后坐标碎片化导致 VoxelShape 合并爆炸
                double x0 = snap(r[0]), y0 = snap(r[1]), z0 = snap(r[2]);
                double x1 = snap(r[3]), y1 = snap(r[4]), z1 = snap(r[5]);
                if (x1 - x0 < 1e-6 || y1 - y0 < 1e-6 || z1 - z0 < 1e-6) continue;
                shape = Shapes.or(shape, Shapes.box(x0, y0, z0, x1, y1, z1));
            }
            out[s] = shape;
        }
        return out;
    }

    private static double snap(double v) { return Math.round(v * 16.0) / 16.0; }

    private VoxelShape boneShape(BlockState state) {
        int part = (PART != null && state.hasProperty(PART)) ? state.getValue(PART) : 0;
        if (part != 0) return Shapes.empty();
        if (boneShapes == null || boneShapes.length == 0) return Shapes.empty();
        int steps = (ROTATION != null && state.hasProperty(ROTATION)) ? state.getValue(ROTATION) : 0;
        return boneShapes[Math.floorMod(steps, boneShapes.length)];
    }

    /** 绕 (cx,cz) 转 Y 角后取 AABB（与 FacingRotator.rotateY 同向）。 */
    private static double[] rotateBoxY(double[] b, double cx, double cz, double deg) {
        double a = Math.toRadians(deg), c = Math.cos(a), s = Math.sin(a);
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            double x = (i & 1) == 0 ? b[0] : b[3];
            double z = (i & 2) == 0 ? b[2] : b[5];
            double dx = x - cx, dz = z - cz;
            double rx = cx + dx * c + dz * s;
            double rz = cz - dx * s + dz * c;
            minX = Math.min(minX, rx); maxX = Math.max(maxX, rx);
            minZ = Math.min(minZ, rz); maxZ = Math.max(maxZ, rz);
        }
        return new double[]{ minX, b[1], minZ, maxX, b[4], maxZ };
    }

    /** 绕 (cx,cz) 转 Y 角一个点，返回 {rx, rz}。 */
    private static double[] rotatePointY(double px, double pz, double cx, double cz, double deg) {
        double a = Math.toRadians(deg), c = Math.cos(a), s = Math.sin(a);
        double dx = px - cx, dz = pz - cz;
        return new double[]{ cx + dx * c + dz * s, cz - dx * s + dz * c };
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        boolean occ;
        if (def != null) occ = def.occlusion;
        else { Props p = PENDING.get(); occ = p != null && p.occlusion; }
        return occ ? super.getOcclusionShape(state, level, pos) : Shapes.empty();
    }

    @Override
    public boolean useShapeForLightOcclusion(BlockState state) {
        BlockDefinition d = this.def;
        if (d != null) return d.occlusion;
        Props p = PENDING.get();
        return p != null && p.occlusion;
    }

    // ---------- 交互 ----------
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // 座位：普通右键（非蹲下）坐到 mmysit 骨骼上方
        if (seats != null && seats.length > 0 && !player.isShiftKeyDown() && !player.isPassenger()) {
            if (!level.isClientSide) trySit(level, state, pos, player);
            return InteractionResult.SUCCESS;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!def.onUseToggle.isEmpty()) { BooleanProperty prop = boolProp(def.onUseToggle); if (prop != null) { toggleAll(level, pos, state, prop, null); return InteractionResult.SUCCESS; } }
        if (!def.onUseCycle.isEmpty()) { BooleanProperty prop = boolProp(def.onUseCycle); if (prop != null) { toggleAll(level, pos, state, prop, null); return InteractionResult.SUCCESS; } }
        return InteractionResult.PASS;
    }

    private void trySit(Level level, BlockState state, BlockPos pos, Player player) {
        double[] seat = seats[0];
        int steps = (ROTATION != null && state.hasProperty(ROTATION)) ? state.getValue(ROTATION) : 0;
        double angle = def.rotationStep * steps;
        double cx = def.size[0] / 2.0, cz = def.size[2] / 2.0;
        double[] p = rotatePointY(seat[0], seat[2], cx, cz, angle);
        BlockPos anchor = MultiblockHelper.anchorOf(this, state, pos);
        double wx = anchor.getX() + p[0];
        // 座位点 = 座椅方块的「顶面」：实体本身要再往下挪一个高度，玩家才坐在顶面上
        double wy = anchor.getY() + seat[1] - SeatEntity.HEIGHT;
        double wz = anchor.getZ() + p[1];
        if (DecorRegistration.SEAT_TYPE == null) return;
        SeatEntity seatEntity = DecorRegistration.SEAT_TYPE.create(level);
        if (seatEntity == null) return;
        seatEntity.moveTo(wx, wy, wz, player.getYRot(), 0);
        level.addFreshEntity(seatEntity);
        player.startRiding(seatEntity, true);
    }

    private BooleanProperty boolProp(String name) { for (BooleanProperty b : BOOLS) if (b.getName().equals(name)) return b; return null; }

    private void toggleAll(Level level, BlockPos pos, BlockState state, BooleanProperty prop, Boolean forced) {
        boolean newVal = forced != null ? forced : !state.getValue(prop);
        BlockPos anchor = MultiblockHelper.anchorOf(this, state, pos);
        for (BlockPos p : MultiblockHelper.cellPositions(this, anchor, state)) {
            BlockState st = level.getBlockState(p);
            if (st.is(this)) level.setBlock(p, st.setValue(prop, newVal), 3);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
        super.neighborChanged(state, level, pos, block, fromPos, isMoving);
        if (!level.isClientSide && "lit_by_power".equals(def.redstoneMode) && !BOOLS.isEmpty()) {
            BooleanProperty prop = BOOLS.get(0);
            boolean powered = level.hasNeighborSignal(pos);
            if (state.getValue(prop) != powered) toggleAll(level, pos, state, prop, powered);
        }
    }

    // ---------- 含水 ----------
    @Override
    public FluidState getFluidState(BlockState state) {
        return WATERLOGGED != null && state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : Fluids.EMPTY.defaultFluidState();
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (WATERLOGGED != null && state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(state, dir, neighbor, level, pos, neighborPos);
    }

    /** MapColor 的公开调色板（MaterialColors 私有，只能自己列） */
    private static final MapColor[] MAP_PALETTE = {
            MapColor.GRASS, MapColor.SAND, MapColor.WOOL, MapColor.FIRE, MapColor.ICE,
            MapColor.METAL, MapColor.PLANT, MapColor.SNOW, MapColor.CLAY, MapColor.DIRT,
            MapColor.STONE, MapColor.WATER, MapColor.WOOD, MapColor.QUARTZ,
            MapColor.COLOR_ORANGE, MapColor.COLOR_MAGENTA, MapColor.COLOR_LIGHT_BLUE,
            MapColor.COLOR_YELLOW, MapColor.COLOR_LIGHT_GREEN, MapColor.COLOR_PINK,
            MapColor.COLOR_GRAY, MapColor.COLOR_LIGHT_GRAY, MapColor.COLOR_CYAN,
            MapColor.COLOR_PURPLE, MapColor.COLOR_BLUE, MapColor.COLOR_BROWN,
            MapColor.COLOR_GREEN, MapColor.COLOR_RED, MapColor.COLOR_BLACK
    };

    private static MapColor mapColor(BlockDefinition def) {
        // 有贴图平均色就用它找最近的 MapColor（DH 的 LOD 色块取的就是这里）
        if (def != null && def.avgRgb >= 0) {
            int r = (def.avgRgb >> 16) & 0xFF, g = (def.avgRgb >> 8) & 0xFF, b = def.avgRgb & 0xFF;
            MapColor best = null;
            int bestDist = Integer.MAX_VALUE;
            for (MapColor mc : MAP_PALETTE) {
                if (mc == null || mc == MapColor.NONE) continue;
                int mcRgb = mc.calculateRGBColor(MapColor.Brightness.HIGH);
                int dr = ((mcRgb >> 16) & 0xFF) - r, dg = ((mcRgb >> 8) & 0xFF) - g, dbl = (mcRgb & 0xFF) - b;
                int dist = dr * dr + dg * dg + dbl * dbl;
                if (dist < bestDist) { bestDist = dist; best = mc; }
            }
            if (best != null) return best;
        }
        switch (def.tool) {
            case "pickaxe": return MapColor.STONE;
            case "shovel": return MapColor.DIRT;
            default: return MapColor.WOOD;
        }
    }

    private static SoundType sound(String s) {
        switch (s) {
            case "stone": return SoundType.STONE;
            case "metal": return SoundType.METAL;
            case "glass": return SoundType.GLASS;
            case "wool": return SoundType.WOOL;
            case "sand": return SoundType.SAND;
            case "gravel": return SoundType.GRAVEL;
            case "grass": return SoundType.GRASS;
            case "bamboo": return SoundType.BAMBOO;
            case "chain": return SoundType.CHAIN;
            case "deepslate": return SoundType.DEEPSLATE;
            default: return SoundType.WOOD;
        }
    }

    private static PushReaction pushReaction(String s) {
        if ("destroy".equals(s)) return PushReaction.DESTROY;
        if ("block".equals(s)) return PushReaction.BLOCK;
        return PushReaction.NORMAL;
    }
}
