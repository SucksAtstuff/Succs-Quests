package net.succ.succsquests.client;

import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.succ.succsquests.SuccsQuests;
import net.succ.succsquests.client.ClientQuests.State;
import net.succ.succsquests.client.edit.ChapterEditScreen;
import net.succ.succsquests.client.edit.QuestEditScreen;
import net.succ.succsquests.client.ui.FlatButton;
import net.succ.succsquests.client.ui.FlatButton.Style;
import net.succ.succsquests.network.Payloads;
import net.succ.succsquests.quest.Chapter;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.Reward;
import net.succ.succsquests.quest.QuestText;
import net.succ.succsquests.quest.Task;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The quest book: chapters on the left, the chapter's quest map in the middle (drag to move,
 * scroll to zoom), and a details panel on the right for the selected quest.
 */
public class QuestBookScreen extends Screen {
    // Colors (ARGB)
    private static final int PANEL = 0xF0141518;
    private static final int SIDEBAR = 0xF0101114;
    private static final int EDGE = 0xFF2A2C31;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int MUTED = 0xFF9A9DA3;
    private static final int FAINT = 0xFF6B6E73;
    private static final int GOLD = 0xFFE8C468;
    private static final int GRID = 0x0CFFFFFF;

    private static final int SIDEBAR_W = 130;
    private static final int DETAIL_W = 220;
    private static final int PAD = 8;
    /** Pixels per grid unit at zoom 1. */
    private static final int UNIT = 30;
    /** Node size in pixels at zoom 1 and quest size 1. */
    private static final int NODE = 24;

    /** Remembered between openings. */
    private static String chapterId;
    @Nullable
    private static String selectedId;
    private static double zoom = 1;
    private static double panX, panY;
    private static String centeredChapter;

    @Nullable
    private final Screen parent;
    private final Runnable listener = () -> minecraft.execute(this::refresh);

    // Layout
    private int px, py, pw, ph, mapX, mapY, mapW, mapH;
    private boolean dragging;
    private double dragStartX, dragStartY;
    private boolean dragMoved;
    /** Edit mode: the quest being dragged to a new spot, and where it is now (grid units). */
    @Nullable
    private String movingId;
    private double moveX, moveY;
    @Nullable
    private ContextMenu menu;
    private int detailScroll;

    public QuestBookScreen(@Nullable Screen parent) {
        super(Component.literal("Quests"));
        this.parent = parent;
    }

    // ---------------------------------------------------------------- state helpers

    @Nullable
    private Chapter chapter() {
        var chapters = ClientQuests.book().chapters();
        if (chapters.isEmpty()) return null;
        return ClientQuests.book().chapter(chapterId).orElse(chapters.getFirst());
    }

    @Nullable
    private Quest selected() {
        if (selectedId == null) return null;
        Chapter chapter = chapter();
        Quest quest = ClientQuests.book().quest(selectedId).orElse(null);
        if (quest == null || chapter == null || !chapter.quests().contains(quest) || !ClientQuests.isVisible(quest)) return null;
        return quest;
    }

