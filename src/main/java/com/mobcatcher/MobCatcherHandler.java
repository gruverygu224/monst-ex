package com.mobcatcher;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

public final class MobCatcherHandler {
	private static final String KEY_ID = "MobId";
	private static final String KEY_DATA = "MobData";

	private MobCatcherHandler() {
	}

	public static void register() {
		UseEntityCallback.EVENT.register(MobCatcherHandler::onUseEntity);
		UseBlockCallback.EVENT.register(MobCatcherHandler::onUseBlock);
	}

	/** Right-click a mob with an empty Mob Catcher: capture it. */
	private static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand, Entity entity, EntityHitResult hitResult) {
		ItemStack stack = player.getItemInHand(hand);

		if (!stack.is(MobCatcherMod.MOB_CATCHER) || player.isSpectator()) {
			return InteractionResult.PASS;
		}

		// A catcher that already holds a mob does nothing on entities.
		if (stack.get(DataComponents.CUSTOM_DATA) != null) {
			return InteractionResult.PASS;
		}

		// All the real work happens on the server.
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.PASS;
		}

		if (!(entity instanceof Mob)) {
			return InteractionResult.PASS;
		}

		if (!MobCatcherConfig.isAllowed(entity.getType())) {
			serverPlayer.sendSystemMessage(Component.translatable("message.mobcatcher.not_allowed", entity.getName()), true);
			return InteractionResult.FAIL;
		}

		if (entity.isPassenger() || entity.isVehicle()) {
			serverPlayer.sendSystemMessage(Component.translatable("message.mobcatcher.busy", entity.getName()), true);
			return InteractionResult.FAIL;
		}

		// Save the whole mob (health, name, age, equipment, owner, villager trades, ...).
		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, serverLevel.registryAccess());
		entity.saveWithoutId(output);
		CompoundTag mobData = output.buildResult();

		CompoundTag root = new CompoundTag();
		root.putString(KEY_ID, BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
		root.put(KEY_DATA, mobData);

		Component name = entity.getName();

		ItemStack filled = new ItemStack(MobCatcherMod.MOB_CATCHER);
		filled.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
		filled.set(DataComponents.CUSTOM_NAME,
				Component.translatable("item.mobcatcher.mob_catcher.filled", name).withStyle(style -> style.withItalic(false)));

		entity.discard();
		player.setItemInHand(hand, filled);

		serverPlayer.sendSystemMessage(Component.translatable("message.mobcatcher.captured", name), true);
		return InteractionResult.SUCCESS;
	}

	/** Right-click a block with a filled Mob Catcher: release the mob there. */
	private static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hitResult) {
		ItemStack stack = player.getItemInHand(hand);

		if (!stack.is(MobCatcherMod.MOB_CATCHER) || player.isSpectator()) {
			return InteractionResult.PASS;
		}

		CustomData customData = stack.get(DataComponents.CUSTOM_DATA);

		if (customData == null) {
			return InteractionResult.PASS;
		}

		// On the client just accept the click, so the server gets the packet and the arm swings.
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}

		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.PASS;
		}

		CompoundTag root = customData.copyTag();
		Optional<CompoundTag> mobData = root.getCompound(KEY_DATA);
		Identifier typeId;

		try {
			typeId = Identifier.parse(root.getStringOr(KEY_ID, ""));
		} catch (RuntimeException e) {
			return invalid(serverPlayer);
		}

		if (mobData.isEmpty() || !BuiltInRegistries.ENTITY_TYPE.containsKey(typeId)) {
			return invalid(serverPlayer);
		}

		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(typeId);
		Entity entity = type.create(serverLevel, EntitySpawnReason.SPAWN_ITEM_USE);

		if (entity == null) {
			return invalid(serverPlayer);
		}

		entity.load(TagValueInput.create(ProblemReporter.DISCARDING, serverLevel.registryAccess(), mobData.get()));

		// Place it on the face of the clicked block.
		BlockPos target = hitResult.getBlockPos().relative(hitResult.getDirection());
		entity.snapTo(Vec3.atBottomCenterOf(target));
		entity.setDeltaMovement(Vec3.ZERO);

		if (!serverLevel.addFreshEntity(entity)) {
			// The UUID is probably already in use (e.g. a duplicated item). Retry with a new one.
			entity.setUUID(UUID.randomUUID());

			if (!serverLevel.addFreshEntity(entity)) {
				return invalid(serverPlayer);
			}
		}

		player.setItemInHand(hand, new ItemStack(MobCatcherMod.MOB_CATCHER));
		serverPlayer.sendSystemMessage(Component.translatable("message.mobcatcher.released", entity.getName()), true);
		return InteractionResult.SUCCESS;
	}

	private static InteractionResult invalid(ServerPlayer player) {
		player.sendSystemMessage(Component.translatable("message.mobcatcher.invalid"), true);
		return InteractionResult.FAIL;
	}
}
