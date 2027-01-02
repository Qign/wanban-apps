package tv.wanban.apps.hextris;

import java.lang.reflect.Method;
import java.util.Arrays;

/** Production rule regression checks; no Android stubs, desktop renderer or JAR delivery. */
public final class HextrisChecks {
    private static int scenarios;

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void scenario(String name, Runnable body) {
        body.run();
        scenarios++;
        System.out.println("PASS " + name);
    }

    private static GameCore running(int difficulty) {
        GameCore game = new GameCore();
        game.reset(101L);
        game.setDifficulty(difficulty);
        game.startGame();
        game.consumeSound();
        return game;
    }

    private static void resolve(GameCore game) {
        try {
            Method method = GameCore.class.getDeclaredMethod("resolveMatches");
            method.setAccessible(true);
            method.invoke(game);
            settle(game);
        } catch (ReflectiveOperationException exc) {
            throw new AssertionError("Cannot exercise production match resolver", exc);
        }
    }

    private static void settle(GameCore game) {
        int frames = 0;
        while (game.clearing && frames++ < 600) game.update(1f / 60f, false);
        expect(!game.clearing, "finite clear sequence drains");
    }

    private static void cell(GameCore game, int slot, int layer, int color) {
        game.grid[slot * GameCore.LAYERS + layer] = color;
        game.slotCount[slot] = Math.max(game.slotCount[slot], layer + 1);
    }

    private static void invariant(GameCore game) {
        expect(game.webRotation >= 0 && game.webRotation < 6, "rotation range");
        expect(game.blockCount >= 0 && game.blockCount <= GameCore.MAX_BLOCKS, "entity budget");
        expect(game.score >= 0 && game.bestScore >= game.score, "score invariant");
        for (int slot = 0; slot < 6; slot++) {
            int count = game.slotCount[slot];
            expect(count >= 0 && count <= GameCore.LAYERS, "layer budget");
            for (int layer = 0; layer < GameCore.LAYERS; layer++) {
                int color = game.grid[slot * GameCore.LAYERS + layer];
                expect(layer < count ? color >= 0 && color < GameCore.COLOR_COUNT : color == -1,
                       "stack is contiguous and colors are valid");
            }
        }
        for (int i = 0; i < game.blockCount; i++) {
            GameCore.Block block = game.blocks[i];
            if (block.active) {
                expect(block.baseSlot >= 0 && block.baseSlot < 6, "falling track");
                expect(Float.isFinite(block.radius) && Float.isFinite(block.hold), "finite motion");
            }
        }
    }

