package nvimulator.core;

import static nvimulator.core.Fixture.*;

/** A closed fold counts as one line. Most tests use l0..l9 with lines 2..5 folded. */
public class FoldTest {
    private static Fixture at(int line) { return lines(10).fold(2, 5).caretLine(line); }

    /** Runs keys from a line and expects the caret line, with the fold still closed. */
    private static void moves(int from, String keys, int to) {
        Fixture f = at(from).keys(keys);
        if (f.caretLine() != to)
            throw new AssertionError(from + " " + keys + ": expected line " + to + " but was " + f.caretLine());
        assertTrue(from + " " + keys + ": opened the fold", f.foldsOpened() == 0);
    }

    /** Runs keys from a line and expects the lines that are left. */
    private static void leaves(int from, String keys, String text) {
        eq(text, at(from).keys(keys).editor().text.toString());
    }

    public static void testDownUp() {
        moves(2, "j", 6);
        moves(1, "j", 2);
        moves(1, "2j", 6);
        moves(0, "4j", 7);
        moves(6, "k", 2);
        moves(6, "2k", 1);
        moves(2, "k", 1);
        moves(2, "99j", 9);
        moves(9, "99k", 0);
    }

    public static void testLineStartMotions() {
        moves(2, "+", 6);
        moves(2, "<CR>", 6);
        moves(6, "-", 2);
        moves(1, "3_", 6);
        moves(1, "3$", 6);
    }

    public static void testDownKeepsColumn() {
        Fixture f = of("ab|c\nabc\nx\nabc").fold(1, 2).keys("jj");
        eq("abc\nabc\nx\nab|c", f.render());
    }

    public static void testDownFailsOnLastFold() {
        Fixture f = lines(4).fold(1, 3).caretLine(1).keys("j");
        eq(1, f.caretLine());
        eq(1, f.beeps());
        eq(0, f.foldsOpened());
    }

    public static void testGoToLine() {
        moves(0, "4G", 2);
        moves(9, "4gg", 2);
        Fixture f = lines(6).fold(3, 5).keys("G");
        eq(3, f.caretLine());
        eq(0, f.foldsOpened());
    }

    public static void testNestedFolds() {
        eq(7, lines(10).fold(2, 6).fold(3, 4).caretLine(2).keys("j").caretLine());
        eq(2, lines(10).fold(2, 6).fold(3, 4).caretLine(7).keys("k").caretLine());
    }

    public static void testDelete() {
        leaves(2, "dd", "l0\nl1\nl6\nl7\nl8\nl9");
        leaves(1, "2dd", "l0\nl6\nl7\nl8\nl9");
        leaves(2, "2dd", "l0\nl1\nl7\nl8\nl9");
        leaves(1, "dj", "l0\nl6\nl7\nl8\nl9");
        leaves(2, "dj", "l0\nl1\nl7\nl8\nl9");
        leaves(6, "dk", "l0\nl1\nl7\nl8\nl9");
        leaves(2, "dgg", "l6\nl7\nl8\nl9");
        leaves(1, "dd", "l0\nl2\nl3\nl4\nl5\nl6\nl7\nl8\nl9");
    }

    public static void testDeleteLastFold() {
        eq("l0", lines(4).fold(1, 3).caretLine(1).keys("dd").editor().text.toString());
        // the empty line after a final newline is not part of the fold
        eq("a\n", of("a\n|b\nc\n").fold(1, 3).keys("dd").editor().text.toString());
    }

    public static void testYank() {
        Fixture f = at(2).keys("yy");
        eq("l2\nl3\nl4\nl5\n", f.register());
        eq(0, f.foldsOpened());
        eq(2, f.caretLine());
        eq("l1\nl2\nl3\nl4\nl5\n", at(1).keys("2yy").register());
        eq("l2\nl3\nl4\nl5\nl6\n", at(6).keys("yk").register());
    }

    public static void testOtherLinewiseOperators() {
        leaves(2, "ccx<Esc>", "l0\nl1\nx\nl6\nl7\nl8\nl9");
        leaves(2, "gUU", "l0\nl1\nL2\nL3\nL4\nL5\nl6\nl7\nl8\nl9");
        leaves(2, ">>", "l0\nl1\n    l2\n    l3\n    l4\n    l5\nl6\nl7\nl8\nl9");
        Fixture f = at(2).keys("==");
        eq(2, f.lastReindent()[0]);
        eq(5, f.lastReindent()[1]);
    }

    public static void testCharwiseStaysOnItsLine() {
        leaves(2, "x", "l0\nl1\n2\nl3\nl4\nl5\nl6\nl7\nl8\nl9");
        leaves(2, "D", "l0\nl1\n\nl3\nl4\nl5\nl6\nl7\nl8\nl9");
    }

