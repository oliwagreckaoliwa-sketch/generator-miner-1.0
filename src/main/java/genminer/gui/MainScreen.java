package genminer.gui;

import genminer.generators.GenData;
import genminer.generators.GeneratorBot;
import genminer.generators.GeneratorModule;
import genminer.keybinds.KeybindManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Główne okno moda (G): sidebar z zakładkami i płynne animacje - ten sam design co AutoMiner Ultimate. */
public final class MainScreen extends Screen {
    private static int lastTab = 0;

    private static final String[] NAMES = {"Dashboard", "Zones", "Blocks", "Auto Repair", "Settings"};
    private static final int SIDEBAR_W = 108;

    private final GuiPanel[] panels = {
            new DashboardPanel(), new ZonesPanel(), new GeneratorsPanel(), new RepairPanel(), new SettingsPanel()};
    private final ItemStack[] icons = {
            new ItemStack(Items.COMPASS), new ItemStack(Items.MAP), new ItemStack(Items.IRON_PICKAXE),
            new ItemStack(Items.ANVIL), new ItemStack(Items.COMPARATOR)};
    private final Ui ui = new Ui();
    private int tab;

    public MainScreen() { this(lastTab); }

    public MainScreen(int tab) {
        super(Component.literal("Generator Miner"));
        this.tab = Math.max(0, Math.min(panels.length - 1, tab));
        lastTab = this.tab;
        ui.setAnim("open", 0f);
        ui.setAnim("tab", 1f);
    }

    private void switchTab(int i) {
        if (i == tab) return;
        tab = i;
        lastTab = i;
        ui.setAnim("tab", 0f);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ui.begin(ctx, font, mouseX, mouseY);
        float open = ui.anim("open", 1f, 9f);
        ctx.fill(0, 0, width, height, Draw.alpha(0xAA05060A, open));

        int pw = Math.min(width - 8, Math.max(380, Math.min(600, width - 24)));
        int ph = Math.min(height - 8, Math.max(220, Math.min(340, height - 24)));
        int px = (width - pw) / 2;
        int py = (height - ph) / 2 + Math.round((1f - open) * 12f);

        ui.alpha = open;
        Draw.card(ctx, px, py, pw, ph, 8, Draw.PANEL, open);
        ui.text("GENERATOR MINER", px + 14, py + 10, ui.accent);
        ui.text(NAMES[tab], px + 14 + font.width("GENERATOR MINER") + 10, py + 10, Draw.MUTED);

        String st = GeneratorBot.statusText();
        int col = statusColor();
        int pillW = font.width(st) + 24;
        int pillX = px + pw - pillW - 32;
        ui.rect(pillX, py + 7, pillW, 14, 7, Draw.alpha(col, 0.22f));
        ui.rect(pillX + 6, py + 12, 4, 4, 2, col);
        ui.text(st, pillX + 14, py + 10, col);
        ui.button("close", px + pw - 24, py + 6, 16, 16, "x", Ui.Style.GHOST, true, this::onClose);
        ui.rect(px + 8, py + 27, pw - 16, 1, 0, Draw.BORDER);

        int sx = px + 8;
        for (int i = 0; i < panels.length; i++) {
            int ry = py + 34 + i * 26;
            boolean act = i == tab;
            float hov = ui.anim("nav" + i, ui.hover(sx, ry, SIDEBAR_W, 22) ? 1f : 0f, 14f);
            ui.rect(sx, ry, SIDEBAR_W, 22, 5, act ? Draw.alpha(ui.accent, 0.22f) : Draw.alpha(Draw.CARD_HOVER, hov));
            if (act) ui.rect(sx, ry + 4, 3, 14, 1, ui.accent);
            ui.item(icons[i], sx + 8, ry + 3);
            ui.text(NAMES[i], sx + 30, ry + 7, act ? Draw.TEXT : Draw.MUTED);
            int idx = i;
            ui.hit(sx, ry, SIDEBAR_W, 22, () -> switchTab(idx));
        }

        float te = Draw.easeOut(ui.anim("tab", 1f, 7f));
        ui.alpha = open * te;
        int cx = px + 8 + SIDEBAR_W + 10;
        int cy = py + 34;
        int cw = pw - (8 + SIDEBAR_W + 10) - 10;
        int ch = ph - 34 - 10;
        int slide = Math.round((1f - te) * 16f);
        panels[tab].render(ui, cx + slide, cy, cw - slide, ch, minecraft);
        ui.alpha = 1f;
        GeneratorModule.notifications.render(ctx, font, width);
    }

    static int statusColor() {
        return switch (GeneratorBot.state()) {
            case OFF -> Draw.OFF;
            case AT_GEN -> Draw.WARN;
            default -> Draw.ON;
        };
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (click.button() == 0 && ui.click(click.x(), click.y())) return true;
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double deltaX, double deltaY) {
        if (ui.drag(click.x())) return true;
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        ui.release();
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (ui.scroll(mouseX, mouseY, verticalAmount)) return true;
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        if (ui.key(input.key())) return true;
        if (KeybindManager.openGui.matches(input)) {
            onClose();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharacterEvent input) {
        String value = input.codepointAsString();
        if (!value.isEmpty() && ui.charTyped(value.charAt(0))) return true;
        return super.charTyped(input);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void removed() { GenData.save(); }
}
