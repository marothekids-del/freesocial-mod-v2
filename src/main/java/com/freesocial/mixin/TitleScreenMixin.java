package com.freesocial.mixin;

import com.freesocial.FreeSocialClient;
import com.freesocial.widgets.DarkButtonWidget;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    protected TitleScreenMixin(Text title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"))
    private void freesocial$addSocialButton(CallbackInfo ci) {
        int btnWidth = 104;
        int btnHeight = 20;
        int x = this.width - btnWidth - 10;
        int y = 10;

        this.addDrawableChild(new DarkButtonWidget(
                x, y, btnWidth, btnHeight,
                Text.translatable("button.freesocial.title_entry"),
                button -> FreeSocialClient.openAppropriateScreen(this.client)
        ));
    }
}