    public static void testVisualLine() {
        eq("l2\nl3\nl4\nl5\n", at(2).keys("V").selectedText());
        eq("l1\nl2\nl3\nl4\nl5\n", at(1).keys("Vj").selectedText());
        eq("l2\nl3\nl4\nl5\nl6\n", at(6).keys("Vk").selectedText());
        eq("l1\nl2\nl3\nl4\nl5\n", at(2).keys("Vk").selectedText());
        leaves(2, "Vd", "l0\nl1\nl6\nl7\nl8\nl9");
        leaves(2, "VJ", "l0\nl1\nl2 l3 l4 l5\nl6\nl7\nl8\nl9");
        eq(0, at(2).keys("V").foldsOpened());
    }

    public static void testVisualRange() {
        int[] r = at(2).keys("V<Esc>").engine().lastVisualLines();
        eq(2, r[0]);
        eq(5, r[1]);
        r = at(2).keys("v<Esc>").engine().lastVisualLines();
        eq(2, r[1]);
    }

    public static void testOpenLine() {
        leaves(2, "ox<Esc>", "l0\nl1\nl2\nl3\nl4\nl5\nx\nl6\nl7\nl8\nl9");
        leaves(2, "Ox<Esc>", "l0\nl1\nx\nl2\nl3\nl4\nl5\nl6\nl7\nl8\nl9");
        eq("l0\nl1\nl2\nx", lines(3).fold(1, 2).caretLine(1).keys("ox<Esc>").editor().text.toString());
    }

    // ---- 30 lines, 10 on screen, 2..11 folded: lines 0 1 2 12 13 14 15 16 17 18 are on screen
    private static Fixture screen(int first, int caret) {
        return lines(30).fold(2, 11).caretLine(caret).viewport(first, 10);
    }

    private static void view(Fixture f, int first, int caret) {
        eq("first " + first + " caret " + caret, "first " + f.firstVisibleLine() + " caret " + f.caretLine());
        eq(0, f.foldsOpened());
    }

    public static void testHalfPage() {
        view(screen(0, 0).keys("<C-d>"), 14, 14);
        view(screen(0, 0).keys("<C-d><C-u>"), 0, 0);
        view(screen(0, 0).keys("2<C-d>"), 2, 2);
        view(screen(20, 22).keys("<C-d>"), 20, 27);
    }

    public static void testScrollLines() {
        view(screen(2, 2).keys("<C-e>"), 12, 12);
        view(screen(12, 14).keys("<C-y>"), 2, 14);
        view(screen(2, 19).keys("<C-y>"), 1, 19);
        view(screen(2, 20).keys("<C-y>"), 1, 19);
    }

    public static void testScrollPosition() {
        view(screen(0, 18).keys("zb"), 0, 18);
        view(screen(0, 18).keys("zz"), 14, 18);
        view(screen(0, 18).keys("zt"), 18, 18);
        view(screen(0, 18).keys("5zt"), 2, 2);
    }

    public static void testScreenLines() {
        view(screen(0, 0).keys("L"), 0, 18);
        view(screen(0, 0).keys("8L"), 0, 2);
        view(screen(0, 0).keys("M"), 0, 13);
        view(screen(0, 0).keys("4H"), 0, 12);
    }

    // ---- fold commands: 0 a / 1 b { 2 c / 3 d { 4 e 5 f } 6 g } 7 h / 8 i { 9 j } 10 k
    private static Fixture nested(int line) {
        return lines(11).levels(0, 0, 1, 1, 2, 2, 1, 0, 0, 1, 0).caretLine(line);
    }

