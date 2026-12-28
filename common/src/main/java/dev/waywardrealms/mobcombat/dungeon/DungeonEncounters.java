package dev.waywardrealms.mobcombat.dungeon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import dev.waywardrealms.mobcombat.Combatant;
import dev.waywardrealms.mobcombat.MobCombat;
import java.util.ArrayList;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class DungeonEncounters {
    private static final Identifier HEALTH = Identifier.fromNamespaceAndPath(MobCombat.ID, "dungeon_health");
    private static final Set<String> RESERVED = Set.of("wr.veteran", "wr.elite", "wr.champion", "wr.boss");
    private static final DynamicCommandExceptionType INVALID =
            new DynamicCommandExceptionType(message -> Component.literal("Dungeon enrollment: " + message));

    private DungeonEncounters() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("wrmobcombat")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("enroll").then(Commands.argument("difficulty", IntegerArgumentType.integer(1, 5))
                        .executes(context -> command(context.getSource(), IntegerArgumentType.getInteger(context, "difficulty"), null))
                        .then(Commands.argument("ability", IdentifierArgument.id()).executes(context ->
                                command(context.getSource(), IntegerArgumentType.getInteger(context, "difficulty"),
                                        IdentifierArgument.getId(context, "ability")))))));
    }

    private static int command(CommandSourceStack source, int difficulty, Identifier ability)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (!(source.getEntity() instanceof Mob mob) || mob.level() != source.getLevel()) {
            throw INVALID.create("use execute summon <mob> run wrmobcombat enroll <1..5> [ability]");
        }
        var config = EncounterConfig.current(source.getLevel());
        if (config == null) throw INVALID.create("missing or invalid " + EncounterConfig.FILE);
        try {
            enroll(mob, difficulty, config, ability);
        } catch (IllegalArgumentException ex) {
            throw INVALID.create(ex.getMessage());
        }
        return 1;
    }

    public static void enroll(Mob mob, int difficulty, EncounterConfig config) {
        enroll(mob, difficulty, config, null);
    }

    public static void enroll(Mob mob, int difficulty, EncounterConfig config, Identifier ability) {
        if (!(mob.level() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || mob.tickCount != 0 || !mob.isAlive() || mob.getType().getCategory() != MobCategory.MONSTER
                || mob.getType() == EntityTypes.WITHER || mob.getType() == EntityTypes.ENDER_DRAGON
                || mob.getType() == EntityTypes.WARDEN || mob.getType() == EntityTypes.ELDER_GUARDIAN
                || mob.entityTags().stream().anyMatch(RESERVED::contains)) {
            throw new IllegalArgumentException("expected a fresh, non-boss hostile dungeon mob");
        }
        var state = ((Combatant) mob).waywardDungeonRank();
        if (!state.consumeSummon(level.getGameTime())) {
            throw new IllegalArgumentException("expected a fresh execute summon target");
        }
        var health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (state.enrolled() || health == null || health.getModifier(HEALTH) != null || mob.entityTags().size() >= 1024) {
            throw new IllegalArgumentException("already enrolled or cannot receive dungeon stats");
        }
        for (var effect : DungeonEffects.values()) {
            if (effect.active(mob)) throw new IllegalArgumentException("mob already carries a dungeon modifier");
        }
        if (ability != null) {
            var definition = config.abilities().get(ability);
            if (definition == null) throw new IllegalArgumentException("Unknown ability " + ability);
            if (definition.prepare(mob) == null) {
                if (!definition.optional()) throw new IllegalArgumentException("Unsupported ability " + ability);
                MobCombat.LOGGER.warn("Skipping unavailable optional ability {}", ability);
                ability = null;
            }
        }
        var rank = config.roll(difficulty, mob.getRandom());
        if (rank.name().equals("normal")) {
            state.commit(rank, null);
            return;
        }
        var effects = config.choose(rank.modifiers(), mob);
        var added = new ArrayList<MobEffectInstance>();
        float oldHealth = mob.getHealth();
        float oldAbsorption = mob.getAbsorptionAmount();
        float fraction = oldHealth / mob.getMaxHealth();
        // Shielded's one-time grant must observe the final rank-scaled health cap.
        health.addPermanentModifier(new AttributeModifier(HEALTH, rank.health() - 1,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        try {
            mob.setHealth(mob.getMaxHealth() * fraction);
            for (var effect : effects) {
                if (!mob.addEffect(effect)) throw new IllegalArgumentException("modifier rejected " + effect.getEffect());
                added.add(effect);
            }
            if (!mob.addTag("wr." + rank.name())) throw new IllegalArgumentException("could not add dungeon rank label");
            state.commit(rank, ability);
            state.updateBonuses(mob, config);
            for (var slot : EquipmentSlot.values()) mob.setDropChance(slot, 0);
        } finally {
            if (!state.enrolled()) {
                added.forEach(previous -> mob.removeEffect(previous.getEffect()));
                health.removeModifier(HEALTH);
                mob.setHealth(oldHealth);
                mob.setAbsorptionAmount(oldAbsorption);
            }
        }
    }
}
