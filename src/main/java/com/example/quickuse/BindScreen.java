package com.example.quickuse;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Меню назначения клавиши на предмет. */
public class BindScreen extends Screen {
    private final Screen parent;
    private final ItemStack stack;
    private Binding.Mode mode;
    private boolean waiting;

    public BindScreen(Screen parent, ItemStack stack) {
        super(Text.translatable("screen.quickuse.title"));
        this.parent = parent;
        this.stack = stack.copy();
        String key = Bindings.keyFor(stack);
        if (key != null) {
            mode = Bindings.get(key).mode();
        } else {
            // Инструменты и оружие берём в руку, остальное используем сразу
            mode = stack.isDamageable() ? Binding.Mode.TAKE : Binding.Mode.USE;
        }
    }

    @Override
    protected void init() {
        int x = width / 2 - 100;
        int y = height / 2 - 30;
        String key = Bindings.keyFor(stack);

        Text keyText = waiting
                ? Text.translatable("screen.quickuse.press")
                : Text.translatable("screen.quickuse.key", key == null
                        ? Text.translatable("screen.quickuse.none")
                        : InputUtil.fromTranslationKey(key).getLocalizedText());
        addDrawableChild(ButtonWidget.builder(keyText, button -> {
            waiting = true;
            clearAndInit();
        }).dimensions(x, y, 200, 20).build());

        addDrawableChild(ButtonWidget.builder(
                Text.translatable("screen.quickuse.mode." + mode.name().toLowerCase(java.util.Locale.ROOT)),
                button -> {
                    mode = mode == Binding.Mode.TAKE ? Binding.Mode.USE : Binding.Mode.TAKE;
                    String current = Bindings.keyFor(stack);
                    if (current != null) {
                        Bindings.put(current, stack, mode);
                    }
                    clearAndInit();
                }).dimensions(x, y + 24, 200, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.quickuse.remove"), button -> {
            Bindings.remove(stack);
            clearAndInit();
        }).dimensions(x, y + 48, 200, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.quickuse.done"),
                button -> close()).dimensions(x, y + 72, 200, 20).build());
    }

    private void assign(InputUtil.Key key) {
        Bindings.put(key.getTranslationKey(), stack, mode);
        waiting = false;
        clearAndInit();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (waiting) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                waiting = false;
                clearAndInit();
            } else {
                assign(InputUtil.fromKeyCode(keyCode, scanCode));
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Боковые кнопки мыши и колёсико тоже можно назначить
        if (waiting && button >= GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            assign(InputUtil.Type.MOUSE.createFromCode(button));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int top = height / 2 - 30;
        context.drawItem(stack, width / 2 - 8, top - 40);
        context.drawCenteredTextWithShadow(textRenderer, stack.getName(), width / 2, top - 18, 0xFFFFFF);

        String key = Bindings.keyFor(stack);
        if (key != null && client != null) {
            for (KeyBinding other : client.options.allKeys) {
                if (other.getBoundKeyTranslationKey().equals(key)) {
                    context.drawCenteredTextWithShadow(textRenderer,
                            Text.translatable("screen.quickuse.conflict",
                                    Text.translatable(other.getTranslationKey())),
                            width / 2, top + 100, 0xFF5555);
                    break;
                }
            }
        }
    }

    @Override
    public void close() {
        if (client != null) {
            client.setScreen(parent);
        }
    }
}
