package com.freesocial;

import com.freesocial.api.SupabaseConfig;
import com.freesocial.api.SupabaseHttpClient;
import com.freesocial.auth.AuthService;
import com.freesocial.auth.SessionStorage;
import com.freesocial.config.ModConfig;
import com.freesocial.friends.FriendsService;
import com.freesocial.messaging.MessagingService;
import com.freesocial.profiles.ProfileService;
import com.freesocial.screens.AuthScreen;
import com.freesocial.screens.FreeSocialMainScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class FreeSocialClient implements ClientModInitializer {
    public static final String MOD_ID = "freesocial";
    public static final Logger LOGGER = LoggerFactory.getLogger("FreeSocial");

    private static FreeSocialClient instance;
    private static KeyBinding openHubKey;

    private ExecutorService networkExecutor;
    private ModConfig modConfig;
    private SupabaseHttpClient httpClient;
    private SessionStorage sessionStorage;
    private AuthService authService;
    private ProfileService profileService;
    private FriendsService friendsService;
    private MessagingService messagingService;
    private int presenceTickCounter = 0;

    @Override
    public void onInitializeClient() {
        instance = this;
        LOGGER.info("Initializing FreeSocial client platform...");

        this.networkExecutor = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "FreeSocial-Net");
            t.setDaemon(true);
            return t;
        });

        this.modConfig = ModConfig.load();
        SupabaseConfig supabaseConfig = new SupabaseConfig(modConfig.getSupabaseUrl(), modConfig.getSupabaseAnonKey());
        this.httpClient = new SupabaseHttpClient(supabaseConfig, networkExecutor);
        this.sessionStorage = new SessionStorage();
        this.authService = new AuthService(httpClient, sessionStorage, networkExecutor);
        this.profileService = new ProfileService(httpClient, authService, networkExecutor);
        this.friendsService = new FriendsService(httpClient, authService, networkExecutor);
        this.messagingService = new MessagingService(httpClient, authService, networkExecutor);

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
        openHubKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.freesocial.open_menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, category));

        authService.restoreSessionAsync().thenAccept(restored -> {
            if (restored) profileService.syncMinecraftIdentityAsync();
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void onClientTick(MinecraftClient client) {
        while (openHubKey.wasPressed()) openAppropriateScreen(client);
        if (authService.isAuthenticated()) {
            presenceTickCounter++;
            if (presenceTickCounter >= 600) {
                presenceTickCounter = 0;
                profileService.sendPresenceHeartbeatAsync(detectCurrentActivity(client));
            }
        }
    }

    public static void openAppropriateScreen(MinecraftClient client) {
        FreeSocialClient app = getInstance();
        if (app.authService.isAuthenticated()) client.setScreen(new FreeSocialMainScreen(client.currentScreen));
        else client.setScreen(new AuthScreen(client.currentScreen));
    }

    private String detectCurrentActivity(MinecraftClient client) {
        if (client.getCurrentServerEntry() != null) return "Playing Multiplayer";
        if (client.isInSingleplayer()) return "Playing Singleplayer";
        return "In Main Menu";
    }

    public static FreeSocialClient getInstance() { return instance; }
    public ModConfig getModConfig() { return modConfig; }
    public AuthService getAuthService() { return authService; }
    public ProfileService getProfileService() { return profileService; }
    public FriendsService getFriendsService() { return friendsService; }
    public MessagingService getMessagingService() { return messagingService; }
}
