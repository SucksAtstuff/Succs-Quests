package net.succ.succsquests.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.succ.succsclaims.data.ClaimsData;
import net.succ.succsquests.SuccsQuests;
import net.succ.succsquests.data.ProgressData;
import net.succ.succsquests.logic.QuestEditor;
import net.succ.succsquests.logic.QuestManager;
import net.succ.succsquests.quest.Chapter;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.QuestBook;
import net.succ.succsquests.quest.QuestLogic;
import net.succ.succsquests.quest.QuestOptions;
import net.succ.succsquests.quest.Reward;
import net.succ.succsquests.quest.RewardTable;
import net.succ.succsquests.quest.Task;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Quest logic checks, run with ./gradlew runGameTestServer. They use their own in-memory book. */
@GameTestHolder(SuccsQuests.MODID)
@PrefixGameTestTemplate(false)
public final class QuestGameTests {
    private QuestGameTests() {}

    private static Quest quest(String id, List<String> deps, List<Task> tasks, List<Reward> rewards) {
        return new Quest(id, id, List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, deps, false, tasks, rewards);
    }

    private static Task.ItemTask item(String id, net.minecraft.world.item.Item item, long count, boolean consume) {
        return new Task.ItemTask(id, Optional.of(BuiltInRegistries.ITEM.getKey(item)), Optional.empty(), count, consume, Optional.empty());
    }

