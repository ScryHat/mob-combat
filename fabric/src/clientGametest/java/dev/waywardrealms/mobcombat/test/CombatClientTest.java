package dev.waywardrealms.mobcombat.test;

import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.client.AttackRenderState;
import dev.waywardrealms.mobcombat.client.GroundTelegraph;
import dev.waywardrealms.mobcombat.engine.AttackVolume;
import dev.waywardrealms.mobcombat.dungeon.DungeonEffects;
import net.minecraft.client.gui.Hud;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Proxy;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.monster.skeleton.SkeletonModel;
import net.minecraft.client.model.monster.piglin.AdultPiglinModel;
import net.minecraft.client.model.monster.piglin.AdultZombifiedPiglinModel;
import net.minecraft.client.model.monster.illager.IllagerModel;
import net.minecraft.client.model.monster.zombie.ZombieVillagerModel;
import net.minecraft.client.model.monster.zombie.BabyZombieModel;
import net.minecraft.client.model.monster.zombie.BabyZombieVillagerModel;
import net.minecraft.client.model.monster.piglin.BabyPiglinModel;
import net.minecraft.client.model.monster.piglin.BabyZombifiedPiglinModel;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import net.minecraft.client.renderer.entity.state.PiglinRenderState;
import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import net.minecraft.client.renderer.entity.state.ZombieVillagerRenderState;
import net.minecraft.client.renderer.entity.state.ZombifiedPiglinRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.monster.zombie.Zombie;

