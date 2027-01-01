package com.joplayx.client;

import com.joplayx.VillagerReroll;
import com.joplayx.client.command.RerollCommands;
import com.joplayx.client.config.EnchantTargetListScreen;
import com.joplayx.client.config.FoundTradeScreen;
import com.joplayx.client.config.RerollerConfig;
import com.joplayx.client.config.SearchTarget;
import com.joplayx.client.hud.RerollerHud;
import com.joplayx.client.input.Shortcut;
import com.joplayx.client.input.Shortcuts;
import com.joplayx.client.state.RerollController;
import com.joplayx.client.util.MerchantSearch;
import com.joplayx.client.util.NearbyVillagers;
import com.joplayx.client.util.QuickSetup;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public class VillagerRerollClient implements ClientModInitializer {
	public static final String PREFIX = "villager-reroll.";

	public static final RerollController CONTROLLER = new RerollController();

	@Override
	public void onInitializeClient() {
		RerollerConfig.load();
		MerchantSearch.register();
		ClientCommandRegistrationCallback.EVENT.register(RerollCommands::register);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			QuickSetup.tick(client);
			RerollCommands.tick(client);
			MerchantSearch.tick(client);
			NearbyVillagers.tick(client);
			for (var shortcut = Shortcuts.poll(); shortcut != null; shortcut = Shortcuts.poll())
				if (client.player != null) run(client, shortcut);
			if (client.player == null) { CONTROLLER.onDisconnect(client); return; }
			CONTROLLER.tick(client);
		});

		HudElementRegistry.attachElementBefore(
				VanillaHudElements.CHAT,
				Identifier.fromNamespaceAndPath(VillagerReroll.MOD_ID, "reroller_hud"),
				RerollerHud::extractRenderState
		);

		VillagerReroll.LOGGER.info("[VillagerReroll] Client initialized.");
	}

	private static void run(Minecraft client, Shortcut shortcut) {
		switch (shortcut) {
			case START_STOP -> CONTROLLER.toggleStartStop(client);
			case EMERGENCY_STOP -> CONTROLLER.emergencyStop(client);
			case SELECT_VILLAGER -> QuickSetup.toggleLock(client);
			case NEXT_HUD_PAGE -> RerollerHud.nextPage();
			case OPEN_CONFIG -> {
				CONTROLLER.pauseForConfig(client);
				var list = new EnchantTargetListScreen(null);
				client.gui.setScreen(RerollerConfig.get().targets.stream().anyMatch(t -> t.status == SearchTarget.Status.FOUND)
						? new FoundTradeScreen(list) : list);
			}
		}
	}
}
