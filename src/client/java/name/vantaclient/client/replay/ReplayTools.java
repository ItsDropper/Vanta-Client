package name.vantaclient.client.replay;

import name.vantaclient.client.gui.VantaNotificationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Breaking, placing, adding and removing things in the replayed world. Every change can be undone. */
public final class ReplayTools {
    public enum Tool {
        LOOK("Look around", "Drag the picture to look around"),
        BREAK("Break", "Click a block or entity to remove it"),
        PLACE("Place", "Click a face to put your block on it"),
        PLAYER("Add player", "Click the ground to stand a player there");

        public final String label;
        public final String about;

        Tool(String label, String about) {
            this.label = label;
            this.about = about;
        }
    }

    private static final double REACH = 96;

    private static Tool tool = Tool.LOOK;
    private static BlockState block = Blocks.STONE.defaultBlockState();
    private static UUID copyOf;
    private static String name = "";
    private static boolean sneaking;
    private static boolean fromHere;

    private ReplayTools() {}

    public static Tool tool() {
        return tool;
    }

    public static void tool(Tool value) {
        tool = value;
    }

    public static BlockState block() {
        return block;
    }

    public static void block(BlockState value) {
        block = value;
        tool = Tool.PLACE;
    }

    /** The recorded player to copy, or null to use {@link #name()}. */
    public static UUID copyOf() {
        return copyOf;
    }

    public static void copyOf(UUID value) {
        copyOf = value;
        tool = Tool.PLAYER;
    }

    public static String name() {
        return name;
    }

    public static void name(String value) {
        name = value;
        copyOf = null;
    }

    public static boolean sneaking() {
        return sneaking;
    }

    public static void toggleSneaking() {
        sneaking = !sneaking;
    }

    /** Whether changes start at the playhead instead of applying to the whole recording. */
    public static boolean fromHere() {
        return fromHere;
    }

    public static void toggleFromHere() {
        fromHere = !fromHere;
    }

    // ---- in flight: aim with the crosshair -----------------------------------------------------

    public static void leftClick() {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        // With nothing selected, the left button still breaks: it is what anyone tries first.
        use(camera.position(), new Vec3(camera.forwardVector()), tool == Tool.LOOK ? Tool.BREAK : tool);
    }

    public static void rightClick() {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        use(camera.position(), new Vec3(camera.forwardVector()), tool == Tool.PLAYER ? Tool.PLAYER : Tool.PLACE);
    }

    public static void pick() {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 from = camera.position();
        BlockHitResult hit = blockHit(from, from.add(new Vec3(camera.forwardVector()).scale(REACH)));
        if (hit != null) {
            block = Minecraft.getInstance().level.getBlockState(hit.getBlockPos());
            tool = Tool.PLACE;
        }
    }

    private static BlockHitResult blockHit(Vec3 from, Vec3 to) {
        Minecraft client = Minecraft.getInstance();
        BlockHitResult hit = client.level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, client.player));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    /** The recorded player a ray meets first, or null when it meets none or a block is in front. */
    public static AbstractClientPlayer playerAt(Vec3 from, Vec3 direction) {
        if (Minecraft.getInstance().level == null) return null;
        Vec3 to = from.add(direction.normalize().scale(REACH));
        BlockHitResult hit = blockHit(from, to);
        double nearest = hit == null ? Double.MAX_VALUE : hit.getLocation().distanceToSqr(from);
        AbstractClientPlayer found = null;
        for (AbstractClientPlayer each : ReplayPlayer.get().players()) {
            if (each == Minecraft.getInstance().getCameraEntity()) continue;
            var point = each.getBoundingBox().inflate(0.25).clip(from, to);
            if (point.isPresent() && point.get().distanceToSqr(from) < nearest) {
                nearest = point.get().distanceToSqr(from);
                found = each;
            }
        }
        return found;
    }

    /** Applies the chosen tool along a ray, such as one through the mouse pointer. */
    public static void use(Vec3 from, Vec3 direction, Tool with) {
        Minecraft client = Minecraft.getInstance();
        ReplayPlayer player = ReplayPlayer.get();
        if (with == Tool.LOOK || client.level == null || !player.active()) return;
        Vec3 to = from.add(direction.normalize().scale(REACH));
        BlockHitResult hit = blockHit(from, to);
        double nearest = hit == null ? Double.MAX_VALUE : hit.getLocation().distanceToSqr(from);
        Entity target = null;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity == client.player || entity == client.getCameraEntity()) continue;
            AABB box = entity.getBoundingBox().inflate(0.1);
            var point = box.clip(from, to);
            if (point.isPresent() && point.get().distanceToSqr(from) < nearest) {
                nearest = point.get().distanceToSqr(from);
                target = entity;
            }
        }
        int since = fromHere ? player.position() : 0;
        ReplayProject project = player.project();
        switch (with) {
            case BREAK -> {
                if (target != null) {
                    remove(project, target, since);
                } else if (hit != null) {
                    project.add(new ReplayProject.BlockChange(since, hit.getBlockPos().asLong(),
                            Block.getId(Blocks.AIR.defaultBlockState())));
                }
            }
            case PLACE -> {
                if (hit == null) return;
                BlockPos at = hit.getBlockPos().relative(hit.getDirection());
                project.add(new ReplayProject.BlockChange(since, at.asLong(), Block.getId(block)));
            }
            case PLAYER -> {
                if (hit == null) return;
                if (copyOf == null && !name.matches("[A-Za-z0-9_]{1,16}")) {
                    VantaNotificationManager.warning("Vanta Replay", "Pick a player to copy, or type a username");
                    return;
                }
                Vec3 spot = hit.getLocation();
                float yaw = (float) Math.toDegrees(Math.atan2(-(from.x - spot.x), from.z - spot.z));
                String shown = name;
                List<String> items = new ArrayList<>();
                for (AbstractClientPlayer source : player.players()) {
                    if (!source.getUUID().equals(copyOf)) continue;
                    shown = source.getGameProfile().name();
                    for (EquipmentSlot slot : EquipmentSlot.values()) {
                        ItemStack stack = source.getItemBySlot(slot);
                        items.add(stack.isEmpty() ? ""
                                : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                    }
                    break;
                }
                if (shown.isEmpty()) return;
                project.add(new ReplayProject.Actor(since, UUID.randomUUID(), shown, copyOf, spot.x, spot.y, spot.z,
                        yaw, sneaking, items));
            }
            default -> {
                return;
            }
        }
        player.changed();
    }

    private static void remove(ReplayProject project, Entity target, int since) {
        // Taking away an added player deletes the change that added it.
        for (ReplayProject.Change change : project.changes()) {
            if (change instanceof ReplayProject.Actor actor && actor.id().equals(target.getUUID())) {
                project.remember();
                project.changes().remove(change);
                return;
            }
        }
        project.add(new ReplayProject.Hidden(since, target.getUUID()));
    }
}