    private boolean detailOpen() {
        return selected() != null;
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void init() {
        ClientQuests.addListener(listener);
        px = PAD;
        py = PAD;
        pw = width - PAD * 2;
        ph = height - PAD * 2;
        mapX = px + SIDEBAR_W;
        mapY = py + 24;
        mapW = pw - SIDEBAR_W - (detailOpen() ? DETAIL_W : 0);
        mapH = ph - 24;

        addRenderableWidget(new FlatButton(px + pw - 18, py + 5, 14, 14, Component.literal("✕"), Style.TAB, b -> onClose()));
        // Top bar buttons, laid out from the right
        int[] rx = {px + pw - 22};
        java.util.function.BiFunction<Integer, FlatButton, FlatButton> top = (w, button) -> {
            rx[0] -= w + 4;
            button.setX(rx[0]);
            return addRenderableWidget(button);
        };
        if (ClientQuests.canEdit()) {
            boolean on = ClientQuests.editing();
            top.apply(80, new FlatButton(0, py + 4, 80, 16, Component.literal(on ? "Edit mode: On" : "Edit mode: Off"),
                    on ? Style.PRIMARY : Style.NORMAL, b -> {
                ClientQuests.setEditMode(!ClientQuests.editing());
                menu = null;
                rebuildWidgets();
            }).tooltip("Ops can edit the quest book here. Changes are saved to config/succsquests."));
        }
        if (ClientQuests.editing()) {
            top.apply(56, new FlatButton(0, py + 4, 56, 16, Component.literal("Settings"), Style.NORMAL,
                    b -> minecraft.setScreen(new net.succ.succsquests.client.edit.BookSettingsScreen(this)))
                    .tooltip("The book's title, progression mode, emergency items and other settings"));
            top.apply(52, new FlatButton(0, py + 4, 52, 16, Component.literal("Tables"), Style.NORMAL,
                    b -> minecraft.setScreen(new net.succ.succsquests.client.edit.RewardTablesScreen(this)))
                    .tooltip("Reward tables, for \"choose a reward\", random and loot rewards"));
        }
        long claimable = claimAllCount();
        if (claimable > 0) {
            top.apply(72, new FlatButton(0, py + 4, 72, 16, Component.literal("Claim all (" + claimable + ")"), Style.PRIMARY,
                    b -> PacketDistributor.sendToServer(new Payloads.ClaimAll()))
                    .tooltip("Claims every quest with rewards waiting (not ones where you choose a reward)"));
        }
        if (!ClientQuests.book().settings().emergencyItems().isEmpty()) {
            emergencyButton = top.apply(96, new FlatButton(0, py + 4, 96, 16, Component.literal(emergencyLabel()), Style.NORMAL,
                    b -> PacketDistributor.sendToServer(new Payloads.GetEmergencyItems()))
                    .tooltip("Stuck? Get " + ClientQuests.book().settings().emergencyItems().stream()
                            .map(st -> st.getCount() + "x " + st.getHoverName().getString()).collect(java.util.stream.Collectors.joining(", "))));
        } else {
            emergencyButton = null;
        }
        boolean auto = ClientQuests.autoPin();
        top.apply(70, new FlatButton(0, py + 4, 70, 16, Component.literal(auto ? "Auto-pin: On" : "Auto-pin: Off"), auto ? Style.PRIMARY : Style.NORMAL,
                b -> PacketDistributor.sendToServer(new Payloads.SetAutoPin(!ClientQuests.autoPin())))
                .tooltip("On: the on-screen tracker shows every quest you can work on, not just pinned ones"));

        // Chapter list, with group headings; scrolls when it doesn't fit
        List<Chapter> chapters = ClientQuests.book().chapters();
        Chapter current = chapter();
        int listTop = py + 28, listBottom = py + ph - 4;
        List<SidebarRow> rows = sidebarRows();
        int contentH = ClientQuests.editing() ? 24 : 0;
        for (SidebarRow row : rows) contentH += rowHeight(row) + 2;
        sidebarScroll = Mth.clamp(sidebarScroll, 0, Math.max(0, contentH - (listBottom - listTop)));
        int y = listTop - sidebarScroll;
        for (SidebarRow row : rows) {
            int rowH = rowHeight(row);
            if (y >= listTop && y + rowH <= listBottom) {
                if (row.chapter() != null) {
                    Chapter c = row.chapter();
                    addRenderableWidget(new ChapterButton(px + 4 + (row.indented() ? INDENT : 0), y, rowWidth(row), rowH, c,
                            c == current, b -> {
                        chapterId = c.id();
                        selectedId = null;
                        rebuildWidgets();
                    }).indented(row.indented()));
                } else {
                    String groupId = row.group().id();
                    boolean collapsed = COLLAPSED.contains(groupId);
                    addRenderableWidget(new GroupButton(px + 4, y, SIDEBAR_W - 8, rowH,
                            Component.literal((collapsed ? "▸ " : "▾ ")).append(QuestText.of(row.group().title().isEmpty() ? "Group" : row.group().title())),
                            b -> {
                        if (!COLLAPSED.remove(groupId)) COLLAPSED.add(groupId);
                        rebuildWidgets();
                    }));
                }
            }
            y += rowH + 2;
        }
        if (ClientQuests.editing() && y + 18 <= listBottom && y >= listTop) {
            addRenderableWidget(new FlatButton(px + 6, y + 2, SIDEBAR_W - 12, 18, Component.literal("+ New chapter"), Style.NORMAL,
                    b -> minecraft.setScreen(new ChapterEditScreen(this, null, chapters.size()))));
        }

        if (current != null && !current.id().equals(centeredChapter)) centerOn(current);
        initDetail();
    }

    /** How far chapters in a group sit in from their group heading. */
    private static final int INDENT = 10;

    private static int rowWidth(SidebarRow row) {
        return SIDEBAR_W - 8 - (row.indented() ? INDENT : 0);
    }

    /** Group headings are one line; chapter rows grow to fit their whole title. */
    private int rowHeight(SidebarRow row) {
        if (row.chapter() == null) return Math.max(16, font.split(QuestText.of(row.group().title()), SIDEBAR_W - 22).size() * 10 + 4);
        return Math.max(20, ChapterButton.titleLines(font, row.chapter(), rowWidth(row)).size() * 10 + 4);
    }

    /** A sidebar line: a chapter, or a group heading (chapter null). */
    private record SidebarRow(@Nullable Chapter chapter, @Nullable net.succ.succsquests.quest.ChapterGroup group, boolean indented) {}

    private static final java.util.Set<String> COLLAPSED = new java.util.HashSet<>();
    private static int sidebarScroll;

    private List<SidebarRow> sidebarRows() {
        List<SidebarRow> rows = new ArrayList<>();
        String lastGroup = "";
        for (Chapter c : ClientQuests.book().chapters()) {
            if (c.alwaysInvisible() && !ClientQuests.editing()) continue;
            var group = ClientQuests.book().group(c.group()).orElse(null);
            if (group != null && !group.id().equals(lastGroup)) rows.add(new SidebarRow(null, group, false));
            lastGroup = group == null ? "" : group.id();
            if (group == null || !COLLAPSED.contains(group.id())) rows.add(new SidebarRow(c, null, group != null));
        }
        return rows;
    }

    private void refresh() {
        pendingMove = null;
        if (minecraft.screen == this) rebuildWidgets();
    }

    @Override
    public void removed() {
        ClientQuests.removeListener(listener);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return ClientQuests.book().settings().pauseGame();
    }

    @Nullable
    private FlatButton emergencyButton;

    private static String emergencyLabel() {
        int left = ClientQuests.emergencySecondsLeft();
        return left <= 0 ? "Emergency items" : "Emergency: " + (left >= 60 ? left / 60 + "m " + left % 60 + "s" : left + "s");
    }

    @Override
    public void tick() {
        super.tick();
        if (emergencyButton != null) {
            emergencyButton.setMessage(Component.literal(emergencyLabel()));
            emergencyButton.enabled(ClientQuests.emergencySecondsLeft() <= 0);
        }
    }

    /** Snaps a grid position to the book's grid (grid_scale), like FTB Quests. */
    private static double snap(double v) {
        double step = ClientQuests.book().settings().gridScale();
        return Math.round(v / step) * step;
    }

    private void centerOn(Chapter chapter) {
        centeredChapter = chapter.id();
        var focus = ClientQuests.book().quest(chapter.autofocus());
        if (focus.isPresent() && chapter.quests().contains(focus.get())) {
            panX = -focus.get().x() * UNIT;
            panY = -focus.get().y() * UNIT;
            return;
        }
        double minX = 0, maxX = 0, minY = 0, maxY = 0;
        boolean first = true;
        for (Quest q : chapter.quests()) {
            if (first) {
                minX = maxX = q.x();
                minY = maxY = q.y();
                first = false;
            }
            minX = Math.min(minX, q.x());
            maxX = Math.max(maxX, q.x());
            minY = Math.min(minY, q.y());
            maxY = Math.max(maxY, q.y());
        }
        panX = -(minX + maxX) / 2 * UNIT;
        panY = -(minY + maxY) / 2 * UNIT;
    }

    // ---------------------------------------------------------------- map coordinates

    private double unit() {
        return UNIT * zoom;
    }

    private double screenX(double gridX) {
        return mapX + mapW / 2.0 + panX * zoom + gridX * unit();
    }

    private double screenY(double gridY) {
        return mapY + mapH / 2.0 + panY * zoom + gridY * unit();
    }

    /** A quest that was just moved: drawn at its new spot until the server's updated book arrives. */
    @Nullable
    private String pendingMove;
    private double pendingX, pendingY;

    private double qx(Quest q) {
        if (q.id().equals(movingId)) return screenX(moveX);
        if (q.id().equals(pendingMove)) return screenX(pendingX);
        return screenX(q.x());
    }

    private double qy(Quest q) {
        if (q.id().equals(movingId)) return screenY(moveY);
        if (q.id().equals(pendingMove)) return screenY(pendingY);
        return screenY(q.y());
    }

    private double nodeSize(Quest q) {
        return NODE * q.size() * zoom;
    }

    private boolean inMap(double mx, double my) {
        return mx >= mapX && mx < mapX + mapW && my >= mapY && my < mapY + mapH;
    }

    @Nullable
    private Quest questAt(double mx, double my) {
        Chapter chapter = chapter();
        if (chapter == null || !inMap(mx, my)) return null;
        for (Quest q : chapter.quests()) {
            if (!ClientQuests.isVisible(q)) continue;
            double half = nodeSize(q) / 2;
            if (Math.abs(mx - qx(q)) <= half && Math.abs(my - qy(q)) <= half) return q;
        }
        return null;
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (menu != null) {
            ContextMenu open = menu;
            menu = null;
            open.click(mx, my);
            return true;
        }
        if (ClientQuests.editing() && button == 1 && openEditMenu(mx, my)) return true;
        if (super.mouseClicked(mx, my, button)) return true;
        var clickedStyle = descriptionStyleAt(mx, my);
        if (button == 0 && clickedStyle != null && clickedStyle.getClickEvent() != null) {
            var click = clickedStyle.getClickEvent();
            if (click.getAction() == net.minecraft.network.chat.ClickEvent.Action.CHANGE_PAGE) openQuest(click.getValue());
            else handleComponentClicked(clickedStyle);
            return true;
        }
        ItemStack clickedItem = detailItemAt(mx, my);
        if (!clickedItem.isEmpty() && (button == 0 || button == 1)
                && net.succ.succsquests.compat.recipes.RecipeViewers.show(clickedItem, button == 1)) {
            return true;
        }
        if (button == 0 && inMap(mx, my)) {
            Quest q = questAt(mx, my);
            if (ClientQuests.editing() && q != null) {
                Quest sel = selected();
                if (hasShiftDown() && sel != null && sel != q) {
                    toggleDependency(q, sel);
                    return true;
                }
                // Start moving the quest (it's only moved if the mouse actually moves)
                movingId = q.id();
                moveX = q.x();
                moveY = q.y();
            } else if (ClientQuests.editing()) {
                var link = linkAt(mx, my);
                var img = link == null ? imageAt(mx, my) : null;
                if (link != null) {
                    movingLink = link.id();
                    moveX = link.x();
                    moveY = link.y();
                } else if (img != null) {
                    movingImage = img.id();
                    moveX = img.x();
                    moveY = img.y();
                }
            }
            dragging = true;
            dragMoved = false;
            dragStartX = mx;
            dragStartY = my;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging && button == 0) {
            if (Math.abs(mx - dragStartX) + Math.abs(my - dragStartY) > 3) dragMoved = true;
            if (movingId != null || movingLink != null || movingImage != null) {
                if (dragMoved) {
                    // Snap to half grid steps; hold Ctrl to place freely
                    double gx = (mx - screenX(0)) / unit(), gy = (my - screenY(0)) / unit();
                    moveX = hasControlDown() ? Math.round(gx * 100) / 100.0 : snap(gx);
                    moveY = hasControlDown() ? Math.round(gy * 100) / 100.0 : snap(gy);
                }
            } else {
                panX += dx / zoom;
                panY += dy / zoom;
            }
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging && button == 0) {
            dragging = false;
            String moved = movingId;
            movingId = null;
            String movedLink = movingLink, movedImage = movingImage;
            movingLink = null;
            movingImage = null;
            Chapter here = chapter();
            if (here != null && dragMoved && (movedLink != null || movedImage != null)) {
                var images = here.images().stream().map(im -> im.id().equals(movedImage) ? im.at(moveX, moveY) : im).toList();
                var links = here.links().stream().map(l -> l.id().equals(movedLink) ? l.at(moveX, moveY) : l).toList();
                sendExtras(here, images, links);
            }
            if (moved != null && dragMoved) {
                Quest q = ClientQuests.book().quest(moved).orElse(null);
                Chapter chapter = chapter();
                if (q != null && chapter != null && (q.x() != moveX || q.y() != moveY)) {
                    send(chapter, withPosition(q, moveX, moveY));
                    // Keep showing it at the new spot until the server's update arrives
                    pendingMove = moved;
                    pendingX = moveX;
                    pendingY = moveY;
                }
            }
            if (!dragMoved) {
                Quest q = questAt(mx, my);
                if (q == null) {
                    var link = linkAt(mx, my);
                    if (link != null) q = ClientQuests.book().quest(link.quest()).orElse(null);
                }
                if (q == null && !ClientQuests.editing()) {
                    var img = imageAt(mx, my);
                    if (img != null && !img.click().isEmpty()) {
                        clickImage(img.click());
                        return true;
                    }
                }
                String newSelection = q == null ? null : q.id();
                if (!java.util.Objects.equals(newSelection, selectedId)) {
                    selectedId = newSelection;
                    detailScroll = 0;
                    rebuildWidgets();
                }
            }
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    /** Edit mode: .png files dropped on the map are uploaded and placed where they were dropped. */
    @Override
    public void onFilesDrop(List<java.nio.file.Path> files) {
        Chapter chapter = chapter();
        if (!ClientQuests.editing() || chapter == null) {
            if (ClientQuests.canEdit()) ClientHooks.showToast("Turn on edit mode", "to add pictures by dropping them here", ItemStack.EMPTY);
            return;
        }
        var window = minecraft.getWindow();
        double mx = minecraft.mouseHandler.xpos() * width / window.getScreenWidth();
        double my = minecraft.mouseHandler.ypos() * height / window.getScreenHeight();
        double gx = snap((mx - screenX(0)) / unit()), gy = snap((my - screenY(0)) / unit());
        for (java.nio.file.Path file : files) {
            // Wayland sometimes drops clipboard text instead; an {image:...} code is placed as it is
            var code = java.util.regex.Pattern.compile("\\{image:(\\S+)(?:.*?width:(\\d+))?(?:.*?height:(\\d+))?").matcher(file.toString());
            if (code.find()) {
                String image = code.group(1).replace("}", "");
                double w = 3, h = 3;
                if (code.group(2) != null && code.group(3) != null) h = Math.max(0.5, 3.0 * Integer.parseInt(code.group(3)) / Math.max(1, Integer.parseInt(code.group(2))));
                Chapter now = ClientQuests.book().chapter(chapter.id()).orElse(chapter);
                sendExtras(now, append(now.images(), new net.succ.succsquests.quest.ChapterImage(net.succ.succsquests.quest.Ids.random(), image,
                        gx, gy, w, h, 0, -1, 255, 0xFFFFFF, "", false)), now.links());
                continue;
            }
            ClientUploads.upload(file, result -> minecraft.execute(() -> {
                if (!result.ok()) {
                    ClientHooks.showToast("Upload failed", result.message(), ItemStack.EMPTY);
                    return;
                }
                // 3 squares wide, keeping the picture's shape
                double w = 3, h = Math.max(0.5, 3.0 * result.height() / Math.max(1, result.width()));
                String image = SuccsQuests.MODID + ":uploaded/" + result.name();
                Chapter now = ClientQuests.book().chapter(chapter.id()).orElse(chapter);
                sendExtras(now, append(now.images(), new net.succ.succsquests.quest.ChapterImage(net.succ.succsquests.quest.Ids.random(), image,
                        gx, gy, w, h, 0, -1, 255, 0xFFFFFF, "", false)), now.links());
                minecraft.keyboardHandler.setClipboard("{image:" + image + " width:" + Math.min(200, result.width()) + " height:"
                        + Math.min(200, result.width()) * result.height() / Math.max(1, result.width()) + " align:center}");
                ClientHooks.showToast("Picture uploaded", "Placed on the map; description code copied", ItemStack.EMPTY);
            }));
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (ClientQuests.editing() && (key == 261 || key == 259) && selected() != null && !(getFocused() instanceof net.minecraft.client.gui.components.EditBox)) {
            confirmDelete(selected()); // Delete or Backspace
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= px && mx < px + SIDEBAR_W && my >= py + 28) {
            sidebarScroll = Math.max(0, sidebarScroll - (int) (sy * 22));
            rebuildWidgets();
            return true;
        }
        if (detailOpen() && mx >= mapX + mapW) {
            detailScroll = Math.max(0, detailScroll - (int) (sy * 16));
            rebuildWidgets();
            return true;
        }
        if (inMap(mx, my)) {
            // Zoom around the mouse: keep the grid point under it in place
            double gx = (mx - screenX(0)) / unit(), gy = (my - screenY(0)) / unit();
            zoom = Mth.clamp(zoom * (sy > 0 ? 1.15 : 1 / 1.15), 0.4, 2.5);
            panX += (mx - screenX(gx)) / zoom;
            panY += (my - screenY(gy)) / zoom;
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(px, py, px + pw, py + ph, PANEL);
        g.renderOutline(px, py, pw, ph, EDGE);
        g.fill(px, py, px + SIDEBAR_W, py + ph, SIDEBAR);
        g.fill(px + SIDEBAR_W, py, px + SIDEBAR_W + 1, py + ph, EDGE);
        g.fill(px + SIDEBAR_W, py + 23, px + pw, py + 24, EDGE);

        g.drawString(font, QuestText.of(ClientQuests.book().title()), px + 8, py + 9, GOLD);
        Chapter chapter = chapter();
        if (chapter != null) {
            g.drawString(font, QuestText.of(chapter.title()), mapX + 8, py + 8, TEXT);
            var required = chapter.quests().stream().filter(q -> !q.options().optional()).toList();
            long done = required.stream().filter(ClientQuests::isComplete).count();
            String count = done + "/" + required.size() + " complete";
            String team = ClientQuests.progress().teamName();
            g.drawString(font, count + (team.isEmpty() ? "" : "  ·  " + team), mapX + 16 + font.width(QuestText.of(chapter.title())), py + 8, MUTED);
        }
        if (ClientQuests.editing()) {
            String hint = "Right-click: options  ·  Drag: move (Ctrl: no snap)  ·  Shift+click: needs selected quest  ·  Del: delete";
            int hy = py + ph - 12;
            g.fill(mapX + 1, hy - 3, mapX + mapW, py + ph - 1, 0xC0101114);
            g.drawString(font, font.plainSubstrByWidth(hint, mapW - 12), mapX + 6, hy, 0xFFE8C468, false);
        }

        renderMap(g, mouseX, mouseY);
        if (detailOpen()) renderDetail(g, selected());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        Quest hovered = dragging && dragMoved ? null : questAt(mouseX, mouseY);
        if (hovered != null) {
            List<Component> lines = new ArrayList<>();
            lines.add(QuestText.of(hovered.displayTitle()));
            lines.add(Component.literal(stateText(ClientQuests.state(hovered))).withStyle(ChatFormatting.GRAY));
            if (ClientQuests.editing()) lines.add(Component.literal("id: " + hovered.id()).withStyle(ChatFormatting.DARK_GRAY));
            if (menu == null) g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
        Reward hoveredReward = menu == null ? rewardAt(mouseX, mouseY) : null;
        if (hoveredReward instanceof Reward.TableReward t) {
            var table = ClientQuests.book().table(t.table()).orElse(null);
            if (table != null) {
                List<Component> tip = new ArrayList<>();
                tip.add(QuestText.of(table.displayTitle()).copy().withStyle(ChatFormatting.GOLD));
                float total = (float) table.entries().stream().mapToDouble(e -> Math.max(0, e.weight())).sum();
                for (var e : table.entries()) {
                    var line = e.reward().title().copy();
                    if (t.kind() != Reward.TableReward.Kind.ALL && t.kind() != Reward.TableReward.Kind.CHOICE && total > 0) {
                        line.append(Component.literal(String.format(" %.0f%%", 100 * Math.max(0, e.weight()) / total)).withStyle(ChatFormatting.DARK_GRAY));
                    }
                    tip.add(line);
                    if (tip.size() > 16) {
                        tip.add(Component.literal("...").withStyle(ChatFormatting.DARK_GRAY));
                        break;
                    }
                }
                if (t.kind() == Reward.TableReward.Kind.LOOT) tip.add(Component.literal(table.lootSize() + " picks").withStyle(ChatFormatting.GRAY));
                g.renderComponentTooltip(font, tip, mouseX, mouseY);
            }
        }
        var hoveredStyle = menu == null ? descriptionStyleAt(mouseX, mouseY) : null;
        if (hoveredStyle != null && hoveredStyle.getHoverEvent() != null) g.renderComponentHoverEffect(font, hoveredStyle, mouseX, mouseY);
        ItemStack hoveredItem = menu == null ? detailItemAt(mouseX, mouseY) : ItemStack.EMPTY;
        if (!hoveredItem.isEmpty()) {
            List<Component> tip = new ArrayList<>(getTooltipFromItem(minecraft, hoveredItem));
            if (net.succ.succsquests.compat.recipes.RecipeViewers.available()) {
                tip.add(Component.literal("Click: recipes  ·  Right-click: uses").withStyle(ChatFormatting.DARK_GRAY));
            }
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
        }
        if (menu != null) menu.render(g, mouseX, mouseY);
    }

    private void renderMap(GuiGraphics g, int mouseX, int mouseY) {
        Chapter chapter = chapter();
        g.enableScissor(mapX, mapY, mapX + mapW, mapY + mapH);
        // Grid dots
        double u = unit();
        double ox = screenX(0) % u, oy = screenY(0) % u;
        for (double x = mapX + (ox - mapX % u + u) % u; x < mapX + mapW; x += u) {
            for (double y = mapY + (oy - mapY % u + u) % u; y < mapY + mapH; y += u) {
                g.fill((int) x, (int) y, (int) x + 1, (int) y + 1, GRID);
            }
        }
        if (chapter == null) {
            g.drawCenteredString(font, "This quest book is empty.", mapX + mapW / 2, mapY + mapH / 2 - 4, MUTED);
            g.disableScissor();
            return;
        }
        if (chapter.quests().isEmpty()) {
            g.drawCenteredString(font, "No quests in this chapter yet.", mapX + mapW / 2, mapY + mapH / 2 - 4, MUTED);
        }

        // Pictures behind everything (order below 0), then lines, then the rest of the pictures, then quests
        drawImages(g, chapter, true);

        // Dependency lines, under the nodes, with an arrow toward the quest each one unlocks. With a
        // quest selected, the lines to what it needs (blue) and what it unlocks (orange) stand out
        // and the rest fade.
        Quest sel = selectedId == null ? null : chapter.quests().stream().filter(q -> q.id().equals(selectedId)).findFirst().orElse(null);
        java.util.Set<String> needs = new java.util.HashSet<>(), unlocks = new java.util.HashSet<>();
        List<double[]> highlighted = new ArrayList<>();
        for (Quest q : chapter.quests()) {
            if (!ClientQuests.isVisible(q)) continue;
            if (q.options().hideDependencyLines() && !ClientQuests.editing()) continue;
            for (String depId : q.dependencies()) {
                Quest dep = ClientQuests.book().quest(depId).or(() -> ClientQuests.book().questOfTask(depId)).orElse(null);
                if (dep == null || !chapter.quests().contains(dep) || !ClientQuests.isVisible(dep)) continue;
                if (dep.options().hideDependentLines() && !ClientQuests.editing()) continue;
                int color = ClientQuests.isDependencyMet(depId) ? (ClientQuests.isComplete(q) ? 0xFF4CD964 : 0xFFE0E0E0) : 0xFF4A4C52;
                if (sel != null && q == sel) {
                    needs.add(dep.id());
                    highlighted.add(new double[]{qx(dep), qy(dep), qx(q), qy(q), NEEDS_COLOR});
                    continue;
                }
                if (sel != null && dep == sel) {
                    unlocks.add(q.id());
                    highlighted.add(new double[]{qx(dep), qy(dep), qx(q), qy(q), UNLOCKS_COLOR});
                    continue;
                }
                if (sel != null) color = (color & 0x00FFFFFF) | 0x55000000;
                dependencyLine(g, qx(dep), qy(dep), qx(q), qy(q), Math.max(1.5, 2.5 * zoom), color, nodeSize(q));
            }
        }
        for (double[] l : highlighted) {
            dependencyLine(g, l[0], l[1], l[2], l[3], Math.max(2, 3.5 * zoom), (int) (long) l[4], nodeSize(sel));
        }

        drawImages(g, chapter, false);

        // Quests, then links to quests in other chapters
        for (Quest q : chapter.quests()) {
            if (!ClientQuests.isVisible(q)) continue;
            if (needs.contains(q.id())) drawShape(g, q.shape(), qx(q), qy(q), nodeSize(q) * 1.3, NEEDS_COLOR & 0xFFFFFF, 0.85F);
            else if (unlocks.contains(q.id())) drawShape(g, q.shape(), qx(q), qy(q), nodeSize(q) * 1.3, UNLOCKS_COLOR & 0xFFFFFF, 0.85F);
            drawNode(g, q, qx(q), qy(q), nodeSize(q), q.shape(), q.id().equals(selectedId), false);
        }
        for (var link : chapter.links()) {
            Quest q = ClientQuests.book().quest(link.quest()).orElse(null);
            if (q == null || !ClientQuests.isVisible(q)) continue;
            double size = NODE * link.size() * zoom;
            drawNode(g, q, linkX(link), linkY(link), size, link.shape().orElse(q.shape()), q.id().equals(selectedId), true);
        }
        g.disableScissor();
    }

    /** One quest on the map: shape colored by state, icon, badges. Links get a small arrow. */
    private void drawNode(GuiGraphics g, Quest q, double cx, double cy, double size, Quest.Shape shape, boolean selected, boolean link) {
        State state = ClientQuests.state(q);
        if (state == State.CLAIMABLE) {
            // Soft pulsing glow behind quests with rewards waiting
            float pulse = 0.5F + 0.5F * Mth.sin(System.currentTimeMillis() / 250F);
            drawShape(g, shape, cx, cy, size * (1.25 + 0.1 * pulse), 0xE8C468, 0.35F + 0.25F * pulse);
        }
        if (selected) drawShape(g, shape, cx, cy, size * 1.25, 0xFFFFFF, 0.6F);
        drawShape(g, shape, cx, cy, size, stateColor(state), 1F);
        // Icon
        ItemStack icon = q.icon();
        float iconScale = (float) (size * 0.62 * q.options().iconScale() / 16);
        g.pose().pushPose();
        g.pose().translate(cx - 8 * iconScale, cy - 8 * iconScale, 0);
        g.pose().scale(iconScale, iconScale, 1);
        if (state == State.LOCKED) g.setColor(0.45F, 0.45F, 0.45F, 1F);
        g.renderFakeItem(icon, 0, 0);
        g.setColor(1F, 1F, 1F, 1F);
        g.pose().popPose();
        if (state == State.DONE || state == State.CLAIMABLE) {
            // Small badge in the corner
            int bx = (int) (cx + size / 2 - 7), by = (int) (cy - size / 2 - 1);
            g.fill(bx, by, bx + 8, by + 8, state == State.DONE ? 0xFF2F8F45 : 0xFFB8892A);
            g.drawString(font, state == State.DONE ? "✔" : "!", bx + (state == State.DONE ? 1 : 3), by, TEXT, false);
        } else if (state == State.LOCKED && !q.options().hideLockIcon() && ClientQuests.book().settings().showLockIcons()) {
            int ls = Math.max(6, (int) (size * 0.32));
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.blit(LOCK, (int) (cx + size / 2 - ls + 1), (int) (cy + size / 2 - ls + 1), ls, ls, 0, 0, 64, 64, 64, 64);
        }
        if (link) g.drawString(font, "↗", (int) (cx - size / 2), (int) (cy - size / 2 - 2), 0xFFB0C4FF, true);
    }

    private static final ResourceLocation LOCK = SuccsQuests.id("textures/gui/lock.png");
    private static final java.util.Map<Quest.Shape, ResourceLocation> SHAPES = new java.util.EnumMap<>(Quest.Shape.class);

    static {
        for (Quest.Shape shape : Quest.Shape.values()) SHAPES.put(shape, SuccsQuests.id("textures/gui/" + shape.key() + ".png"));
    }

    private static void drawShape(GuiGraphics g, Quest.Shape shape, double cx, double cy, double size, int rgb, float alpha) {
        if (shape == Quest.Shape.NONE) return;
        int s = Math.max(4, (int) Math.round(size));
        int x = (int) Math.round(cx - s / 2.0), y = (int) Math.round(cy - s / 2.0);
        g.setColor(((rgb >> 16) & 255) / 255F, ((rgb >> 8) & 255) / 255F, (rgb & 255) / 255F, alpha);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(SHAPES.get(shape), x, y, s, s, 0, 0, 64, 64, 64, 64);
        g.setColor(1F, 1F, 1F, 1F);
    }

    // ---------------------------------------------------------------- chapter pictures and links

    /** The picture being dragged in edit mode, and where it is now (grid units). */
    @Nullable
    private String movingImage, movingLink;

    private double imageX(net.succ.succsquests.quest.ChapterImage img) {
        return screenX(img.id().equals(movingImage) ? moveX : img.x());
    }

    private double imageY(net.succ.succsquests.quest.ChapterImage img) {
        return screenY(img.id().equals(movingImage) ? moveY : img.y());
    }

    private double linkX(net.succ.succsquests.quest.QuestLink link) {
        return screenX(link.id().equals(movingLink) ? moveX : link.x());
    }

    private double linkY(net.succ.succsquests.quest.QuestLink link) {
        return screenY(link.id().equals(movingLink) ? moveY : link.y());
    }

    private void drawImages(GuiGraphics g, Chapter chapter, boolean behind) {
        List<net.succ.succsquests.quest.ChapterImage> images = new ArrayList<>(chapter.images());
        images.sort(java.util.Comparator.comparingInt(net.succ.succsquests.quest.ChapterImage::order));
        for (var img : images) {
            if ((img.order() < 0) != behind || (img.dev() && !ClientQuests.editing())) continue;
            ResourceLocation tex = ClientImages.resolve(img.image());
            double w = img.width() * unit(), h = img.height() * unit();
            g.pose().pushPose();
            g.pose().translate(imageX(img), imageY(img), 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees((float) img.rotation()));
            if (tex != null && ClientImages.available(tex)) {
                int c = img.color();
                g.setColor(((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F, Mth.clamp(img.alpha(), 0, 255) / 255F);
                com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                g.blit(tex, (int) (-w / 2), (int) (-h / 2), (int) w, (int) h, 0, 0, 16, 16, 16, 16);
                g.setColor(1F, 1F, 1F, 1F);
            } else if (ClientQuests.editing()) {
                g.fill((int) (-w / 2), (int) (-h / 2), (int) (w / 2), (int) (h / 2), 0x30FFFFFF);
            }
            g.pose().popPose();
        }
    }

    /** The top-most picture under the mouse (ignoring rotation). */
    @Nullable
    private net.succ.succsquests.quest.ChapterImage imageAt(double mx, double my) {
        Chapter chapter = chapter();
        if (chapter == null || !inMap(mx, my)) return null;
        net.succ.succsquests.quest.ChapterImage found = null;
        for (var img : chapter.images()) {
            if (img.dev() && !ClientQuests.editing()) continue;
            double w = img.width() * unit() / 2, h = img.height() * unit() / 2;
            if (Math.abs(mx - imageX(img)) <= w && Math.abs(my - imageY(img)) <= h && (found == null || img.order() >= found.order())) found = img;
        }
        return found;
    }

    @Nullable
    private net.succ.succsquests.quest.QuestLink linkAt(double mx, double my) {
        Chapter chapter = chapter();
        if (chapter == null || !inMap(mx, my)) return null;
        for (var link : chapter.links()) {
            double half = NODE * link.size() * zoom / 2;
            if (Math.abs(mx - linkX(link)) <= half && Math.abs(my - linkY(link)) <= half) return link;
        }
        return null;
    }

    /** Lines to what the selected quest needs, and to what it unlocks. */
    private static final int NEEDS_COLOR = 0xFF5AA9FF, UNLOCKS_COLOR = 0xFFFFA040;

    /**
     * A dependency line from the quest that's needed to the one it unlocks, with an arrowhead
     * between them pointing toward the unlocked quest.
     */
    private static void dependencyLine(GuiGraphics g, double x1, double y1, double x2, double y2, double width, int color, double toSize) {
        line(g, x1, y1, x2, y2, width, color);
        double dx = x2 - x1, dy = y2 - y1;
        double length = Math.sqrt(dx * dx + dy * dy);
        if (length < toSize * 1.5) return; // too short to fit an arrow between the quests
        // Halfway along the part of the line that isn't under a quest
        double t = 0.5 + (toSize * 0.5 - toSize * 0.25) / length * 0.5;
        int size = (int) Math.max(5, Math.round(width * 2.6));
        g.pose().pushPose();
        g.pose().translate(x1 + dx * t, y1 + dy * t, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        // A filled triangle pointing along +x, one column at a time
        for (int c = 0; c < size; c++) {
            int half = (int) Math.round((size - c) * 0.6);
            g.fill(c - size / 2, -half, c - size / 2 + 1, half + 1, color);
        }
        g.pose().popPose();
    }

    /** A thick line from (x1, y1) to (x2, y2): a rotated rectangle. */
    private static void line(GuiGraphics g, double x1, double y1, double x2, double y2, double width, int color) {
        double dx = x2 - x1, dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        g.pose().pushPose();
        g.pose().translate(x1, y1, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        int half = Math.max(1, (int) Math.round(width / 2));
        g.fill(0, -half, Math.round(length), half, color);
        g.pose().popPose();
    }

    private static int stateColor(State state) {
        return switch (state) {
            case LOCKED -> 0x55585E;
            case AVAILABLE -> 0xD8DADF;
            case IN_PROGRESS -> 0x6CB4FF;
            case CLAIMABLE -> 0xE8C468;
            case DONE -> 0x4CD964;
        };
    }

    private static String stateText(State state) {
        return switch (state) {
            case LOCKED -> "Locked: finish the quests before it first";
            case AVAILABLE -> "Available";
            case IN_PROGRESS -> "In progress";
            case CLAIMABLE -> "Complete! Rewards waiting";
            case DONE -> "Complete";
        };
    }

    // ---------------------------------------------------------------- details panel

    private int detailX() {
        return mapX + mapW;
    }

    /** Lays out the panel's content: the same positions are used for drawing and for its buttons. */
    private record DetailLayout(int titleY, List<FormattedCharSequence> titleLines, List<DescLine> description,
                                int descY, int tasksY, List<Row> tasks, int rewardsY, List<Row> rewards, int claimY, int bottom) {}

    /** One line of a description: text, a picture ({image:...}), or a page break ({@pagebreak}). */
    private record DescLine(@Nullable FormattedCharSequence text, @Nullable ResourceLocation image, int w, int h, int align, int height) {
        static DescLine text(FormattedCharSequence t) {
            return new DescLine(t, null, 0, 0, 0, 10);
        }
    }

    /** FTB Quests' picture syntax: {image:ftb:textures/quests/x.png width:100 height:100 align:center} */
    private static final java.util.regex.Pattern IMAGE = java.util.regex.Pattern.compile("\\{image:([^ }]+)([^}]*)}");
    private static final java.util.regex.Pattern IMAGE_ATTR = java.util.regex.Pattern.compile("(width|height|align):([^ }]+)");

    private List<DescLine> description(Quest quest, int w) {
        List<DescLine> out = new ArrayList<>();
        if (!quest.subtitle().isBlank()) {
            font.split(QuestText.of("&7&o" + quest.subtitle()), w).forEach(t -> out.add(DescLine.text(t)));
            if (!quest.description().isEmpty()) out.add(DescLine.text(FormattedCharSequence.EMPTY));
        }
        for (String line : quest.description()) {
            String t = line.trim();
            if (t.equals("{@pagebreak}")) {
                out.add(new DescLine(null, null, 0, 0, 0, 9));
                continue;
            }
            java.util.regex.Matcher m = IMAGE.matcher(t);
            if (m.matches()) {
                // Short paths (minecraft:item/emerald) mean a texture: textures/item/emerald.png
                ResourceLocation rl = ClientImages.resolve(m.group(1));
                int iw = 100, ih = 100, align = 1;
                java.util.regex.Matcher a = IMAGE_ATTR.matcher(m.group(2));
                while (a.find()) {
                    try {
                        switch (a.group(1)) {
                            case "width" -> iw = (int) Double.parseDouble(a.group(2));
                            case "height" -> ih = (int) Double.parseDouble(a.group(2));
                            default -> align = a.group(2).equals("left") ? 0 : a.group(2).equals("right") ? 2 : 1;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (iw > w) { // shrink to fit, keeping the shape
                    ih = Math.max(1, ih * w / iw);
                    iw = w;
                }
                if (rl != null) {
                    out.add(new DescLine(null, rl, iw, ih, align, ih + 4));
                    continue;
                }
            }
            if (t.isEmpty()) out.add(DescLine.text(FormattedCharSequence.EMPTY));
            else font.split(QuestText.of(line), w).forEach(l -> out.add(DescLine.text(l)));
        }
        return out;
    }

    /** The text style under the mouse in the description, for hover text and clicks. */
    @Nullable
    private net.minecraft.network.chat.Style descriptionStyleAt(double mx, double my) {
        Quest quest = selected();
        if (quest == null || mx < detailX() + 10 || my < mapY || my >= mapY + mapH) return null;
        DetailLayout l = layout(quest);
        int y = l.descY();
        for (DescLine line : l.description()) {
            if (line.text() != null && my >= y && my < y + line.height()) {
                return font.getSplitter().componentStyleAtWidth(line.text(), (int) (mx - (detailX() + 10)));
            }
            y += line.height();
        }
        return null;
    }

    /** Opens a quest, switching chapter if needed (FTB's change_page links). */
    private void openQuest(String id) {
        Quest q = ClientQuests.book().quest(id).or(() -> ClientQuests.book().questOfTask(id)).orElse(null);
        if (q == null) return;
        ClientQuests.book().chapterOf(q.id()).ifPresent(c -> {
            chapterId = c.id();
            centeredChapter = c.id();
        });
        selectedId = q.id();
        panX = -q.x() * UNIT;
        panY = -q.y() * UNIT;
        detailScroll = 0;
        rebuildWidgets();
    }

    /** A task or reward row: where it starts, its wrapped name, its height, and the button it has (if any). */
    private record Row(int y, List<FormattedCharSequence> lines, int height, @Nullable String button) {}

    private static final int BUTTON_W = 50;

    /** Tasks shown in the panel: none while details are hidden ("hide details until startable"). */
    private static List<Task> shownTasks(Quest quest) {
        return ClientQuests.detailsHidden(quest) ? List.of() : quest.tasks();
    }

    private static List<Reward> shownRewards(Quest quest) {
        return ClientQuests.detailsHidden(quest) ? List.of() : ClientQuests.shownRewards(quest);
    }

    /** A reward's name, with "(given automatically)" / "(team)" notes. */
    private static Component rewardTitle(Quest quest, Reward reward) {
        var title = reward.title().copy();
        if (reward instanceof Reward.TableReward t) {
            ClientQuests.book().table(t.table()).ifPresent(table -> title.append(Component.literal(": ").append(QuestText.of(table.displayTitle()))));
        }
        if (ClientQuests.isAutomatic(quest, reward)) title.append(Component.literal(" (automatic)").withStyle(ChatFormatting.DARK_GRAY));
        if (quest.options().teamRewards().contains(reward.id())) title.append(Component.literal(" (team)").withStyle(ChatFormatting.DARK_GRAY));
        return title;
    }

    /** The button a task shows, if it needs one right now. */
    @Nullable
    private static String taskButton(Quest quest, Task task) {
        if (!ClientQuests.canProgress(quest) || ClientQuests.isComplete(quest) || ClientQuests.progress(task) >= task.target()) return null;
        return switch (task) {
            case Task.CheckmarkTask c -> "Done";
            case Task.UnknownTask u -> "Done";
            case Task.ItemTask it when it.consume() && !it.onlyFromCrafting() -> "Submit";
            default -> null;
        };
    }

    /** Text shown at the right of a task row instead of a button, like "3/16". */
    @Nullable
    private static String taskCount(Task task, boolean hasButton) {
        if (hasButton || task.target() <= 1) return null;
        if (task instanceof Task.EnergyTask) {
            return Task.formatEnergy(ClientQuests.progress(task)).replace(" FE", "") + "/" + Task.formatEnergy(task.target());
        }
        return ClientQuests.progress(task) + "/" + task.target();
    }

    private DetailLayout layout(Quest quest) {
        int x = detailX() + 10, w = DETAIL_W - 20;
        int y = mapY + 22 - detailScroll;
        List<FormattedCharSequence> titleLines = font.split(QuestText.of(quest.displayTitle()), w - 24);
        int titleY = y;
        y += Math.max(20, titleLines.size() * 10 + 4) + 4;
        List<DescLine> desc = ClientQuests.textHidden(quest)
                ? List.of(DescLine.text(Component.literal("???").withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText()))
                : description(quest, w);
        int descY = y;
        for (DescLine d : desc) y += d.height();
        y += desc.isEmpty() ? 0 : 8;
        int tasksY = y;
        y += 14;
        List<Row> tasks = new ArrayList<>();
        for (Task task : shownTasks(quest)) {
            String button = taskButton(quest, task);
            String count = taskCount(task, button != null);
            int textW = w - 22 - (button != null ? BUTTON_W + 6 : count != null ? font.width(count) + 6 : 0);
            Component name = quest.options().optionalTasks().contains(task.id())
                    ? task.title().copy().append(Component.literal(" (optional)").withStyle(ChatFormatting.DARK_GRAY)) : task.title();
            List<FormattedCharSequence> lines = font.split(name, Math.max(40, textW));
            int height = Math.max(26, lines.size() * 10 + 12);
            tasks.add(new Row(y, lines, height, button));
            y += height + 4;
        }
        y += 6;
        int rewardsY = y;
        List<Row> rewards = new ArrayList<>();
        if (!shownRewards(quest).isEmpty()) {
            y += 14;
            for (Reward reward : shownRewards(quest)) {
                List<FormattedCharSequence> lines = font.split(rewardTitle(quest, reward), w - 22);
                int height = Math.max(20, lines.size() * 10 + 6);
                rewards.add(new Row(y, lines, height, null));
                y += height;
            }
            y += 6;
        }
        int claimY = y;
        y += 26;
        return new DetailLayout(titleY, titleLines, desc, descY, tasksY, tasks, rewardsY, rewards, claimY, y);
    }

    private void initDetail() {
        Quest quest = selected();
        if (quest == null) return;
        int x = detailX(), w = DETAIL_W;
        addRenderableWidget(new FlatButton(x + w - 18, mapY + 4, 14, 14, Component.literal("✕"), Style.TAB, b -> {
            selectedId = null;
            rebuildWidgets();
        }));
        if (ClientQuests.editing()) {
            Chapter chapter = chapter();
            addRenderableWidget(new FlatButton(x + w - 18 - 46, mapY + 4, 42, 14, Component.literal("Edit"), Style.NORMAL,
                    b -> minecraft.setScreen(new QuestEditScreen(this, chapter.id(), quest))));
            addRenderableWidget(new FlatButton(x + w - 18 - 46 - 46, mapY + 4, 42, 14, Component.literal("Delete"), Style.DANGER,
                    b -> confirmDelete(quest)));
        }
        boolean pinned = ClientQuests.isPinned(quest);
        addRenderableWidget(new FlatButton(x + 6, mapY + 4, 46, 14, Component.literal(pinned ? "Unpin" : "Pin"), pinned ? Style.PRIMARY : Style.NORMAL,
                b -> PacketDistributor.sendToServer(new Payloads.SetPinned(quest.id(), !ClientQuests.isPinned(quest))))
                .tooltip("Pinned quests show on your screen while you play (toggle the tracker with a key in Controls)"));
        DetailLayout l = layout(quest);
        for (int i = 0; i < shownTasks(quest).size(); i++) {
            Task task = shownTasks(quest).get(i);
            Row row = l.tasks().get(i);
            if (row.button() == null || !visibleInDetail(row.y() + 3, 16)) continue;
            addRenderableWidget(new FlatButton(x + w - 10 - BUTTON_W, row.y() + 3, BUTTON_W, 16, Component.literal(row.button()),
                    Style.PRIMARY, b -> PacketDistributor.sendToServer(new Payloads.TaskAction(task.id()))));
        }
        if (!net.succ.succsquests.quest.QuestLogic.manualRewards(ClientQuests.book(), quest).isEmpty() && visibleInDetail(l.claimY(), 20)) {
            State state = ClientQuests.state(quest);
            String text = state == State.CLAIMABLE ? "Claim rewards" : state == State.DONE ? "Claimed" : "Complete the quest to claim";
            addRenderableWidget(new FlatButton(x + 10, l.claimY(), w - 20, 20, Component.literal(text), Style.PRIMARY, b -> claim(quest))
                    .enabled(state == State.CLAIMABLE));
        }
    }

    /** The reward row under the mouse in the details panel. */
    @Nullable
    private Reward rewardAt(double mx, double my) {
        Quest quest = selected();
        if (quest == null || mx < detailX() + 6 || mx >= detailX() + DETAIL_W - 6 || my < mapY || my >= mapY + mapH) return null;
        DetailLayout l = layout(quest);
        List<Reward> shown = shownRewards(quest);
        for (int i = 0; i < shown.size() && i < l.rewards().size(); i++) {
            Row row = l.rewards().get(i);
            if (my >= row.y() && my < row.y() + row.height()) return shown.get(i);
        }
        return null;
    }

    /** The item of the task or reward row under the mouse in the details panel, for tooltips and recipes. */
    private ItemStack detailItemAt(double mx, double my) {
        Quest quest = selected();
        if (quest == null || mx < detailX() + 6 || mx >= detailX() + DETAIL_W - 6 || my < mapY || my >= mapY + mapH) return ItemStack.EMPTY;
        DetailLayout l = layout(quest);
        int iconX = detailX() + 10;
        for (int i = 0; i < shownTasks(quest).size(); i++) {
            Row row = l.tasks().get(i);
            int iy = row.y() + Math.max(3, (row.height() - 16) / 2);
            if (shownTasks(quest).get(i) instanceof Task.ItemTask item && mx >= iconX && mx < iconX + 18 && my >= iy && my < iy + 16) return item.icon();
        }
        for (int i = 0; i < shownRewards(quest).size(); i++) {
            Row row = l.rewards().get(i);
            if (mx >= iconX && mx < iconX + 18 && my >= row.y() + 1 && my < row.y() + 17) return shownRewards(quest).get(i).icon();
        }
        return ItemStack.EMPTY;
    }

    /** Claims a quest; if it has "choose a reward" rewards, the player picks first. */
    private void claim(Quest quest) {
        List<Reward.TableReward> choices = net.succ.succsquests.quest.QuestLogic.manualRewards(ClientQuests.book(), quest).stream()
                .filter(r -> r instanceof Reward.TableReward t && t.kind() == Reward.TableReward.Kind.CHOICE
                        && ClientQuests.book().table(t.table()).map(tb -> !tb.entries().isEmpty()).orElse(false))
                .map(r -> (Reward.TableReward) r).toList();
        if (choices.isEmpty()) {
            PacketDistributor.sendToServer(new Payloads.Claim(quest.id()));
            return;
        }
        minecraft.setScreen(new ChooseRewardScreen(this, quest, choices, picks -> PacketDistributor.sendToServer(new Payloads.Claim(quest.id(), picks))));
    }

    /** Quests "Claim all" would claim (QuestLogic.inClaimAll). */
    private static long claimAllCount() {
        long n = 0;
        for (Quest q : ClientQuests.book().allQuests()) {
            if (ClientQuests.state(q) != State.CLAIMABLE) continue;
            if (net.succ.succsquests.quest.QuestLogic.inClaimAll(ClientQuests.book(), q)) n++;
        }
        return n;
    }

    private boolean visibleInDetail(int y, int h) {
        return y >= mapY && y + h <= mapY + mapH;
    }

    private void renderDetail(GuiGraphics g, Quest quest) {
        int x = detailX(), w = DETAIL_W;
        g.fill(x, mapY, x + 1, py + ph, EDGE);
        g.fill(x + 1, mapY, x + w, py + ph, 0xF0181A1E);
        DetailLayout l = layout(quest);
        g.enableScissor(x + 1, mapY, x + w, py + ph);
        int tx = x + 10, tw = w - 20;

        // Title with the quest's icon
        g.renderFakeItem(quest.icon(), tx, l.titleY() + 1);
        for (int i = 0; i < l.titleLines().size(); i++) g.drawString(font, l.titleLines().get(i), tx + 22, l.titleY() + 2 + i * 10, TEXT);
        State state = ClientQuests.state(quest);
        g.drawString(font, stateText(state), tx + 22, l.titleY() + 2 + l.titleLines().size() * 10, 0xFF000000 | stateColor(state), false);

        int dy = l.descY();
        for (DescLine line : l.description()) {
            if (line.text() != null) {
                g.drawString(font, line.text(), tx, dy, MUTED, false);
            } else if (line.image() != null) {
                int ix = tx + switch (line.align()) {
                    case 0 -> 0;
                    case 2 -> tw - line.w();
                    default -> (tw - line.w()) / 2;
                };
                if (ClientImages.available(line.image())) {
                    com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                    g.blit(line.image(), ix, dy + 2, 0, 0, line.w(), line.h(), line.w(), line.h());
                } else {
                    // The picture's mod or resource pack isn't installed
                    g.fill(ix, dy + 2, ix + line.w(), dy + 2 + line.h(), 0x40FFFFFF);
                    g.drawCenteredString(font, "image not found", ix + line.w() / 2, dy + 2 + line.h() / 2 - 4, FAINT);
                }
            } else {
                g.fill(tx, dy + 4, tx + tw, dy + 5, 0x33FFFFFF); // page break
            }
            dy += line.height();
        }

        // Tasks
        section(g, "Tasks", tx, l.tasksY(), tw);
        for (int i = 0; i < shownTasks(quest).size(); i++) {
            Task task = shownTasks(quest).get(i);
            Row row = l.tasks().get(i);
            int ty = row.y();
            long have = ClientQuests.progress(task);
            boolean done = have >= task.target();
            if (i % 2 == 0) g.fill(tx - 4, ty, tx + tw + 4, ty + row.height(), 0x0FFFFFFF);
            g.renderFakeItem(task.icon(), tx, ty + Math.max(3, (row.height() - 16) / 2));
            for (int j = 0; j < row.lines().size(); j++) {
                g.drawString(font, row.lines().get(j), tx + 20, ty + 3 + j * 10, done ? 0xFF4CD964 : TEXT, false);
            }
            String count = taskCount(task, row.button() != null);
            if (count != null) g.drawString(font, count, tx + tw - font.width(count), ty + 3, done ? FAINT : MUTED, false);
            // Progress bar under the name
            int bx = tx + 20, by = ty + row.lines().size() * 10 + 5;
            int barW = tw - 20 - (row.button() != null ? BUTTON_W + 6 : 0);
            g.fill(bx, by, bx + barW, by + 3, 0xFF2A2C31);
            int filled = (int) (barW * have / Math.max(1, task.target()));
            g.fill(bx, by, bx + filled, by + 3, done ? 0xFF4CD964 : 0xFF6CB4FF);
        }

        // Rewards
        if (!shownRewards(quest).isEmpty()) {
            section(g, "Rewards", tx, l.rewardsY(), tw);
            for (int i = 0; i < shownRewards(quest).size(); i++) {
                Reward r = shownRewards(quest).get(i);
                Row row = l.rewards().get(i);
                g.renderFakeItem(r.icon(), tx, row.y() + 1);
                for (int j = 0; j < row.lines().size(); j++) g.drawString(font, row.lines().get(j), tx + 20, row.y() + 5 + j * 10, TEXT, false);
            }
        }
        g.disableScissor();
    }

    private void section(GuiGraphics g, String title, int x, int y, int w) {
        g.drawString(font, title, x, y, GOLD, false);
        int lx = x + font.width(title) + 5;
        g.fill(lx, y + 4, x + w, y + 5, 0x33FFFFFF);
    }

    // ---------------------------------------------------------------- editing

    private static void send(Chapter chapter, Quest quest) {
        PacketDistributor.sendToServer(new Payloads.EditQuest(chapter.id(), quest));
    }

    private static Quest withPosition(Quest q, double x, double y) {
        return q.withPosition(x, y);
    }

    private static Quest withDependencies(Quest q, List<String> deps) {
        return q.withDependencies(deps);
    }

    /** Makes "quest" need "required", or removes that link if it's already there. */
    private void toggleDependency(Quest quest, Quest required) {
        Chapter chapter = chapter();
        if (chapter == null) return;
        List<String> deps = new ArrayList<>(quest.dependencies());
        if (!deps.remove(required.id())) deps.add(required.id());
        send(chapter, withDependencies(quest, deps));
    }

    private void confirmDelete(Quest quest) {
        minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
            if (yes) {
                PacketDistributor.sendToServer(new Payloads.DeleteQuest(quest.id()));
                if (quest.id().equals(selectedId)) selectedId = null;
            }
            minecraft.setScreen(this);
        }, Component.literal("Delete \"" + QuestText.plain(quest.displayTitle()) + "\"?"),
                Component.literal("Everyone's progress on it is lost, and other quests stop needing it.")));
    }

    private Quest newQuest(double x, double y) {
        return new Quest(net.succ.succsquests.quest.Ids.random(), "New Quest", List.of(), java.util.Optional.empty(), x, y, 1,
                ClientQuests.book().settings().defaultShape(), List.of(), false, List.of(new Task.CheckmarkTask(net.succ.succsquests.quest.Ids.random(),
                java.util.Optional.empty())), List.of());
    }

    /** Right-click in edit mode: a menu for the quest or chapter under the mouse, or the empty map. */
    private boolean openEditMenu(double mx, double my) {
        Chapter chapter = chapter();
        // Chapters in the sidebar
        List<Chapter> chapters = ClientQuests.book().chapters();
        if (mx >= px && mx < px + SIDEBAR_W) {
            for (int i = 0; i < chapters.size(); i++) {
                int y = py + 28 + i * 22;
                if (my >= y && my < y + 20) {
                    Chapter c = chapters.get(i);
                    int index = i;
                    menu = new ContextMenu(mx, my, List.of(
                            new MenuItem("Rename / icon", false, () -> minecraft.setScreen(new ChapterEditScreen(this, c, index))),
                            new MenuItem("Move up", false, () -> moveChapter(c, index - 1)),
                            new MenuItem("Move down", false, () -> moveChapter(c, index + 1)),
                            new MenuItem("Delete chapter", true, () -> confirmDeleteChapter(c))));
                    return true;
                }
            }
            return false;
        }
        if (chapter == null || !inMap(mx, my)) return false;
        Quest q = questAt(mx, my);
        double gx = snap((mx - screenX(0)) / unit()), gy = snap((my - screenY(0)) / unit());
        var link = q == null ? linkAt(mx, my) : null;
        if (link != null) {
            menu = new ContextMenu(mx, my, List.of(
                    new MenuItem("Open the linked quest", false, () -> openQuest(link.quest())),
                    new MenuItem("Remove this link", true, () -> sendExtras(chapter, chapter.images(),
                            chapter.links().stream().filter(l -> !l.id().equals(link.id())).toList()))));
            return true;
        }
        var img = q == null ? imageAt(mx, my) : null;
        if (img != null) {
            java.util.function.UnaryOperator<net.succ.succsquests.quest.ChapterImage> none = x -> x;
            java.util.function.Consumer<java.util.function.UnaryOperator<net.succ.succsquests.quest.ChapterImage>> change = op -> sendExtras(chapter,
                    chapter.images().stream().map(im -> im.id().equals(img.id()) ? op.apply(im) : im).toList(), chapter.links());
            menu = new ContextMenu(mx, my, List.of(
                    new MenuItem("Bigger", false, () -> change.accept(im -> im.resized(im.width() * 1.25, im.height() * 1.25))),
                    new MenuItem("Smaller", false, () -> change.accept(im -> im.resized(im.width() / 1.25, im.height() / 1.25))),
                    new MenuItem("Rotate 45°", false, () -> change.accept(im -> im.rotated((im.rotation() + 45) % 360))),
                    new MenuItem(img.order() < 0 ? "Bring in front of lines" : "Send behind lines", false,
                            () -> change.accept(im -> im.withOrder(im.order() < 0 ? 0 : -1))),
                    new MenuItem("Edit...", false, () -> minecraft.setScreen(new net.succ.succsquests.client.edit.ImageEditScreen(this, img,
                            edited -> sendExtras(chapter, chapter.images().stream().map(im -> im.id().equals(img.id()) ? edited : im).toList(),
                                    chapter.links())))),
                    new MenuItem("Delete picture", true, () -> sendExtras(chapter,
                            chapter.images().stream().filter(im -> !im.id().equals(img.id())).toList(), chapter.links()))));
            return true;
        }
        if (q == null) {
            List<MenuItem> items = new ArrayList<>();
            items.add(new MenuItem("New quest here", false, () -> {
                Quest created = newQuest(gx, gy);
                send(chapter, created);
                selectedId = created.id();
                minecraft.setScreen(new QuestEditScreen(this, chapter.id(), created));
            }));
            Quest sel = selected();
            if (sel != null) {
                items.add(new MenuItem("New quest here, after \"" + QuestText.plain(sel.displayTitle()) + "\"", false, () -> {
                    Quest created = withDependencies(newQuest(gx, gy), List.of(sel.id()));
                    send(chapter, created);
                    selectedId = created.id();
                    minecraft.setScreen(new QuestEditScreen(this, chapter.id(), created));
                }));
            }
            items.add(new MenuItem("Add a picture here...", false, () -> minecraft.setScreen(new net.succ.succsquests.client.edit.ImageEditScreen(this,
                    new net.succ.succsquests.quest.ChapterImage(net.succ.succsquests.quest.Ids.random(), "", gx, gy, 2, 2, 0, -1, 255, 0xFFFFFF, "", false),
                    added -> sendExtras(chapter, append(chapter.images(), added), chapter.links())))));
            menu = new ContextMenu(mx, my, items);
            return true;
        }
        selectedId = q.id();
        rebuildWidgets();
        List<MenuItem> items = new ArrayList<>();
        items.add(new MenuItem("Edit...", false, () -> minecraft.setScreen(new QuestEditScreen(this, chapter.id(), q))));
        items.add(new MenuItem(ClientQuests.isPinned(q) ? "Unpin" : "Pin", false,
                () -> PacketDistributor.sendToServer(new Payloads.SetPinned(q.id(), !ClientQuests.isPinned(q)))));
        items.add(new MenuItem("Duplicate", false, () -> {
            Quest copy = net.succ.succsquests.client.edit.Copies.withNewIds(q, minecraft.level.registryAccess());
            if (copy != null) send(chapter, withPosition(copy, q.x() + 1, q.y()));
        }));
        if (!q.dependencies().isEmpty()) {
            items.add(new MenuItem("Remove all links before it", false, () -> send(chapter, withDependencies(q, List.of()))));
        }
        for (Chapter other : chapters) {
            if (other != chapter) items.add(new MenuItem("Move to " + QuestText.plain(other.title()), false, () -> send(other, q)));
        }
        for (Chapter other : chapters) {
            if (other != chapter) items.add(new MenuItem("Also show in " + QuestText.plain(other.title()), false, () -> sendExtras(other, other.images(),
                    append(other.links(), new net.succ.succsquests.quest.QuestLink(net.succ.succsquests.quest.Ids.random(), q.id(), q.x(), q.y(), 1,
                            java.util.Optional.empty())))));
        }
        items.add(new MenuItem("Delete", true, () -> confirmDelete(q)));
        menu = new ContextMenu(mx, my, items);
        return true;
    }

    private static void sendExtras(Chapter chapter, List<net.succ.succsquests.quest.ChapterImage> images, List<net.succ.succsquests.quest.QuestLink> links) {
        PacketDistributor.sendToServer(new Payloads.EditChapterExtras(chapter.id(), images, links));
    }

    private static <T> List<T> append(List<T> list, T item) {
        List<T> out = new ArrayList<>(list);
        out.add(item);
        return out;
    }

    /** A picture's click action: FTB's "open_uri:<link>", a link, or a quest id. */
    private void clickImage(String click) {
        String target = click.startsWith("open_uri:") ? click.substring("open_uri:".length()) : click;
        if (target.startsWith("http://") || target.startsWith("https://")) {
            handleComponentClicked(net.minecraft.network.chat.Style.EMPTY.withClickEvent(
                    new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.OPEN_URL, target)));
        } else {
            openQuest(target);
        }
    }

    private void moveChapter(Chapter c, int index) {
        if (index < 0 || index >= ClientQuests.book().chapters().size()) return;
        String group = ClientQuests.book().group(c.group()).map(net.succ.succsquests.quest.ChapterGroup::title).orElse("");
        PacketDistributor.sendToServer(new Payloads.EditChapter(c.id(), c.title(), c.iconItem().orElse(ItemStack.EMPTY), index, group, c.progression().key()));
    }

    private void confirmDeleteChapter(Chapter c) {
        minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
            if (yes) PacketDistributor.sendToServer(new Payloads.DeleteChapter(c.id()));
            minecraft.setScreen(this);
        }, Component.literal("Delete the chapter \"" + QuestText.plain(c.title()) + "\"?"),
                Component.literal("Its " + c.quests().size() + " quest(s) and everyone's progress on them are deleted too.")));
    }

    private record MenuItem(String label, boolean danger, Runnable action) {}

    /** A small popup list. Drawn on top of everything; any click closes it. */
    private class ContextMenu {
        private final int x, y, w;
        private final List<MenuItem> items;

        ContextMenu(double mx, double my, List<MenuItem> items) {
            this.items = items;
            int width = 0;
            for (MenuItem i : items) width = Math.max(width, font.width(i.label()));
            this.w = width + 16;
            int h = items.size() * 14 + 4;
            this.x = (int) Math.min(mx, QuestBookScreen.this.width - w - 2);
            this.y = (int) Math.min(my, QuestBookScreen.this.height - h - 2);
        }

        void click(double mx, double my) {
            for (int i = 0; i < items.size(); i++) {
                int iy = y + 2 + i * 14;
                if (mx >= x && mx < x + w && my >= iy && my < iy + 14) {
                    items.get(i).action().run();
                    return;
                }
            }
        }

        void render(GuiGraphics g, int mouseX, int mouseY) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 500);
            int h = items.size() * 14 + 4;
            g.fill(x, y, x + w, y + h, 0xF8202226);
            g.renderOutline(x, y, w, h, 0xFF3A3D43);
            for (int i = 0; i < items.size(); i++) {
                MenuItem item = items.get(i);
                int iy = y + 2 + i * 14;
                if (mouseX >= x && mouseX < x + w && mouseY >= iy && mouseY < iy + 14) g.fill(x + 1, iy, x + w - 1, iy + 14, 0x33FFFFFF);
                g.drawString(font, item.label(), x + 8, iy + 3, item.danger() ? 0xFFFF7070 : TEXT, false);
            }
            g.pose().popPose();
        }
    }

    // ---------------------------------------------------------------- chapter button

    /** A group heading in the sidebar: left-aligned, gold, click to fold its chapters away. */
    private static class GroupButton extends FlatButton {
        GroupButton(int x, int y, int w, int h, Component title, OnPress onPress) {
            super(x, y, w, h, title, Style.TAB, onPress);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY();
            if (isHoveredOrFocused()) g.fill(x, y, x + width, y + height, 0x14FFFFFF);
            var font = net.minecraft.client.Minecraft.getInstance().font;
            var lines = font.split(getMessage(), width - 6);
            int ty = y + (height - lines.size() * 10) / 2 + 1;
            for (var line : lines) {
                g.drawString(font, line, x + 3, ty, isHoveredOrFocused() ? 0xFFFFE7A3 : GOLD, false);
                ty += 10;
            }
        }
    }

    /** A chapter in the sidebar: icon, title and how many of its quests are complete. */
    private static class ChapterButton extends FlatButton {
        private final Chapter chapter;
        private final boolean current;

        private boolean indented;

        ChapterButton(int x, int y, int w, int h, Chapter chapter, boolean current, OnPress onPress) {
            super(x, y, w, h, Component.literal(chapter.title()), Style.TAB, onPress);
            this.chapter = chapter;
            this.current = current;
        }

        ChapterButton indented(boolean on) {
            indented = on;
            return this;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY();
            // A faint line down the left of a group's chapters
            if (indented) g.fill(x - INDENT + 4, y - 2, x - INDENT + 5, y + height, 0x33FFFFFF);
            if (current) {
                g.fill(x, y, x + width, y + height, 0x22FFFFFF);
                g.fill(x, y, x + 2, y + height, GOLD);
            } else if (isHoveredOrFocused()) {
                g.fill(x, y, x + width, y + height, 0x14FFFFFF);
            }
            var font = net.minecraft.client.Minecraft.getInstance().font;
            g.renderFakeItem(chapter.icon(), x + 4, y + (height - 16) / 2);
            var lines = titleLines(font, chapter, width);
            int ty = y + (height - lines.size() * 10) / 2 + 1;
            for (var line : lines) {
                g.drawString(font, line, x + 23, ty, current ? TEXT : 0xFFC8CAD0, false);
                ty += 10;
            }
            if (hasClaimable(chapter)) {
                int by = y + (height - 9) / 2;
                g.fill(x + width - 12, by, x + width - 3, by + 9, 0xFFB8892A);
                g.drawString(font, "!", x + width - 9, by + 1, TEXT, false);
            }
        }

        private static boolean hasClaimable(Chapter chapter) {
            return chapter.quests().stream().anyMatch(q -> ClientQuests.state(q) == State.CLAIMABLE);
        }

        /** The title wrapped to the row (room left for the icon and the "!" badge). */
        static List<net.minecraft.util.FormattedCharSequence> titleLines(net.minecraft.client.gui.Font font, Chapter chapter, int width) {
            int textW = width - 26 - (hasClaimable(chapter) ? 12 : 0);
            return font.split(QuestText.of(chapter.title()), Math.max(20, textW));
        }
    }
}
