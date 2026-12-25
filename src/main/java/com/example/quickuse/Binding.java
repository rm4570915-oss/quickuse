package com.example.quickuse;

import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

/** Назначение клавиши на предмет. */
public record Binding(String itemId, String name, Mode mode) {
    public enum Mode { TAKE, USE }

    /** Серверные предметы отличаются от обычных названием, поэтому сравниваем и его. */
    public static Binding of(ItemStack stack, Mode mode) {
        return new Binding(Registries.ITEM.getId(stack.getItem()).toString(), clean(stack), mode);
    }

    public boolean matches(ItemStack stack) {
        return !stack.isEmpty()
                && Registries.ITEM.getId(stack.getItem()).toString().equals(itemId)
                && clean(stack).equals(name);
    }

    private static String clean(ItemStack stack) {
        return stack.getName().getString().replaceAll("[\\t\\r\\n]", " ");
    }
}
