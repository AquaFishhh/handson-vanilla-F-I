package com.pockyl.handson_vanilla.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Text from the same data components and font wrapping as the ordinary book screen. */
final class WrittenPages {
    static final int WIDTH = 155;
    static final int HEIGHT = 242;
    private ItemStack stack = ItemStack.EMPTY;
    private List<List<FormattedCharSequence>> lines = List.of();

    boolean read(ItemStack now) {
        if (ItemStack.matches(stack, now)) {
            return false;
        }
        stack = now.copy();
        var access = BookViewScreen.BookAccess.fromItem(stack);
        List<List<FormattedCharSequence>> pages = new ArrayList<>();
        for (int i = 0; i < access.getPageCount(); i++) {
            pages.add(Minecraft.getInstance().font.split(access.getPage(i), 114));
        }
        lines = pages;
        return true;
    }

    int spreads() {
        return Math.max(1, (lines.size() + 1) / 2);
    }

    void paint(OpenBook.Canvas page, int number, boolean resting) {
        if (number < 0 || number >= lines.size()) {
            return;
        }
        List<FormattedCharSequence> text = lines.get(number);
        for (int i = 0; i < Math.min(14, text.size()); i++) {
            page.text(text.get(i), 20.0F, 12.0F + i * 14.0F, 0x22190F, 1.0F);
        }
        String count = (number + 1) + "/" + lines.size();
        var font = Minecraft.getInstance().font;
        page.text(Component.literal(count), (WIDTH - font.width(count)) / 2.0F, 224.0F, 0x69543A, 1.0F);
    }
}
