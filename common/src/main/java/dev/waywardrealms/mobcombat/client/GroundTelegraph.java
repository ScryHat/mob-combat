package dev.waywardrealms.mobcombat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.waywardrealms.mobcombat.Combatant;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class GroundTelegraph {
    private static final double CELL_SIZE = 0.2;
    private static final int BASE_RED = 0x40FF2020;
    private static final int FILL_RED = 0xB0FF2020;

    private GroundTelegraph() {}

    public record Quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {}

    public record Mesh(List<Quad> quads, float progress) {
        public static final Mesh EMPTY = new Mesh(List.of(), 0);
    }

    public static Mesh extract(LivingEntity entity, Combatant attack, float elapsed, float partialTick) {
        double reach = attack.waywardTelegraphReach();
        if (!entity.isAlive() || attack.waywardStartedAt() < 0 || reach <= 0
                || attack.waywardWindup() <= 0 || elapsed >= attack.waywardWindup()) return Mesh.EMPTY;
        float progress = Math.clamp(elapsed / attack.waywardWindup(), 0, 1);
        Vec3 renderOrigin = entity.getPosition(partialTick);
        double yaw = Math.toRadians(attack.waywardYaw());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 right = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        boolean disk = attack.waywardShape() == Combatant.NOVA;
        double minDepth = disk ? -reach : 0;
        double halfWidth = disk ? reach : Math.min(0.35, reach / 8);
        int rows = Math.min(40, (int) Math.ceil((reach - minDepth) / CELL_SIZE));
        int columns = Math.min(40, (int) Math.ceil(halfWidth * 2 / CELL_SIZE));
        var quads = new ArrayList<Quad>();
        for (int row = 0; row < rows; row++) {
            double near = minDepth + row * (reach - minDepth) / rows;
            double far = minDepth + (row + 1) * (reach - minDepth) / rows;
            for (int column = 0; column < columns; column++) {
                double left = -halfWidth + column * 2 * halfWidth / columns;
                double rightEdge = -halfWidth + (column + 1) * 2 * halfWidth / columns;
                double radius = disk ? Math.hypot((near + far) / 2, (left + rightEdge) / 2) : 0;
                if (radius > reach) continue;
                Vec3 center = entity.position().add(forward.scale((near + far) / 2))
                        .add(right.scale((left + rightEdge) / 2));
                var ground = entity.level().clip(new ClipContext(center.add(0, 0.6, 0),
                        center.add(0, -1.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
                if (ground.getType() != HitResult.Type.BLOCK || ground.getDirection() != Direction.UP) continue;
                Vec3 surface = ground.getLocation().add(0, 0.01, 0);
                var sight = entity.level().clip(new ClipContext(entity.getEyePosition(), surface,
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
                if (sight.getType() == HitResult.Type.BLOCK) continue;
                double height = surface.y - renderOrigin.y;
                Vec3 offset = entity.position().subtract(renderOrigin).multiply(1, 0, 1);
                quads.add(quad(offset, forward, right, left, rightEdge, near, far, height, BASE_RED));
                double filled = disk ? (radius <= reach * progress ? far : near) : Math.min(far, reach * progress);
                if (filled > near) {
                    quads.add(quad(offset, forward, right, left, rightEdge, near, filled, height + 0.001, FILL_RED));
                }
            }
        }
        return new Mesh(List.copyOf(quads), progress);
    }

    public static void submit(Mesh mesh, PoseStack poses, SubmitNodeCollector collector) {
        if (mesh.quads().isEmpty()) return;
        collector.submitCustomGeometry(poses, RenderTypes.debugFilledBox(), (pose, vertices) -> {
            for (Quad quad : mesh.quads()) {
                vertex(vertices, pose, quad.a(), quad.color());
                vertex(vertices, pose, quad.b(), quad.color());
                vertex(vertices, pose, quad.c(), quad.color());
                vertex(vertices, pose, quad.d(), quad.color());
            }
        });
    }

    private static Quad quad(Vec3 offset, Vec3 forward, Vec3 right, double left, double rightEdge,
                             double near, double far, double height, int color) {
        return new Quad(point(offset, forward, right, left, near, height),
                point(offset, forward, right, left, far, height),
                point(offset, forward, right, rightEdge, far, height),
                point(offset, forward, right, rightEdge, near, height), color);
    }

    private static Vec3 point(Vec3 offset, Vec3 forward, Vec3 right, double side, double depth, double height) {
        return offset.add(forward.scale(depth)).add(right.scale(side)).add(0, height, 0);
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, Vec3 point, int color) {
        vertices.addVertex(pose.pose(), (float) point.x, (float) point.y, (float) point.z).setColor(color);
    }
}
