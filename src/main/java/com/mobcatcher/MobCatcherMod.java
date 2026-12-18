package com.mobcatcher;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MobCatcherMod implements ModInitializer {
	public static final String MOD_ID = "mobcatcher";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Item MOB_CATCHER;

	@Override
	public void onInitialize() {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id("mob_catcher"));
		MOB_CATCHER = Registry.register(
				BuiltInRegistries.ITEM,
				key,
				new Item(new Item.Properties().stacksTo(1).setId(key)));

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(content -> content.accept(MOB_CATCHER));

		// Read the config when a world/server starts, so entity types added by other mods are registered by then.
		ServerLifecycleEvents.SERVER_STARTING.register(server -> MobCatcherConfig.load());

		MobCatcherHandler.register();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
