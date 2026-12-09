package com.freesocial.screens;

import com.freesocial.FreeSocialClient;
import com.freesocial.config.ModConfig;
import com.freesocial.widgets.DarkButtonWidget;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

public class AuthScreen extends Screen {
    private enum Mode { LOGIN, REGISTER, RECOVER, BACKEND_SETUP }

    private final Screen parent;
    private Mode mode = Mode.LOGIN;

    private TextFieldWidget emailField;
    private TextFieldWidget usernameField;
    private TextFieldWidget passwordField;
    private TextFieldWidget confirmPasswordField;
    private TextFieldWidget supabaseUrlField;
    private TextFieldWidget supabaseKeyField;

    private String feedbackMessage = "";
    private int feedbackColor = 0xFF9CA3AF;
    private boolean busy = false;

    public AuthScreen(Screen parent) {
        super(Text.literal("FreeSocial — Authentication"));
        this.parent = parent;
        if (!FreeSocialClient.getInstance().getModConfig().isConfigured()) {
            this.mode = Mode.BACKEND_SETUP;
        }
    }

    @Override
    protected void init() {
        this.clearChildren();
        int cardWidth = 300;
        int left = (this.width - cardWidth) / 2;
        int top = Math.max(36, (this.height - 250) / 2);

        int tabW = 72;
        this.addDrawableChild(createModeTab(left, top, tabW, "Login", Mode.LOGIN));
        this.addDrawableChild(createModeTab(left + 76, top, tabW, "Register", Mode.REGISTER));
        this.addDrawableChild(createModeTab(left + 152, top, tabW, "Recover", Mode.RECOVER));
        this.addDrawableChild(createModeTab(left + 228, top, tabW, "Backend", Mode.BACKEND_SETUP));

        int y = top + 34;

        if (mode == Mode.BACKEND_SETUP) {
            ModConfig cfg = FreeSocialClient.getInstance().getModConfig();
            supabaseUrlField = new TextFieldWidget(textRenderer, left, y, cardWidth, 20, Text.literal("Supabase URL"));
            supabaseUrlField.setMaxLength(200);
            supabaseUrlField.setPlaceholder(Text.literal("https://your-project.supabase.co"));
            supabaseUrlField.setText(cfg.getSupabaseUrl());
            this.addDrawableChild(supabaseUrlField);
            y += 28;

            supabaseKeyField = new TextFieldWidget(textRenderer, left, y, cardWidth, 20, Text.literal("Supabase Anon Key"));
            supabaseKeyField.setMaxLength(400);
            supabaseKeyField.setPlaceholder(Text.literal("Public anon key (eyJ...)"));
            supabaseKeyField.setText(cfg.getSupabaseAnonKey());
            this.addDrawableChild(supabaseKeyField);
            y += 32;

            this.addDrawableChild(new DarkButtonWidget(left, y, cardWidth, 22,
                    Text.literal("Save Backend Configuration"), b -> saveBackendConfig()));
        } else {
            emailField = new TextFieldWidget(textRenderer, left, y, cardWidth, 20, Text.literal("Email"));
            emailField.setMaxLength(120);
            emailField.setPlaceholder(Text.literal("Email address"));
            this.addDrawableChild(emailField);
            y += 26;

            if (mode == Mode.REGISTER) {
                usernameField = new TextFieldWidget(textRenderer, left, y, cardWidth, 20, Text.literal("Username"));
                usernameField.setMaxLength(20);
                usernameField.setPlaceholder(Text.literal("Unique FreeSocial username"));
                this.addDrawableChild(usernameField);
                y += 26;
            }

            if (mode == Mode.LOGIN || mode == Mode.REGISTER) {
                passwordField = new TextFieldWidget(textRenderer, left, y, cardWidth, 20, Text.literal("Password"));
                passwordField.setMaxLength(128);
                passwordField.setPlaceholder(Text.literal("Password (min 8 chars)"));
                this.addDrawableChild(passwordField);
                y += 26;
            }

            if (mode == Mode.REGISTER) {
                confirmPasswordField = new TextFieldWidget(textRenderer, left, y, cardWidth, 20, Text.literal("Confirm Password"));
                confirmPasswordField.setMaxLength(128);
                confirmPasswordField.setPlaceholder(Text.literal("Confirm password"));
                this.addDrawableChild(confirmPasswordField);
                y += 28;
            } else {
                y += 4;
            }

            String actionLabel = switch (mode) {
                case LOGIN -> "Sign In";
                case REGISTER -> "Create Account";
                case RECOVER -> "Send Recovery Email";
                default -> "Continue";
            };

            this.addDrawableChild(new DarkButtonWidget(left, y, cardWidth, 22,
                    Text.literal(actionLabel), b -> submitForm()));
            y += 26;

            if (mode == Mode.LOGIN) {
                this.addDrawableChild(new DarkButtonWidget(left, y, cardWidth, 20,
                        Text.literal("Resend Verification Email"), b -> resendVerification()));
            }
        }

        this.addDrawableChild(new DarkButtonWidget(12, this.height - 30, 80, 20,
                Text.literal("Back"), b -> { if (this.client != null) this.client.setScreen(parent); }));
    }