    /** Runs keys and expects the visible lines and, marked with *, the caret line. */
    private static void shows(int line, String keys, String visible) {
        Fixture f = nested(line).keys(keys);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 11; i++)
            if (f.editor().lineVisible(i)) sb.append(i == f.caretLine() ? "*" : "").append(i).append(' ');
        String got = sb.toString().trim();
        if (!got.equals(visible)) throw new AssertionError(line + " " + keys + ": expected <" + visible + "> but was <" + got + ">");
        assertTrue(line + " " + keys + ": caret opened a fold", f.foldsOpened() == 0);
    }

    public static void testClose() {
        shows(1, "zc", "0 *1 7 8 9 10");
        shows(2, "zc", "0 *1 7 8 9 10");
        shows(3, "zc", "0 1 2 *3 6 7 8 9 10");
        shows(5, "zc", "0 1 2 *3 6 7 8 9 10");
        shows(5, "zczc", "0 *1 7 8 9 10");
        shows(5, "2zc", "0 *1 7 8 9 10");
        shows(1, "zczc", "0 *1 7 8 9 10");
        // the fold above a closed one is not touched
        shows(8, "zczc", "0 1 2 3 4 5 6 7 *8 10");
        shows(5, "zC", "0 *1 7 8 9 10");
        eq(1, nested(0).keys("zc").beeps());
        eq(1, nested(7).keys("zC").beeps());
    }

    public static void testOpen() {
        shows(1, "zczo", "0 *1 2 3 6 7 8 9 10");
        shows(1, "zczojjzo", "0 1 2 *3 4 5 6 7 8 9 10");
        shows(1, "zczO", "0 *1 2 3 4 5 6 7 8 9 10");
        shows(3, "zckzO", "0 1 *2 3 4 5 6 7 8 9 10");
        shows(5, "zo", "0 1 2 3 4 *5 6 7 8 9 10");
        eq(1, nested(0).keys("zo").beeps());
        eq(1, nested(0).keys("zO").beeps());
    }

    public static void testToggle() {
        shows(5, "za", "0 1 2 *3 6 7 8 9 10");
        shows(5, "zaza", "0 1 2 *3 4 5 6 7 8 9 10");
        shows(1, "zaza", "0 *1 2 3 6 7 8 9 10");
        shows(5, "zA", "0 *1 7 8 9 10");
        shows(5, "zAzA", "0 *1 2 3 4 5 6 7 8 9 10");
    }

    public static void testAllFolds() {
        shows(5, "zM", "0 *1 7 8 10");
        shows(5, "zMzR", "0 *1 2 3 4 5 6 7 8 9 10");
        shows(5, "zm", "0 1 2 *3 6 7 8 9 10");
        shows(5, "zmzm", "0 *1 7 8 10");
        shows(5, "2zm", "0 *1 7 8 10");
        shows(5, "zmzmzm", "0 *1 7 8 10");
        shows(5, "zMzr", "0 *1 2 3 6 7 8 9 10");
        shows(5, "zMzrzr", "0 *1 2 3 4 5 6 7 8 9 10");
        shows(5, "zM2zr", "0 *1 2 3 4 5 6 7 8 9 10");
        shows(5, "zr", "0 1 2 3 4 *5 6 7 8 9 10");
    }

    public static void testFoldCommandsInVisualMode() {
        shows(1, "VGzc", "0 *1 7 8 10");
        shows(1, "zMVGzo", "0 *1 2 3 6 7 8 9 10");
        shows(1, "zMVGzO", "0 *1 2 3 4 5 6 7 8 9 10");
        shows(4, "VjzC", "0 *1 7 8 9 10");
        eq(Mode.NORMAL, nested(1).keys("VGzc").mode());
        eq(Mode.VISUAL_LINE, nested(1).keys("VzM").mode());
    }

    public static void testNextFold() {
        shows(0, "zj", "0 *1 2 3 4 5 6 7 8 9 10");
        shows(1, "zj", "0 1 2 *3 4 5 6 7 8 9 10");
        shows(0, "3zj", "0 1 2 3 4 5 6 7 *8 9 10");
        shows(1, "zczj", "0 1 7 *8 9 10");
        eq(1, nested(8).keys("zj").beeps());
    }

    public static void testPreviousFold() {
        shows(10, "zk", "0 1 2 3 4 5 6 7 8 *9 10");
        shows(10, "2zk", "0 1 2 3 4 5 *6 7 8 9 10");
        shows(6, "zk", "0 1 2 3 4 *5 6 7 8 9 10");
        shows(8, "zczk", "0 1 2 3 4 5 *6 7 8 10");
        shows(1, "zcjjzk", "0 *1 7 8 9 10");
        eq(1, nested(3).keys("zk").beeps());
    }

    public static void testFoldStartAndEnd() {
        shows(5, "[z", "0 1 2 *3 4 5 6 7 8 9 10");
        shows(5, "[z[z", "0 *1 2 3 4 5 6 7 8 9 10");
        shows(5, "2[z", "0 *1 2 3 4 5 6 7 8 9 10");
        shows(4, "]z", "0 1 2 3 4 *5 6 7 8 9 10");
        shows(4, "]z]z", "0 1 2 3 4 5 *6 7 8 9 10");
        shows(1, "]z", "0 1 2 3 4 5 *6 7 8 9 10");
        shows(3, "]z", "0 1 2 3 4 *5 6 7 8 9 10");
        eq(1, nested(0).keys("[z").beeps());
        eq(1, nested(1).keys("[z").beeps());
        eq(1, nested(6).keys("]z").beeps());
        eq(1, nested(0).keys("]z").beeps());
    }

    public static void testFoldMotionsWithOperators() {
        eq(9, nested(0).keys("dzj").editor().lineCount());
        eq("l0\nl1\n", nested(0).keys("yzj").register());
        eq("l9\nl10\n", nested(10).keys("yzk").register());
        eq("l3\nl4\n", nested(5).keys("y[z").register());
        eq("l3\nl4\nl5", nested(3).keys("V]z").selectedText().trim());
        Fixture f = nested(0).keys("dzq");
        eq(1, f.beeps());
        eq(11, f.editor().lineCount());
    }
}
