package com.example.quickuse;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class QuickUseClient implements ClientModInitializer {
    private static final Path CONFIG =
            FabricLoader.getInstance().getConfigDir().resolve("quickuse.txt");

    private KeyBinding useItemKey;
    private KeyBinding assignKey;

    /** Идентификатор запомненного предмета, например "minecraft:ender_pearl". */
    private String itemId = "";

    // Состояние, пока предмет используется (еда, лук, зелье и т. п.)
    private boolean active;
    private int previousSlot; // какой слот хотбара был выбран
    private int usedSlot;     // слот хотбара, из которого используем
    private int swappedSlot;  // слот инвентаря, откуда взяли предмет, или -1

    @Override
    public void onInitializeClient() {
        useItemKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.quickuse.use", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "category.quickuse"));
        assignKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.quickuse.assign", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.quickuse"));
        load();
        // START: до того, как игра обработает ввод в этом тике
        ClientTickEvents.START_CLIENT_TICK.register(this::tick);
    }

    private void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;

        if (player == null || client.interactionManager == null || !player.isAlive()) {
            if (active) {
                client.options.useKey.setPressed(false);
                active = false;
            }
            drain(useItemKey);
            drain(assignKey);
            return;
        }

        if (active) {
            continueUse(client, player);
            drain(useItemKey);
            drain(assignKey);
            return;
        }

        while (assignKey.wasPressed()) {
            assign(player);
        }

        boolean pressed = false;
        while (useItemKey.wasPressed()) {
            pressed = true;
        }
        if (pressed && client.currentScreen == null) {
            startUse(client, player);
        }
    }

    private void assign(ClientPlayerEntity player) {
        ItemStack stack = player.getMainHandStack();
        if (stack.isEmpty()) {
            player.sendMessage(Text.translatable("message.quickuse.empty_hand"), true);
            return;
        }
        itemId = Registries.ITEM.getId(stack.getItem()).toString();
        save();
        player.sendMessage(Text.translatable("message.quickuse.assigned", stack.getName()), true);
    }

    private boolean matches(ItemStack stack) {
        return !stack.isEmpty()
                && Registries.ITEM.getId(stack.getItem()).toString().equals(itemId);
    }

    private void startUse(MinecraftClient client, ClientPlayerEntity player) {
        if (player.isSpectator() || player.isUsingItem()) {
            return;
        }
        if (itemId.isEmpty()) {
            player.sendMessage(Text.translatable("message.quickuse.not_assigned"), true);
            return;
        }

        PlayerInventory inventory = player.getInventory();
        previousSlot = inventory.selectedSlot;
        usedSlot = previousSlot;
        swappedSlot = -1;
        Hand hand = Hand.MAIN_HAND;

        if (matches(player.getOffHandStack())) {
            hand = Hand.OFF_HAND;
        } else {
            int found = -1;
            for (int i = 0; i < PlayerInventory.MAIN_SIZE; i++) {
                if (matches(inventory.getStack(i))) {
                    found = i;
                    break;
                }
            }
            if (found == -1) {
                player.sendMessage(Text.translatable("message.quickuse.not_found"), true);
                return;
            }
            if (PlayerInventory.isValidHotbarIndex(found)) {
                usedSlot = found;
                inventory.selectedSlot = found;
            } else {
                if (player.currentScreenHandler != player.playerScreenHandler) {
                    return;
                }
                swappedSlot = found;
                swap(client, player);
            }
        }

        ActionResult result = client.interactionManager.interactItem(player, hand);
        if (result instanceof ActionResult.Success success
                && success.swingSource() == ActionResult.SwingSource.CLIENT) {
            player.swingHand(hand);
        }

        if (player.isUsingItem()) {
            // Предмет нужно удерживать: имитируем зажатую кнопку использования
            client.options.useKey.setPressed(true);
            active = true;
        } else {
            restore(client, player);
        }
    }

    private void continueUse(MinecraftClient client, ClientPlayerEntity player) {
        if (player.isUsingItem()) {
            // Отпустили нашу клавишу - отпускаем и "использование" (выстрел из лука)
            client.options.useKey.setPressed(useItemKey.isPressed());
            return;
        }
        client.options.useKey.setPressed(false);
        // Если открыт сундук и т. п., ждём его закрытия, чтобы вернуть предмет
        if (swappedSlot != -1 && player.currentScreenHandler != player.playerScreenHandler) {
            return;
        }
        restore(client, player);
        active = false;
    }

    private void restore(MinecraftClient client, ClientPlayerEntity player) {
        if (swappedSlot != -1) {
            swap(client, player);
        } else if (player.getInventory().selectedSlot == usedSlot) {
            player.getInventory().selectedSlot = previousSlot;
        }
    }

    /** Меняет местами слот инвентаря (9-35) и слот хотбара usedSlot. */
    private void swap(MinecraftClient client, ClientPlayerEntity player) {
        client.interactionManager.clickSlot(player.playerScreenHandler.syncId,
                swappedSlot, usedSlot, SlotActionType.SWAP, player);
    }

    private static void drain(KeyBinding key) {
        while (key.wasPressed()) {
            // сбрасываем накопленные нажатия
        }
    }

    private void load() {
        try {
            if (Files.exists(CONFIG)) {
                itemId = Files.readString(CONFIG).trim();
            }
        } catch (IOException e) {
            System.err.println("[quickuse] Не удалось прочитать настройки: " + e);
        }
    }

    private void save() {
        try {
            Files.writeString(CONFIG, itemId);
        } catch (IOException e) {
            System.err.println("[quickuse] Не удалось сохранить настройки: " + e);
        }
    }
}
