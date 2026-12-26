package tv.wanban.apps.hexwar;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.Random;

import tv.wanban.sdk.AppContext;
import tv.wanban.sdk.AppPalette;
import tv.wanban.sdk.InputActions;

/**
 * 单屏六边形回合制战棋。
 * 设计约束（F-01）：
 *  - 热路径零分配：所有 Paint/Path/RectF/数组在构造时建好，draw/onKey 不 new。
 *  - 时间只用 now，dt 夹紧 [0, 0.05]。
 *  - start()/reset() 全量重置；pause() 清按住状态。
 *  - 固定 1280x720 设计坐标。
 */
public final class MyGame {

    // ---------- 棋盘常量 ----------
    private static final int COLS = 8;
    private static final int ROWS = 8;
    private static final int NCELL = COLS * ROWS;

    private static final int TERRAIN_PLAIN = 0;
    private static final int TERRAIN_FOREST = 1;
    private static final int TERRAIN_MOUNTAIN = 2;

    // 六边形尺寸（odd-r 偏移，尖顶朝上）
    private static final float HEX_R = 52f;                 // 外接圆半径
    private static final float HEX_W = (float) (Math.sqrt(3.0) * HEX_R); // 宽
    private static final float HEX_H = 2f * HEX_R;          // 高
    private static final float BOARD_X = 360f;              // 棋盘左上偏移
    private static final float BOARD_Y = 70f;
    private static final float ROW_STEP = HEX_H * 0.75f;

    // ---------- 单位 ----------
    private static final int TEAM_PLAYER = 0;
    private static final int TEAM_ENEMY = 1;

    private static final int MAX_UNITS = 8;
    private final Unit[] units = new Unit[MAX_UNITS];
    private int unitCount;

    // 单位类型
    private static final int TYPE_SWORDSMAN = 0;
    private static final int TYPE_ARCHER = 1;
    private static final int TYPE_MAGE = 2;

    // ---------- 游戏状态 ----------
    private static final int STATE_PLAYER_TURN = 0;
    private static final int STATE_ENEMY_TURN = 1;
    private static final int STATE_GAME_OVER = 2;

    private int state;
    private int turnCount;

    // 焦点与选择
    private int focusCol, focusRow;          // 焦点格子
    private int selectedUnit = -1;           // 当前选中的我方单位索引
    private int menuIndex = -1;              // 0=移动 1=攻击 2=待机；-1 表示未开菜单
    private int targetUnit = -1;             // 攻击目标单位索引（-1 无）
    private boolean showingMoveRange;        // 是否显示移动范围
    private boolean showingAttackRange;      // 是否显示攻击范围

    // 高亮标记（固定数组，避免每帧分配）
    private final boolean[] moveReach = new boolean[NCELL];
    private final boolean[] attackReach = new boolean[NCELL];

    // 地形
    private final byte[] terrain = new byte[NCELL];

    // 计时/动画
    private long lastFrame;
    private float animT;                      // 通用动画时间
    private float enemyTimer;                 // 敌方回合行动间隔
    private int enemyActIndex;                // 敌方行动游标
    private boolean enemyStarted;

    // 渲染对象（全部复用）
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint boldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path hexPath = new Path();
    private final RectF tmpRect = new RectF();
    private final float[] hexX = new float[NCELL];
    private final float[] hexY = new float[NCELL];

    // 文本缓存（变化时才更新）
    private String topText = "";
    private String infoName = "";
    private String infoStats = "";
    private String infoTip = "";
    private String menuText0 = "移动";
    private String menuText1 = "攻击";
    private String menuText2 = "待机";

    // 搜索缓冲（寻路/范围）
    private final int[] bfsQueue = new int[NCELL];
    private final int[] bfsDist = new int[NCELL];
    private final boolean[] bfsVisited = new boolean[NCELL];

    private final AppContext ctx;
    private final Random rng = new Random(12345L);

    // 分数
    private int kills;
    private int score;

