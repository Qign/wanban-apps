package tv.wanban.apps.maze;

import static tv.wanban.sdk.AppPalette.*;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.KeyEvent;
import android.os.SystemClock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Random;

/** 迷宫追逐 - 家庭休闲向吃豆人变体（蛇尾/传送门/破墙/单向门/星级） */
public final class MazeChaseGame {
    private static final int W = 17, H = 11, CELL = 44, LEFT = 266, TOP = 150;

    private static final char WALL = '#', PELLET = '.', POWER = 'o',
            PLAYER = 'P', BREAKABLE = '=', STAR = '*',
            GATE_R = '>', GATE_L = '<', EMPTY = ' ';

    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DY = {-1, 0, 1, 0};

    private static final Typeface TF_BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    private static final Typeface TF_NORMAL = Typeface.create("sans-serif", Typeface.NORMAL);

    private final char[][] maze = new char[H][W];
    private final ArrayList<Ghost> ghosts = new ArrayList<>();
    private final Paint p = new Paint(3);

    private int px, py, startPx, startPy;
    private int level = 1, lives = 3, pellets, powerTurns, score;
    private int queuedDir = -1, currentDir = -1;
    private int ghostMoveInterval = 3, movesSinceGhost;
    private long lastAutoMove;
    private boolean over, won;

    // 尾巴
    private final int[] tailX = new int[8];
    private final int[] tailY = new int[8];
    private int tailLen = 0;
    private int maxTailLen = 4;

    // 传送门
    private int portalAx, portalAy, portalBx, portalBy;
    private boolean hasPortal;

    // 可破坏墙
    private int breakableCount;

    // 星级
    private boolean hurtThisLevel;
    private boolean hasStar;
    private int stars;

    // 弹字
    private final float[] popupX = new float[8];
    private final float[] popupY = new float[8];
    private final int[] popupVal = new int[8];
    private final long[] popupTime = new long[8];
    private int popupCount = 0;

    private int ghostCombo = 0;

    public void start() { level = 1; lives = 3; score = 0; over = won = false; newLevel(); }
    public void nextLevel() { if (level < 12) level++; newLevel(); }

