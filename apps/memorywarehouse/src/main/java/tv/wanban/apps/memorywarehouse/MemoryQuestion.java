package tv.wanban.apps.memorywarehouse;

/** One immutable question and its evidence from this exact generated session. */
final class MemoryQuestion {
    final String id, stem, evidence;
    final String[] options;
    final int correct;
    final int[][] patterns;

    MemoryQuestion(String id, String stem, String[] options, int correct, String evidence) {
        this(id, stem, options, correct, evidence, null);
    }

    MemoryQuestion(String id, String stem, String[] options, int correct, String evidence, int[][] patterns) {
        this.id = id; this.stem = stem; this.options = options; this.correct = correct;
        this.evidence = evidence; this.patterns = patterns;
    }
}
