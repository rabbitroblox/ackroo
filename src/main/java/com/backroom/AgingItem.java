package com.backroom;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

public class AgingItem extends Item {
    public record Spec(double start, double gain, int days, double cap, String unit,
                       int seconds, Holder<MobEffect> side, List<Holder<MobEffect>> effects) {}

    private final Spec spec;

    public AgingItem(Spec spec, Properties properties) {
        super(properties);
        this.spec = spec;
    }

    private static CustomData data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
    }

    private double potency(ItemStack stack) {
        return data(stack).copyTag().getDoubleOr("potency", spec.start());
    }

    // Ages only while a player is carrying it. Chests pause aging.
    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        if (!(entity instanceof Player) || level.getGameTime() % 100 != 0) return;
        long age = data(stack).copyTag().getLongOr("age", 0) + 100;
        double now = Math.min(spec.cap(), spec.start() + (age / (24000L * spec.days())) * spec.gain());
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putLong("age", age);
            tag.putDouble("potency", now);
        });
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            double strength = potency(stack) / spec.start();
            int ticks = (int) (spec.seconds() * 20 * strength);
            int amplifier = potency(stack) >= spec.cap() ? 1 : 0;
            for (Holder<MobEffect> effect : spec.effects()) {
                player.addEffect(new MobEffectInstance(effect, ticks, amplifier));
            }
            player.addEffect(new MobEffectInstance(spec.side(), 200, 0));
            player.getCooldowns().addCooldown(stack, 100);
            stack.consume(1, player);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.literal(potency(stack) + spec.unit() + " (cap " + spec.cap() + ")")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        lines.accept(Component.literal("+" + spec.gain() + " every " + spec.days() + " days carried")
                .withStyle(ChatFormatting.GRAY));
    }
}