    private void newLevel() {
        int extraOpen = 8 + level * 2;
        int maxDeadEnds = 2;
        int minLoops = 4;

        Random rng = null;
        for (int attempt = 0; attempt < 30; attempt++) {
            rng = new Random(713L + level * 379L + attempt * 104729L);
            generateMaze(rng, extraOpen);
            if (validateMaze(maxDeadEnds, minLoops)) break;
        }

        // 玩家初始位置
        int[] pStart = findPlayerStart();
        px = pStart[0]; py = pStart[1];
        startPx = px; startPy = py;

        // 幽灵
        ghosts.clear();
        int ghostCount = Math.min(4, 1 + (level - 1) / 3);
        ghostMoveInterval = level <= 3 ? 3 : level <= 6 ? 2 : 1;
        int[][] starts = {{W - 2, H - 2}, {W - 2, 1}, {1, H - 2}, {W / 2, H - 2}};
        for (int i = 0; i < ghostCount; i++) {
            int[] pos = nearestOpen(starts[i][0], starts[i][1]);
            ghosts.add(new Ghost(pos[0], pos[1]));
        }

        // 传送门（第 5 关起）
        hasPortal = level >= 5;
        if (hasPortal) {
            int[] a = findFarthestOpen(px, py);
            char savedA = maze[a[1]][a[0]];
            maze[a[1]][a[0]] = WALL;
            int[] b = findFarthestOpen(px, py);
            maze[a[1]][a[0]] = savedA;
            portalAx = a[0]; portalAy = a[1];
            portalBx = b[0]; portalBy = b[1];
            maze[portalAy][portalAx] = EMPTY;
            maze[portalBy][portalBx] = EMPTY;
        }

        // 可破坏墙（第 8 关起）
        breakableCount = 0;
        if (level >= 8) {
            for (int tries = 0; tries < 60 && breakableCount < 3; tries++) {
                int x = 1 + rng.nextInt(W - 2);
                int y = 1 + rng.nextInt(H - 2);
                if (maze[y][x] == WALL) {
                    boolean adj = false;
                    for (int d = 0; d < 4; d++) {
                        int nx = x + DX[d], ny = y + DY[d];
                        if (nx >= 0 && nx < W && ny >= 0 && ny < H && maze[ny][nx] != WALL) { adj = true; break; }
                    }
                    if (adj) { maze[y][x] = BREAKABLE; breakableCount++; }
                }
            }
        }

        // 单向门（第 11 关起）
        if (level >= 11) {
            int count = 0;
            for (int tries = 0; tries < 40 && count < 3; tries++) {
                int x = 1 + rng.nextInt(W - 2);
                int y = 1 + rng.nextInt(H - 2);
                if (maze[y][x] == PELLET) {
                    boolean leftOpen = x > 1 && maze[y][x - 1] != WALL;
                    boolean rightOpen = x < W - 2 && maze[y][x + 1] != WALL;
                    if (leftOpen && rightOpen) {
                        maze[y][x] = rng.nextBoolean() ? GATE_R : GATE_L;
                        count++;
                    }
                }
            }
        }

        // 隐藏星星
        int[] starPos = findFarthestOpen(px, py);
        if (starPos[0] != px || starPos[1] != py) {
            maze[starPos[1]][starPos[0]] = STAR;
        }

        // 能量豆
        int[] powerA = findFarthestOpen(px, py);
        if (powerA[0] != px || powerA[1] != py) {
            maze[powerA[1]][powerA[0]] = POWER;
            char saved = maze[powerA[1]][powerA[0]];
            maze[powerA[1]][powerA[0]] = WALL;
            int[] powerB = findFarthestOpen(px, py);
            maze[powerA[1]][powerA[0]] = saved;
            if (powerB[0] != px || powerB[1] != py) {
                maze[powerB[1]][powerB[0]] = POWER;
            }
        }

        // 玩家落位
        maze[py][px] = PLAYER;

        // 统计目标
        pellets = 0;
        for (int y = 1; y < H - 1; y++) {
            for (int x = 1; x < W - 1; x++) {
                if (maze[y][x] == PELLET || maze[y][x] == POWER) pellets++;
            }
        }

        // 状态重置
        powerTurns = 0;
        movesSinceGhost = 0;
        queuedDir = -1;
        currentDir = -1;
        lastAutoMove = SystemClock.uptimeMillis();
        over = false; won = false;
        hurtThisLevel = false;
        hasStar = false;
        stars = 0;
        clearTail();
        popupCount = 0;
        ghostCombo = 0;
        maxTailLen = Math.min(8, 4 + level / 3);
    }

    // ============ 生成器 ============

    private void generateMaze(Random rng, int extraOpen) {
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) maze[y][x] = WALL;

        ArrayDeque<int[]> stack = new ArrayDeque<>();
        boolean[][] visited = new boolean[H][W];
        stack.push(new int[]{1, 1});
        visited[1][1] = true;
        maze[1][1] = PELLET;
        while (!stack.isEmpty()) {
            int[] at = stack.peek();
            ArrayList<int[]> options = new ArrayList<>();
            for (int d = 0; d < 4; d++) {
                int nx = at[0] + DX[d] * 2, ny = at[1] + DY[d] * 2;
                if (nx > 0 && nx < W - 1 && ny > 0 && ny < H - 1 && !visited[ny][nx]) {
                    options.add(new int[]{d});
                }
            }
            if (options.isEmpty()) { stack.pop(); continue; }
            int d = options.get(rng.nextInt(options.size()))[0];
            int nx = at[0] + DX[d] * 2, ny = at[1] + DY[d] * 2;
            maze[at[1] + DY[d]][at[0] + DX[d]] = PELLET;
            maze[ny][nx] = PELLET;
            visited[ny][nx] = true;
            stack.push(new int[]{nx, ny});
        }

        braid(rng);

        for (int i = 0; i < extraOpen; i++) {
            int x = 1 + rng.nextInt(W - 2);
            int y = 1 + rng.nextInt(H - 2);
            if (maze[y][x] == WALL) maze[y][x] = PELLET;
        }