public final class CombatClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            var server = world.getServer();
            var connection = world.getConnection();
            context.runOnClient(client -> {
                var atlas = client.getAtlasManager().getAtlasOrThrow(AtlasIds.GUI);
                for (var effect : DungeonEffects.values()) {
                    var holder = BuiltInRegistries.MOB_EFFECT.get(effect.id).orElseThrow();
                    var id = Hud.getMobEffectSprite(holder);
                    var sprite = atlas.getSprite(id).contents();
                    if (!id.equals(sprite.name()) || sprite.width() != 18 || sprite.height() != 18) {
                        throw new AssertionError("Missing 18x18 dungeon effect sprite " + id);
                    }
                }
            });
            int entityId = server.computeOnServer(instance -> {
                instance.setDifficulty(Difficulty.NORMAL, true);
                var level = connection.getServerLevel();
                var zombie = java.util.Objects.requireNonNull(EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND));
                zombie.setNoAi(true);
                zombie.setNoGravity(true);
                zombie.setInvulnerable(true);
                zombie.setPos(connection.getServerPlayer().position().add(0, 0, 3));
                for (int x = -1; x <= 3; x++) {
                    for (int z = -1; z <= 1; z++) {
                        level.setBlock(zombie.blockPosition().offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
                    }
                }
                ((Combatant) zombie).waywardVisual(level.getGameTime(), 200, 120,
                        AttackVolume.Shape.OVERHEAD.ordinal(), false, -90, 10, 2.5);
                if (!level.addFreshEntity(zombie)) throw new AssertionError("Could not spawn tracking fixture");
                return zombie.getId();
            });
            context.waitFor(client -> client.level.getEntity(entityId) instanceof Combatant state
                    && state.waywardStartedAt() >= 0
                    && !GroundTelegraph.extract((Zombie) client.level.getEntity(entityId), state, 0, 0).quads().isEmpty());
            context.runOnClient(client -> {
                var zombie = (Zombie) client.level.getEntity(entityId);
                var state = (Combatant) zombie;
                if (state.waywardDuration() != 200 || state.waywardWindup() != 120
                        || state.waywardYaw() != -90 || state.waywardPitch() != 10
                        || state.waywardTelegraphReach() != 2.5) {
                    throw new AssertionError("Initial tracking must synchronize the complete existing attack");
                }
                zombie.setYRot(90);
                zombie.yBodyRot = 90;
                zombie.yHeadRot = 90;
                var renderState = new ZombieRenderState();
                HumanoidMobRenderer.extractHumanoidRenderState(zombie, renderState, 0, client.getItemModelResolver());
                var pose = (AttackRenderState) renderState;
                if (renderState.bodyRot != -90 || renderState.yRot != 0 || renderState.xRot != 10) {
                    throw new AssertionError("Rendered body and head must use committed facing, not client interpolation");
                }
                var early = GroundTelegraph.extract(zombie, state, 30, 0);
                var late = GroundTelegraph.extract(zombie, state, 90, 0);
                if (filledArea(early) <= 0 || filledArea(late) < filledArea(early) * 2.9) {
                    throw new AssertionError("Red ground fill must visibly progress toward impact");
                }
                for (var quad : late.quads()) {
                    for (var point : java.util.List.of(quad.a(), quad.b(), quad.c(), quad.d())) {
                        if (point.x < -0.001 || point.x > 2.501 || Math.abs(point.z) > 0.313) {
                            throw new AssertionError("Ground shape must remain narrow and face the committed +X direction");
                        }
                    }
                }
                if (!GroundTelegraph.extract(zombie, state, 120, 0).quads().isEmpty()) {
                    throw new AssertionError("Telegraph must disappear at actual impact, not after recovery");
                }
                assertRenderSubmission(client.getEntityRenderDispatcher().getRenderer(zombie), zombie);
                state.waywardVisual(client.level.getGameTime(), 21, 20, Combatant.NOVA, false, 0, 0, 2.5);
                var novaState = new ZombieRenderState();
                HumanoidMobRenderer.extractHumanoidRenderState(zombie, novaState, 0.5F, client.getItemModelResolver());
                var nova = ((AttackRenderState) novaState).waywardTelegraph();
                if (nova.quads().isEmpty() || nova.quads().stream().noneMatch(q -> q.a().z < -0.1)
                        || nova.quads().stream().noneMatch(q -> q.a().z > 0.1)
                        || !GroundTelegraph.extract(zombie, state, 20, 0).quads().isEmpty()) {
                    throw new AssertionError("Nova must warn in front and behind, ending on the impact tick");
                }
                if (pose.waywardProgress() < 0 || pose.waywardShape() != AttackVolume.Shape.OVERHEAD.ordinal()) {
                    throw new AssertionError("Renderer must extract synchronized attack state: progress="
                            + pose.waywardProgress() + ", shape=" + pose.waywardShape()
                            + ", clientTime=" + client.level.getGameTime() + ", start=" + state.waywardStartedAt());
                }
                contactPose(pose);
                var model = new ZombieModel<>(client.getEntityModels().bakeLayer(ModelLayers.ZOMBIE));
                model.setupAnim(renderState);
                assertContact(model.rightArm);
                renderState.mainArm = HumanoidArm.LEFT;
                model.setupAnim(renderState);
                assertContact(model.leftArm);

                var skeletonState = new SkeletonRenderState();
                contactPose((AttackRenderState) skeletonState);
                var skeleton = new SkeletonModel<>(client.getEntityModels().bakeLayer(ModelLayers.SKELETON));
                skeleton.setupAnim(skeletonState);
                assertContact(skeleton.rightArm);
                for (var layer : java.util.List.of(ModelLayers.PIGLIN, ModelLayers.PIGLIN_BRUTE)) {
                    var piglinState = new PiglinRenderState();
                    contactPose((AttackRenderState) piglinState);
                    var piglin = new AdultPiglinModel(client.getEntityModels().bakeLayer(layer));
                    piglin.setupAnim(piglinState);
                    assertContact(piglin.rightArm);
                }
                var villagerState = new ZombieVillagerRenderState();
                contactPose((AttackRenderState) villagerState);
                var villager = new ZombieVillagerModel<>(client.getEntityModels().bakeLayer(ModelLayers.ZOMBIE_VILLAGER));
                villager.setupAnim(villagerState);
                assertContact(villager.rightArm);
                var zombifiedState = new ZombifiedPiglinRenderState();
                contactPose((AttackRenderState) zombifiedState);
                var zombified = new AdultZombifiedPiglinModel(client.getEntityModels().bakeLayer(ModelLayers.ZOMBIFIED_PIGLIN));
                zombified.setupAnim(zombifiedState);
                assertContact(zombified.rightArm);
                var illagerState = new IllagerRenderState();
                contactPose((AttackRenderState) illagerState);
                var illager = new IllagerModel<>(client.getEntityModels().bakeLayer(ModelLayers.VINDICATOR));
                illager.setupAnim(illagerState);
                assertContact(illager.root().getChild("right_arm"));
                if (illager.root().getChild("arms").visible) throw new AssertionError("Heavy must unfold illager arms");
                var babyZombie = new BabyZombieModel<>(client.getEntityModels().bakeLayer(ModelLayers.ZOMBIE_BABY));
                babyZombie.setupAnim(renderState);
                assertContact(babyZombie.leftArm);
                var babyVillager = new BabyZombieVillagerModel<>(client.getEntityModels().bakeLayer(ModelLayers.ZOMBIE_VILLAGER_BABY));
                babyVillager.setupAnim(villagerState);
                assertContact(babyVillager.rightArm);
                var babyPiglin = new BabyPiglinModel(client.getEntityModels().bakeLayer(ModelLayers.PIGLIN_BABY));
                var babyPiglinState = new PiglinRenderState();
                contactPose((AttackRenderState) babyPiglinState);
                babyPiglin.setupAnim(babyPiglinState);
                assertContact(babyPiglin.rightArm);
                var babyZombified = new BabyZombifiedPiglinModel(client.getEntityModels().bakeLayer(ModelLayers.ZOMBIFIED_PIGLIN_BABY));
                babyZombified.setupAnim(zombifiedState);
                assertContact(babyZombified.rightArm);
            });
            server.runOnServer(instance -> {
                var level = connection.getServerLevel();
                ((Combatant) level.getEntity(entityId)).waywardVisual(level.getGameTime() - 1, 200, 1,
                        AttackVolume.Shape.OVERHEAD.ordinal(), false, -90, 10, 2.5);
            });
            context.waitFor(client -> client.level.getEntity(entityId) instanceof Combatant state
                    && state.waywardWindup() == 1
                    && client.level.getGameTime() >= state.waywardStartedAt() + state.waywardWindup());
            context.runOnClient(client -> {
                var zombie = (Zombie) client.level.getEntity(entityId);
                var renderState = new ZombieRenderState();
                HumanoidMobRenderer.extractHumanoidRenderState(zombie, renderState, 0, client.getItemModelResolver());
                if (!((AttackRenderState) renderState).waywardTelegraph().quads().isEmpty() || renderState.bodyRot != -90) {
                    throw new AssertionError("After impact telegraph must clear while recovery facing remains locked");
                }
            });
            server.runOnServer(instance -> ((Combatant) connection.getServerLevel().getEntity(entityId))
                    .waywardVisual(-1, 0, 0, 0, false, 0, 0, 0));
            connection.waitForClientboundPackets();
            context.runOnClient(client -> {
                if (((Combatant) client.level.getEntity(entityId)).waywardStartedAt() != -1) {
                    throw new AssertionError("Cancellation must clear the tracking client's attack");
                }
                var zombie = (Zombie) client.level.getEntity(entityId);
                var renderState = new ZombieRenderState();
                renderState.bodyRot = 45;
                HumanoidMobRenderer.extractHumanoidRenderState(zombie, renderState, 0, client.getItemModelResolver());
                if (!((AttackRenderState) renderState).waywardTelegraph().quads().isEmpty() || renderState.bodyRot != 45) {
                    throw new AssertionError("Cancellation must clear ground mesh and release rendered facing");
                }
            });
            server.runOnServer(instance -> DungeonReloadTest.verify(instance, connection.getServerLevel()));
        }
    }

    private static double filledArea(GroundTelegraph.Mesh mesh) {
        return mesh.quads().stream().filter(quad -> (quad.color() >>> 24) > 100)
                .mapToDouble(quad -> quad.b().subtract(quad.a()).cross(quad.d().subtract(quad.a())).length()).sum();
    }

    private static <T extends Entity, S extends EntityRenderState> void assertRenderSubmission(
            EntityRenderer<? super T, S> renderer, T entity) {
        AABB[] culled = {null};
        renderer.shouldRender(entity, new Frustum(new Matrix4f(), new Matrix4f()) {
            @Override public boolean isVisible(AABB box) {
                culled[0] = box;
                return true;
            }
        }, entity.getX(), entity.getY(), entity.getZ());
        if (culled[0] == null || culled[0].maxX < entity.getX() + 2.5) {
            throw new AssertionError("Culling bounds must include the ground warning even when the body is offscreen");
        }
        int[] submitted = {0};
        int[] vertices = {0};
        var consumer = (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("addVertex")) vertices[0]++;
                    return proxy;
                });
        var collector = (SubmitNodeCollector) Proxy.newProxyInstance(SubmitNodeCollector.class.getClassLoader(),
                new Class<?>[]{SubmitNodeCollector.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("order")) return proxy;
                    if (method.getName().equals("submitCustomGeometry")) {
                        submitted[0]++;
                        ((SubmitNodeCollector.CustomGeometryRenderer) arguments[2])
                                .render(((PoseStack) arguments[0]).last(), consumer);
                    }
                    return null;
                });
        S state = renderer.createRenderState(entity, 0);
        renderer.submit(state, new PoseStack(), collector, new CameraRenderState());
        if (submitted[0] != 1 || vertices[0] == 0 || vertices[0] % 4 != 0) {
            throw new AssertionError("Real entity submit hook must emit the ground quads through the native collector");
        }
    }

    private static void contactPose(AttackRenderState state) {
        state.waywardAttackPose(0.6F, 0.6F, AttackVolume.Shape.OVERHEAD.ordinal(), false);
    }

    private static void assertContact(ModelPart arm) {
        if (Math.abs(arm.xRot + 0.4F) > 0.001F || Math.abs(arm.yRot) > 0.001F) {
            throw new AssertionError("Overhead must reach frontal contact at the server's 60-percent impact");
        }
    }
}
