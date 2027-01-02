package tv.wanban.apps.zizhenmozhan;

/** Immutable chapter rules. Briefing and spawning read the same sequence. */
final class MozhanChapter {
    static final int COUNT = 6;
    static final String TITLE = "第一章 · 江南定墨";
    private static final String[] GLYPHS = {"盾", "弓", "骑"};
    static final Stage[] STAGES = {
        new Stage("渡口初阵", "落日渡口", "常规交战，三波敌军逐次推进",
                "先弓破盾，再补盾稳住前线；盾弓骑可成三军破阵。", false, "篡", 0,
                new int[]{0,0,1, 0,1,0, 0,1,2}),
        new Stage("月下夺墨", "月夜江南", "第三波敌将蓄力 4 秒，夺走最多 30 墨",
                "弓兵居多，骑兵迎击；预警时先出兵，或蓄满按 ↑ 打断。", true, "蚀", 0,
                new int[]{1,1,0, 1,2,1, 0,1,2}),
        new Stage("竹林破盾", "青竹古渡", "重甲守军：敌方盾兵生命 +25%",
                "盾兵居多，疾风配合弓弓弓；留盾保护弓兵。", false, "篡", 0,
                new int[]{0,0,0, 0,0,1, 0,1,0}),
        new Stage("古道截骑", "落日古道", "急行骑队：敌方骑兵移速 +20%",
                "骑兵居多，厚甲配合盾盾盾；及早建立盾兵前线。", false, "篡", 0,
                new int[]{2,2,0, 2,1,2, 0,2,2}),
        new Stage("孤城援军", "薄暮孤城", "三军增援：每波额外增加 2 名敌兵",
                "混编轮换，墨泉支持补兵；盾弓医可减伤并持续回血。", false, "篡", 2,
                new int[]{1,0,1, 2,1,0, 1,2,0}),
        new Stage("墨关决战", "月下墨关", "霸：开场夺墨；半血蓄力 4 秒后狂暴",
                "先应对夺墨，留 ↑ 打断狂暴；击败敌将后清完余兵。", true, "霸", 0,
                new int[]{0,1,2, 2,0,1, 1,2,0})
    };

    static Stage at(int level) {
        return STAGES[Math.max(0, Math.min(COUNT - 1, level - 1))];
    }

    static final class Stage {
        final String name, terrain, rule, tip, boss, heading, briefing;
        final String[] previews = new String[3];
        final boolean night;
        final int extra;
        private final int[] order;

        Stage(String name, String terrain, String rule, String tip, boolean night,
              String boss, int extra, int[] order) {
            this.name = name; this.terrain = terrain; this.rule = rule; this.tip = tip;
            this.night = night; this.boss = boss; this.extra = extra; this.order = order;
            heading = name + "  ·  " + terrain;
            for (int w = 0; w < 3; w++) {
                previews[w] = GLYPHS[order[w * 3]] + " → " + GLYPHS[order[w * 3 + 1]]
                        + " → " + GLYPHS[order[w * 3 + 2]];
            }
            briefing = "一波 " + previews[0] + "     二波 " + previews[1] + "     三波 " + previews[2];
        }

        int enemyType(int wave, int spawned, int total) {
            int group = Math.min(2, spawned * 3 / Math.max(1, total));
            return order[Math.max(0, Math.min(2, wave)) * 3 + group];
        }
    }
}