        int roomCount = 2 + level / 4;
        for (int i = 0; i < roomCount; i++) {
            int rw = 2 + rng.nextInt(2);
            int rh = 2 + rng.nextInt(2);
            int rx = 1 + rng.nextInt(W - 2 - rw);
            int ry = 1 + rng.nextInt(H - 2 - rh);
            for (int y = ry; y < ry + rh; y++) {
                for (int x = rx; x < rx + rw; x++) maze[y][x] = PELLET;
            }
        }
    }

    private void braid(Random rng) {
        for (int y = 1; y < H - 1; y++) {
            for (int x = 1; x < W - 1; x++) {
                if (maze[y][x] == WALL) continue;
                int openN = 0;
                for (int d = 0; d < 4; d++) {
                    int nx = x + DX[d], ny = y + DY[d];
                    if (nx >= 0 && nx < W && ny >= 0 && ny < H && maze[ny][nx] != WALL) openN++;
                }
                if (openN != 1) continue;

                ArrayList<int[]> candidates = new ArrayList<>();
                for (int d = 0; d < 4; d++) {
                    int wx = x + DX[d], wy = y + DY[d];
                    if (wx <= 0 || wx >= W - 1 || wy <= 0 || wy >= H - 1) continue;
                    if (maze[wy][wx] != WALL) continue;
                    boolean ok = false;
                    for (int d2 = 0; d2 < 4; d2++) {
                        int ox = wx + DX[d2], oy = wy + DY[d2];
                        if (ox == x && oy == y) continue;
                        if (ox >= 0 && ox < W && oy >= 0 && oy < H && maze[oy][ox] != WALL) { ok = true; break; }
                    }
                    if (ok) candidates.add(new int[]{wx, wy});
                }
                if (!candidates.isEmpty()) {
                    int[] pick = candidates.get(rng.nextInt(candidates.size()));
                    maze[pick[1]][pick[0]] = PELLET;
                }
            }
        }
    }

    private boolean validateMaze(int maxDeadEnds, int minLoops) {
        int openCount = 0, startX = -1, startY = -1;
        for (int y = 1; y < H - 1; y++) {
            for (int x = 1; x < W - 1; x++) {
                if (maze[y][x] != WALL) {
                    openCount++;
                    if (startX < 0) { startX = x; startY = y; }
                }
            }
        }
        if (startX < 0) return false;

        boolean[][] vis = new boolean[H][W];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{startX, startY});
        vis[startY][startX] = true;
        int reached = 0;
        while (!q.isEmpty()) {
            int[] a = q.poll();
            reached++;
            for (int d = 0; d < 4; d++) {
                int nx = a[0] + DX[d], ny = a[1] + DY[d];
                if (nx >= 0 && nx < W && ny >= 0 && ny < H && !vis[ny][nx] && maze[ny][nx] != WALL) {
                    vis[ny][nx] = true;
                    q.add(new int[]{nx, ny});
                }
            }
        }
        if (reached != openCount) return false;

        int deadEnds = 0, edges = 0;
        for (int y = 1; y < H - 1; y++) {
            for (int x = 1; x < W - 1; x++) {
                if (maze[y][x] == WALL) continue;
                int n = 0;
                for (int d = 0; d < 4; d++) {
                    int nx = x + DX[d], ny = y + DY[d];
                    if (nx >= 0 && nx < W && ny >= 0 && ny < H && maze[ny][nx] != WALL) n++;
                }
                if (n == 1) deadEnds++;
                edges += n;
            }
        }
        edges /= 2;
        int loops = edges - openCount + 1;
        return deadEnds <= maxDeadEnds && loops >= minLoops;
    }

    // ============ 位置查找 ============

    private int[] findPlayerStart() {
        for (int r = 0; r < 20; r++) {
            for (int y = 1; y < H - 1; y++) {
                for (int x = 1; x < W - 1; x++) {
                    if (Math.abs(x - 1) + Math.abs(y - 1) <= r && maze[y][x] == PELLET) {
                        return new int[]{x, y};
                    }
                }
            }
        }
        return new int[]{1, 1};
    }

    private int[] nearestOpen(int x, int y) {
        for (int r = 0; r < Math.max(W, H); r++) {
            for (int yy = 1; yy < H - 1; yy++) {
                for (int xx = 1; xx < W - 1; xx++) {
                    if (Math.abs(xx - x) + Math.abs(yy - y) <= r && maze[yy][xx] == PELLET) {
                        return new int[]{xx, yy};
                    }
                }
            }
        }
        return new int[]{W - 2, H - 2};
    }

    private int[] findFarthestOpen(int fromX, int fromY) {
        int[][] dist = new int[H][W];
        for (int y = 0; y < H; y++) java.util.Arrays.fill(dist[y], -1);
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{fromX, fromY});
        dist[fromY][fromX] = 0;
        int bestX = fromX, bestY = fromY, bestD = -1;
        while (!q.isEmpty()) {
            int[] a = q.poll();
            int d = dist[a[1]][a[0]];
            if (maze[a[1]][a[0]] == PELLET && d > bestD) {
                bestD = d; bestX = a[0]; bestY = a[1];
            }
            for (int dir = 0; dir < 4; dir++) {
                int nx = a[0] + DX[dir], ny = a[1] + DY[dir];
                if (nx >= 0 && nx < W && ny >= 0 && ny < H && dist[ny][nx] < 0 && maze[ny][nx] != WALL) {
                    dist[ny][nx] = d + 1;
                    q.add(new int[]{nx, ny});
                }
            }
        }
        return new int[]{bestX, bestY};
    }

    // ============ 输入 ============

    boolean onKey(int key) {
        if (over || won) {
            if (confirm(key)) {
                if (won) nextLevel();
                else start();
            }
            return true;
        }
        int d = direction(key);
        if (d < 0) return false;
        queuedDir = d;
        if (canEnter(px, py, px + dx(d), py + dy(d))) {
            currentDir = d;
            stepPlayer(px + dx(d), py + dy(d));
            lastAutoMove = SystemClock.uptimeMillis();
        }
        return true;
    }

    private void updateAuto(long now) {
        if (over || won) return;
        if (lastAutoMove <= 0) lastAutoMove = now;
        while (now - lastAutoMove >= 155) {
            int d = queuedDir >= 0 && canEnter(px, py, px + dx(queuedDir), py + dy(queuedDir))
                    ? queuedDir : currentDir;
            if (d < 0 || !canEnter(px, py, px + dx(d), py + dy(d))) break;
            currentDir = d;
            stepPlayer(px + dx(d), py + dy(d));
            lastAutoMove += 155;
        }
    }

    // ============ 玩家移动 ============

    private boolean open(int x, int y) {
        if (x < 0 || x >= W || y < 0 || y >= H) return false;
        char c = maze[y][x];
        return c != WALL && c != BREAKABLE;
    }

    private boolean canEnter(int fromX, int fromY, int toX, int toY) {
        if (!open(toX, toY)) return false;
        char c = maze[toY][toX];
        if (c == GATE_R) return toX > fromX;
        if (c == GATE_L) return toX < fromX;
        return true;
    }

    private void stepPlayer(int nx, int ny) {
        char cell = maze[ny][nx];

        if (cell == PELLET) { pellets--; score += 10; }
        else if (cell == POWER) { pellets--; powerTurns = 10; score += 50; ghostCombo = 0; }
        else if (cell == STAR) { hasStar = true; score += 100; addPopup(nx, ny, 100); }

        addTail(px, py);

        maze[py][px] = EMPTY;
        px = nx; py = ny;
        maze[py][px] = PLAYER;

        if (cell == PELLET || cell == POWER) {
            breakAdjacentWall(nx, ny);
        }

        if (hasPortal) {
            if (px == portalAx && py == portalAy) {
                clearTail();
                maze[portalAy][portalAx] = EMPTY;
                px = portalBx; py = portalBy;
                maze[py][px] = PLAYER;
            } else if (px == portalBx && py == portalBy) {
                clearTail();
                maze[portalBy][portalBx] = EMPTY;
                px = portalAx; py = portalAy;
                maze[py][px] = PLAYER;
            }
        }

        if (pellets <= 0) {
            pellets = 0;
            won = true;
            stars = 1;
            if (!hurtThisLevel) stars++;
            if (hasStar) stars++;
            return;
        }

        moveGhosts();

        for (int i = ghosts.size() - 1; i >= 0; i--) {
            Ghost ghost = ghosts.get(i);
            if (ghost.x == px && ghost.y == py) {
                if (powerTurns > 0) {
                    ghosts.remove(i);
                    ghostCombo++;
                    int pts = 200 * ghostCombo;
                    score += pts;
                    addPopup(px, py, pts);
                } else {
                    lives--;
                    hurtThisLevel = true;
                    if (lives <= 0) over = true;
                    else resetAfterHit();
                    return;
                }
            }
        }

        if (powerTurns > 0) powerTurns--;
    }

    private void breakAdjacentWall(int x, int y) {
        for (int d = 0; d < 4; d++) {
            int nx = x + DX[d], ny = y + DY[d];
            if (nx >= 0 && nx < W && ny >= 0 && ny < H && maze[ny][nx] == BREAKABLE) {
                maze[ny][nx] = EMPTY;
                breakableCount--;
                score += 20;
                addPopup(nx, ny, 20);
            }
        }
    }

    private void resetAfterHit() {
        maze[py][px] = EMPTY;
        px = startPx; py = startPy;
        maze[py][px] = PLAYER;
        for (Ghost ghost : ghosts) {
            ghost.x = ghost.startX;
            ghost.y = ghost.startY;
        }
        powerTurns = 0;
        movesSinceGhost = 0;
        clearTail();
        ghostCombo = 0;
        won = false;
    }

    // ============ 尾巴 ============

    private void addTail(int x, int y) {
        for (int i = 0; i < tailLen; i++) {
            if (tailX[i] == x && tailY[i] == y) {
                for (int j = i; j < tailLen - 1; j++) {
                    tailX[j] = tailX[j + 1];
                    tailY[j] = tailY[j + 1];
                }
                tailLen--;
                break;
            }
        }
        if (tailLen >= maxTailLen) {
            for (int j = 0; j < tailLen - 1; j++) {
                tailX[j] = tailX[j + 1];
                tailY[j] = tailY[j + 1];
            }
            tailLen--;
        }
        tailX[tailLen] = x;
        tailY[tailLen] = y;
        tailLen++;
    }

    private boolean isTail(int x, int y) {
        for (int i = 0; i < tailLen; i++) {
            if (tailX[i] == x && tailY[i] == y) return true;
        }
        return false;
    }

    private void clearTail() { tailLen = 0; }

    // ============ 幽灵 ============

    private void moveGhosts() {
        movesSinceGhost++;
        if (movesSinceGhost < ghostMoveInterval) return;
        movesSinceGhost = 0;
        for (Ghost ghost : ghosts) {
            int first = shortestStep(ghost.x, ghost.y, px, py);
            if (first >= 0) {
                int nx = ghost.x + dx(first), ny = ghost.y + dy(first);
                if (canEnter(ghost.x, ghost.y, nx, ny) && !isTail(nx, ny)) {
                    ghost.x = nx; ghost.y = ny;
                }
            }
        }
    }

    private int shortestStep(int sx, int sy, int tx, int ty) {
        int[][] dist = new int[H][W], first = new int[H][W];
        for (int y = 0; y < H; y++) java.util.Arrays.fill(dist[y], -1);
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{sx, sy});
        dist[sy][sx] = 0;
        while (!q.isEmpty()) {
            int[] a = q.poll();
            if (a[0] == tx && a[1] == ty) return first[a[1]][a[0]];
            for (int d = 0; d < 4; d++) {
                int nx = a[0] + DX[d], ny = a[1] + DY[d];
                if (nx >= 0 && nx < W && ny >= 0 && ny < H && dist[ny][nx] < 0
                        && open(nx, ny) && canEnter(a[0], a[1], nx, ny) && !isTail(nx, ny)) {
                    dist[ny][nx] = dist[a[1]][a[0]] + 1;
                    first[ny][nx] = dist[a[1]][a[0]] == 0 ? d : first[a[1]][a[0]];
                    q.add(new int[]{nx, ny});
                }
            }
        }
        return -1;
    }

    // ============ 弹字 ============

    private void addPopup(int x, int y, int val) {
        if (popupCount >= popupX.length) {
            for (int i = 0; i < popupCount - 1; i++) {
                popupX[i] = popupX[i + 1];
                popupY[i] = popupY[i + 1];
                popupVal[i] = popupVal[i + 1];
                popupTime[i] = popupTime[i + 1];
            }
            popupCount--;
        }
        popupX[popupCount] = x;
        popupY[popupCount] = y;
        popupVal[popupCount] = val;
        popupTime[popupCount] = SystemClock.uptimeMillis();
        popupCount++;
    }

    // ============ 工具 ============

    private int direction(int k) {
        if (k == KeyEvent.KEYCODE_DPAD_UP) return 0;
        if (k == KeyEvent.KEYCODE_DPAD_RIGHT) return 1;
        if (k == KeyEvent.KEYCODE_DPAD_DOWN) return 2;
        if (k == KeyEvent.KEYCODE_DPAD_LEFT) return 3;
        return -1;
    }

    private int dx(int d) { return d == 1 ? 1 : d == 3 ? -1 : 0; }
    private int dy(int d) { return d == 2 ? 1 : d == 0 ? -1 : 0; }
    private boolean confirm(int k) { return k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER; }

    // ============ 绘制 ============

    void draw(Canvas c, long now) {
        updateAuto(SystemClock.uptimeMillis());

        p.setShader(null);
        p.setTypeface(TF_NORMAL);

        p.setColor(SURFACE);
        c.drawRoundRect(60, 38, 1220, 682, 24, 24, p);
        p.setColor(BACKGROUND);
        c.drawRoundRect(LEFT - 14, TOP - 14, LEFT + W * CELL + 14, TOP + H * CELL + 14, 16, 16, p);

        text(c, "迷宫追逐", 95, 88, 29, PRIMARY, true);
        text(c, "第 " + level + " 关    剩余目标 " + pellets + "    生命 " + lives + "    分数 " + score,
                95, 125, 18, ACCENT, false);

        String hint = "方向键 / WASD 持续移动 · 能量豆可反制幽灵 · 尾巴可堵幽灵";
        if (level >= 5) hint += " · 传送门";
        if (level >= 8) hint += " · 吃豆破墙";
        if (level >= 11) hint += " · 单向门";
        text(c, hint, 95, 650, 17, TEXT_MUTED, false);

        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                float xx = LEFT + x * CELL, yy = TOP + y * CELL;
                char cell = maze[y][x];
                if (cell == WALL) {
                    p.setColor(OUTLINE);
                    c.drawRoundRect(xx + 1, yy + 1, xx + CELL - 1, yy + CELL - 1, 5, 5, p);
                } else if (cell == BREAKABLE) {
                    p.setColor(ERROR);
                    c.drawRoundRect(xx + 3, yy + 3, xx + CELL - 3, yy + CELL - 3, 5, 5, p);
                    p.setColor(BACKGROUND);
                    c.drawRect(xx + CELL / 2 - 2, yy + 6, xx + CELL / 2 + 2, yy + CELL - 6, p);
                    c.drawRect(xx + 6, yy + CELL / 2 - 2, xx + CELL - 6, yy + CELL / 2 + 2, p);
                } else {
                    p.setColor(SURFACE);
                    c.drawRect(xx, yy, xx + CELL, yy + CELL, p);
                    if (cell == PELLET) {
                        p.setColor(ACCENT);
                        c.drawCircle(xx + CELL / 2, yy + CELL / 2, 3, p);
                    } else if (cell == POWER) {
                        p.setColor(ACCENT);
                        c.drawCircle(xx + CELL / 2, yy + CELL / 2, 8, p);
                    } else if (cell == STAR) {
                        p.setColor(0xFFFFD700);
                        c.drawCircle(xx + CELL / 2, yy + CELL / 2, 10, p);
                        p.setColor(0xFFFFFFFF);
                        c.drawCircle(xx + CELL / 2, yy + CELL / 2, 5, p);
                    } else if (cell == GATE_R) {
                        p.setColor(0xFF66DDFF);
                        c.drawRect(xx + 4, yy + CELL / 2 - 2, xx + CELL - 4, yy + CELL / 2 + 2, p);
                        c.drawCircle(xx + CELL - 8, yy + CELL / 2, 4, p);
                    } else if (cell == GATE_L) {
                        p.setColor(0xFF66DDFF);
                        c.drawRect(xx + 4, yy + CELL / 2 - 2, xx + CELL - 4, yy + CELL / 2 + 2, p);
                        c.drawCircle(xx + 8, yy + CELL / 2, 4, p);
                    }
                }
            }
        }

        if (hasPortal) {
            drawPortal(c, portalAx, portalAy, 0xFF66DDFF);
            drawPortal(c, portalBx, portalBy, 0xFFFF66DD);
        }

        // 尾巴（越新越亮）
        for (int i = 0; i < tailLen; i++) {
            float fade = (i + 1f) / Math.max(1, tailLen);
            int alpha = (int) (0x30 + 0x60 * fade);
            int color = (PRIMARY & 0x00FFFFFF) | (alpha << 24);
            p.setColor(color);
            float xx = LEFT + tailX[i] * CELL, yy = TOP + tailY[i] * CELL;
            c.drawRoundRect(xx + 6, yy + 6, xx + CELL - 6, yy + CELL - 6, 6, 6, p);
        }

        // 能量豆光环
        if (powerTurns > 0) {
            float t = Math.min(1f, powerTurns / 10f);
            int alpha = (int) (0x50 + 0x80 * t);
            p.setColor((alpha << 24) | (PRIMARY & 0x00FFFFFF));
            c.drawCircle(LEFT + px * CELL + CELL / 2f, TOP + py * CELL + CELL / 2f, 20, p);
        }

        // 玩家
        p.setColor(PRIMARY);
        c.drawCircle(LEFT + px * CELL + CELL / 2f, TOP + py * CELL + CELL / 2f, 13, p);

        // 幽灵
        for (int i = 0; i < ghosts.size(); i++) {
            Ghost g = ghosts.get(i);
            p.setColor(powerTurns > 0 ? SUCCESS : new int[]{ERROR, ACCENT, PRIMARY, SUCCESS}[i % 4]);
            c.drawCircle(LEFT + g.x * CELL + CELL / 2f, TOP + g.y * CELL + CELL / 2f, 13, p);
        }

        drawPopups(c, now);

        if (won) {
            overlay(c, "本关完成 " + starString(stars), "OK 进入下一关");
        } else if (over) {
            overlay(c, "游戏结束", "OK 重新开始");
        }
    }

    private void drawPortal(Canvas c, int x, int y, int color) {
        float xx = LEFT + x * CELL, yy = TOP + y * CELL;
        p.setColor(color);
        c.drawCircle(xx + CELL / 2, yy + CELL / 2, 16, p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(xx + CELL / 2, yy + CELL / 2, 8, p);
    }

    private void drawPopups(Canvas c, long now) {
        int w = 0;
        for (int i = 0; i < popupCount; i++) {
            long age = now - popupTime[i];
            if (age > 800) continue;
            popupX[w] = popupX[i];
            popupY[w] = popupY[i];
            popupVal[w] = popupVal[i];
            popupTime[w] = popupTime[i];
            w++;
        }
        popupCount = w;

        p.setTypeface(TF_BOLD);
        p.setTextSize(20);
        for (int i = 0; i < popupCount; i++) {
            long age = now - popupTime[i];
            float t = age / 800f;
            float yOff = -t * 40;
            int alpha = (int) (255 * (1 - t));
            p.setColor((alpha << 24) | 0xFFD700);
            c.drawText("+" + popupVal[i],
                    LEFT + popupX[i] * CELL + CELL / 2,
                    TOP + popupY[i] * CELL + CELL / 2 + yOff, p);
        }
        p.setTypeface(TF_NORMAL);
    }

    private String starString(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append("★");
        for (int i = n; i < 3; i++) sb.append("☆");
        return sb.toString();
    }

    private void text(Canvas c, String s, float x, float y, float z, int color, boolean bold) {
        p.setColor(color);
        p.setTextSize(z);
        p.setTypeface(bold ? TF_BOLD : TF_NORMAL);
        c.drawText(s, x, y, p);
    }

    private void overlay(Canvas c, String title, String hint) {
        p.setColor(SCRIM);
        c.drawRoundRect(350, 270, 930, 450, 20, 20, p);
        p.setTextSize(33);
        p.setTypeface(TF_BOLD);
        p.setColor(TEXT_PRIMARY);
        c.drawText(title, (1280 - p.measureText(title)) / 2, 340, p);
        p.setTextSize(20);
        p.setColor(PRIMARY);
        c.drawText(hint, (1280 - p.measureText(hint)) / 2, 400, p);
    }

    private static final class Ghost {
        final int startX, startY;
        int x, y;
        Ghost(int x, int y) { this.x = this.startX = x; this.y = this.startY = y; }
    }
}