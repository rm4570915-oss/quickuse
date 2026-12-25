package com.example.quickuse;

import com.example.quickuse.mixin.HandledScreenAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;

public class QuickUseClient implements ClientModInitializer {
    /** Клавиша, нажатая в игре и ждущая обработки в ближайшем тике. */
    private static String pending;

    // Состояние, пока предмет используется (еда, лук, зелье и т. п.)
    private String activeKey;
    private int previousSlot;
    private int usedSlot;
    private int swappedSlot; // откуда взяли предмет из инвентаря, или -1

    /** Вызывается из миксинов при нажатии клавиши или кнопки мыши. */
    public static void onPress(InputUtil.Key key) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.currentScreen == null && client.player != null
                && Bindings.get(key.getTranslationKey()) != null) {
            pending = key.getTranslationKey();
        }
    }

    @Override
    public void onInitializeClient() {
        Bindings.load();
        ClientTickEvents.START_CLIENT_TICK.register(this::tick);

        // Клик колёсиком по предмету в инвентаре открывает меню назначения
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof InventoryScreen)) {
                return;
            }
            ScreenMouseEvents.allowMouseClick(screen).register((current, mouseX, mouseY, button) -> {
                Slot slot = ((HandledScreenAccessor) current).quickuse$getFocusedSlot();
                if (button != GLFW.GLFW_MOUSE_BUTTON_MIDDLE || slot == null || !slot.hasStack()) {
                    return true;
                }
                client.setScreen(new BindScreen(current, slot.getStack()));
                return false;
            });
        });
    }

    private void tick(MinecraftClient client) {
        String key = pending;
        pending = null;
        ClientPlayerEntity player = client.player;

        if (player == null || client.interactionManager == null || !player.isAlive()) {
            if (activeKey != null) {
                client.options.useKey.setPressed(false);
                activeKey = null;
            }
            return;
        }
        if (activeKey != null) {
            continueUse(client, player);
        } else if (key != null && client.currentScreen == null) {
            activate(client, player, key);
        }
    }

    private void activate(MinecraftClient client, ClientPlayerEntity player, String key) {
        Binding binding = Bindings.get(key);
        if (binding == null || player.isSpectator() || player.isUsingItem()
                || player.currentScreenHandler != player.playerScreenHandler) {
            return;
        }

        PlayerInventory inventory = player.getInventory();
        previousSlot = inventory.selectedSlot;
        usedSlot = previousSlot;
        swappedSlot = -1;
        Hand hand = Hand.MAIN_HAND;

        if (binding.mode() == Binding.Mode.USE && binding.matches(player.getOffHandStack())) {
            hand = Hand.OFF_HAND;
        } else if (!binding.matches(player.getMainHandStack())) {
            int found = -1;
            for (int i = 0; i < PlayerInventory.MAIN_SIZE; i++) {
                if (binding.matches(inventory.getStack(i))) {
                    found = i;
                    break;
                }
            }
            if (found == -1) {
                player.sendMessage(Text.translatable("message.quickuse.not_found", binding.name()), true);
                return;
            }
            if (PlayerInventory.isValidHotbarIndex(found)) {
                usedSlot = found;
                inventory.selectedSlot = found;
            } else {
                swappedSlot = found;
                swap(client, player);
            }
        }

        if (binding.mode() == Binding.Mode.TAKE) {
            return; // предмет остаётся в руке
        }

        ActionResult result = client.interactionManager.interactItem(player, hand);
        if (result instanceof ActionResult.Success success
                && success.swingSource() == ActionResult.SwingSource.CLIENT) {
            player.swingHand(hand);
        }

        if (player.isUsingItem()) {
            client.options.useKey.setPressed(true);
            activeKey = key;
        } else {
            restore(client, player);
        }
    }

    private void continueUse(MinecraftClient client, ClientPlayerEntity player) {
        if (player.isUsingItem()) {
            // Отпустили клавишу - отпускаем и "использование" (выстрел из лука)
            client.options.useKey.setPressed(isDown(client, activeKey));
            return;
        }
        client.options.useKey.setPressed(false);
        if (swappedSlot != -1 && player.currentScreenHandler != player.playerScreenHandler) {
            return; // открыт сундук: вернём предмет после закрытия
        }
        restore(client, player);
        activeKey = null;
    }

    private static boolean isDown(MinecraftClient client, String translationKey) {
        InputUtil.Key key = InputUtil.fromTranslationKey(translationKey);
        long window = client.getWindow().getHandle();
        if (key.getCategory() == InputUtil.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getCode()) == GLFW.GLFW_PRESS;
        }
        return InputUtil.isKeyPressed(window, key.getCode());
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
}