    public static void main(String[] args) {
        scenario("ready, start, reset and best score", () -> {
            GameCore game = new GameCore();
            game.rotateStep(1);
            expect(game.webRotation == 0 && game.state == GameCore.STATE_READY, "ready stays idle");
            game.update(1f / 60f, false);
            expect(game.blockCount == 0, "no falling blocks before start");
            game.update(1f / 60f, true);
            expect(game.state == GameCore.STATE_RUNNING, "confirm starts");
            expect(game.consumeSound() == GameCore.SOUND_START && game.consumeSound() == GameCore.SOUND_NONE,
                   "sound consumed once");
            game.bestScore = 90; game.score = 30;
            game.setDifficulty(GameCore.DIFF_HARD);
            game.reset(202L);
            expect(game.score == 0 && game.blockCount == 0 && game.bestScore == 90, "reset retains record");
            expect(game.difficulty == GameCore.DIFF_HARD, "reset retains difficulty");
            invariant(game);
        });
        scenario("difficulty clamps and batch progression", () -> {
            GameCore clamp = new GameCore();
            clamp.setDifficulty(-99); expect(clamp.difficulty == 0, "lower clamp");
            clamp.setDifficulty(99); expect(clamp.difficulty == 2, "upper clamp");
            for (int diff = 0; diff < 3; diff++) {
                for (int turn : new int[]{0, 2, 3, 5, 6, 40}) {
                    GameCore game = running(diff); game.batchIndex = turn;
                    game.update(1f / 60f, false);
                    int expected = diff == 0 || turn < 3 ? 1 : diff == 1 || turn < 6 ? 2 : 3;
                    expect(game.blockCount == expected && game.batchIndex == turn + 1, "batch threshold");
                    for (int i = 1; i < expected; i++) {
                        expect(game.blocks[i].baseSlot == (game.blocks[0].baseSlot + i) % 6, "adjacent tracks");
                    }
                }
            }
        });
        scenario("outer hold cannot be skipped by acceleration", () -> {
            GameCore game = running(0); game.update(1f / 60f, false);
            float radius = game.blocks[0].radius;
            for (int i = 0; i < 59; i++) game.update(1f / 60f, true);
            expect(game.blocks[0].radius == radius, "one-second hold");
            for (int i = 0; i < 4; i++) game.update(1f / 60f, true);
            expect(game.blocks[0].radius < radius, "falls after hold");
        });
        scenario("confirm accelerates only falling motion", () -> {
            GameCore normal = running(0), fast = running(0);
            normal.update(0.01f, false); fast.update(0.01f, false);
            normal.blocks[0].hold = 0; fast.blocks[0].hold = 0;
            normal.update(0.05f, false); fast.update(0.05f, true);
            expect(fast.blocks[0].radius < normal.blocks[0].radius, "fast fall speed");
        });
        scenario("rotation wraps, falling tracks stay fixed, landing converts slots", () -> {
            GameCore game = running(0); game.update(0.01f, false);
            int track = game.blocks[0].baseSlot;
            game.rotateStep(-1); expect(game.webRotation == 5, "left wraps");
            game.rotateStep(1); expect(game.webRotation == 0, "right wraps");
            game.rotateStep(1);
            expect(game.blocks[0].baseSlot == track, "screen track does not rotate");
            game.blocks[0].hold = 0; game.blocks[0].radius = GameCore.INNER_APOTHEM;
            game.update(0.01f, false);
            expect(game.slotCount[(track + 5) % 6] == 1 && game.blockCount == 0, "land in rotated slot");
        });
        scenario("horizontal match wraps across edge 5 to 0", () -> {
            GameCore game = running(0);
            cell(game, 5, 0, 2); cell(game, 0, 0, 2); cell(game, 1, 0, 2);
            resolve(game);
            expect(game.score == 10 && Arrays.stream(game.slotCount).sum() == 0, "wrap match");
            expect(game.bestScore == 10 && game.consumeSound() == GameCore.SOUND_CLEAR, "clear feedback");
        });
        scenario("vertical match compresses surviving color", () -> {
            GameCore game = running(0);
            cell(game, 0, 0, 1); cell(game, 0, 1, 1); cell(game, 0, 2, 1); cell(game, 0, 3, 4);
            resolve(game);
            expect(game.score == 10 && game.slotCount[0] == 1 && game.grid[0] == 4, "compression");
            invariant(game);
        });
        scenario("two plus one match and disconnected rejection", () -> {
            GameCore game = running(0);
            cell(game, 0, 0, 3); cell(game, 0, 1, 3); cell(game, 5, 0, 3);
            resolve(game); expect(game.score == 10, "L shape across wrap");
            game = running(0);
            cell(game, 0, 0, 3); cell(game, 2, 0, 3); cell(game, 4, 0, 3);
            resolve(game); expect(game.score == 0, "disconnected cells cannot clear");
        });
        scenario("chain continues beyond three with exact cumulative reward", () -> {
            GameCore game = running(0);
            for (int slot = 0; slot < 4; slot++) {
                for (int layer = 0; layer < 3; layer++) cell(game, slot, layer, slot);
            }
            resolve(game);
            expect(game.score == 100 && game.gainAmount == 100 && game.gainTimer > 0, "10+20+30+40 chain");
            expect(Arrays.stream(game.slotCount).sum() == 0 && game.chainCount == 4, "all four groups clear");
            expect(game.consumeSound() == GameCore.SOUND_CHAIN, "chain sound");
        });
        scenario("animated clear phases freeze falling motion, allow rotation, reset cleanly", () -> {
            GameCore game = running(0);
            game.update(0.01f, false);
            game.blocks[0].hold = 0;
            float radius = game.blocks[0].radius;
            cell(game, 0, 0, 1); cell(game, 0, 1, 1); cell(game, 0, 2, 1); cell(game, 0, 3, 4);
            try {
                Method method = GameCore.class.getDeclaredMethod("resolveMatches");
                method.setAccessible(true); method.invoke(game);
            } catch (ReflectiveOperationException exc) { throw new AssertionError(exc); }
            expect(game.clearing && game.score == 0 && game.slotCount[0] == 4, "flash retains original cells");
            game.rotateStep(1);
            expect(game.webRotation == 1 && game.rotationOffset == -60f, "rotation accepts input immediately");
            game.update(0.05f, true);
            expect(game.blocks[0].radius == radius && game.score == 0, "clear holds falling block");
            game.update(0.09f, true);
            expect(game.clearRemoved && game.score == 10 && game.grid[0] == 4 && game.collapseFrom[0] == 3,
                    "remove once and retain collapse source");
            settle(game);
            expect(game.score == 10 && game.blocks[0].radius == radius, "no duplicate reward or movement");
            game.update(0.01f, false);
            expect(game.blocks[0].radius < radius, "fall resumes after chain");
            game.reset(5);
            expect(!game.clearing && game.chainCount == 0 && game.rotationOffset == 0, "restart clears effects");
        });
        scenario("full board drains all eighteen groups without a chain limit", () -> {
            GameCore game = running(0);
            for (int slot = 0; slot < 6; slot++)
                for (int layer = 0; layer < 9; layer++) cell(game, slot, layer, slot);
            resolve(game);
            expect(game.chainCount == 18 && game.score == 1710, "18 groups reward triangular sum");
            expect(Arrays.stream(game.slotCount).sum() == 0, "no residual matches");
            invariant(game);
        });
        scenario("preview follows every rotation and height; upgrade announces before batch", () -> {
            GameCore game = running(2); game.update(0.01f, false);
            for (int r = 0; r < 12; r++) {
                game.rotateStep(1);
                int slot = game.landingSlot(game.blocks[0]);
                expect((slot + game.webRotation) % 6 == game.blocks[0].baseSlot, "preview agrees with collision");
            }
            for (int diff = 0; diff < 3; diff++) {
                game.setDifficulty(diff);
                for (int n = 0; n < 12; n++) {
                    game.batchIndex = n;
                    expect(game.nextBatchSize() == (diff == 0 || n < 3 ? 1 : diff == 1 || n < 6 ? 2 : 3), "next batch");
                    expect(game.batchUpgradeSoon() == (diff > 0 && (n == 3 || (diff == 2 && n == 6))), "advance notice");
                }
            }
        });
        scenario("overflow enters game over without writing beyond grid", () -> {
            GameCore game = running(0);
            for (int layer = 0; layer < GameCore.LAYERS; layer++) cell(game, 0, layer, layer % 2);
            game.blockCount = 1;
            GameCore.Block block = game.blocks[0]; block.active = true; block.baseSlot = 0;
            block.radius = GameCore.OUTER_APOTHEM; block.hold = 0; block.color = 4;
            int[] before = game.grid.clone();
            game.update(0.01f, false);
            expect(game.state == GameCore.STATE_GAME_OVER && Arrays.equals(before, game.grid), "overflow is bounded");
            expect(game.consumeSound() == GameCore.SOUND_GAME_OVER, "game over feedback");
            game.rotateStep(1); expect(game.webRotation == 0, "finished board cannot rotate");
            game.update(0.1f, false); expect(game.gameOverTimer > 0, "game over timer advances");
        });
        scenario("36 deterministic seeded sessions preserve board and entity budgets", () -> {
            for (int diff = 0; diff < 3; diff++) {
                for (int seed = 1; seed <= 12; seed++) {
                    GameCore first = running(diff), second = running(diff);
                    first.reset(seed); second.reset(seed); first.startGame(); second.startGame();
                    for (int frame = 0; frame < 1800; frame++) {
                        if (frame % 23 == 0) { first.rotateStep(1); second.rotateStep(1); }
                        boolean accelerate = frame % 7 < 3;
                        first.update(1f / 60f, accelerate); second.update(1f / 60f, accelerate);
                        invariant(first); invariant(second);
                        expect(first.score == second.score && first.state == second.state
                               && first.batchIndex == second.batchIndex && Arrays.equals(first.grid, second.grid),
                               "same seed and input replay deterministically");
                    }
                }
            }
        });
        System.out.println("Hextris: " + scenarios + " scenarios passed; 36 seeded sessions; no desktop artifacts");
    }
}