    // 按住状态（本玩法方向键用离散触发，无需按住；但保留以符合协议）
    private boolean leftDown, rightDown, upDown, downDown;

    public MyGame(AppContext ctx) {
        this.ctx = ctx;
        paint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(3f);
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        textPaint.setTextSize(22f);
        boldPaint.setColor(AppPalette.TEXT_PRIMARY);
        boldPaint.setTextSize(28f);
        boldPaint.setTypeface(Typeface.DEFAULT_BOLD);

        // 预计算每个格子的中心坐标
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int idx = r * COLS + c;
                hexX[idx] = BOARD_X + c * HEX_W + ((r & 1) == 1 ? HEX_W * 0.5f : 0f);
                hexY[idx] = BOARD_Y + r * ROW_STEP;
            }
        }
        // 预建单位对象池
        for (int i = 0; i < MAX_UNITS; i++) {
            units[i] = new Unit();
        }
    }

    // ---------- 生命周期 ----------

    public void reset(long now) {
        lastFrame = now;
        animT = 0f;
        state = STATE_PLAYER_TURN;
        turnCount = 0;
        focusCol = 3;
        focusRow = 6;
        selectedUnit = -1;
        menuIndex = -1;
        targetUnit = -1;
        showingMoveRange = false;
        showingAttackRange = false;
        enemyStarted = false;
        enemyTimer = 0f;
        enemyActIndex = 0;
        kills = 0;
        score = 0;
        leftDown = rightDown = upDown = downDown = false;

        // 清空可达标记
        for (int i = 0; i < NCELL; i++) {
            moveReach[i] = false;
            attackReach[i] = false;
            terrain[i] = TERRAIN_PLAIN;
        }
        // 布置地形（示例：中间几格森林/山地）
        terrain[2 * COLS + 2] = TERRAIN_FOREST;
        terrain[2 * COLS + 3] = TERRAIN_FOREST;
        terrain[3 * COLS + 4] = TERRAIN_MOUNTAIN;
        terrain[4 * COLS + 1] = TERRAIN_FOREST;
        terrain[5 * COLS + 5] = TERRAIN_MOUNTAIN;

        // 布置单位
        unitCount = 0;
        // 我方
        spawnUnit(TEAM_PLAYER, TYPE_SWORDSMAN, 2, 6);
        spawnUnit(TEAM_PLAYER, TYPE_ARCHER, 3, 6);
        spawnUnit(TEAM_PLAYER, TYPE_MAGE, 4, 6);
        // 敌方
        spawnUnit(TEAM_ENEMY, TYPE_SWORDSMAN, 2, 1);
        spawnUnit(TEAM_ENEMY, TYPE_ARCHER, 3, 1);
        spawnUnit(TEAM_ENEMY, TYPE_MAGE, 5, 1);

        updateTopText();
        updateInfoText();
    }

    public void onPause(long now) {
        leftDown = rightDown = upDown = downDown = false;
    }

    public void onResume(long now) {
        lastFrame = now;
        animT = 0f;
        // 清掉可能残留的按住状态
        leftDown = rightDown = upDown = downDown = false;
    }

    public void onStop() {
        if (score > 0) {
            ctx.submitScore(score);
        }
    }

    // ---------- 输入 ----------

    public boolean onKeyDown(String action, long now) {
        if (InputActions.MOVE_LEFT.equals(action)) {
            leftDown = true;
            handleDirection(-1, 0);
            return true;
        }
        if (InputActions.MOVE_RIGHT.equals(action)) {
            rightDown = true;
            handleDirection(1, 0);
            return true;
        }
        if (InputActions.MOVE_UP.equals(action)) {
            upDown = true;
            handleDirection(0, -1);
            return true;
        }
        if (InputActions.MOVE_DOWN.equals(action)) {
            downDown = true;
            handleDirection(0, 1);
            return true;
        }
        if (InputActions.CONFIRM.equals(action)) {
            handleConfirm();
            return true;
        }
        return false;
    }

    public boolean onKeyUp(String action, long now) {
        if (InputActions.MOVE_LEFT.equals(action)) { leftDown = false; return true; }
        if (InputActions.MOVE_RIGHT.equals(action)) { rightDown = false; return true; }
        if (InputActions.MOVE_UP.equals(action)) { upDown = false; return true; }
        if (InputActions.MOVE_DOWN.equals(action)) { downDown = false; return true; }
        return false;
    }

    private void handleDirection(int dc, int dr) {
        if (state == STATE_GAME_OVER) {
            // 游戏结束后任意方向可重开？不，重开由宿主暂停面板负责；这里忽略
            return;
        }
        if (state == STATE_ENEMY_TURN) {
            return; // 敌方回合不接受移动焦点
        }
        if (menuIndex >= 0) {
            // 菜单打开时，左右切换菜单项
            if (dc != 0) {
                menuIndex += dc;
                if (menuIndex < 0) menuIndex = 2;
                if (menuIndex > 2) menuIndex = 0;
                return;
            }
            return; // 上下不处理
        }
        // 焦点移动（六边形 odd-r 偏移）
        int nc = focusCol + dc;
        int nr = focusRow + dr;
        if (nc < 0) nc = 0;
        if (nc >= COLS) nc = COLS - 1;
        if (nr < 0) nr = 0;
        if (nr >= ROWS) nr = ROWS - 1;
        focusCol = nc;
        focusRow = nr;
        // 焦点变化时，若在选目标模式，尝试匹配攻击目标
        if (showingAttackRange) {
            targetUnit = unitAt(focusCol, focusRow);
            if (targetUnit >= 0 && units[targetUnit].team != TEAM_ENEMY) {
                targetUnit = -1;
            }
        }
        updateInfoText();
    }

    private void handleConfirm() {
        if (state == STATE_GAME_OVER) {
            return;
        }
        if (state == STATE_ENEMY_TURN) {
            return;
        }
        // 1) 菜单打开：执行菜单项
        if (menuIndex >= 0) {
            if (menuIndex == 0) {
                // 移动：进入移动目标选择（用焦点格子）
                // 这里简化为：菜单里选“移动”后，焦点已在可达格上则移动
                if (selectedUnit >= 0 && moveReach[focusRow * COLS + focusCol]) {
                    moveSelectedTo(focusCol, focusRow);
                }
                closeMenu();
                return;
            }
            if (menuIndex == 1) {
                // 攻击：进入目标选择
                showingMoveRange = false;
                showingAttackRange = true;
                computeAttackRange(selectedUnit);
                menuIndex = -1;
                targetUnit = -1;
                updateInfoText();
                return;
            }
            if (menuIndex == 2) {
                // 待机
                endPlayerUnitAction();
                return;
            }
            return;
        }

        // 2) 攻击目标模式：确认攻击
        if (showingAttackRange) {
            if (targetUnit >= 0 && units[targetUnit].team == TEAM_ENEMY) {
                performAttack(selectedUnit, targetUnit);
                closeMenu();
                endPlayerUnitAction();
            } else {
                // 没选到目标：取消攻击模式
                showingAttackRange = false;
                updateInfoText();
            }
            return;
        }

        // 3) 未选中单位：尝试选中焦点格的我方单位
        int u = unitAt(focusCol, focusRow);
        if (u >= 0 && units[u].team == TEAM_PLAYER && units[u].alive) {
            selectedUnit = u;
            menuIndex = -1;
            showingMoveRange = true;
            showingAttackRange = false;
            computeMoveRange(u);
            updateInfoText();
            return;
        }
        // 4) 已选中单位但未开菜单：打开菜单
        if (selectedUnit >= 0 && units[selectedUnit].alive) {
            menuIndex = 0;
            showingMoveRange = false;
            updateInfoText();
            return;
        }
        // 5) 点空白：取消选择
        selectedUnit = -1;
        showingMoveRange = false;
        showingAttackRange = false;
        updateInfoText();
    }

    private void closeMenu() {
        menuIndex = -1;
        showingMoveRange = false;
        showingAttackRange = false;
        targetUnit = -1;
        updateInfoText();
    }

    private void endPlayerUnitAction() {
        if (selectedUnit >= 0) {
            units[selectedUnit].acted = true;
        }
        selectedUnit = -1;
        menuIndex = -1;
        showingMoveRange = false;
        showingAttackRange = false;
        targetUnit = -1;
        // 检查是否所有我方单位都已行动
        if (allPlayerActed()) {
            startEnemyTurn();
        }
        updateInfoText();
    }

    // ---------- 单位与战斗 ----------

    private void spawnUnit(int team, int type, int col, int row) {
        if (unitCount >= MAX_UNITS) return;
        Unit u = units[unitCount];
        u.reset();
        u.team = team;
        u.type = type;
        u.col = col;
        u.row = row;
        u.alive = true;
        u.acted = false;
        switch (type) {
            case TYPE_SWORDSMAN:
                u.name = "剑士";
                u.maxHp = 30; u.hp = 30; u.atk = 10; u.def = 4; u.mov = 3; u.range = 1;
                break;
            case TYPE_ARCHER:
                u.name = "弓手";
                u.maxHp = 22; u.hp = 22; u.atk = 9; u.def = 2; u.mov = 3; u.range = 2;
                break;
            case TYPE_MAGE:
                u.name = "法师";
                u.maxHp = 18; u.hp = 18; u.atk = 12; u.def = 1; u.mov = 2; u.range = 2;
                break;
        }
        unitCount++;
    }

    private int unitAt(int col, int row) {
        for (int i = 0; i < unitCount; i++) {
            Unit u = units[i];
            if (u.alive && u.col == col && u.row == row) return i;
        }
        return -1;
    }

    private void computeMoveRange(int unitIdx) {
        for (int i = 0; i < NCELL; i++) {
            moveReach[i] = false;
            bfsDist[i] = 999;
            bfsVisited[i] = false;
        }
        Unit u = units[unitIdx];
        int start = u.row * COLS + u.col;
        int head = 0, tail = 0;
        bfsQueue[tail++] = start;
        bfsDist[start] = 0;
        bfsVisited[start] = true;

        while (head < tail) {
            int cur = bfsQueue[head++];
            int d = bfsDist[cur];
            if (d >= u.mov) continue;
            int cc = cur % COLS;
            int cr = cur / COLS;
            // 6 个邻居（odd-r）
            for (int k = 0; k < 6; k++) {
                int nc = cc + NEIGHBOR_DC[(cr & 1)][k];
                int nr = cr + NEIGHBOR_DR[k];
                if (nc < 0 || nc >= COLS || nr < 0 || nr >= ROWS) continue;
                int ni = nr * COLS + nc;
                if (bfsVisited[ni]) continue;
                if (terrain[ni] == TERRAIN_MOUNTAIN) continue; // 山地不可走
                if (unitAt(nc, nr) >= 0) continue;              // 有单位不可走
                int cost = (terrain[ni] == TERRAIN_FOREST) ? 2 : 1;
                bfsDist[ni] = d + cost;
                if (bfsDist[ni] <= u.mov) {
                    moveReach[ni] = true;
                }
                bfsVisited[ni] = true;
                bfsQueue[tail++] = ni;
            }
        }
        // 起点本身也可选（原地）
        moveReach[start] = true;
    }

    private void computeAttackRange(int unitIdx) {
        for (int i = 0; i < NCELL; i++) {
            attackReach[i] = false;
        }
        if (unitIdx < 0) return;
        Unit u = units[unitIdx];
        int cc = u.col, cr = u.row;
        for (int i = 0; i < NCELL; i++) {
            int c = i % COLS;
            int r = i / COLS;
            int dist = hexDistance(cc, cr, c, r);
            if (dist >= 1 && dist <= u.range) {
                attackReach[i] = true;
            }
        }
    }

    private void moveSelectedTo(int col, int row) {
        if (selectedUnit < 0) return;
        Unit u = units[selectedUnit];
        u.col = col;
        u.row = row;
        showingMoveRange = false;
        // 移动后自动打开菜单
        menuIndex = 0;
        updateInfoText();
    }

    private void performAttack(int attackerIdx, int targetIdx) {
        Unit a = units[attackerIdx];
        Unit t = units[targetIdx];
        if (!a.alive || !t.alive) return;
        int dist = hexDistance(a.col, a.row, t.col, t.row);
        if (dist > a.range) return;
        int defBonus = terrainDefense(t.col, t.row);
        int dmg = a.atk - t.def - defBonus;
        if (dmg < 1) dmg = 1;
        t.hp -= dmg;
        if (t.hp <= 0) {
            t.hp = 0;
            t.alive = false;
            if (t.team == TEAM_ENEMY) {
                kills++;
                score += 100;
            }
        }
        // 攻击者也标记已行动
        a.acted = true;
    }

    private int terrainDefense(int col, int row) {
        int t = terrain[row * COLS + col];
        if (t == TERRAIN_FOREST) return 2;
        if (t == TERRAIN_MOUNTAIN) return 3;
        return 0;
    }

    private boolean allPlayerActed() {
        for (int i = 0; i < unitCount; i++) {
            Unit u = units[i];
            if (u.alive && u.team == TEAM_PLAYER && !u.acted) return false;
        }
        return true;
    }

    private boolean allEnemyDead() {
        for (int i = 0; i < unitCount; i++) {
            Unit u = units[i];
            if (u.alive && u.team == TEAM_ENEMY) return false;
        }
        return true;
    }

    private boolean allPlayerDead() {
        for (int i = 0; i < unitCount; i++) {
            Unit u = units[i];
            if (u.alive && u.team == TEAM_PLAYER) return false;
        }
        return true;
    }

    // ---------- 回合流转 ----------

    private void startEnemyTurn() {
        state = STATE_ENEMY_TURN;
        enemyStarted = false;
        enemyActIndex = 0;
        enemyTimer = 0.4f; // 短暂停顿
        updateTopText();
    }

    private void startPlayerTurn() {
        state = STATE_PLAYER_TURN;
        turnCount++;
        for (int i = 0; i < unitCount; i++) {
            Unit u = units[i];
            if (u.alive && u.team == TEAM_PLAYER) {
                u.acted = false;
            }
        }
        selectedUnit = -1;
        menuIndex = -1;
        showingMoveRange = false;
        showingAttackRange = false;
        targetUnit = -1;
        updateTopText();
        updateInfoText();
    }

    private void updateEnemyTurn(float dt) {
        if (state != STATE_ENEMY_TURN) return;
        enemyTimer -= dt;
        if (enemyTimer > 0f) return;

        // 找到下一个未行动的敌方单位
        while (enemyActIndex < unitCount) {
            Unit u = units[enemyActIndex];
            if (u.alive && u.team == TEAM_ENEMY && !u.acted) {
                break;
            }
            enemyActIndex++;
        }
        if (enemyActIndex >= unitCount) {
            // 敌方回合结束
            for (int i = 0; i < unitCount; i++) {
                Unit u = units[i];
                if (u.alive && u.team == TEAM_ENEMY) u.acted = false;
            }
            if (allEnemyDead()) {
                state = STATE_GAME_OVER;
                updateTopText();
                return;
            }
            startPlayerTurn();
            return;
        }

        Unit enemy = units[enemyActIndex];
        // 简单 AI：找最近的我方单位，若在射程内则攻击，否则朝其移动
        int nearest = -1;
        int bestDist = 999;
        for (int i = 0; i < unitCount; i++) {
            Unit p = units[i];
            if (p.alive && p.team == TEAM_PLAYER) {
                int d = hexDistance(enemy.col, enemy.row, p.col, p.row);
                if (d < bestDist) { bestDist = d; nearest = i; }
            }
        }
        if (nearest >= 0) {
            Unit target = units[nearest];
            if (bestDist <= enemy.range) {
                performAttack(enemyActIndex, nearest);
            } else {
                // 朝目标移动一步（简化：直接选一个能缩短距离的相邻空格）
                int stepCol = enemy.col;
                int stepRow = enemy.row;
                int bestNewDist = bestDist;
                int cc = enemy.col, cr = enemy.row;
                for (int k = 0; k < 6; k++) {
                    int nc = cc + NEIGHBOR_DC[(cr & 1)][k];
                    int nr = cr + NEIGHBOR_DR[k];
                    if (nc < 0 || nc >= COLS || nr < 0 || nr >= ROWS) continue;
                    if (terrain[nr * COLS + nc] == TERRAIN_MOUNTAIN) continue;
                    if (unitAt(nc, nr) >= 0) continue;
                    int d = hexDistance(nc, nr, target.col, target.row);
                    if (d < bestNewDist) {
                        bestNewDist = d;
                        stepCol = nc;
                        stepRow = nr;
                    }
                }
                enemy.col = stepCol;
                enemy.row = stepRow;
                // 移动后若在射程内，立刻攻击
                int d2 = hexDistance(enemy.col, enemy.row, target.col, target.row);
                if (d2 <= enemy.range) {
                    performAttack(enemyActIndex, nearest);
                }
            }
        }
        enemy.acted = true;
        enemyActIndex++;
        enemyTimer = 0.35f;
    }

    // ---------- 每帧 ----------

    public void frame(Canvas c, long now) {
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrame) / 1000f));
        lastFrame = now;
        animT += dt;

        // 逻辑
        if (state == STATE_ENEMY_TURN) {
            updateEnemyTurn(dt);
        }
        if (state == STATE_PLAYER_TURN) {
            if (allEnemyDead()) {
                state = STATE_GAME_OVER;
                score += 500;
                updateTopText();
            } else if (allPlayerDead()) {
                state = STATE_GAME_OVER;
                updateTopText();
            }
        }

        // 渲染
        render(c);
    }

    private void render(Canvas c) {
        c.drawColor(AppPalette.BACKGROUND);

        // 顶部信息栏
        paint.setColor(AppPalette.SURFACE);
        c.drawRect(0f, 0f, 1280f, 56f, paint);
        boldPaint.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(topText, 32f, 38f, boldPaint);

        // 棋盘
        for (int r = 0; r < ROWS; r++) {
            for (int col = 0; col < COLS; col++) {
                int idx = r * COLS + col;
                float cx = hexX[idx];
                float cy = hexY[idx];
                drawHex(c, cx, cy, idx);
            }
        }

        // 高亮：移动范围 / 攻击范围
        if (showingMoveRange) {
            for (int i = 0; i < NCELL; i++) {
                if (moveReach[i]) {
                    paint.setColor(0x5533CCAA);
                    buildHex(hexX[i], hexY[i]);
                    c.drawPath(hexPath, paint);
                }
            }
        }
        if (showingAttackRange) {
            for (int i = 0; i < NCELL; i++) {
                if (attackReach[i]) {
                    paint.setColor(0x55CC5533);
                    buildHex(hexX[i], hexY[i]);
                    c.drawPath(hexPath, paint);
                }
            }
        }

        // 单位
        for (int i = 0; i < unitCount; i++) {
            Unit u = units[i];
            if (!u.alive) continue;
            drawUnit(c, u, i);
        }

        // 焦点框
        int fIdx = focusRow * COLS + focusCol;
        float fx = hexX[fIdx];
        float fy = hexY[fIdx];
        strokePaint.setColor(AppPalette.ACCENT);
        strokePaint.setStrokeWidth(4f);
        buildHex(fx, fy);
        c.drawPath(hexPath, strokePaint);

        // 指令菜单
        if (menuIndex >= 0) {
            drawMenu(c);
        }

        // 底部信息栏
        paint.setColor(AppPalette.SURFACE);
        c.drawRect(0f, 640f, 1280f, 720f, paint);
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        c.drawText(infoName, 32f, 674f, textPaint);
        c.drawText(infoStats, 32f, 704f, textPaint);
        textPaint.setColor(AppPalette.TEXT_SECONDARY);
        c.drawText(infoTip, 640f, 704f, textPaint);

        // 游戏结束遮罩
        if (state == STATE_GAME_OVER) {
            paint.setColor(AppPalette.SCRIM);
            c.drawRect(0f, 0f, 1280f, 720f, paint);
            boldPaint.setColor(AppPalette.ACCENT);
            boldPaint.setTextSize(56f);
            String msg = allEnemyDead() ? "胜利！" : "失败…";
            c.drawText(msg, 520f, 340f, boldPaint);
            textPaint.setColor(AppPalette.TEXT_PRIMARY);
            textPaint.setTextSize(28f);
            c.drawText("按返回键打开暂停面板重开", 430f, 400f, textPaint);
            boldPaint.setTextSize(28f);
        }
    }

    private void drawHex(Canvas c, float cx, float cy, int idx) {
        int t = terrain[idx];
        int color;
        if (t == TERRAIN_FOREST) color = 0xFF2E5E3E;
        else if (t == TERRAIN_MOUNTAIN) color = 0xFF4A4A55;
        else color = AppPalette.SURFACE_ELEVATED;
        paint.setColor(color);
        buildHex(cx, cy);
        c.drawPath(hexPath, paint);
        strokePaint.setColor(AppPalette.OUTLINE);
        strokePaint.setStrokeWidth(2f);
        c.drawPath(hexPath, strokePaint);
    }

    private void drawUnit(Canvas c, Unit u, int idx) {
        float cx = hexX[u.row * COLS + u.col];
        float cy = hexY[u.row * COLS + u.col];
        // 颜色：我方青绿，敌方红
        paint.setColor(u.team == TEAM_PLAYER ? AppPalette.PRIMARY : AppPalette.ERROR);
        c.drawCircle(cx, cy - 6f, 18f, paint);
        // 血条
        float hpRatio = (float) u.hp / (float) u.maxHp;
        tmpRect.set(cx - 20f, cy + 18f, cx + 20f, cy + 26f);
        paint.setColor(AppPalette.OUTLINE);
        c.drawRect(tmpRect, paint);
        tmpRect.set(cx - 20f, cy + 18f, cx - 20f + 40f * hpRatio, cy + 26f);
        paint.setColor(hpRatio > 0.5f ? AppPalette.SUCCESS : AppPalette.ERROR);
        c.drawRect(tmpRect, paint);
        // 名字首字
        textPaint.setColor(AppPalette.TEXT_PRIMARY);
        textPaint.setTextSize(18f);
        c.drawText(u.name.substring(0, 1), cx - 9f, cy - 2f, textPaint);
    }

    private void drawMenu(Canvas c) {
        // 菜单浮在焦点格右侧
        int fIdx = focusRow * COLS + focusCol;
        float mx = hexX[fIdx] + HEX_W * 0.6f;
        float my = hexY[fIdx] - 40f;
        if (mx > 1000f) mx = 1000f;
        if (my < 70f) my = 70f;
        paint.setColor(AppPalette.SURFACE);
        tmpRect.set(mx, my, mx + 150f, my + 150f);
        c.drawRect(tmpRect, paint);
        strokePaint.setColor(AppPalette.OUTLINE);
        strokePaint.setStrokeWidth(2f);
        c.drawRect(tmpRect, strokePaint);

        String[] labels = {menuText0, menuText1, menuText2};
        for (int i = 0; i < 3; i++) {
            float ty = my + 40f + i * 40f;
            if (i == menuIndex) {
                paint.setColor(AppPalette.PRIMARY);
                c.drawRect(mx + 8f, ty - 26f, mx + 142f, ty + 6f, paint);
                textPaint.setColor(AppPalette.BACKGROUND);
            } else {
                textPaint.setColor(AppPalette.TEXT_PRIMARY);
            }
            c.drawText(labels[i], mx + 24f, ty, textPaint);
        }
    }

    private void buildHex(float cx, float cy) {
        hexPath.reset();
        for (int i = 0; i < 6; i++) {
            double angle = Math.PI / 180.0 * (60.0 * i - 30.0);
            float x = cx + (float) (HEX_R * Math.cos(angle));
            float y = cy + (float) (HEX_R * Math.sin(angle));
            if (i == 0) hexPath.moveTo(x, y);
            else hexPath.lineTo(x, y);
        }
        hexPath.close();
    }

    // ---------- 六边形数学 ----------

    private static final int[][] NEIGHBOR_DC = {
            // 偶行 (r even)
            { 1, 1, 0, -1, -1, 0 },
            // 奇行 (r odd)
            { 1, 0, -1, -1, 0, 1 }
    };
    private static final int[] NEIGHBOR_DR = { 0, -1, -1, 0, 1, 1 };

    private int hexDistance(int c1, int r1, int c2, int r2) {
        // 转立方坐标
        int x1 = c1 - (r1 - (r1 & 1)) / 2;
        int z1 = r1;
        int y1 = -x1 - z1;
        int x2 = c2 - (r2 - (r2 & 1)) / 2;
        int z2 = r2;
        int y2 = -x2 - z2;
        return (Math.abs(x1 - x2) + Math.abs(y1 - y2) + Math.abs(z1 - z2)) / 2;
    }

    // ---------- 文本更新（变化时才拼） ----------

    private void updateTopText() {
        String s;
        if (state == STATE_PLAYER_TURN) s = "你的回合 · 第 " + (turnCount + 1) + " 回合";
        else if (state == STATE_ENEMY_TURN) s = "敌方回合…";
        else s = "游戏结束";
        topText = s + "   击杀 " + kills + "   分数 " + score;
    }

    private void updateInfoText() {
        if (showingAttackRange && selectedUnit >= 0) {
            Unit u = units[selectedUnit];
            infoName = u.name + "（选择攻击目标）";
            infoStats = "ATK " + u.atk + "  射程 " + u.range;
            infoTip = "方向键移动焦点，OK 确认目标";
            return;
        }
        if (selectedUnit >= 0 && units[selectedUnit].alive) {
            Unit u = units[selectedUnit];
            infoName = u.name + (u.acted ? "（已行动）" : "");
            infoStats = "HP " + u.hp + "/" + u.maxHp + "  ATK " + u.atk + "  DEF " + u.def + "  MOV " + u.mov + "  射程 " + u.range;
            infoTip = "OK 打开指令菜单";
            return;
        }
        int u = unitAt(focusCol, focusRow);
        if (u >= 0 && units[u].alive) {
            Unit unit = units[u];
            infoName = unit.name + (unit.team == TEAM_PLAYER ? "（我方）" : "（敌方）");
            infoStats = "HP " + unit.hp + "/" + unit.maxHp + "  ATK " + unit.atk + "  DEF " + unit.def + "  MOV " + unit.mov + "  射程 " + unit.range;
        } else {
            infoName = "地形：" + terrainName(terrain[focusRow * COLS + focusCol]);
            infoStats = "坐标 (" + focusCol + ", " + focusRow + ")";
        }
        infoTip = "OK 选中我方单位";
    }

    private String terrainName(int t) {
        if (t == TERRAIN_FOREST) return "森林（防+2，移动耗2）";
        if (t == TERRAIN_MOUNTAIN) return "山地（防+3，不可走）";
        return "平地";
    }

    // ---------- 单位数据 ----------

    private static final class Unit {
        int team;
        int type;
        String name;
        int col, row;
        int maxHp, hp;
        int atk, def, mov, range;
        boolean alive;
        boolean acted;

        void reset() {
            team = 0; type = 0; name = "";
            col = 0; row = 0;
            maxHp = hp = 0;
            atk = def = mov = range = 0;
            alive = false;
            acted = false;
        }
    }
}