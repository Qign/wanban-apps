package tv.wanban.apps.doudizhu;

/** Generated from voice-lines-ogg-v1.json; durations include encoded silence. */
final class VoiceClips {
    private VoiceClips() {}
    static final int BID=0, SINGLE=4, PAIR=19, TRIPLE=32, TRIPLE_SINGLE=33, TRIPLE_PAIR=34,
            STRAIGHT=35, PAIR_RUN=36, PLANE=37, FOUR_TWO=38, BOMB=39, ROCKET=40,
            PASS=41, CANNOT_BEAT=42, LAST_ONE=43, LAST_TWO=44, WIN=45, LOSE=46, SPRING=47;
    static final String[] FILES={
        "bid_pass.ogg",
        "bid_1.ogg",
        "bid_2.ogg",
        "bid_3.ogg",
        "single_3.ogg",
        "single_4.ogg",
        "single_5.ogg",
        "single_6.ogg",
        "single_7.ogg",
        "single_8.ogg",
        "single_9.ogg",
        "single_10.ogg",
        "single_j.ogg",
        "single_q.ogg",
        "single_k.ogg",
        "single_a.ogg",
        "single_2.ogg",
        "single_small_joker.ogg",
        "single_big_joker.ogg",
        "pair_3.ogg",
        "pair_4.ogg",
        "pair_5.ogg",
        "pair_6.ogg",
        "pair_7.ogg",
        "pair_8.ogg",
        "pair_9.ogg",
        "pair_10.ogg",
        "pair_j.ogg",
        "pair_q.ogg",
        "pair_k.ogg",
        "pair_a.ogg",
        "pair_2.ogg",
        "triple.ogg",
        "triple_single.ogg",
        "triple_pair.ogg",
        "straight.ogg",
        "pair_run.ogg",
        "plane.ogg",
        "four_two.ogg",
        "bomb.ogg",
        "rocket.ogg",
        "pass.ogg",
        "cannot_beat.ogg",
        "last_one.ogg",
        "last_two.ogg",
        "win.ogg",
        "lose.ogg",
        "spring.ogg"
    };
    static final int[] DURATION_MS={1104,1128,1152,1176,1008,1008,960,984,984,960,936,1056,960,1032,984,960,960,1128,1080,1128,1176,1128,1128,1152,1104,1128,1176,1128,1176,1128,1152,1128,1176,1320,1320,1152,1176,1176,1296,1104,1104,1080,1248,1752,1800,1320,1344,1128};
    static int forMove(Rules.Move move){
        switch(move.type){
            case Rules.SINGLE:return SINGLE+move.high;
            case Rules.PAIR:return PAIR+move.high;
            case Rules.TRIPLE:return TRIPLE;
            case Rules.TRIPLE_SINGLE:return TRIPLE_SINGLE;
            case Rules.TRIPLE_PAIR:return TRIPLE_PAIR;
            case Rules.STRAIGHT:return STRAIGHT;
            case Rules.PAIR_RUN:return PAIR_RUN;
            case Rules.PLANE:case Rules.PLANE_SINGLE:case Rules.PLANE_PAIR:return PLANE;
            case Rules.FOUR_SINGLE:case Rules.FOUR_PAIR:return FOUR_TWO;
            case Rules.BOMB:return BOMB;
            case Rules.ROCKET:return ROCKET;
            default:return -1;
        }
    }
}
