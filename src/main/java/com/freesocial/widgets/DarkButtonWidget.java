package com.freesocial.widgets;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public class DarkButtonWidget extends ButtonWidget {
    private boolean activeTab = false;

    public DarkButtonWidget(int x, int y, int width, int height, net.minecraft.text.Text message, PressAction onPress) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION_SUPPLIER);
    }

    public void setActiveTab(boolean activeTab) { this.activeTab = activeTab; }

    @Override
    protected void drawIcon(DrawContext context, int mouseX, int mouseY, float delta) {
        int bgColor;
        int borderColor;
        net.minecraft.text.Text labelText = getMessage();
        int textColor = this.active ? 0xFFF4F6FB : 0xFF6B7280;

        if (!this.active) { bgColor = 0xFF12151C; borderColor = 0xFF1F2430; }
        else if (this.activeTab) { bgColor = 0xFF232B3E; borderColor = 0xFF5B8CFF; }
        else if (this.isHovered()) { bgColor = 0xFF1E2433; borderColor = 0xFF3E4C6B; }
        else { bgColor = 0xFF161B26; borderColor = 0xFF283044; }

        context.fill(getX(), getY(), getX() + width, getY() + height, bgColor);
        context.fill(getX(), getY(), getX() + width, getY() + 1, borderColor);
        context.fill(getX(), getY() + height - 1, getX() + width, getY() + height, borderColor);
        context.fill(getX(), getY(), getX() + 1, getY() + height, borderColor);
        context.fill(getX() + width - 1, getY(), getX() + width, getY() + height, borderColor);

        MinecraftClient client = MinecraftClient.getInstance();
        int textWidth = client.textRenderer.getWidth(labelText);
        int textX = getX() + (width - textWidth) / 2;
        int textY = getY() + (height - 8) / 2;
        context.drawTextWithShadow(client.textRenderer, labelText, textX, textY, textColor);
    }
}
