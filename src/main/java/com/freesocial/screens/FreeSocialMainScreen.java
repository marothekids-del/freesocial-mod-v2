package com.freesocial.screens;

import com.freesocial.FreeSocialClient;
import com.freesocial.friends.FriendEntry;
import com.freesocial.friends.FriendRequestEntry;
import com.freesocial.messaging.DirectMessage;
import com.freesocial.profiles.PlayerProfile;
import com.freesocial.widgets.DarkButtonWidget;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public class FreeSocialMainScreen extends Screen {
    private enum Section { FRIENDS, MESSAGES, INVITATIONS, COSMETICS, VOICE, PROFILE, SETTINGS }

    private final Screen parent;
    private Section activeSection = Section.FRIENDS;

    private List<FriendEntry> friends = new ArrayList<>();
    private List<FriendRequestEntry> pendingRequests = new ArrayList<>();
    private List<PlayerProfile> searchResults = new ArrayList<>();
    private List<DirectMessage> activeMessages = new ArrayList<>();
    private FriendEntry selectedChatFriend;

    private TextFieldWidget searchField;
    private TextFieldWidget chatInputField;
    private TextFieldWidget bioInputField;

    private String statusBanner = "Loading FreeSocial data...";
    private boolean loading = false;

    public FreeSocialMainScreen(Screen parent) {
        super(Text.literal("FreeSocial Hub"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearChildren();
        int sidebarW = 128;
        int y = 42;

        for (Section sec : Section.values()) {
            String label = sec.name().charAt(0) + sec.name().substring(1).toLowerCase();
            DarkButtonWidget nav = new DarkButtonWidget(12, y, sidebarW - 16, 22, Text.literal(label), b -> {
                this.activeSection = sec;
                this.init();
            });
            nav.setActiveTab(this.activeSection == sec);
            this.addDrawableChild(nav);
            y += 26;
        }

        this.addDrawableChild(new DarkButtonWidget(12, this.height - 54, sidebarW - 16, 20, Text.literal("Sign Out"), b -> signOut()));
        this.addDrawableChild(new DarkButtonWidget(12, this.height - 30, sidebarW - 16, 20, Text.literal("Close"), b -> {
            if (this.client != null) this.client.setScreen(parent);
        }));

        int contentX = sidebarW + 14;
        int contentW = this.width - contentX - 16;

        if (activeSection == Section.FRIENDS) {
            searchField = new TextFieldWidget(textRenderer, contentX, 42, contentW - 88, 20, Text.literal("Search users"));
            searchField.setPlaceholder(Text.literal("Search FreeSocial username..."));
            this.addDrawableChild(searchField);
            this.addDrawableChild(new DarkButtonWidget(contentX + contentW - 82, 42, 82, 20, Text.literal("Search"), b -> runUserSearch()));

            int rowY = 74;
            for (PlayerProfile found : searchResults.stream().limit(3).toList()) {
                this.addDrawableChild(new DarkButtonWidget(contentX + contentW - 92, rowY, 92, 18, Text.literal("Add Friend"), b -> sendFriendRequest(found.id())));
                rowY += 22;
            }
            if (!searchResults.isEmpty()) rowY += 8;

            for (FriendRequestEntry req : pendingRequests.stream().limit(3).toList()) {
                if (req.incoming()) {
                    this.addDrawableChild(new DarkButtonWidget(contentX + contentW - 124, rowY, 58, 18, Text.literal("Accept"), b -> acceptRequest(req.requestId())));
                    this.addDrawableChild(new DarkButtonWidget(contentX + contentW - 62, rowY, 62, 18, Text.literal("Decline"), b -> declineRequest(req.requestId())));
                } else {
                    this.addDrawableChild(new DarkButtonWidget(contentX + contentW - 72, rowY, 72, 18, Text.literal("Cancel"), b -> declineRequest(req.requestId())));
                }
                rowY += 22;
            }
            if (!pendingRequests.isEmpty()) rowY += 8;

            for (FriendEntry friend : friends.stream().limit(6).toList()) {
                this.addDrawableChild(new DarkButtonWidget(contentX + contentW - 128, rowY, 60, 18, Text.literal("Message"), b -> openChatWith(friend)));
                this.addDrawableChild(new DarkButtonWidget(contentX + contentW - 64, rowY, 64, 18, Text.literal("Remove"), b -> removeFriend(friend.friendshipId())));
                rowY += 22;
            }
        } else if (activeSection == Section.MESSAGES) {
            int friendColW = 130;
            int fy = 42;
            for (FriendEntry friend : friends.stream().limit(8).toList()) {
                DarkButtonWidget fBtn = new DarkButtonWidget(contentX, fy, friendColW, 20, Text.literal(friend.friendProfile().username()), b -> openChatWith(friend));
                fBtn.setActiveTab(selectedChatFriend != null && selectedChatFriend.friendshipId().equals(friend.friendshipId()));
                this.addDrawableChild(fBtn);
                fy += 24;
            }

            int chatX = contentX + friendColW + 10;
            int chatW = contentW - friendColW - 10;
            if (selectedChatFriend != null && chatW > 90) {
                chatInputField = new TextFieldWidget(textRenderer, chatX, this.height - 34, chatW - 66, 20, Text.literal("Message"));
                chatInputField.setMaxLength(1000);
                chatInputField.setPlaceholder(Text.literal("Message " + selectedChatFriend.friendProfile().username() + "..."));
                this.addDrawableChild(chatInputField);
                this.addDrawableChild(new DarkButtonWidget(chatX + chatW - 62, this.height - 34, 62, 20, Text.literal("Send"), b -> sendChatMessage()));
            }
        } else if (activeSection == Section.PROFILE) {
            PlayerProfile self = FreeSocialClient.getInstance().getProfileService().getCachedSelf();
            bioInputField = new TextFieldWidget(textRenderer, contentX, 118, Math.min(320, contentW), 20, Text.literal("Bio"));
            bioInputField.setMaxLength(240);
            bioInputField.setText(self != null ? self.bio() : "");
            this.addDrawableChild(bioInputField);
            this.addDrawableChild(new DarkButtonWidget(contentX, 146, 120, 20, Text.literal("Save Bio"), b -> saveBio()));
        }

        if (!loading && friends.isEmpty() && pendingRequests.isEmpty()) refreshSocialData();
    }

    private void refreshSocialData() {
        loading = true;
        statusBanner = "Syncing with backend...";
        FreeSocialClient app = FreeSocialClient.getInstance();
        app.getProfileService().fetchOwnProfileAsync();
        app.getFriendsService().listFriendsAsync().thenAccept(fRes ->
                app.getFriendsService().listPendingRequestsAsync().thenAccept(rRes -> {
                    if (this.client != null) {
                        this.client.execute(() -> {
                            loading = false;
                            if (fRes.success()) this.friends = fRes.data();
                            if (rRes.success()) this.pendingRequests = rRes.data();
                            this.statusBanner = fRes.success() ? "Connected (" + friends.size() + " friends)" : fRes.errorMessage();
                            this.init();
                        });
                    }
                }));
    }

    private void runUserSearch() {
        if (searchField == null) return;
        statusBanner = "Searching...";
        FreeSocialClient.getInstance().getFriendsService().searchUsersAsync(searchField.getText()).thenAccept(res -> {
            if (this.client != null) {
                this.client.execute(() -> {
                    if (res.success()) { this.searchResults = res.data(); this.statusBanner = "Found " + searchResults.size() + " user(s)."; }
                    else this.statusBanner = res.errorMessage();
                    this.init();
                });
            }
        });
    }

    private void sendFriendRequest(String userId) {
        FreeSocialClient.getInstance().getFriendsService().sendFriendRequestAsync(userId).thenAccept(res -> {
            if (this.client != null) {
                this.client.execute(() -> { this.statusBanner = res.success() ? res.data() : res.errorMessage(); refreshSocialData(); });
            }
        });
    }

    private void acceptRequest(String requestId) {
        FreeSocialClient.getInstance().getFriendsService().acceptRequestAsync(requestId).thenAccept(res -> {
            if (this.client != null) {
                this.client.execute(() -> { this.statusBanner = res.success() ? "Friend request accepted." : res.errorMessage(); refreshSocialData(); });
            }
        });
    }

    private void declineRequest(String requestId) {
        FreeSocialClient.getInstance().getFriendsService().declineOrCancelRequestAsync(requestId).thenAccept(res -> {
            if (this.client != null) this.client.execute(this::refreshSocialData);
        });
    }

    private void removeFriend(String friendshipId) {
        FreeSocialClient.getInstance().getFriendsService().removeFriendAsync(friendshipId).thenAccept(res -> {
            if (this.client != null) this.client.execute(this::refreshSocialData);
        });
    }

    private void openChatWith(FriendEntry friend) {
        this.selectedChatFriend = friend;
        this.activeSection = Section.MESSAGES;
        this.activeMessages = List.of();
        this.init();
        FreeSocialClient.getInstance().getMessagingService().fetchConversationAsync(friend.friendProfile().id(), 40).thenAccept(res -> {
            if (this.client != null) {
                this.client.execute(() -> {
                    if (res.success()) this.activeMessages = res.data();
                    else this.statusBanner = res.errorMessage();
                });
            }
        });
    }

    private void sendChatMessage() {
        if (selectedChatFriend == null || chatInputField == null) return;
        String text = chatInputField.getText();
        chatInputField.setText("");
        FreeSocialClient.getInstance().getMessagingService().sendMessageAsync(selectedChatFriend.friendProfile().id(), text).thenAccept(res -> {
            if (this.client != null) {
                this.client.execute(() -> {
                    if (res.success()) openChatWith(selectedChatFriend);
                    else this.statusBanner = res.errorMessage();
                });
            }
        });
    }

    private void saveBio() {
        if (bioInputField == null) return;
        FreeSocialClient.getInstance().getProfileService().updateBioAsync(bioInputField.getText()).thenAccept(res -> {
            if (this.client != null) {
                this.client.execute(() -> {
                    this.statusBanner = res.success() ? "Bio updated." : res.errorMessage();
                    FreeSocialClient.getInstance().getProfileService().fetchOwnProfileAsync();
                });
            }
        });
    }

    private void signOut() {
        FreeSocialClient.getInstance().getAuthService().logoutAsync().thenRun(() -> {
            if (this.client != null) this.client.execute(() -> this.client.setScreen(new AuthScreen(parent)));
        });
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, 0xF00B0E14);
        context.fill(0, 0, this.width, 32, 0xFF111622);
        context.fill(0, 32, 134, this.height, 0xFF0E131D);
        context.drawTextWithShadow(textRenderer, "FREESOCIAL", 14, 12, 0xFF5B8CFF);
        context.drawTextWithShadow(textRenderer, statusBanner, 146, 12, 0xFF9CA3AF);
        super.render(context, mouseX, mouseY, delta);

        int contentX = 142;
        if (activeSection == Section.FRIENDS) renderFriendsSection(context, contentX);
        else if (activeSection == Section.MESSAGES) renderMessagesSection(context, contentX);
        else if (activeSection == Section.PROFILE) renderProfileSection(context, contentX);
        else context.drawTextWithShadow(textRenderer, activeSection.name() + " module ready.", contentX, 48, 0xFFD1D5DB);
    }

    private void renderFriendsSection(DrawContext context, int x) {
        int y = 78;
        for (PlayerProfile found : searchResults.stream().limit(3).toList()) {
            context.drawTextWithShadow(textRenderer, "[Search] " + found.username() + " (MC: " + found.minecraftUsername() + ")", x, y, 0xFF93C5FD);
            y += 22;
        }
        if (!searchResults.isEmpty()) y += 8;
        for (FriendRequestEntry req : pendingRequests.stream().limit(3).toList()) {
            String dir = req.incoming() ? "[Incoming Request] " : "[Sent Request] ";
            context.drawTextWithShadow(textRenderer, dir + req.otherUsername() + " (" + req.otherMinecraftUsername() + ")", x, y, 0xFFFBBF24);
            y += 22;
        }
        if (!pendingRequests.isEmpty()) y += 8;
        if (friends.isEmpty() && searchResults.isEmpty() && pendingRequests.isEmpty()) {
            context.drawTextWithShadow(textRenderer, "No friends yet. Search a FreeSocial username above.", x, y + 6, 0xFF9CA3AF);
            return;
        }
        for (FriendEntry f : friends.stream().limit(6).toList()) {
            PlayerProfile p = f.friendProfile();
            int dotColor = p.online() ? 0xFF34D399 : 0xFF6B7280;
            String state = p.online() ? ("Online — " + p.statusText()) : "Offline";
            context.drawTextWithShadow(textRenderer, "●", x, y, dotColor);
            context.drawTextWithShadow(textRenderer, p.username() + " [" + p.minecraftUsername() + "] • " + state, x + 12, y, 0xFFF3F4F6);
            y += 22;
        }
    }

    private void renderMessagesSection(DrawContext context, int x) {
        int chatX = x + 140;
        if (selectedChatFriend == null) {
            context.drawTextWithShadow(textRenderer, "Select a friend on the left to open direct messages.", chatX, 48, 0xFF9CA3AF);
            return;
        }
        String selfId = FreeSocialClient.getInstance().getAuthService().getCurrentSession().userId();
        int y = 44;
        for (DirectMessage msg : activeMessages.stream().skip(Math.max(0, activeMessages.size() - 12)).toList()) {
            boolean isSelf = msg.senderId().equals(selfId);
            String prefix = isSelf ? "You: " : (selectedChatFriend.friendProfile().username() + ": ");
            context.drawTextWithShadow(textRenderer, prefix + msg.content(), chatX, y, isSelf ? 0xFF93C5FD : 0xFFE5E7EB);
            y += 16;
        }
    }

    private void renderProfileSection(DrawContext context, int x) {
        PlayerProfile self = FreeSocialClient.getInstance().getProfileService().getCachedSelf();
        if (self == null) { context.drawTextWithShadow(textRenderer, "Loading profile...", x, 48, 0xFF9CA3AF); return; }
        context.drawTextWithShadow(textRenderer, "FreeSocial Username: " + self.username(), x, 46, 0xFFF9FAFB);
        context.drawTextWithShadow(textRenderer, "Minecraft Account: " + self.minecraftUsername() + " (" + self.minecraftUuid() + ")", x, 64, 0xFF9CA3AF);
        context.drawTextWithShadow(textRenderer, "Status: " + self.statusText(), x, 82, 0xFF34D399);
        context.drawTextWithShadow(textRenderer, "Biography:", x, 104, 0xFFD1D5DB);
    }
}