    private DarkButtonWidget createModeTab(int x, int y, int w, String label, Mode target) {
        DarkButtonWidget btn = new DarkButtonWidget(x, y, w, 20, Text.literal(label), b -> {
            this.mode = target;
            this.feedbackMessage = "";
            this.init();
        });
        btn.setActiveTab(this.mode == target);
        return btn;
    }

    private void saveBackendConfig() {
        String url = supabaseUrlField.getText();
        String key = supabaseKeyField.getText();
        if (!url.startsWith("https://") || key.isBlank()) {
            setFeedback("Enter a valid https:// Supabase URL and public anon key.", 0xFFF87171);
            return;
        }
        FreeSocialClient.getInstance().getModConfig().setSupabaseCredentials(url, key);
        setFeedback("Saved. Restart or switch to Login/Register.", 0xFF34D399);
        this.mode = Mode.LOGIN;
        this.init();
    }

    private void submitForm() {
        if (busy) return;
        FreeSocialClient app = FreeSocialClient.getInstance();
        String email = emailField != null ? emailField.getText() : "";

        if (mode == Mode.LOGIN) {
            busy = true;
            setFeedback("Signing in...", 0xFF60A5FA);
            app.getAuthService().loginAsync(email, passwordField.getText()).thenAccept(res -> {
                if (this.client != null) {
                    this.client.execute(() -> {
                        busy = false;
                        if (res.success()) {
                            app.getProfileService().syncMinecraftIdentityAsync();
                            this.client.setScreen(new FreeSocialMainScreen(parent));
                        } else setFeedback(res.errorMessage(), 0xFFF87171);
                    });
                }
            });
        } else if (mode == Mode.REGISTER) {
            busy = true;
            setFeedback("Creating account...", 0xFF60A5FA);
            app.getAuthService().registerAsync(email, usernameField.getText(), passwordField.getText(), confirmPasswordField.getText())
                    .thenAccept(res -> {
                        if (this.client != null) {
                            this.client.execute(() -> {
                                busy = false;
                                setFeedback(res.success() ? res.data() : res.errorMessage(), res.success() ? 0xFF34D399 : 0xFFF87171);
                            });
                        }
                    });
        } else if (mode == Mode.RECOVER) {
            busy = true;
            setFeedback("Requesting recovery email...", 0xFF60A5FA);
            app.getAuthService().requestPasswordResetAsync(email).thenAccept(res -> {
                if (this.client != null) {
                    this.client.execute(() -> {
                        busy = false;
                        setFeedback(res.success() ? res.data() : res.errorMessage(), res.success() ? 0xFF34D399 : 0xFFF87171);
                    });
                }
            });
        }
    }

    private void resendVerification() {
        if (busy || emailField == null) return;
        busy = true;
        setFeedback("Resending verification...", 0xFF60A5FA);
        FreeSocialClient.getInstance().getAuthService().resendVerificationAsync(emailField.getText()).thenAccept(res -> {
            if (this.client != null) {
                this.client.execute(() -> {
                    busy = false;
                    setFeedback(res.success() ? res.data() : res.errorMessage(), res.success() ? 0xFF34D399 : 0xFFF87171);
                });
            }
        });
    }

    private void setFeedback(String message, int color) {
        this.feedbackMessage = message == null ? "" : message;
        this.feedbackColor = color;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, 0xE60B0E14);
        int cardWidth = 324;
        int left = (this.width - cardWidth) / 2;
        int top = Math.max(22, (this.height - 270) / 2);

        context.fill(left, top, left + cardWidth, top + 245, 0xFF111622);
        context.drawCenteredTextWithShadow(textRenderer, "FREESOCIAL", this.width / 2, top - 14, 0xFF5B8CFF);
        super.render(context, mouseX, mouseY, delta);
        if (!feedbackMessage.isEmpty()) {
            context.drawCenteredTextWithShadow(textRenderer, feedbackMessage, this.width / 2, top + 225, feedbackColor);
        }
    }
}