    /** Unlocking, every task type's progress path, completion and claiming, with two players sharing a team. */
    @GameTest(template = "empty")
    public static void questFlow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        QuestBook original = QuestManager.book();
        try {
            String run = Integer.toHexString(level.random.nextInt(0xFFFFFF));
            String a = "a" + run, b = "b" + run, c = "c" + run, d = "d" + run;
            QuestBook book = new QuestBook("Test", List.of(new Chapter("ch" + run, "Test", Optional.empty(), List.of(
                    quest(a, List.of(), List.of(new Task.CheckmarkTask(a + "t", Optional.empty())),
                            List.of(new Reward.ItemReward(a + "r", new ItemStack(Items.EMERALD, 2)))),
                    quest(b, List.of(a), List.of(item(b + "t", Items.IRON_INGOT, 3, false)), List.of()),
                    quest(c, List.of(b), List.of(new Task.KillTask(c + "t", ResourceLocation.withDefaultNamespace("zombie"), 2, Optional.empty())), List.of()),
                    quest(d, List.of(c), List.of(item(d + "t", Items.DIAMOND, 3, true)), List.of())))));
            QuestManager.setBookInMemory(book);
            Quest qa = book.quest(a).orElseThrow(), qb = book.quest(b).orElseThrow(), qc = book.quest(c).orElseThrow(), qd = book.quest(d).orElseThrow();

            FakePlayer alice = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "QAlice" + run.substring(0, 3)));
            FakePlayer bob = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "QBob" + run.substring(0, 3)));
            // Put both in one Succs Claims team
            ClaimsData teams = ClaimsData.get(server);
            teams.onPlayerJoin(alice.getUUID(), alice.getGameProfile().getName());
            teams.onPlayerJoin(bob.getUUID(), bob.getGameProfile().getName());
            var party = teams.createParty(alice.getUUID(), "QTeam" + run);
            teams.addMember(party, bob.getUUID());
            UUID team = QuestManager.teamOf(alice);
            check(helper, team.equals(QuestManager.teamOf(bob)), "both players should share a team");
            var progress = ProgressData.get(server).team(team);

            // B is locked until A is done: holding iron does nothing yet
            alice.getInventory().add(new ItemStack(Items.IRON_INGOT, 3));
            QuestManager.poll(alice);
            check(helper, progress.task(b + "t") == 0, "locked quest made progress");

            QuestManager.taskAction(alice, a + "t");
            check(helper, progress.isComplete(a), "checkmark didn't complete A");

            QuestManager.poll(alice);
            check(helper, progress.isComplete(b), "holding 3 iron didn't complete B");
            check(helper, alice.getInventory().countItem(Items.IRON_INGOT) == 3, "a non-consume item task took items");

            QuestManager.onKill(alice, EntityType.SKELETON);
            check(helper, progress.task(c + "t") == 0, "killing the wrong mob counted");
            QuestManager.onKill(bob, EntityType.ZOMBIE); // a teammate's kill counts for the team
            QuestManager.onKill(alice, EntityType.ZOMBIE);
            check(helper, progress.isComplete(c), "two zombie kills by the team didn't complete C");

            alice.getInventory().add(new ItemStack(Items.DIAMOND, 1));
            QuestManager.taskAction(alice, d + "t");
            check(helper, progress.task(d + "t") == 1 && alice.getInventory().countItem(Items.DIAMOND) == 0, "submitting 1 diamond went wrong");
            alice.getInventory().add(new ItemStack(Items.DIAMOND, 5));
            QuestManager.taskAction(alice, d + "t");
            check(helper, progress.isComplete(d), "submitting the rest didn't complete D");
            check(helper, alice.getInventory().countItem(Items.DIAMOND) == 3, "submit took more diamonds than needed");

            // Rewards: once per player, every team member gets their own
            QuestManager.claim(alice, a);
            QuestManager.claim(alice, a);
            check(helper, alice.getInventory().countItem(Items.EMERALD) == 2, "claiming twice gave rewards twice");
            check(helper, bob.getInventory().countItem(Items.EMERALD) == 0, "bob got rewards he didn't claim");
            QuestManager.claim(bob, a);
            check(helper, bob.getInventory().countItem(Items.EMERALD) == 2, "bob couldn't claim his own rewards");

            QuestManager.reset(server, team, qd);
            check(helper, !progress.isComplete(d) && progress.task(d + "t") == 0, "reset didn't clear D");
            QuestManager.forceComplete(server, team, qd);
            check(helper, progress.isComplete(d), "force complete didn't complete D");
            check(helper, qb.dependencies().contains(a) && qc != null && qa != null, "sanity");
            helper.succeed();
        } finally {
            QuestManager.setBookInMemory(original);
        }
    }

    /** The editor's book changes: add/replace/move quests, loops refused, deletes clean up links, chapters. */
    @GameTest(template = "empty")
    public static void editorOperations(GameTestHelper helper) {
        Chapter one = new Chapter("one", "One", Optional.empty(), List.of(quest("q1", List.of(), List.of(), List.of())));
        Chapter two = new Chapter("two", "Two", Optional.empty(), List.of());
        QuestBook book = new QuestBook("Test", List.of(one, two));

        book = QuestEditor.upsertQuest(book, "one", quest("q2", List.of("q1"), List.of(), List.of()));
        check(helper, book.chapter("one").orElseThrow().quests().size() == 2, "add didn't add");
        book = QuestEditor.upsertQuest(book, "one", new Quest("q2", "Renamed", List.of(), Optional.empty(), 3, 4, 1, Quest.Shape.SQUARE,
                List.of("q1"), false, List.of(), List.of()));
        check(helper, book.quest("q2").orElseThrow().title().equals("Renamed") && book.chapter("one").orElseThrow().quests().size() == 2,
                "replace should keep one copy");

        // q1 can't need q2, since q2 already needs q1
        boolean refused = false;
        try {
            QuestEditor.upsertQuest(book, "one", quest("q1", List.of("q2"), List.of(), List.of()));
        } catch (IllegalArgumentException e) {
            refused = true;
        }
        check(helper, refused, "a dependency loop was allowed");
        QuestBook selfDep = QuestEditor.upsertQuest(book, "one", quest("q1", List.of("q1", "missing"), List.of(), List.of()));
        check(helper, selfDep.quest("q1").orElseThrow().dependencies().isEmpty(), "self and missing dependencies should be dropped");

        book = QuestEditor.upsertQuest(book, "two", book.quest("q2").orElseThrow());
        check(helper, book.chapterOf("q2").orElseThrow().id().equals("two") && book.chapter("one").orElseThrow().quests().size() == 1,
                "moving to another chapter went wrong");

        book = QuestEditor.deleteQuest(book, "q1");
        check(helper, book.quest("q1").isEmpty() && book.quest("q2").orElseThrow().dependencies().isEmpty(),
                "deleting q1 should remove it from q2's dependencies");

        book = QuestEditor.upsertChapter(book, "three", "Three", ItemStack.EMPTY, 0, "");
        check(helper, book.chapters().getFirst().id().equals("three") && book.chapters().size() == 3, "new chapter not at index 0");
        book = QuestEditor.upsertChapter(book, "three", "Third", ItemStack.EMPTY, 5, "");
        check(helper, book.chapters().getLast().title().equals("Third") && book.chapters().size() == 3, "moving/renaming a chapter went wrong");
        book = QuestEditor.deleteChapter(book, "two");
        check(helper, book.chapter("two").isEmpty() && book.quest("q2").isEmpty(), "deleting a chapter should delete its quests");
        helper.succeed();
    }

    /** A small FTB Quests book in their file format: relaxed SNBT, lang file, filters, task and reward types. */
    @GameTest(template = "empty")
    public static void ftbImport(GameTestHelper helper) throws java.io.IOException {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("ftbtest");
        java.nio.file.Files.createDirectories(dir.resolve("chapters"));
        java.nio.file.Files.createDirectories(dir.resolve("lang"));
        java.nio.file.Files.writeString(dir.resolve("chapters/basics.snbt"), """
                {
                	filename: "basics"
                	id: "AAAA000000000001"
                	icon: { id: "minecraft:oak_log" }
                	quests: [
                		{
                			id: "Q1"
                			shape: "rsquare"
                			size: 1.5d
                			tasks: [{ id: "T1", item: { components: { "ftbfiltersystem:filter": "ftbfiltersystem:item_tag(minecraft:logs)" }, count: 1, id: "ftbfiltersystem:smart_filter" }, type: "item", count: 16L }]
                			rewards: [{ id: "R1", type: "xp_levels", xp_levels: 3 }]
                			x: 1.0d
                			y: -2.0d
                		}
                		{
                			dependencies: ["Q1"]
                			id: "Q2"
                			tasks: [
                				{ entity: "minecraft:zombie", id: "T2", type: "kill", value: 5L }
                				{ id: "T3", type: "custom", structure: "minecraft:village" }
                			]
                			rewards: [
                				{ id: "R2", type: "command", command: "/give {p} minecraft:diamond" }
                				{ id: "R3", type: "random", table_id: 123L }
                			]
                		}
                	]
                }
                """);
        java.nio.file.Files.writeString(dir.resolve("lang/en_us.snbt"), """
                {
                	chapter.AAAA000000000001.title: "&aBasics"
                	quest.Q1.title: "Logs!"
                	quest.Q1.quest_desc: ["Line one", "{image:foo.png}", "Line two"]
                	quest.Q2.quest_subtitle: "Fight"
                }
                """);
        var loaded = net.succ.succsquests.data.ftb.FtbFormat.read(dir, helper.getLevel().registryAccess());
        check(helper, loaded.book().chapters().size() == 1 && loaded.quests() == 2, "wrong chapter/quest count");
        Chapter ch = loaded.book().chapters().getFirst();
        check(helper, ch.id().equals("basics") && ch.title().equals("&aBasics"), "chapter id/title wrong: " + ch.id() + " " + ch.title());
        Quest q1 = ch.quests().getFirst(), q2 = ch.quests().get(1);
        check(helper, q1.title().equals("Logs!") && q1.description().equals(List.of("Line one", "{image:foo.png}", "Line two")),
                "title/description wrong: " + q1.description());
        check(helper, q1.shape() == Quest.Shape.RSQUARE && q1.size() == 1.5 && q1.x() == 1 && q1.y() == -2, "shape/size/position wrong");
        check(helper, q1.tasks().getFirst() instanceof Task.ItemTask it && it.tag().isPresent() && it.count() == 16, "tag filter not converted");
        check(helper, q1.rewards().getFirst() instanceof Reward.XpReward xp && xp.levels() && xp.amount() == 3, "xp_levels reward wrong");
        check(helper, q2.dependencies().equals(List.of("Q1")) && q2.subtitle().equals("Fight"), "dependency/subtitle wrong");
        check(helper, q2.tasks().get(0) instanceof Task.KillTask k && k.count() == 5, "kill task wrong");
        check(helper, q2.tasks().get(1) instanceof Task.UnknownTask u && u.ftbType().equals("custom"), "unknown task should be kept as unknown");
        check(helper, q2.rewards().size() == 2 && q2.rewards().getFirst() instanceof Reward.CommandReward c
                && c.command().equals("give @p minecraft:diamond") && q2.rewards().get(1) instanceof Reward.TableReward tr && tr.kind() == Reward.TableReward.Kind.RANDOM, "rewards wrong");
        check(helper, loaded.notes().keySet().stream().anyMatch(n -> n.contains("custom")), "unknown task not reported");

        // Round trip: writing and reading again gives the same book, and FTB-only data is still in the files
        java.nio.file.Path out = java.nio.file.Files.createTempDirectory("ftbtest-out");
        roundTrip(helper, loaded, out);
        String chapterFile = java.nio.file.Files.readString(out.resolve("chapters/basics.snbt"));
        String langFile = java.nio.file.Files.readString(out.resolve("lang/en_us.snbt"));
        check(helper, chapterFile.contains("table_id: 123L") && chapterFile.contains("structure: \"minecraft:village\""),
                "FTB-only reward/task data was lost:\n" + chapterFile);
        check(helper, chapterFile.contains("ftbfiltersystem:item_tag(minecraft:logs)") && chapterFile.contains("count: 16L"), "item task not written FTB style");
        check(helper, langFile.contains("quest.Q1.title: \"Logs!\"") && langFile.contains("quest.Q2.quest_subtitle: \"Fight\""),
                "lang file wrong:\n" + langFile);

        // Optional: a real book, e.g. SUCCSQUESTS_FTB_TEST=".../FTB Skies 2/minecraft/config/ftbquests/quests"
        String real = System.getenv("SUCCSQUESTS_FTB_TEST");
        if (real != null && !real.isBlank()) {
            var big = net.succ.succsquests.data.ftb.FtbFormat.read(java.nio.file.Path.of(real), helper.getLevel().registryAccess());
            var ops = net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE, helper.getLevel().registryAccess());
            int biggest = 0;
            for (Chapter c : big.book().chapters()) biggest = Math.max(biggest, Chapter.CODEC.encodeStart(ops, c).getOrThrow().sizeInBytes());
            roundTrip(helper, big, java.nio.file.Files.createTempDirectory("ftbtest-real"));
            SuccsQuests.LOGGER.info("FTB test: {} chapters, {} quests, {} tasks, {} rewards, biggest chapter {} KB, round trip OK, notes {}",
                    big.book().chapters().size(), big.quests(), big.tasks(), big.rewards(), biggest / 1024, big.notes());
            check(helper, biggest < 2 * 1024 * 1024, "a chapter is too big to send: " + biggest);
        }
        helper.succeed();
    }

    /** Create stress and speed: a creative motor turning a shaft next to the player (skipped without Create). */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void createKineticTasks(GameTestHelper helper) {
        var motor = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("create:creative_motor"));
        var shaft = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("create:shaft"));
        if (motor.isEmpty() || shaft.isEmpty()) {
            helper.succeed();
            return;
        }
        var motorState = motor.get().defaultBlockState();
        var facing = motor.get().getStateDefinition().getProperty("facing");
        if (facing instanceof net.minecraft.world.level.block.state.properties.DirectionProperty dp) motorState = motorState.setValue(dp, net.minecraft.core.Direction.EAST);
        var shaftState = shaft.get().defaultBlockState();
        var axisProperty = net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS;
        if (shaftState.hasProperty(axisProperty)) shaftState = shaftState.setValue(axisProperty, net.minecraft.core.Direction.Axis.X);
        helper.setBlock(new net.minecraft.core.BlockPos(4, 2, 4), motorState);
        helper.setBlock(new net.minecraft.core.BlockPos(5, 2, 4), shaftState);
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "QCreate"));
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(6, 2, 4));
        player.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        helper.succeedWhen(() -> {
            float su = net.succ.succsquests.compat.create.CreateTasks.capacityNear(player, 8);
            float rpm = net.succ.succsquests.compat.create.CreateTasks.speedNear(player, 8);
            if (su <= 0 || rpm <= 0) helper.fail("waiting for the network: " + su + " SU, " + rpm + " RPM");
            if (net.succ.succsquests.compat.create.CreateTasks.speedNear(player, 0) > 0 && at.distSqr(helper.absolutePos(new net.minecraft.core.BlockPos(5, 2, 4))) > 0) {
                helper.fail("radius 0 shouldn't see the shaft");
            }
        });
    }

    /** Phase A: automatic command rewards, team rewards, repeatable quests, optional tasks, dependency modes, visibility. */
    @GameTest(template = "empty")
    public static void questOptions(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        QuestBook original = QuestManager.book();
        try {
            String run = Integer.toHexString(level.random.nextInt(0xFFFFFF));
            var target = helper.absolutePos(new net.minecraft.core.BlockPos(2, 1, 2));
            var none = QuestOptions.DEFAULT;
            java.util.function.Function<String, Task> check = id -> new Task.CheckmarkTask(id, Optional.empty());
            // 1: an automatic command reward + a manual team reward + a manual per-player reward
            Quest q1 = new Quest("A" + run, "", List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, List.of(), false,
                    List.of(check.apply("A" + run + "t")),
                    List.of(new Reward.CommandReward("A" + run + "c", "setblock " + target.getX() + " " + target.getY() + " " + target.getZ()
                                    + " minecraft:gold_block", Optional.empty(), Optional.empty()),
                            new Reward.ItemReward("A" + run + "team", new ItemStack(Items.DIAMOND)),
                            new Reward.ItemReward("A" + run + "mine", new ItemStack(Items.EMERALD))), "",
                    new QuestOptions(false, false, QuestOptions.DependencyMode.ALL_COMPLETED, 0, false, false, false, false, false, false, false,
                            java.util.Set.of(), java.util.Map.of("A" + run + "c", QuestOptions.AutoClaim.ENABLED), java.util.Set.of("A" + run + "team")));
            // 2: repeatable, one required task and one optional task
            Quest q2 = new Quest("B" + run, "", List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, List.of(), false,
                    List.of(check.apply("B" + run + "req"), check.apply("B" + run + "opt")),
                    List.of(new Reward.ItemReward("B" + run + "r", new ItemStack(Items.APPLE))), "",
                    new QuestOptions(false, true, QuestOptions.DependencyMode.ALL_COMPLETED, 0, false, false, false, false, false, false, false,
                            java.util.Set.of("B" + run + "opt"), java.util.Map.of(), java.util.Set.of()));
            // 3: needs ONE of A, B, X; 4: needs 2 of A, B, X; X is never done
            Quest qx = new Quest("X" + run, "", List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, List.of(), false,
                    List.of(check.apply("X" + run + "t")), List.of(), "", none);
            Quest q3 = new Quest("C" + run, "", List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, List.of("A" + run, "X" + run), false,
                    List.of(check.apply("C" + run + "t")), List.of(), "",
                    new QuestOptions(false, false, QuestOptions.DependencyMode.ONE_COMPLETED, 0, false, false, false, false, false, false, false,
                            java.util.Set.of(), java.util.Map.of(), java.util.Set.of()));
            Quest q4 = new Quest("D" + run, "", List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, List.of("A" + run, "C" + run, "X" + run), false,
                    List.of(check.apply("D" + run + "t")), List.of(), "",
                    new QuestOptions(false, false, QuestOptions.DependencyMode.ALL_COMPLETED, 2, false, false, false, false, false, false, false,
                            java.util.Set.of(), java.util.Map.of(), java.util.Set.of()));
            // 5: invisible until done; 6: hidden until its dependency (5) is visible
            Quest q5 = new Quest("E" + run, "", List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, List.of(), false,
                    List.of(check.apply("E" + run + "t")), List.of(), "",
                    new QuestOptions(false, false, QuestOptions.DependencyMode.ALL_COMPLETED, 0, true, false, false, false, false, false, false,
                            java.util.Set.of(), java.util.Map.of(), java.util.Set.of()));
            Quest q6 = new Quest("F" + run, "", List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, List.of("E" + run), false,
                    List.of(check.apply("F" + run + "t")), List.of(), "",
                    new QuestOptions(false, false, QuestOptions.DependencyMode.ALL_COMPLETED, 0, false, true, false, false, false, false, false,
                            java.util.Set.of(), java.util.Map.of(), java.util.Set.of()));
            QuestBook book = new QuestBook("Test", List.of(new Chapter("opt" + run, "Options", Optional.empty(), List.of(q1, q2, qx, q3, q4, q5, q6))));
            QuestManager.setBookInMemory(book);

            FakePlayer alice = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "OAlice" + run.substring(0, 3)));
            FakePlayer bob = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "OBob" + run.substring(0, 3)));
            ClaimsData teams = ClaimsData.get(server);
            teams.onPlayerJoin(alice.getUUID(), alice.getGameProfile().getName());
            teams.onPlayerJoin(bob.getUUID(), bob.getGameProfile().getName());
            teams.addMember(teams.createParty(alice.getUUID(), "OTeam" + run), bob.getUUID());
            UUID team = QuestManager.teamOf(alice);
            var progress = ProgressData.get(server).team(team);

            // Automatic command on completion (fake players aren't "online", so give it like a login would)
            QuestManager.taskAction(alice, "A" + run + "t");
            QuestManager.giveAutomaticRewards(alice, q1);
            check(helper, level.getBlockState(target).is(net.minecraft.world.level.block.Blocks.GOLD_BLOCK), "automatic command reward didn't run");
            QuestManager.giveAutomaticRewards(alice, q1);
            QuestManager.claim(alice, "A" + run);
            QuestManager.claim(bob, "A" + run);
            check(helper, alice.getInventory().countItem(Items.DIAMOND) == 1 && bob.getInventory().countItem(Items.DIAMOND) == 0,
                    "team reward should go to the first claimer only");
            check(helper, alice.getInventory().countItem(Items.EMERALD) == 1 && bob.getInventory().countItem(Items.EMERALD) == 1,
                    "per-player reward should go to both");

            // Optional task isn't needed; repeatable resets after claiming
            QuestManager.taskAction(alice, "B" + run + "req");
            check(helper, progress.isComplete("B" + run), "optional task shouldn't be needed");
            QuestManager.claim(alice, "B" + run);
            check(helper, alice.getInventory().countItem(Items.APPLE) == 1, "repeatable reward not given");
            check(helper, !progress.isComplete("B" + run) && progress.task("B" + run + "req") == 0, "repeatable quest didn't start over");

            // Dependency modes
            check(helper, QuestLogic.isUnlocked(book, progress, q3), "ONE_COMPLETED: A alone should unlock C");
            check(helper, !QuestLogic.isUnlocked(book, progress, q4), "2 of 3: only A is done, D should be locked");
            QuestManager.taskAction(alice, "C" + run + "t");
            check(helper, QuestLogic.isUnlocked(book, progress, q4), "2 of 3: A and C are done, D should unlock");

            // Visibility
            check(helper, !QuestLogic.isVisible(book, progress, q5) && !QuestLogic.isVisible(book, progress, q6), "invisible chain should be hidden");
            QuestManager.taskAction(alice, "E" + run + "t");
            check(helper, QuestLogic.isVisible(book, progress, q5) && QuestLogic.isVisible(book, progress, q6), "completing E should show E and F");
            helper.succeed();
        } finally {
            QuestManager.setBookInMemory(original);
        }
    }

    /** Reward tables (all / random / choose one), popup rewards, stat and biome checks, map pictures and links, uploads. */
    @GameTest(template = "empty")
    public static void tablesAndMap(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        QuestBook original = QuestManager.book();
        try {
            String run = Integer.toHexString(level.random.nextInt(0xFFFFFF));
            RewardTable table = new RewardTable("T" + run, "Gems", Optional.empty(), 2, List.of(
                    new RewardTable.Entry(new Reward.ItemReward("T" + run + "d", new ItemStack(Items.DIAMOND)), 1),
                    new RewardTable.Entry(new Reward.ItemReward("T" + run + "e", new ItemStack(Items.EMERALD)), 1),
                    new RewardTable.Entry(new Reward.ItemReward("T" + run + "g", new ItemStack(Items.GOLD_INGOT)), 0)));
            java.util.function.BiFunction<String, Reward, Quest> q = (id, reward) -> new Quest(id, "", List.of(), Optional.empty(), 0, 0, 1,
                    Quest.Shape.CIRCLE, List.of(), false, List.of(new Task.CheckmarkTask(id + "t", Optional.empty())), List.of(reward), "", QuestOptions.DEFAULT);
            Quest all = q.apply("A" + run, new Reward.TableReward("A" + run + "r", Reward.TableReward.Kind.ALL, table.id(), Optional.empty()));
            Quest random = q.apply("R" + run, new Reward.TableReward("R" + run + "r", Reward.TableReward.Kind.RANDOM, table.id(), Optional.empty()));
            Quest choice = q.apply("C" + run, new Reward.TableReward("C" + run + "r", Reward.TableReward.Kind.CHOICE, table.id(), Optional.empty()));
            Quest toast = q.apply("P" + run, new Reward.ToastReward("P" + run + "r", "Hi", "there", Optional.empty()));
            QuestBook book = new QuestBook("Test", List.of(new Chapter("tb" + run, "Tables", Optional.empty(), List.of(all, random, choice, toast))),
                    QuestOptions.AutoClaim.DISABLED, List.of(), List.of(table));
            QuestManager.setBookInMemory(book);

            FakePlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "TAl" + run.substring(0, 3)));
            ClaimsData.get(server).onPlayerJoin(p.getUUID(), p.getGameProfile().getName());
            var inv = p.getInventory();

            QuestManager.taskAction(p, "A" + run + "t");
            QuestManager.claim(p, "A" + run);
            check(helper, inv.countItem(Items.DIAMOND) == 1 && inv.countItem(Items.EMERALD) == 1 && inv.countItem(Items.GOLD_INGOT) == 1,
                    "'all' table reward should give every entry");
            inv.clearContent();

            QuestManager.taskAction(p, "R" + run + "t");
            QuestManager.claim(p, "R" + run);
            check(helper, inv.countItem(Items.DIAMOND) + inv.countItem(Items.EMERALD) == 1 && inv.countItem(Items.GOLD_INGOT) == 0,
                    "random table reward should give one entry, never a weight 0 one");
            inv.clearContent();

            QuestManager.taskAction(p, "C" + run + "t");
            QuestManager.claim(p, "C" + run);
            check(helper, inv.isEmpty(), "choice reward claimed without a choice");
            QuestManager.claim(p, "C" + run, java.util.Map.of("C" + run + "r", 7));
            check(helper, inv.isEmpty(), "choice reward claimed with a bad choice");
            QuestManager.claim(p, "C" + run, java.util.Map.of("C" + run + "r", 1));
            check(helper, inv.countItem(Items.EMERALD) == 1 && inv.countItem(Items.DIAMOND) == 0, "chosen reward not given");
            QuestManager.claim(p, "C" + run, java.util.Map.of("C" + run + "r", 0));
            check(helper, inv.countItem(Items.DIAMOND) == 0, "choice reward claimed twice");

            QuestManager.taskAction(p, "P" + run + "t");
            QuestManager.claim(p, "P" + run); // a popup for a player without the mod: nothing breaks
            check(helper, ProgressData.get(server).team(QuestManager.teamOf(p)).hasClaimed(p.getUUID(), "P" + run), "popup reward not claimed");

            // Loot picks lootSize entries, weight 0 never
            var picks = table.pick(level.random, 50);
            check(helper, picks.size() == 50 && picks.stream().noneMatch(e -> e.weight() == 0), "loot picks wrong");

            // Statistic and biome checks
            p.getStats().setValue(p, net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.JUMP), 7);
            check(helper, net.succ.succsquests.logic.TaskChecks.stat(p, net.minecraft.resources.ResourceLocation.withDefaultNamespace("jump")) == 7,
                    "jump statistic wrong");
            p.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1, 2, 1)));
            String biome = level.getBiome(p.blockPosition()).unwrapKey().orElseThrow().location().toString();
            check(helper, net.succ.succsquests.logic.TaskChecks.inBiome(p, biome), "should be in " + biome);
            check(helper, !net.succ.succsquests.logic.TaskChecks.inBiome(p, "#minecraft:is_nether"), "overworld isn't a nether biome");

            // Map pictures and links survive editing the chapter
            var image = new net.succ.succsquests.quest.ChapterImage("I" + run, "succsquests:uploaded/test", 1, 2, 3, 2, 0, -1, 255, 0xFFFFFF, "", false);
            var link = new net.succ.succsquests.quest.QuestLink("L" + run, "A" + run, 5, 5, 1, Optional.empty());
            book = QuestEditor.setChapterExtras(book, "tb" + run, List.of(image), List.of(link));
            book = QuestEditor.upsertChapter(book, "tb" + run, "Tables!", ItemStack.EMPTY, 0, "Group one");
            Chapter ch = book.chapter("tb" + run).orElseThrow();
            check(helper, ch.title().equals("Tables!") && ch.images().equals(List.of(image)) && ch.links().equals(List.of(link)) && ch.quests().size() == 4,
                    "editing a chapter lost its pictures, links or quests");
            check(helper, book.group(ch.group()).map(g -> g.title().equals("Group one")).orElse(false), "chapter group not made");
            book = QuestEditor.upsertChapter(book, "tb" + run, "Tables!", ItemStack.EMPTY, 0, "");
            check(helper, book.groups().isEmpty(), "unused chapter group should be removed");
            book = QuestEditor.deleteTable(book, table.id());
            check(helper, book.tables().isEmpty(), "table not deleted");

            // Upload checks
            byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R', 0, 0, 0, 64, 0, 0, 0, 32};
            int[] size = net.succ.succsquests.logic.ImageStore.pngSize(png);
            check(helper, size != null && size[0] == 64 && size[1] == 32, "PNG size wrong");
            check(helper, net.succ.succsquests.logic.ImageStore.pngSize("GIF89a not a png at all!".getBytes()) == null, "non-PNG accepted");
            check(helper, net.succ.succsquests.logic.ImageStore.cleanName("../My Picture!.PNG").equals("___my_picture_"), "name not cleaned: "
                    + net.succ.succsquests.logic.ImageStore.cleanName("../My Picture!.PNG"));
            helper.succeed();
        } finally {
            QuestManager.setBookInMemory(original);
        }
    }

    /** Linear vs flexible progression, emergency items, pins, and book settings saved in data.snbt. */
    @GameTest(template = "empty")
    public static void bookSettings(GameTestHelper helper) throws java.io.IOException {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        QuestBook original = QuestManager.book();
        try {
            String run = Integer.toHexString(level.random.nextInt(0xFFFFFF));
            java.util.function.BiFunction<String, List<String>, Quest> q = (id, deps) -> new Quest(id, "", List.of(), Optional.empty(), 0, 0, 1,
                    Quest.Shape.CIRCLE, deps, false, List.of(new Task.CheckmarkTask(id + "t", Optional.empty())), List.of(), "", QuestOptions.DEFAULT);
            Quest a = q.apply("A" + run, List.of());
            Quest linear = q.apply("L" + run, List.of("A" + run));
            Quest flexible = new Quest("F" + run, "", List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, List.of("A" + run), false,
                    List.of(new Task.CheckmarkTask("F" + run + "t", Optional.empty())), List.of(), "",
                    QuestOptions.DEFAULT.withProgression(QuestOptions.Progression.FLEXIBLE));
            var settings = new net.succ.succsquests.quest.BookSettings(QuestOptions.Progression.LINEAR, QuestOptions.AutoClaim.DISABLED,
                    Quest.Shape.HEXAGON, List.of(new ItemStack(Items.OAK_SAPLING, 2), new ItemStack(Items.ICE)), 600, true, "&cLocked!", true, false,
                    true, 40, 0.25);
            QuestBook book = new QuestBook("Settings test", List.of(new Chapter("set" + run, "S", Optional.empty(), List.of(a, linear, flexible))),
                    settings, List.of(), List.of());
            QuestManager.setBookInMemory(book);
            FakePlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "SAl" + run.substring(0, 3)));
            ClaimsData.get(server).onPlayerJoin(p.getUUID(), p.getGameProfile().getName());
            var progress = ProgressData.get(server).team(QuestManager.teamOf(p));

            // Linear: no progress before A; flexible: progress, but no completion before A
            QuestManager.taskAction(p, "L" + run + "t");
            check(helper, progress.task("L" + run + "t") == 0, "linear quest progressed while locked");
            QuestManager.taskAction(p, "F" + run + "t");
            check(helper, progress.task("F" + run + "t") == 1 && !progress.isComplete("F" + run), "flexible quest should progress but not complete");
            QuestManager.taskAction(p, "A" + run + "t");
            check(helper, progress.isComplete("F" + run), "flexible quest should complete once A is done");
            check(helper, !progress.isComplete("L" + run), "linear quest completed without its task");

            // Chapter-wide flexible
            QuestBook chapterFlexible = book.withChapters(List.of(book.chapters().getFirst().withProgression(QuestOptions.Progression.FLEXIBLE)));
            check(helper, chapterFlexible.progression(linear) == QuestOptions.Progression.FLEXIBLE
                    && chapterFlexible.progression(flexible) == QuestOptions.Progression.FLEXIBLE
                    && book.progression(linear) == QuestOptions.Progression.LINEAR, "progression mode lookup wrong");

            // Emergency items, then the cooldown
            QuestManager.giveEmergencyItems(p);
            check(helper, p.getInventory().countItem(Items.OAK_SAPLING) == 2 && p.getInventory().countItem(Items.ICE) == 1, "emergency items not given");
            QuestManager.giveEmergencyItems(p);
            check(helper, p.getInventory().countItem(Items.OAK_SAPLING) == 2, "emergency items given again during the cooldown");

            // Pins
            QuestManager.setPinned(p, "A" + run, true);
            QuestManager.setPinned(p, "F" + run, true);
            QuestManager.setPinned(p, "nope" + run, true);
            QuestManager.setPinned(p, "A" + run, false);
            check(helper, ProgressData.get(server).pinned(p.getUUID()).equals(List.of("F" + run)), "pins wrong: " + ProgressData.get(server).pinned(p.getUUID()));
            QuestManager.setAutoPin(p, true);
            check(helper, ProgressData.get(server).autoPin(p.getUUID()), "auto-pin not saved");

            // Settings survive writing FTB files and reading them back
            var dir = java.nio.file.Files.createTempDirectory("ftbtest-settings");
            var registries = level.registryAccess();
            net.succ.succsquests.data.ftb.FtbFormat.write(book, new net.succ.succsquests.data.ftb.FtbFormat.Raw(), dir, registries);
            var back = net.succ.succsquests.data.ftb.FtbFormat.read(dir, registries).book();
            var s2 = back.settings();
            check(helper, s2.progression() == settings.progression() && s2.defaultShape() == Quest.Shape.HEXAGON && s2.emergencyCooldown() == 600
                    && s2.disableGui() && s2.lockMessage().equals("&cLocked!") && s2.pauseGame() && !s2.showLockIcons() && s2.dropBookOnDeath()
                    && s2.detectionDelay() == 40 && s2.gridScale() == 0.25 && s2.emergencyItems().size() == 2
                    && ItemStack.matches(s2.emergencyItems().getFirst(), settings.emergencyItems().getFirst()), "settings didn't survive the files: " + s2);
            check(helper, back.quest("F" + run).map(f -> f.options().progression() == QuestOptions.Progression.FLEXIBLE).orElse(false)
                    && back.quest("A" + run).map(x -> x.shape() == Quest.Shape.CIRCLE).orElse(false), "quest progression or shape lost");
            String data = java.nio.file.Files.readString(dir.resolve("data.snbt"));
            check(helper, data.contains("progression_mode: \"linear\"") || !data.contains("progression_mode"), "progression written oddly");
            check(helper, data.contains("emergency_items_cooldown: 600") && data.contains("default_quest_shape: \"hexagon\""), "data.snbt fields missing:\n" + data);
            helper.succeed();
        } finally {
            QuestManager.setBookInMemory(original);
        }
    }

    /** Game stages, only-from-crafting tasks, loot crates (opening and mob drops), the API and events for scripts. */
    @GameTest(template = "empty")
    public static void stagesCratesScripts(GameTestHelper helper) throws java.io.IOException {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        QuestBook original = QuestManager.book();
        java.util.List<String> events = new java.util.ArrayList<>();
        java.util.function.Consumer<net.succ.succsquests.api.SuccsQuestsEvent.QuestCompleted> onCompleted = c -> events.add("completed " + c.getQuestId());
        java.util.function.Consumer<net.succ.succsquests.api.SuccsQuestsEvent.CustomReward> onCustom = c -> events.add("custom " + c.getRewardId());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.succ.succsquests.api.SuccsQuestsEvent.QuestCompleted.class, onCompleted);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.succ.succsquests.api.SuccsQuestsEvent.CustomReward.class, onCustom);
        try {
            String run = Integer.toHexString(level.random.nextInt(0xFFFFFF));
            String stage = "stage_" + run;
            Quest stageQuest = new Quest("S" + run, "", List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, List.of(), false,
                    List.of(new Task.StageTask("S" + run + "t", stage, false, Optional.empty())),
                    List.of(new Reward.StageReward("S" + run + "r", "reward_" + stage, false, Optional.empty()),
                            new Reward.UnknownReward("S" + run + "c", "custom", Optional.empty())), "", QuestOptions.DEFAULT);
            Quest crafting = new Quest("K" + run, "", List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, List.of(), false,
                    List.of(new Task.ItemTask("K" + run + "t", Optional.of(net.minecraft.resources.ResourceLocation.withDefaultNamespace("stick")),
                            Optional.empty(), 8, false, Optional.empty(), Optional.empty(), false, true)), List.of(), "", QuestOptions.DEFAULT);
            RewardTable crateTable = new RewardTable("C" + run, "Gems", Optional.empty(), 3,
                    List.of(new RewardTable.Entry(new Reward.ItemReward("C" + run + "e", new ItemStack(Items.EMERALD)), 1)),
                    Optional.of(new net.succ.succsquests.quest.LootCrate("gems_" + run, "Gem Crate", 0x00FF00, true, 0, 1, 0)));
            var settings = new net.succ.succsquests.quest.BookSettings(QuestOptions.Progression.LINEAR, QuestOptions.AutoClaim.DISABLED,
                    Quest.Shape.CIRCLE, List.of(), 300, false, "", false, true, false, 20, 0.5, true,
                    new net.succ.succsquests.quest.BookSettings.NoDrop(1, 0, 0));
            QuestBook book = new QuestBook("Scripts", List.of(new Chapter("sc" + run, "S", Optional.empty(), List.of(stageQuest, crafting))),
                    settings, List.of(), List.of(crateTable));
            QuestManager.setBookInMemory(book);
            FakePlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "KAl" + run.substring(0, 3)));
            ClaimsData.get(server).onPlayerJoin(p.getUUID(), p.getGameProfile().getName());
            var progress = ProgressData.get(server).team(QuestManager.teamOf(p));

            // Stage task: done once the player has the stage; stage reward gives one; custom reward fires the event
            QuestManager.poll(p);
            check(helper, !progress.isComplete("S" + run), "stage task done without the stage");
            net.succ.succsquests.api.SuccsQuestsApi.addStage(p, stage);
            check(helper, net.succ.succsquests.api.SuccsQuestsApi.hasStage(p, stage), "stage not added");
            QuestManager.poll(p);
            check(helper, progress.isComplete("S" + run), "stage task not done with the stage");
            QuestManager.claim(p, "S" + run);
            check(helper, net.succ.succsquests.api.SuccsQuestsApi.hasStage(p, "reward_" + stage), "stage reward not given");
            check(helper, events.contains("completed S" + run) && events.contains("custom S" + run + "c"), "events missing: " + events);

            // Only from crafting: holding sticks doesn't count, crafting them does
            p.getInventory().add(new ItemStack(Items.STICK, 16));
            QuestManager.poll(p);
            check(helper, progress.task("K" + run + "t") == 0, "only-from-crafting task counted the inventory");
            QuestManager.onCrafted(p, new ItemStack(Items.STICK, 4));
            QuestManager.onCrafted(p, new ItemStack(Items.DIAMOND, 4));
            check(helper, progress.task("K" + run + "t") == 4, "crafted sticks not counted: " + progress.task("K" + run + "t"));
            QuestManager.onCrafted(p, new ItemStack(Items.STICK, 4));
            check(helper, progress.isComplete("K" + run), "crafting task not complete");

            // API: progress a task by script
            net.succ.succsquests.api.SuccsQuestsApi.resetQuest(p, "K" + run);
            net.succ.succsquests.api.SuccsQuestsApi.addTaskProgress(p, "K" + run + "t", 8);
            check(helper, net.succ.succsquests.api.SuccsQuestsApi.isComplete(p, "K" + run), "API task progress didn't complete the quest");

            // Loot crates: opening gives loot-size picks; the whole stack when sneaking
            ItemStack crate = net.succ.succsquests.LootCrateItem.of("gems_" + run);
            crate.setCount(3);
            p.getInventory().clearContent();
            QuestManager.openCrate(p, crate, false);
            check(helper, p.getInventory().countItem(Items.EMERALD) == 3 && crate.getCount() == 2, "opening a crate wrong");
            QuestManager.openCrate(p, crate, true);
            check(helper, p.getInventory().countItem(Items.EMERALD) == 9 && crate.isEmpty(), "opening all crates wrong");

            // Mob drops: monsters always drop this crate (weight 1, no-drop 0); passive mobs never (no-drop 1, crate 0)
            var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
            var cow = net.minecraft.world.entity.EntityType.COW.create(level);
            ItemStack drop = QuestManager.crateDrop(zombie, level.random);
            check(helper, drop != null && net.succ.succsquests.LootCrateItem.crateId(drop).equals("gems_" + run), "monster didn't drop the crate");
            check(helper, QuestManager.crateDrop(cow, level.random) == null, "passive mob dropped a crate");

            // Crates are written as FTB's crate item and come back as ours
            var dir = java.nio.file.Files.createTempDirectory("ftbtest-crates");
            Quest withCrate = new Quest("R" + run, "", List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, List.of(), false, List.of(),
                    List.of(Reward.ItemReward.of("R" + run + "r", net.succ.succsquests.LootCrateItem.of("gems_" + run), 2)), "", QuestOptions.DEFAULT);
            QuestBook files = book.withChapters(List.of(book.chapters().getFirst().withQuests(List.of(stageQuest, crafting, withCrate))));
            net.succ.succsquests.data.ftb.FtbFormat.write(files, new net.succ.succsquests.data.ftb.FtbFormat.Raw(), dir, level.registryAccess());
            String chapterFile = java.nio.file.Files.readString(java.nio.file.Files.list(dir.resolve("chapters")).findFirst().orElseThrow());
            check(helper, chapterFile.contains("ftbquests:lootcrate") && chapterFile.contains("gamestage") && chapterFile.contains("only_from_crafting: true"),
                    "FTB fields missing:\n" + chapterFile);
            var back = net.succ.succsquests.data.ftb.FtbFormat.read(dir, level.registryAccess()).book();
            check(helper, back.quest("R" + run).map(q -> q.rewards().getFirst() instanceof Reward.ItemReward ir
                    && net.succ.succsquests.LootCrateItem.crateId(ir.item()).equals("gems_" + run) && ir.amount() == 2).orElse(false), "crate reward not read back");
            check(helper, back.table("C" + run).flatMap(RewardTable::crate).map(c -> c.name().equals("Gem Crate") && c.glow() && c.monster() == 1).orElse(false),
                    "loot crate settings not read back");
            check(helper, back.settings().dropLootCrates() && back.settings().noDrop().passive() == 1, "crate drop settings not read back");
            check(helper, back.quest("S" + run).map(q -> q.tasks().getFirst() instanceof Task.StageTask st && st.stage().equals(stage)
                    && q.rewards().getFirst() instanceof Reward.StageReward).orElse(false), "stage task/reward not read back");
            check(helper, back.quest("K" + run).map(q -> q.tasks().getFirst() instanceof Task.ItemTask it && it.onlyFromCrafting()).orElse(false),
                    "only-from-crafting not read back");
            helper.succeed();
        } finally {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(onCompleted);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(onCustom);
            QuestManager.setBookInMemory(original);
        }
    }

    /** Task screens (energy, items, fluid), the detector, quest and stage barriers, and "exclude from claim all". */
    @GameTest(template = "empty")
    public static void questBlocks(GameTestHelper helper) throws java.io.IOException {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        QuestBook original = QuestManager.book();
        try {
            String run = Integer.toHexString(level.random.nextInt(0xFFFFFF));
            String e = "E" + run, f = "F" + run, g = "G" + run, h = "H" + run, k = "K" + run, x = "X" + run, y = "Y" + run;
            QuestOptions excluded = QuestOptions.DEFAULT.withReward(x + "r", QuestOptions.AutoClaim.DEFAULT, false, true);
            QuestBook book = new QuestBook("Blocks", List.of(new Chapter("bl" + run, "Blocks", Optional.empty(), List.of(
                    quest(e, List.of(), List.of(new Task.EnergyTask(e + "t", 2500, 1000, Optional.empty())), List.of()),
                    quest(f, List.of(), List.of(item(f + "t", Items.IRON_INGOT, 4, false)), List.of()),
                    quest(g, List.of(), List.of(new Task.FluidTask(g + "t", ResourceLocation.withDefaultNamespace("water"), 2000, Optional.empty())), List.of()),
                    quest(h, List.of(), List.of(item(h + "t", Items.DIAMOND, 1, true)), List.of()),
                    quest(k, List.of(h), List.of(item(k + "t", Items.GOLD_INGOT, 1, false)), List.of()),
                    new Quest(x, x, List.of(), Optional.empty(), 0, 0, 1, Quest.Shape.CIRCLE, List.of(), false, List.of(),
                            List.of(new Reward.ItemReward(x + "r", new ItemStack(Items.EMERALD))), "", excluded),
                    quest(y, List.of(), List.of(), List.of(new Reward.ItemReward(y + "r", new ItemStack(Items.EMERALD))))))));
            QuestManager.setBookInMemory(book);
            FakePlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "BAl" + run.substring(0, 3)));
            ClaimsData.get(server).onPlayerJoin(p.getUUID(), p.getGameProfile().getName());
            UUID team = QuestManager.teamOf(p);
            var progress = ProgressData.get(server).team(team);

            var pos = helper.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1));
            level.setBlockAndUpdate(pos, net.succ.succsquests.block.ModBlocks.TASK_SCREEN.get().defaultBlockState());
            var screen = (net.succ.succsquests.block.TaskScreenBlockEntity) level.getBlockEntity(pos);
            check(helper, screen != null, "no task screen block entity");
            screen.setTeam(team, "Test");
            Runnable tick = () -> net.succ.succsquests.block.TaskScreenBlockEntity.serverTick(level, pos, level.getBlockState(pos), screen);

            // Energy: at most max input (1000) per tick, added at the end of the tick
            screen.setTarget(e + "t");
            var energy = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, pos, null);
            check(helper, energy != null && energy.canReceive(), "task screen has no energy input");
            check(helper, energy.receiveEnergy(3000, false) == 1000 && energy.receiveEnergy(500, false) == 0, "max input not applied");
            tick.run();
            check(helper, progress.task(e + "t") == 1000, "energy not added: " + progress.task(e + "t"));
            energy.receiveEnergy(1000, false);
            tick.run();
            check(helper, energy.receiveEnergy(1000, false) == 500, "took more energy than the task needs");
            tick.run();
            check(helper, progress.isComplete(e), "energy task not complete");
            check(helper, energy.receiveEnergy(1000, false) == 0, "took energy for a finished task");

            // Items: only what's still needed
            screen.setTarget(f + "t");
            var items = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, pos, null);
            check(helper, items.insertItem(0, new ItemStack(Items.DIRT, 5), false).getCount() == 5, "took the wrong item");
            check(helper, items.insertItem(0, new ItemStack(Items.IRON_INGOT, 10), false).getCount() == 6, "took more iron than needed");
            tick.run();
            check(helper, progress.isComplete(f), "item task not complete from the screen");

            // Fluid
            screen.setTarget(g + "t");
            var fluids = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, pos, null);
            var water = new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 3000);
            var lava = new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 1000);
            check(helper, fluids.fill(lava, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 0, "took the wrong fluid");
            check(helper, fluids.fill(water, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 2000, "fluid amount wrong");
            tick.run();
            check(helper, progress.isComplete(g), "fluid task not complete from the screen");

            // A locked quest's task takes nothing
            screen.setTarget(k + "t");
            check(helper, items.insertItem(0, new ItemStack(Items.GOLD_INGOT), false).getCount() == 1, "locked task took items");
            tick.run();
            check(helper, screen.status() == net.succ.succsquests.block.TaskScreenBlockEntity.Status.LOCKED, "screen doesn't show locked");

            // Barriers: closed until the quest is done / the stage is there
            var barrierPos = pos.east();
            level.setBlockAndUpdate(barrierPos, net.succ.succsquests.block.ModBlocks.QUEST_BARRIER.get().defaultBlockState());
            ((net.succ.succsquests.block.BarrierBlockEntity) level.getBlockEntity(barrierPos)).setTarget(h);
            var stagePos = pos.west();
            level.setBlockAndUpdate(stagePos, net.succ.succsquests.block.ModBlocks.STAGE_BARRIER.get().defaultBlockState());
            ((net.succ.succsquests.block.BarrierBlockEntity) level.getBlockEntity(stagePos)).setTarget("gate_" + run);
            var ctx = net.minecraft.world.phys.shapes.CollisionContext.of(p);
            check(helper, !level.getBlockState(barrierPos).getCollisionShape(level, barrierPos, ctx).isEmpty(), "quest barrier open too early");
            check(helper, !level.getBlockState(stagePos).getCollisionShape(level, stagePos, ctx).isEmpty(), "stage barrier open too early");

            // Detector: completes the quest for the team (h has no lock)
            QuestManager.detect(server, team, h);
            check(helper, progress.isComplete(h), "detector didn't complete the quest");
            check(helper, level.getBlockState(barrierPos).getCollisionShape(level, barrierPos, ctx).isEmpty(), "quest barrier still closed");
            var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
            check(helper, !level.getBlockState(barrierPos).getCollisionShape(level, barrierPos,
                    net.minecraft.world.phys.shapes.CollisionContext.of(zombie)).isEmpty(), "barrier let a mob through");
            net.succ.succsquests.logic.Stages.set(p, "gate_" + run, true);
            check(helper, level.getBlockState(stagePos).getCollisionShape(level, stagePos, ctx).isEmpty(), "stage barrier still closed");
            tick.run();
            check(helper, items.insertItem(0, new ItemStack(Items.GOLD_INGOT), false).isEmpty(), "unlocked task didn't take items");

            // Claim all skips the quest with an excluded reward
            check(helper, !QuestLogic.inClaimAll(book, book.quest(x).orElseThrow()) && QuestLogic.inClaimAll(book, book.quest(y).orElseThrow()),
                    "claim all rules wrong");
            p.getInventory().clearContent();
            QuestManager.poll(p); // X and Y have no tasks: complete now
            check(helper, progress.isComplete(x) && progress.isComplete(y), "quests without tasks not complete");
            check(helper, QuestManager.claimAll(p) == 1 && p.getInventory().countItem(Items.EMERALD) == 1, "claim all didn't skip the excluded quest");

            // FTB files: forge_energy tasks and exclude_from_claim_all
            var dir = java.nio.file.Files.createTempDirectory("ftbtest-blocks");
            net.succ.succsquests.data.ftb.FtbFormat.write(book, new net.succ.succsquests.data.ftb.FtbFormat.Raw(), dir, level.registryAccess());
            String chapterFile = java.nio.file.Files.readString(java.nio.file.Files.list(dir.resolve("chapters")).findFirst().orElseThrow());
            check(helper, chapterFile.contains("forge_energy") && chapterFile.contains("max_input: 1000L") && chapterFile.contains("exclude_from_claim_all: true"),
                    "FTB fields missing:\n" + chapterFile);
            var back = net.succ.succsquests.data.ftb.FtbFormat.read(dir, level.registryAccess()).book();
            check(helper, back.quest(e).map(q -> q.tasks().getFirst() instanceof Task.EnergyTask et && et.energy() == 2500 && et.maxInput() == 1000).orElse(false),
                    "energy task not read back");
            check(helper, back.quest(x).map(q -> q.options().excludeFromClaimAll().contains(x + "r")).orElse(false), "exclude from claim all not read back");
            helper.succeed();
        } finally {
            QuestManager.setBookInMemory(original);
        }
    }

    /** FTB-style text: & codes, hex colors, \& escapes, JSON with click and hover. */
    @GameTest(template = "empty")
    public static void questText(GameTestHelper helper) {
        var c = net.succ.succsquests.quest.QuestText.of("&aGreen &lbold&r plain &#FF8800orange \\&amp");
        List<net.minecraft.network.chat.Component> parts = c.getSiblings();
        check(helper, c.getString().equals("Green bold plain orange &amp"), "text wrong: " + c.getString());
        check(helper, parts.get(0).getStyle().getColor().getValue() == 0x55FF55, "&a should be green");
        check(helper, parts.get(1).getStyle().isBold() && parts.get(1).getStyle().getColor().getValue() == 0x55FF55, "&l should keep the color");
        check(helper, parts.get(2).getStyle().getColor() == null && !parts.get(2).getStyle().isBold(), "&r should reset");
        check(helper, parts.get(3).getStyle().getColor().getValue() == 0xFF8800, "&#FF8800 should be orange");
        var json = net.succ.succsquests.quest.QuestText.of("[\"Go to \", {\"text\": \"Iron\", \"color\": \"yellow\", "
                + "\"clickEvent\": {\"action\": \"change_page\", \"value\": \"4A707D443EC2DE33\"}, "
                + "\"hoverEvent\": {\"action\": \"show_text\", \"contents\": \"Opens the quest\"}}]");
        var link = json.getSiblings().stream().filter(s -> s.getString().equals("Iron")).findFirst().orElseThrow();
        check(helper, json.getString().equals("Go to Iron") && link.getStyle().getClickEvent() != null
                && link.getStyle().getClickEvent().getValue().equals("4A707D443EC2DE33") && link.getStyle().getHoverEvent() != null,
                "JSON text lost its click or hover: " + json);
        helper.succeed();
    }

    /** Writes the book, reads it back, and checks nothing changed. */
    private static void roundTrip(GameTestHelper helper, net.succ.succsquests.data.ftb.FtbFormat.Loaded loaded, java.nio.file.Path out)
            throws java.io.IOException {
        var registries = helper.getLevel().registryAccess();
        net.succ.succsquests.data.ftb.FtbFormat.write(loaded.book(), loaded.raw(), out, registries);
        var again = net.succ.succsquests.data.ftb.FtbFormat.read(out, registries);
        var ops = net.minecraft.resources.RegistryOps.create(net.minecraft.nbt.NbtOps.INSTANCE, registries);
        for (int i = 0; i < loaded.book().chapters().size(); i++) {
            var a = Chapter.CODEC.encodeStart(ops, loaded.book().chapters().get(i)).getOrThrow();
            var b = Chapter.CODEC.encodeStart(ops, again.book().chapters().get(i)).getOrThrow();
            if (!a.equals(b)) {
                helper.fail("chapter " + loaded.book().chapters().get(i).id() + " changed after writing and reading back");
            }
        }
        check(helper, again.book().chapters().size() == loaded.book().chapters().size(), "chapter count changed in the round trip");
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) helper.fail(message);
    }
}
